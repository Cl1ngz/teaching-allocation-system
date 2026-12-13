package pl.pb.tas.teaching_allocation_system.services;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pb.tas.teaching_allocation_system.exceptions.ApiFieldError;
import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateStudyProgramRequest;
import pl.pb.tas.teaching_allocation_system.models.PageResponse;
import pl.pb.tas.teaching_allocation_system.models.ProgramCourseRequest;
import pl.pb.tas.teaching_allocation_system.models.StudyProgramCourseItem;
import pl.pb.tas.teaching_allocation_system.models.StudyProgramCoursesResponse;
import pl.pb.tas.teaching_allocation_system.models.StudyProgramDetail;
import pl.pb.tas.teaching_allocation_system.models.StudyProgramListItem;
import pl.pb.tas.teaching_allocation_system.models.UpdateStudyProgramCoursesRequest;
import pl.pb.tas.teaching_allocation_system.models.UpdateStudyProgramRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.Course;
import pl.pb.tas.teaching_allocation_system.models.entities.CourseProgram;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.entities.StudyProgram;
import pl.pb.tas.teaching_allocation_system.repositories.CourseProgramRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseRepository;
import pl.pb.tas.teaching_allocation_system.repositories.OrganizationalUnitRepository;
import pl.pb.tas.teaching_allocation_system.repositories.StudyProgramRepository;
import pl.pb.tas.teaching_allocation_system.services.helpers.Paging;
import pl.pb.tas.teaching_allocation_system.services.helpers.SortParser;

import static pl.pb.tas.teaching_allocation_system.services.helpers.QueryValues.blankToNull;
import static pl.pb.tas.teaching_allocation_system.services.helpers.QueryValues.searchPattern;

@Service
@Transactional(readOnly = true)
public class StudyProgramService {

