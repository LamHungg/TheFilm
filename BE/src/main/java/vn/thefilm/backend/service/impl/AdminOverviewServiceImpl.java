package vn.thefilm.backend.service.impl;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.thefilm.backend.dto.AdminOverviewDtos.OverviewDto;
import vn.thefilm.backend.dto.AdminOverviewDtos.PeriodSummaryDto;
import vn.thefilm.backend.dto.AdminOverviewDtos.RevenueDayDto;
import vn.thefilm.backend.dto.AdminOverviewDtos.ShowtimeDto;
import vn.thefilm.backend.service.AdminOverviewService;

@Service
public class AdminOverviewServiceImpl implements AdminOverviewService {
    private final JdbcTemplate jdbc;

    public AdminOverviewServiceImpl(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public OverviewDto overview(Long cinemaId) {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate monthStart = today.withDayOfMonth(1);
        PeriodSummaryDto todaySummary = periodSummary(cinemaId, "TODAY", today, today.plusDays(1));
        List<PeriodSummaryDto> periodSummaries = List.of(
                todaySummary,
                periodSummary(cinemaId, "WEEK", weekStart, weekStart.plusWeeks(1)),
                periodSummary(cinemaId, "MONTH", monthStart, monthStart.plusMonths(1)));
        Long screeningsAwaitingPublication = jdbc.queryForObject("""
                SELECT COUNT(*) FROM screening
                WHERE cinema_id = ? AND status = 'SCHEDULED'
                  AND starts_at >= TRUNC(CAST(SYSTIMESTAMP AT TIME ZONE 'Asia/Ho_Chi_Minh' AS DATE))
                """, Long.class, cinemaId);

        List<ShowtimeDto> showtimes = jdbc.query("""
                SELECT screening_row.screening_id,
                       TO_CHAR(screening_row.starts_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'HH24:MI') start_time,
                       film.title_local, room.room_name,
                       COUNT(CASE WHEN show_seat.seat_status = 'SOLD' THEN 1 END) sold_seats,
                       COUNT(show_seat.show_seat_id) total_seats,
                       screening_row.status
                FROM screening screening_row
                JOIN film ON film.film_id = screening_row.film_id
                JOIN cinema_room room ON room.room_id = screening_row.room_id
                LEFT JOIN show_seat ON show_seat.screening_id = screening_row.screening_id
                WHERE screening_row.cinema_id = ?
                  AND screening_row.status IN ('SCHEDULED', 'ON_SALE', 'COMPLETED')
                  AND screening_row.starts_at >= FROM_TZ(CAST(TRUNC(CAST(SYSTIMESTAMP AT TIME ZONE 'Asia/Ho_Chi_Minh' AS DATE)) AS TIMESTAMP), 'Asia/Ho_Chi_Minh')
                  AND screening_row.starts_at < FROM_TZ(CAST(TRUNC(CAST(SYSTIMESTAMP AT TIME ZONE 'Asia/Ho_Chi_Minh' AS DATE)) + 1 AS TIMESTAMP), 'Asia/Ho_Chi_Minh')
                GROUP BY screening_row.screening_id, screening_row.starts_at, film.title_local,
                         room.room_name, screening_row.status
                ORDER BY screening_row.starts_at, screening_row.screening_id
                FETCH FIRST 8 ROWS ONLY
                """, (rs, row) -> new ShowtimeDto(
                rs.getLong("screening_id"), rs.getString("start_time"), rs.getString("title_local"),
                rs.getString("room_name"), rs.getLong("sold_seats"), rs.getLong("total_seats"),
                rs.getString("status")), cinemaId);

        List<RevenueDayDto> revenueByDay = jdbc.query("""
                WITH days AS (
                    SELECT TRUNC(CAST(SYSTIMESTAMP AT TIME ZONE 'Asia/Ho_Chi_Minh' AS DATE)) - 6 + LEVEL - 1 day_value
                    FROM dual CONNECT BY LEVEL <= 7
                )
                SELECT TO_CHAR(days.day_value, 'YYYY-MM-DD') revenue_date,
                       NVL(SUM(order_header.total_amount), 0) revenue
                FROM days
                LEFT JOIN sales_order order_header
                  ON order_header.cinema_id = ? AND order_header.order_status = 'ISSUED'
                 AND order_header.issued_at >= FROM_TZ(CAST(days.day_value AS TIMESTAMP), 'Asia/Ho_Chi_Minh')
                 AND order_header.issued_at < FROM_TZ(CAST(days.day_value + 1 AS TIMESTAMP), 'Asia/Ho_Chi_Minh')
                GROUP BY days.day_value
                ORDER BY days.day_value
                """, (rs, row) -> new RevenueDayDto(rs.getString("revenue_date"),
                rs.getBigDecimal("revenue")), cinemaId);

        return new OverviewDto(todaySummary.revenue(), todaySummary.ticketsIssued(),
                todaySummary.screenings(), todaySummary.films(), todaySummary.screeningsOnSale(),
                valueOrZero(screeningsAwaitingPublication), showtimes, revenueByDay, periodSummaries);
    }

    private PeriodSummaryDto periodSummary(Long cinemaId, String period, LocalDate start, LocalDate end) {
        return jdbc.queryForObject("""
                WITH boundaries AS (
                    SELECT FROM_TZ(CAST(? AS TIMESTAMP), 'Asia/Ho_Chi_Minh') start_at,
                           FROM_TZ(CAST(? AS TIMESTAMP), 'Asia/Ho_Chi_Minh') end_at
                    FROM dual
                )
                SELECT
                    NVL((SELECT SUM(total_amount) FROM sales_order, boundaries
                         WHERE cinema_id = ? AND order_status = 'ISSUED'
                           AND issued_at >= start_at AND issued_at < end_at), 0) revenue,
                    (SELECT COUNT(*) FROM ticket ticket_row
                     JOIN sales_order_line order_line ON order_line.order_line_id = ticket_row.order_line_id
                     JOIN sales_order order_header ON order_header.sales_order_id = order_line.sales_order_id,
                          boundaries
                     WHERE order_header.cinema_id = ? AND ticket_row.ticket_status IN ('VALID', 'USED')
                       AND ticket_row.issued_at >= start_at AND ticket_row.issued_at < end_at) tickets_issued,
                    (SELECT COUNT(*) FROM screening, boundaries
                     WHERE cinema_id = ? AND status IN ('SCHEDULED', 'ON_SALE', 'COMPLETED')
                       AND starts_at >= start_at AND starts_at < end_at) screenings,
                    (SELECT COUNT(DISTINCT film_id) FROM screening, boundaries
                     WHERE cinema_id = ? AND status IN ('SCHEDULED', 'ON_SALE', 'COMPLETED')
                       AND starts_at >= start_at AND starts_at < end_at) films,
                    (SELECT COUNT(*) FROM screening, boundaries
                     WHERE cinema_id = ? AND status = 'ON_SALE'
                       AND starts_at >= start_at AND starts_at < end_at) screenings_on_sale
                FROM dual
                """, (rs, row) -> new PeriodSummaryDto(period,
                valueOrZero(rs.getBigDecimal("revenue")), valueOrZero(rs.getLong("tickets_issued")),
                valueOrZero(rs.getLong("screenings")), valueOrZero(rs.getLong("films")),
                valueOrZero(rs.getLong("screenings_on_sale"))),
                Timestamp.valueOf(start.atStartOfDay()), Timestamp.valueOf(end.atStartOfDay()),
                cinemaId, cinemaId, cinemaId, cinemaId, cinemaId);
    }

    private static long valueOrZero(Long value) {
        return value == null ? 0L : value;
    }

    private static BigDecimal valueOrZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
