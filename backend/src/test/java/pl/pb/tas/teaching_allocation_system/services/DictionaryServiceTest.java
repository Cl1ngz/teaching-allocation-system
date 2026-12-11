package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import pl.pb.tas.teaching_allocation_system.models.AcademicDegreeResponse;
import pl.pb.tas.teaching_allocation_system.models.ClassTypeResponse;
import pl.pb.tas.teaching_allocation_system.models.DutyTypeResponse;
import pl.pb.tas.teaching_allocation_system.models.PositionResponse;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.models.entities.ClassType;
import pl.pb.tas.teaching_allocation_system.models.entities.DutyType;
import pl.pb.tas.teaching_allocation_system.models.entities.Position;
import pl.pb.tas.teaching_allocation_system.models.enums.DutyCategory;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicDegreeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.ClassTypeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.DutyTypeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.PositionRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DictionaryServiceTest {

    @Mock
    private AcademicDegreeRepository academicDegreeRepository;

    @Mock
    private PositionRepository positionRepository;

    @Mock
    private ClassTypeRepository classTypeRepository;

    @Mock
    private DutyTypeRepository dutyTypeRepository;

    @InjectMocks
    private DictionaryService service;

    @Test
    @DisplayName("Degrees are mapped to DTOs and requested sorted by rankOrder")
    void degreesAreMappedAndSortedByRank() {
        AcademicDegree master = new AcademicDegree("MGR", "magister", 10);
        ReflectionTestUtils.setField(master, "id", 1L);
        when(academicDegreeRepository.findAll(any(Sort.class))).thenReturn(List.of(master));

        List<AcademicDegreeResponse> result = service.getAcademicDegrees();

        assertThat(result).containsExactly(new AcademicDegreeResponse(1L, "MGR", "magister", 10));
        ArgumentCaptor<Sort> sort = ArgumentCaptor.forClass(Sort.class);
        verify(academicDegreeRepository).findAll(sort.capture());
        assertThat(sort.getValue()).isEqualTo(Sort.by(Sort.Order.asc("rankOrder")));
    }

    @Test
    @DisplayName("Positions are mapped to DTOs and requested sorted by name, then id")
    void positionsAreMappedAndSortedByName() {
        Position adjunct = new Position("ADIUNKT", "adiunkt");
        ReflectionTestUtils.setField(adjunct, "id", 3L);
        when(positionRepository.findAll(any(Sort.class))).thenReturn(List.of(adjunct));

        List<PositionResponse> result = service.getPositions();

        assertThat(result).containsExactly(new PositionResponse(3L, "ADIUNKT", "adiunkt"));
        ArgumentCaptor<Sort> sort = ArgumentCaptor.forClass(Sort.class);
        verify(positionRepository).findAll(sort.capture());
        assertThat(sort.getValue()).isEqualTo(Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id")));
    }

    @Test
    @DisplayName("Class types are mapped to DTOs and requested sorted by id")
    void classTypesAreMappedAndSortedById() {
        ClassType lecture = mock(ClassType.class);
        when(lecture.getId()).thenReturn(1L);
        when(lecture.getCode()).thenReturn("LECTURE");
        when(lecture.getName()).thenReturn("wykład");
        when(lecture.getHourWeight()).thenReturn(new BigDecimal("1.00"));
        when(classTypeRepository.findAll(any(Sort.class))).thenReturn(List.of(lecture));

        List<ClassTypeResponse> result = service.getClassTypes();

        assertThat(result).containsExactly(new ClassTypeResponse(1L, "LECTURE", "wykład", new BigDecimal("1.00")));
        ArgumentCaptor<Sort> sort = ArgumentCaptor.forClass(Sort.class);
        verify(classTypeRepository).findAll(sort.capture());
        assertThat(sort.getValue()).isEqualTo(Sort.by(Sort.Order.asc("id")));
    }

    @Test
    @DisplayName("Duty types are mapped to DTOs and requested sorted by id")
    void dutyTypesAreMappedAndSortedById() {
        DutyType dean = new DutyType("DEAN", "dziekan", DutyCategory.ADMINISTRATIVE, new BigDecimal("120.00"));
        ReflectionTestUtils.setField(dean, "id", 1L);
        when(dutyTypeRepository.findAll(any(Sort.class))).thenReturn(List.of(dean));

        List<DutyTypeResponse> result = service.getDutyTypes();

        assertThat(result).containsExactly(new DutyTypeResponse(
                1L, "DEAN", "dziekan", DutyCategory.ADMINISTRATIVE, new BigDecimal("120.00")));
        ArgumentCaptor<Sort> sort = ArgumentCaptor.forClass(Sort.class);
        verify(dutyTypeRepository).findAll(sort.capture());
        assertThat(sort.getValue()).isEqualTo(Sort.by(Sort.Order.asc("id")));
    }
}