	private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.asc("p.id"));
	/** Sort fields of the API mapped to the query properties. */
	private static final Map<String, String> SORT_COLUMNS = Map.of(
			"id", "p.id",
			"code", "p.code",
			"name", "p.name",
			"level", "p.level",
			"usosId", "p.usosId",
			"active", "p.active",
			"unitName", "u.name");

	private final StudyProgramRepository programRepository;
	private final CourseProgramRepository courseProgramRepository;
	private final CourseRepository courseRepository;
	private final OrganizationalUnitRepository unitRepository;

	public StudyProgramService(StudyProgramRepository programRepository,
			CourseProgramRepository courseProgramRepository, CourseRepository courseRepository,
			OrganizationalUnitRepository unitRepository) {
		this.programRepository = programRepository;
		this.courseProgramRepository = courseProgramRepository;
		this.courseRepository = courseRepository;
		this.unitRepository = unitRepository;
	}

	public PageResponse<StudyProgramListItem> getStudyPrograms(
			Long unitId, Boolean active, String q, int page, Integer size, String[] sort) {
		Page<StudyProgramListItem> items = programRepository.findListItems(unitId, active, searchPattern(q),
				Paging.pageRequest(page, size, SortParser.parse(sort, SORT_COLUMNS, DEFAULT_SORT)));
		return Paging.response(items);
	}

	public StudyProgramDetail getStudyProgram(long id) {
		return toDetail(requireProgram(id));
	}

	@Transactional
	public StudyProgramDetail createStudyProgram(CreateStudyProgramRequest request) {
		OrganizationalUnit unit = requireActiveUnit(request.unitId());
		assertUnique(null, request.code(), request.usosId());

		StudyProgram program = new StudyProgram(unit, request.code(), request.name(), request.level());
		program.setUsosId(blankToNull(request.usosId()));
		program.setActive(true);

		program = programRepository.save(program);
		return toDetail(program);
	}

	@Transactional
	public StudyProgramDetail updateStudyProgram(long id, UpdateStudyProgramRequest request) {
		StudyProgram program = requireProgram(id);
		if (!program.getVersion().equals(request.version())) {
			throw ApplicationException.staleVersion("study program");
		}
		OrganizationalUnit unit = requireActiveUnit(request.unitId());
		assertUnique(id, request.code(), request.usosId());
		program.setUnit(unit);
		program.setCode(request.code());
		program.setName(request.name());
		program.setLevel(request.level());
		program.setUsosId(blankToNull(request.usosId()));
		programRepository.saveAndFlush(program);
		return toDetail(program);
	}

	@Transactional
	public StudyProgramDetail setActive(long id, boolean active) {
		StudyProgram program = requireProgram(id);
		if (program.isActive() == active) {
			throw ApplicationException.alreadyInState("study program", active ? "active" : "inactive");
		}
		program.setActive(active);
		programRepository.saveAndFlush(program);
		return toDetail(program);
	}

	public StudyProgramCoursesResponse getProgramCourses(long id) {
		StudyProgram program = requireProgram(id);
		return new StudyProgramCoursesResponse(program.getVersion(),
				courseProgramRepository.findCourseItemsByStudyProgramId(id));
	}

	/**
	 * Full replace of the study plan. The study program's own version guards
	 * against concurrent edits: it is compared against the version the client
	 * read and then bumped compare-and-set
	 * ({@link StudyProgramRepository#incrementVersion}), because writing only
	 * the course_programs rows would not move the program's @Version. A course
	 * may appear once per program, but the same course may be planned in
	 * other programs in a different semester.
	 */
	@Transactional
	public StudyProgramCoursesResponse replaceProgramCourses(long id, UpdateStudyProgramCoursesRequest request) {
		assertNoDuplicateCourseIds(request.courses());
		StudyProgram program = requireProgram(id);
		if (!program.getVersion().equals(request.version())) {
			throw ApplicationException.staleVersion("study program");
		}
		Map<Long, Course> courses = requireActiveCourses(request.courses());

		// Compare-and-set bump: 0 rows means another change won the race
		// after the friendly check above.
		if (programRepository.incrementVersion(id, request.version()) == 0) {
			throw ApplicationException.staleVersion("study program");
		}
		courseProgramRepository.deleteByStudyProgramId(id);
		for (ProgramCourseRequest row : request.courses()) {
			courseProgramRepository.save(new CourseProgram(
					courses.get(row.courseId()), program, row.semesterNo(), row.mandatory()));
		}
		return new StudyProgramCoursesResponse(request.version() + 1,
				courseProgramRepository.findCourseItemsByStudyProgramId(id));
	}

	private StudyProgramDetail toDetail(StudyProgram program) {
		return new StudyProgramDetail(program.getId(), program.getCode(), program.getName(),
				program.getLevel(), program.getUsosId(), program.isActive(), program.getVersion(),
				program.getUnit().getId(), program.getUnit().getName());
	}

	private StudyProgram requireProgram(long id) {
		return programRepository.findWithUnitById(id)
				.orElseThrow(() -> ApplicationException.notFound("study program"));
	}

	private OrganizationalUnit requireActiveUnit(Long id) {
		OrganizationalUnit unit = unitRepository.findById(id)
				.orElseThrow(() -> ApplicationException.invalidField("unitId", "Exists",
						"unit does not exist"));
		if (!unit.isActive()) {
			throw ApplicationException.invalidField("unitId", "ActiveUnit", "unit must be active");
		}
		return unit;
	}

	/** Every course must exist and be active; all violations are reported at once. */
	private Map<Long, Course> requireActiveCourses(List<ProgramCourseRequest> rows) {
		Map<Long, Course> courses = new HashMap<>();
		List<ApiFieldError> errors = new java.util.ArrayList<>();
		for (int i = 0; i < rows.size(); i++) {
			ProgramCourseRequest row = rows.get(i);
			String field = "courses[" + i + "].courseId";
			Course course = courseRepository.findById(row.courseId()).orElse(null);
			if (course == null) {
				errors.add(new ApiFieldError(field, "Exists",
						"course " + row.courseId() + " does not exist"));
			} else if (!course.isActive()) {
				errors.add(new ApiFieldError(field, "ActiveCourse",
						"course " + row.courseId() + " must be active"));
			} else {
				courses.put(row.courseId(), course);
			}
		}
		if (!errors.isEmpty()) {
			throw new ApplicationException(ErrorCode.VALIDATION_ERROR,
					"Request validation failed.", List.copyOf(errors));
		}
		return courses;
	}

	private void assertUnique(Long currentId, String code, String usosId) {
		programRepository.findByCode(code)
				.filter(other -> !other.getId().equals(currentId))
				.ifPresent(other -> {
					throw ApplicationException.alreadyExists("study program", "code");
				});
		String normalizedUsosId = blankToNull(usosId);
		if (normalizedUsosId != null) {
			programRepository.findByUsosId(normalizedUsosId)
					.filter(other -> !other.getId().equals(currentId))
					.ifPresent(other -> {
						throw ApplicationException.alreadyExists("study program", "USOS id");
					});
		}
	}

	/** One row per course; checked before any course database access (the primary key is the backstop). */
	private static void assertNoDuplicateCourseIds(List<ProgramCourseRequest> courses) {
		Set<Long> seen = new HashSet<>();
		for (ProgramCourseRequest row : courses) {
			if (!seen.add(row.courseId())) {
				throw ApplicationException.invalidField("courses", "UniqueCourse",
						"each course may appear at most once");
			}
		}
	}
}
