package pl.pb.tas.teaching_allocation_system.services;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pb.tas.teaching_allocation_system.models.AcademicDegreeResponse;
import pl.pb.tas.teaching_allocation_system.models.ClassTypeResponse;
import pl.pb.tas.teaching_allocation_system.models.DutyTypeResponse;
import pl.pb.tas.teaching_allocation_system.models.PositionResponse;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicDegreeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.ClassTypeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.DutyTypeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.PositionRepository;

/**
 * Read-only access to the small dictionaries used by selection fields.
 * The dictionaries are small, so the lists are not paginated; the order is fixed.
 */
@Service
@Transactional(readOnly = true)
public class DictionaryService {

    static final Sort DEGREES_ORDER = Sort.by(Sort.Order.asc("rankOrder"));
    static final Sort POSITIONS_ORDER = Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id"));
    static final Sort CLASS_TYPES_ORDER = Sort.by(Sort.Order.asc("id"));
    static final Sort DUTY_TYPES_ORDER = Sort.by(Sort.Order.asc("id"));

    private final AcademicDegreeRepository academicDegreeRepository;
    private final PositionRepository positionRepository;
    private final ClassTypeRepository classTypeRepository;
    private final DutyTypeRepository dutyTypeRepository;

    public DictionaryService(AcademicDegreeRepository academicDegreeRepository,
            PositionRepository positionRepository,
            ClassTypeRepository classTypeRepository,
            DutyTypeRepository dutyTypeRepository) {
        this.academicDegreeRepository = academicDegreeRepository;
        this.positionRepository = positionRepository;
        this.classTypeRepository = classTypeRepository;
        this.dutyTypeRepository = dutyTypeRepository;
    }

    public List<AcademicDegreeResponse> getAcademicDegrees() {
        return academicDegreeRepository.findAll(DEGREES_ORDER).stream()
                .map(degree -> new AcademicDegreeResponse(
                        degree.getId(), degree.getCode(), degree.getName(), degree.getRankOrder()))
                .toList();
    }

    public List<PositionResponse> getPositions() {
        return positionRepository.findAll(POSITIONS_ORDER).stream()
                .map(position -> new PositionResponse(
                        position.getId(), position.getCode(), position.getName()))
                .toList();
    }

    public List<ClassTypeResponse> getClassTypes() {
        return classTypeRepository.findAll(CLASS_TYPES_ORDER).stream()
                .map(classType -> new ClassTypeResponse(
                        classType.getId(), classType.getCode(), classType.getName(), classType.getHourWeight()))
                .toList();
    }

    public List<DutyTypeResponse> getDutyTypes() {
        return dutyTypeRepository.findAll(DUTY_TYPES_ORDER).stream()
                .map(dutyType -> new DutyTypeResponse(
                        dutyType.getId(), dutyType.getCode(), dutyType.getName(),
                        dutyType.getCategory(), dutyType.getDefaultReductionHours()))
                .toList();
    }
}
