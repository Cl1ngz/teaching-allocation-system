package pl.pb.tas.teaching_allocation_system.services;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.AcademicYearRequest;
import pl.pb.tas.teaching_allocation_system.models.AcademicYearResponse;
import pl.pb.tas.teaching_allocation_system.models.SemesterRequest;
import pl.pb.tas.teaching_allocation_system.models.SemesterResponse;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicYear;
import pl.pb.tas.teaching_allocation_system.models.entities.Semester;
import pl.pb.tas.teaching_allocation_system.models.enums.Term;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicYearRepository;
import pl.pb.tas.teaching_allocation_system.repositories.SemesterRepository;

/**
 * Academic calendar: academic years and their semesters.
 *
 * <p>Rules about a single request (label format, end after start) are Bean Validation
 * constraints on the request objects. Rules that depend on stored data are checked here.
 * The current date comes from the {@link Clock} bean.
 */
@Service
@Transactional(readOnly = true)
public class AcademicYearService {

    static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("startDate"), Sort.Order.desc("id"));

    private final AcademicYearRepository academicYearRepository;
    private final SemesterRepository semesterRepository;
    private final Clock clock;

    public AcademicYearService(AcademicYearRepository academicYearRepository,
            SemesterRepository semesterRepository, Clock clock) {
        this.academicYearRepository = academicYearRepository;
        this.semesterRepository = semesterRepository;
        this.clock = clock;
    }

    @Transactional
    public AcademicYearResponse createAcademicYear(AcademicYearRequest request) {
        if (academicYearRepository.findByLabel(request.label()).isPresent()) {
            throw conflict("An academic year with this label already exists.");
        }
        if (academicYearRepository.existsByStartDateLessThanEqualAndEndDateGreaterThanEqual(
                request.endDate(), request.startDate())) {
            throw conflict("The academic year overlaps an existing academic year.");
        }
        AcademicYear saved = academicYearRepository.save(
                new AcademicYear(request.label(), request.startDate(), request.endDate()));
        return toResponse(saved, List.of());
    }

    @Transactional
    public SemesterResponse addSemester(Long academicYearId, SemesterRequest request) {
        AcademicYear year = academicYearRepository.findById(academicYearId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND, "Academic year not found."));

        if (request.startDate().isBefore(year.getStartDate()) || request.endDate().isAfter(year.getEndDate())) {
            throw new ApplicationException(ErrorCode.VALIDATION_ERROR,
                    "The semester must lie within the academic year.");
        }

        if (semesterRepository.existsByAcademicYearIdAndTerm(academicYearId, request.term())) {
            throw conflict("The academic year already has a semester of this term.");
        }
        // At most one other semester is left here (the other term), needed for the date checks below.
        List<Semester> existing = semesterRepository.findByAcademicYearIdOrderByStartDateAsc(academicYearId);
        for (Semester other : existing) {
            boolean overlaps = !request.endDate().isBefore(other.getStartDate())
                    && !request.startDate().isAfter(other.getEndDate());
            if (overlaps) {
                throw conflict("The semester overlaps another semester of the academic year.");
            }
        }
        for (Semester other : existing) {
            // The terms differ here. The winter semester must start before the summer one.
            boolean wrongOrder = request.term() == Term.WINTER
                    ? request.startDate().isAfter(other.getStartDate())
                    : request.startDate().isBefore(other.getStartDate());
            if (wrongOrder) {
                throw conflict("The winter semester must precede the summer semester.");
            }
        }

        Semester saved = semesterRepository.save(
                new Semester(year, request.term(), request.startDate(), request.endDate()));
        return toResponse(saved);
    }

    /** All academic years with their semesters, newest first. */
    public List<AcademicYearResponse> getAcademicYears() {
        List<AcademicYear> years = academicYearRepository.findAll(NEWEST_FIRST);
        if (years.isEmpty()) {
            return List.of();
        }
        List<Long> ids = years.stream().map(AcademicYear::getId).toList();

        Map<Long, List<SemesterResponse>> semestersByYear = new HashMap<>();
        for (Semester semester : semesterRepository.findByAcademicYearIdInOrderByStartDateAsc(ids)) {
            semestersByYear
                    .computeIfAbsent(semester.getAcademicYear().getId(), key -> new ArrayList<>())
                    .add(toResponse(semester));
        }
        return years.stream()
                .map(year -> new AcademicYearResponse(year.getId(), year.getLabel(),
                        year.getStartDate(), year.getEndDate(),
                        semestersByYear.getOrDefault(year.getId(), List.of())))
                .toList();
    }

    /** The academic year containing today's date (from the Clock bean). */
    public AcademicYearResponse getCurrentAcademicYear() {
        LocalDate today = LocalDate.now(clock);
        AcademicYear year = academicYearRepository.findContaining(today)
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
                        "No academic year contains today's date."));
        List<SemesterResponse> semesters = semesterRepository
                .findByAcademicYearIdOrderByStartDateAsc(year.getId()).stream()
                .map(AcademicYearService::toResponse)
                .toList();
        return toResponse(year, semesters);
    }

    private static AcademicYearResponse toResponse(AcademicYear year, List<SemesterResponse> semesters) {
        return new AcademicYearResponse(year.getId(), year.getLabel(),
                year.getStartDate(), year.getEndDate(), semesters);
    }

    private static SemesterResponse toResponse(Semester semester) {
        return new SemesterResponse(semester.getId(), semester.getTerm(),
                semester.getStartDate(), semester.getEndDate());
    }

    private static ApplicationException conflict(String message) {
        return new ApplicationException(ErrorCode.CONFLICT, message);
    }
}
