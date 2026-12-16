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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.SemesterRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicYear;
import pl.pb.tas.teaching_allocation_system.models.entities.Semester;
import pl.pb.tas.teaching_allocation_system.models.enums.Term;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicYearRepository;
import pl.pb.tas.teaching_allocation_system.repositories.SemesterRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static pl.pb.tas.teaching_allocation_system.TestHelper.setId;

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
        setId(year, id);
        return year;
    }

    private static Semester semester(long id, AcademicYear year, Term term, LocalDate start, LocalDate end) {
        Semester semester = new Semester(year, term, start, end);
        setId(semester, id);
        return semester;
    }

    private static void assertErrorCode(Throwable thrown, ErrorCode expected) {
        assertThat(thrown).isInstanceOfSatisfying(ApplicationException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(expected));
    }

    // ---------------------------------------------------------------- years

    // ------------------------------------------------------------- current

    @Test
    @DisplayName("current returns NOT_FOUND when no year contains the date")
    void currentYearNotFound() {
        when(academicYearRepository.findContaining(TODAY)).thenReturn(java.util.Optional.empty());

        assertThatThrownBy(() -> service.getCurrentAcademicYear())
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.NOT_FOUND));
    }

    // ------------------------------------------------------------ list

    // ------------------------------------------------------------ semesters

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
}
