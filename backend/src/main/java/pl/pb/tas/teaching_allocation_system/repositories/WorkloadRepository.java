package pl.pb.tas.teaching_allocation_system.repositories;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import pl.pb.tas.teaching_allocation_system.models.enums.WorkloadStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.WorkloadVariant;

/**
 * Workload list of an academic year (SF-44) in one aggregating SQL query, without a
 * query per teacher (N+1). Same formulas as services.WorkloadCalculator:
 * hours = sum(group hours x share) / 100, weighted = sum(group hours x share x weight) / 100,
 * rounded to 0.01; status from the rounded weighted yearly hours and the effective pensum.
 *
 * <p>Teachers on the list: active ones, plus inactive ones with a non-cancelled assignment
 * in the year (deactivation does not block assignments, so they are exactly the alert case).
 * Unit = current PRIMARY employment on the given day. Fixed order: last name, first name, id.
 * COUNT(*) OVER() gives the total for paging in the same query.</p>
 */
@Repository
public class WorkloadRepository {

	private static final String SQL = """
			WITH loads AS (
			    SELECT a.teacher_id,
			           SUM(CASE WHEN a.status = 'APPROVED' AND s.term = 'WINTER'
			                    THEN g.hours * a.share_percent ELSE 0 END)                  AS ap_raw_w,
			           SUM(CASE WHEN a.status = 'APPROVED' AND s.term = 'SUMMER'
			                    THEN g.hours * a.share_percent ELSE 0 END)                  AS ap_raw_s,
			           SUM(CASE WHEN a.status = 'APPROVED' AND s.term = 'WINTER'
			                    THEN g.hours * a.share_percent * ct.hour_weight ELSE 0 END) AS ap_wt_w,
			           SUM(CASE WHEN a.status = 'APPROVED' AND s.term = 'SUMMER'
			                    THEN g.hours * a.share_percent * ct.hour_weight ELSE 0 END) AS ap_wt_s,
			           SUM(CASE WHEN s.term = 'WINTER'
			                    THEN g.hours * a.share_percent ELSE 0 END)                  AS pl_raw_w,
			           SUM(CASE WHEN s.term = 'SUMMER'
			                    THEN g.hours * a.share_percent ELSE 0 END)                  AS pl_raw_s,
			           SUM(CASE WHEN s.term = 'WINTER'
			                    THEN g.hours * a.share_percent * ct.hour_weight ELSE 0 END) AS pl_wt_w,
			           SUM(CASE WHEN s.term = 'SUMMER'
			                    THEN g.hours * a.share_percent * ct.hour_weight ELSE 0 END) AS pl_wt_s
			    FROM teaching_assignments a
			    JOIN class_groups g      ON g.id = a.class_group_id
			    JOIN class_types ct      ON ct.id = g.class_type_id
			    JOIN course_offerings o  ON o.id = g.offering_id
			    JOIN semesters s         ON s.id = o.semester_id
			    WHERE s.academic_year_id = :yearId
			      AND a.status <> 'CANCELLED'
			    GROUP BY a.teacher_id
			),
			sums AS (
			    SELECT t.id AS teacher_id, t.first_name, t.last_name, t.active,
			           u.id AS unit_id, u.name AS unit_name,
			           p.effective_hours, p.calculated_at,
			           ROUND(COALESCE(l.ap_raw_w, 0) / 100, 2)                          AS ap_raw_w,
			           ROUND(COALESCE(l.ap_raw_s, 0) / 100, 2)                          AS ap_raw_s,
			           ROUND((COALESCE(l.ap_raw_w, 0) + COALESCE(l.ap_raw_s, 0)) / 100, 2) AS ap_raw_y,
			           ROUND(COALESCE(l.ap_wt_w, 0) / 100, 2)                           AS ap_wt_w,
			           ROUND(COALESCE(l.ap_wt_s, 0) / 100, 2)                           AS ap_wt_s,
			           ROUND((COALESCE(l.ap_wt_w, 0) + COALESCE(l.ap_wt_s, 0)) / 100, 2)   AS ap_wt_y,
			           ROUND(COALESCE(l.pl_raw_w, 0) / 100, 2)                          AS pl_raw_w,
			           ROUND(COALESCE(l.pl_raw_s, 0) / 100, 2)                          AS pl_raw_s,
			           ROUND((COALESCE(l.pl_raw_w, 0) + COALESCE(l.pl_raw_s, 0)) / 100, 2) AS pl_raw_y,
			           ROUND(COALESCE(l.pl_wt_w, 0) / 100, 2)                           AS pl_wt_w,
			           ROUND(COALESCE(l.pl_wt_s, 0) / 100, 2)                           AS pl_wt_s,
			           ROUND((COALESCE(l.pl_wt_w, 0) + COALESCE(l.pl_wt_s, 0)) / 100, 2)   AS pl_wt_y
			    FROM teachers t
			    LEFT JOIN loads l ON l.teacher_id = t.id
			    LEFT JOIN teacher_pensums p ON p.teacher_id = t.id AND p.academic_year_id = :yearId
			    LEFT JOIN LATERAL (
			        SELECT e.unit_id
			        FROM employments e
			        WHERE e.teacher_id = t.id
			          AND e.employment_type = 'PRIMARY'
			          AND e.valid_from <= :today
			          AND (e.valid_to IS NULL OR e.valid_to >= :today)
			        ORDER BY e.id
			        LIMIT 1
			    ) cur ON TRUE
			    LEFT JOIN organizational_units u ON u.id = cur.unit_id
			    WHERE t.active OR l.teacher_id IS NOT NULL
			),
			statuses AS (
			    SELECT sums.*,
			           CASE WHEN effective_hours IS NULL THEN 'NO_PENSUM'
			                WHEN ABS(ap_wt_y - effective_hours) <= 0.01 THEN 'MET'
			                WHEN ap_wt_y < effective_hours THEN 'UNDER'
			                ELSE 'OVER' END AS approved_status,
			           CASE WHEN effective_hours IS NULL THEN 'NO_PENSUM'
			                WHEN ABS(pl_wt_y - effective_hours) <= 0.01 THEN 'MET'
			                WHEN pl_wt_y < effective_hours THEN 'UNDER'
			                ELSE 'OVER' END AS planned_status
			    FROM sums
			)
			SELECT statuses.*, COUNT(*) OVER () AS total
			FROM statuses
			WHERE (CAST(:unitId AS bigint) IS NULL OR unit_id = CAST(:unitId AS bigint))
			  AND (CAST(:status AS varchar) IS NULL
			       OR (CASE WHEN CAST(:variant AS varchar) = 'APPROVED' THEN approved_status ELSE planned_status END)
			          = CAST(:status AS varchar))
			ORDER BY last_name, first_name, teacher_id
			LIMIT :limit OFFSET :offset
			""";

