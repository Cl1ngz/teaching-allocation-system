package pl.pb.tas.teaching_allocation_system.repositories;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Saves the pensum snapshots of a whole academic year in one SQL statement (SF-61), instead
 * of an insert or update per teacher. One row per teacher and year (uq_teacher_pensums_teacher_year):
 * a new row is inserted, an existing one is overwritten and its version is increased.
 * effective_hours is computed by the database.
 *
 * <p>The rows are passed as three parallel PostgreSQL arrays (text literals of numbers only,
 * bound as parameters) and unpacked with unnest, so the statement does not grow with the data.</p>
 */
@Repository
public class PensumSnapshotRepository {

	private static final String UPSERT_SQL = """
			INSERT INTO teacher_pensums (teacher_id, academic_year_id, base_hours, reduction_hours, calculated_at)
			SELECT r.teacher_id, :academicYearId, r.base_hours, r.reduction_hours, :calculatedAt
			FROM unnest(CAST(:teacherIds AS bigint[]),
			            CAST(:baseHours AS numeric[]),
			            CAST(:reductionHours AS numeric[])) AS r(teacher_id, base_hours, reduction_hours)
			ON CONFLICT (teacher_id, academic_year_id) DO UPDATE
			SET base_hours      = EXCLUDED.base_hours,
			    reduction_hours = EXCLUDED.reduction_hours,
			    calculated_at   = EXCLUDED.calculated_at,
			    updated_at      = now(),
			    version         = teacher_pensums.version + 1
			""";

	private final NamedParameterJdbcTemplate jdbc;

	public PensumSnapshotRepository(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** Calculated totals of one teacher. */
	public record Row(Long teacherId, BigDecimal baseHours, BigDecimal reductionHours) {
	}

	/** Inserts or overwrites the snapshots of the given teachers; returns the number of rows written. */
	public int upsertAll(long academicYearId, List<Row> rows, Instant calculatedAt) {
		if (rows.isEmpty()) {
			return 0;
		}
		MapSqlParameterSource params = new MapSqlParameterSource()
				.addValue("academicYearId", academicYearId)
				.addValue("calculatedAt", OffsetDateTime.ofInstant(calculatedAt, ZoneOffset.UTC))
				.addValue("teacherIds", arrayLiteral(rows.stream().map(row -> row.teacherId().toString()).toList()))
				.addValue("baseHours", arrayLiteral(rows.stream().map(row -> row.baseHours().toPlainString()).toList()))
				.addValue("reductionHours",
						arrayLiteral(rows.stream().map(row -> row.reductionHours().toPlainString()).toList()));
		return jdbc.update(UPSERT_SQL, params);
	}

	private static String arrayLiteral(List<String> numbers) {
		return numbers.stream().collect(Collectors.joining(",", "{", "}"));
	}
}
