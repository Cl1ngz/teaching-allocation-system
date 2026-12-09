package pl.pb.tas.teaching_allocation_system.services;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AcademicYearServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 20);
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-11-20T10:00:00Z"), ZoneOffset.UTC);

    private static final LocalDate YEAR_START = LocalDate.of(2026, 10, 1);
    private static final LocalDate YEAR_END = LocalDate.of(2027, 9, 30);

    @Mock
    private AcademicYearRepository academicYearRepository;

    @Mock
    private SemesterRepository semesterRepository;

    private AcademicYearService service;

    @BeforeEach
    void setUp() {
        service = new AcademicYearService(academicYearRepository, semesterRepository, FIXED_CLOCK);
    }

    private static AcademicYear year(long id, String label, LocalDate start, LocalDate end) {
        AcademicYear year = new AcademicYear(label, start, end);
        ReflectionTestUtils.setField(year, "id", id);
        return year;
    }

    private static Semester semester(long id, AcademicYear year, Term term, LocalDate start, LocalDate end) {
        Semester semester = new Semester(year, term, start, end);
        ReflectionTestUtils.setField(semester, "id", id);
        return semester;
    }

    private static void assertErrorCode(Throwable thrown, ErrorCode expected) {
        assertThat(thrown).isInstanceOfSatisfying(ApplicationException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(expected));
    }

    // ---------------------------------------------------------------- years

    @Test
    @DisplayName("2026/2027 with valid dates is created")
    void createsAcademicYear() {
        when(academicYearRepository.findByLabel("2026/2027")).thenReturn(java.util.Optional.empty());
        when(academicYearRepository.existsByStartDateLessThanEqualAndEndDateGreaterThanEqual(YEAR_END, YEAR_START))
                .thenReturn(false);
        when(academicYearRepository.save(any(AcademicYear.class))).thenAnswer(invocation -> {
            AcademicYear saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 10L);
            return saved;
        });

        AcademicYearResponse response = service.createAcademicYear(
                new AcademicYearRequest("2026/2027", YEAR_START, YEAR_END));

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.label()).isEqualTo("2026/2027");
        assertThat(response.startDate()).isEqualTo(YEAR_START);
        assertThat(response.endDate()).isEqualTo(YEAR_END);
        assertThat(response.semesters()).isEmpty();
    }

    @Test
    @DisplayName("Duplicate label returns CONFLICT")
    void rejectsDuplicateLabel() {
        when(academicYearRepository.findByLabel("2026/2027"))
                .thenReturn(java.util.Optional.of(year(1L, "2026/2027", YEAR_START, YEAR_END)));

        assertThatThrownBy(() -> service.createAcademicYear(
                new AcademicYearRequest("2026/2027", YEAR_START, YEAR_END)))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.CONFLICT));
        verify(academicYearRepository, never()).save(any());
    }

    @Test
    @DisplayName("A year overlapping an existing one returns CONFLICT")
    void rejectsOverlappingYear() {
        when(academicYearRepository.findByLabel("2027/2028")).thenReturn(java.util.Optional.empty());
        when(academicYearRepository.existsByStartDateLessThanEqualAndEndDateGreaterThanEqual(
                LocalDate.of(2028, 9, 30), LocalDate.of(2027, 9, 30))).thenReturn(true);

        assertThatThrownBy(() -> service.createAcademicYear(
                new AcademicYearRequest("2027/2028", LocalDate.of(2027, 9, 30), LocalDate.of(2028, 9, 30))))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.CONFLICT));
        verify(academicYearRepository, never()).save(any());
    }

    // ------------------------------------------------------------- current

    @Test
    @DisplayName("current uses the date from the Clock bean (fixed in this test)")
    void currentYearUsesClock() {
        AcademicYear year = year(1L, "2026/2027", YEAR_START, YEAR_END);
        when(academicYearRepository.findContaining(TODAY)).thenReturn(java.util.Optional.of(year));
        when(semesterRepository.findByAcademicYearIdOrderByStartDateAsc(1L)).thenReturn(List.of(
                semester(1L, year, Term.WINTER, YEAR_START, LocalDate.of(2027, 2, 14))));

        AcademicYearResponse response = service.getCurrentAcademicYear();

        assertThat(response.label()).isEqualTo("2026/2027");
        assertThat(response.semesters()).extracting(SemesterResponse::term).containsExactly(Term.WINTER);
        verify(academicYearRepository).findContaining(TODAY);
    }

    @Test
    @DisplayName("current returns NOT_FOUND when no year contains the date")
    void currentYearNotFound() {
        when(academicYearRepository.findContaining(TODAY)).thenReturn(java.util.Optional.empty());

        assertThatThrownBy(() -> service.getCurrentAcademicYear())
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.NOT_FOUND));
    }

    // ------------------------------------------------------------ list

    @Test
    @DisplayName("The list is requested newest first and semesters are grouped per year")
    void listsYearsNewestFirstWithSemesters() {
        AcademicYear older = year(1L, "2026/2027", YEAR_START, YEAR_END);
        AcademicYear newer = year(2L, "2027/2028", LocalDate.of(2027, 10, 1), LocalDate.of(2028, 9, 30));
        when(academicYearRepository.findAll(any(Sort.class))).thenReturn(List.of(newer, older));
        when(semesterRepository.findByAcademicYearIdInOrderByStartDateAsc(anyCollection())).thenReturn(List.of(
                semester(1L, older, Term.WINTER, YEAR_START, LocalDate.of(2027, 2, 14))));

        List<AcademicYearResponse> result = service.getAcademicYears();

        assertThat(result).extracting(AcademicYearResponse::label).containsExactly("2027/2028", "2026/2027");
        assertThat(result.get(0).semesters()).isEmpty();
        assertThat(result.get(1).semesters()).hasSize(1);
        ArgumentCaptor<Sort> sort = ArgumentCaptor.forClass(Sort.class);
        verify(academicYearRepository).findAll(sort.capture());
        assertThat(sort.getValue()).isEqualTo(AcademicYearService.NEWEST_FIRST);
    }

    // ------------------------------------------------------------ semesters

    @Test
    @DisplayName("A semester within the year is created")
    void addsSemester() {
        AcademicYear year = year(1L, "2026/2027", YEAR_START, YEAR_END);
        when(academicYearRepository.findById(1L)).thenReturn(java.util.Optional.of(year));
        when(semesterRepository.findByAcademicYearIdOrderByStartDateAsc(1L)).thenReturn(List.of());
        when(semesterRepository.save(any(Semester.class))).thenAnswer(invocation -> {
            Semester saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 7L);
            return saved;
        });

        SemesterResponse response = service.addSemester(1L,
                new SemesterRequest(Term.WINTER, YEAR_START, LocalDate.of(2027, 2, 14)));

        assertThat(response.id()).isEqualTo(7L);
        assertThat(response.term()).isEqualTo(Term.WINTER);
    }

    @Test
    @DisplayName("A semester of an unknown year returns NOT_FOUND")
    void semesterOfUnknownYear() {
        when(academicYearRepository.findById(99L)).thenReturn(java.util.Optional.empty());

        assertThatThrownBy(() -> service.addSemester(99L,
                new SemesterRequest(Term.WINTER, YEAR_START, LocalDate.of(2027, 2, 14))))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.NOT_FOUND));
    }

    @Test
    @DisplayName("A semester sticking out of the year returns VALIDATION_ERROR (400)")
    void semesterOutsideYear() {
        AcademicYear year = year(1L, "2026/2027", YEAR_START, YEAR_END);
        when(academicYearRepository.findById(1L)).thenReturn(java.util.Optional.of(year));

        assertThatThrownBy(() -> service.addSemester(1L,
                new SemesterRequest(Term.SUMMER, LocalDate.of(2027, 2, 15), LocalDate.of(2027, 10, 15))))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.VALIDATION_ERROR));

        assertThatThrownBy(() -> service.addSemester(1L,
                new SemesterRequest(Term.WINTER, LocalDate.of(2026, 9, 1), LocalDate.of(2027, 2, 14))))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.VALIDATION_ERROR));
        verify(semesterRepository, never()).save(any());
    }

    @Test
    @DisplayName("A second WINTER semester in the year returns CONFLICT")
    void rejectsSecondWinter() {
        AcademicYear year = year(1L, "2026/2027", YEAR_START, YEAR_END);
        when(academicYearRepository.findById(1L)).thenReturn(java.util.Optional.of(year));
        when(semesterRepository.findByAcademicYearIdOrderByStartDateAsc(1L)).thenReturn(List.of(
                semester(1L, year, Term.WINTER, YEAR_START, LocalDate.of(2027, 2, 14))));

        assertThatThrownBy(() -> service.addSemester(1L,
                new SemesterRequest(Term.WINTER, LocalDate.of(2027, 3, 1), LocalDate.of(2027, 6, 30))))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.CONFLICT));
        verify(semesterRepository, never()).save(any());
    }

    @Test
    @DisplayName("Overlapping semesters return CONFLICT")
    void rejectsOverlappingSemester() {
        AcademicYear year = year(1L, "2026/2027", YEAR_START, YEAR_END);
        when(academicYearRepository.findById(1L)).thenReturn(java.util.Optional.of(year));
        when(semesterRepository.findByAcademicYearIdOrderByStartDateAsc(1L)).thenReturn(List.of(
                semester(1L, year, Term.WINTER, YEAR_START, LocalDate.of(2027, 2, 14))));

        // Summer starts on the last day of the winter semester: borders are included.
        assertThatThrownBy(() -> service.addSemester(1L,
                new SemesterRequest(Term.SUMMER, LocalDate.of(2027, 2, 14), YEAR_END)))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.CONFLICT));
    }

    @Test
    @DisplayName("A winter semester after the summer one returns CONFLICT")
    void rejectsWinterAfterSummer() {
        AcademicYear year = year(1L, "2026/2027", YEAR_START, YEAR_END);
        when(academicYearRepository.findById(1L)).thenReturn(java.util.Optional.of(year));
        when(semesterRepository.findByAcademicYearIdOrderByStartDateAsc(1L)).thenReturn(List.of(
                semester(1L, year, Term.SUMMER, LocalDate.of(2026, 10, 1), LocalDate.of(2027, 2, 14))));

        assertThatThrownBy(() -> service.addSemester(1L,
                new SemesterRequest(Term.WINTER, LocalDate.of(2027, 2, 15), YEAR_END)))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.CONFLICT));
    }

    @Test
    @DisplayName("Summer after winter is accepted")
    void acceptsSummerAfterWinter() {
        AcademicYear year = year(1L, "2026/2027", YEAR_START, YEAR_END);
        when(academicYearRepository.findById(1L)).thenReturn(java.util.Optional.of(year));
        when(semesterRepository.findByAcademicYearIdOrderByStartDateAsc(1L)).thenReturn(List.of(
                semester(1L, year, Term.WINTER, YEAR_START, LocalDate.of(2027, 2, 14))));
        when(semesterRepository.save(any(Semester.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SemesterResponse response = service.addSemester(1L,
                new SemesterRequest(Term.SUMMER, LocalDate.of(2027, 2, 15), YEAR_END));

        assertThat(response.term()).isEqualTo(Term.SUMMER);
    }
}