	private final NamedParameterJdbcTemplate jdbc;

	public WorkloadRepository(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** Rounded sums of one variant: hours and weighted hours per semester and year. */
	public record VariantSums(BigDecimal rawWinter, BigDecimal rawSummer, BigDecimal rawYear,
			BigDecimal weightedWinter, BigDecimal weightedSummer, BigDecimal weightedYear, WorkloadStatus status) {
	}

	/** One teacher of the list as the query returns it. */
	public record WorkloadRow(Long teacherId, String firstName, String lastName, boolean active,
			Long unitId, String unitName, BigDecimal effectivePensumHours, Instant pensumCalculatedAt,
			VariantSums approved, VariantSums planned) {
	}

	/** One page of rows and the total number of matching teachers. */
	public record WorkloadPage(List<WorkloadRow> content, long totalElements) {
	}

	public WorkloadPage findWorkloads(long academicYearId, LocalDate today, Long unitId,
			WorkloadStatus status, WorkloadVariant variant, int page, int size) {
		List<CountedRow> rows = query(academicYearId, today, unitId, status, variant, size, (long) page * size);
		long total;
		if (!rows.isEmpty()) {
			total = rows.getFirst().total();
		} else if (page > 0) {
			// A page past the end has no rows to carry the total: count with the first row only.
			List<CountedRow> first = query(academicYearId, today, unitId, status, variant, 1, 0);
			total = first.isEmpty() ? 0 : first.getFirst().total();
		} else {
			total = 0;
		}
		return new WorkloadPage(rows.stream().map(CountedRow::row).toList(), total);
	}

	private List<CountedRow> query(long academicYearId, LocalDate today, Long unitId, WorkloadStatus status,
			WorkloadVariant variant, int limit, long offset) {
		MapSqlParameterSource params = new MapSqlParameterSource()
				.addValue("yearId", academicYearId)
				.addValue("today", today)
				.addValue("unitId", unitId, Types.BIGINT)
				.addValue("status", status == null ? null : status.name(), Types.VARCHAR)
				.addValue("variant", variant.name(), Types.VARCHAR)
				.addValue("limit", limit)
				.addValue("offset", offset);
		return jdbc.query(SQL, params, (rs, rowNum) -> toRow(rs));
	}

	private record CountedRow(WorkloadRow row, long total) {
	}

	private static CountedRow toRow(ResultSet rs) throws SQLException {
		OffsetDateTime calculatedAt = rs.getObject("calculated_at", OffsetDateTime.class);
		long unitId = rs.getLong("unit_id");
		Long unit = rs.wasNull() ? null : unitId;
		WorkloadRow row = new WorkloadRow(
				rs.getLong("teacher_id"),
				rs.getString("first_name"),
				rs.getString("last_name"),
				rs.getBoolean("active"),
				unit,
				rs.getString("unit_name"),
				rs.getBigDecimal("effective_hours"),
				calculatedAt == null ? null : calculatedAt.toInstant(),
				sums(rs, "ap", rs.getString("approved_status")),
				sums(rs, "pl", rs.getString("planned_status")));
		return new CountedRow(row, rs.getLong("total"));
	}

	private static VariantSums sums(ResultSet rs, String prefix, String status) throws SQLException {
		return new VariantSums(
				rs.getBigDecimal(prefix + "_raw_w"), rs.getBigDecimal(prefix + "_raw_s"), rs.getBigDecimal(prefix + "_raw_y"),
				rs.getBigDecimal(prefix + "_wt_w"), rs.getBigDecimal(prefix + "_wt_s"), rs.getBigDecimal(prefix + "_wt_y"),
				WorkloadStatus.valueOf(status));
	}
}
