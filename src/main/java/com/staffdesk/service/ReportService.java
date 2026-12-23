package com.staffdesk.service;

import com.staffdesk.api.Dtos.DepartmentLeaveUsage;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    /**
     * Birim bazında yıllık izin kullanımı. Toplulaştırma, JPA yerine doğrudan SQL ile yapılır:
     * LEFT JOIN + GROUP BY ile izni olmayan birimler de listelenir.
     */
    private static final String LEAVE_USAGE_SQL = """
            SELECT d.name AS department,
                   COUNT(DISTINCT e.id) AS employees,
                   COALESCE(SUM(CASE WHEN l.status = 'APPROVED' AND l.leave_type = 'ANNUAL'
                                      AND l.end_date <= ? THEN l.business_days ELSE 0 END), 0) AS annual_days_used,
                   COALESCE(SUM(CASE WHEN l.status = 'PENDING' THEN 1 ELSE 0 END), 0) AS pending_requests
            FROM department d
            LEFT JOIN employee e ON e.department_id = d.id AND e.active = TRUE
            LEFT JOIN leave_request l ON l.employee_id = e.id AND EXTRACT(YEAR FROM l.start_date) = ?
            GROUP BY d.name
            ORDER BY d.name
            """;

    /** Yıl sınırını aşan onaylı yıllık izinler: yalnızca rapor yılında kalan iş günleri Java'da sayılır. */
    private static final String CROSSING_SQL = """
            SELECT d.name AS department, l.start_date, l.end_date
            FROM leave_request l
            JOIN employee e ON e.id = l.employee_id AND e.active = TRUE
            JOIN department d ON d.id = e.department_id
            WHERE l.status = 'APPROVED' AND l.leave_type = 'ANNUAL'
              AND l.start_date <= ? AND l.end_date >= ?
              AND (l.start_date < ? OR l.end_date > ?)
            """;

    private final JdbcTemplate jdbc;
    private final BusinessDayCalculator businessDays;

    public ReportService(JdbcTemplate jdbc, BusinessDayCalculator businessDays) {
        this.jdbc = jdbc;
        this.businessDays = businessDays;
    }

    @Transactional(readOnly = true)
    public List<DepartmentLeaveUsage> leaveUsageByDepartment(int year) {
        LocalDate from = LocalDate.of(year, 1, 1);
        LocalDate to = LocalDate.of(year, 12, 31);
        Map<String, Long> crossing = new HashMap<>();
        jdbc.query(CROSSING_SQL, rs -> {
            LocalDate start = rs.getDate("start_date").toLocalDate();
            LocalDate end = rs.getDate("end_date").toLocalDate();
            long days = businessDays.count(start.isAfter(from) ? start : from, end.isBefore(to) ? end : to);
            crossing.merge(rs.getString("department"), days, Long::sum);
        }, to, from, from, to);
        return jdbc.query(LEAVE_USAGE_SQL,
                (rs, i) -> new DepartmentLeaveUsage(rs.getString("department"), rs.getLong("employees"),
                        rs.getLong("annual_days_used") + crossing.getOrDefault(rs.getString("department"), 0L),
                        rs.getLong("pending_requests")),
                to, year);
    }
}
