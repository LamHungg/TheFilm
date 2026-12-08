package vn.thefilm.backend.dto;

import java.math.BigDecimal;
import java.util.List;

public final class AdminOverviewDtos {
    private AdminOverviewDtos() { }

    public record OverviewDto(
            BigDecimal revenueToday,
            long ticketsIssuedToday,
            long screeningsToday,
            long filmsToday,
            long screeningsOnSaleToday,
            long screeningsAwaitingPublication,
            List<ShowtimeDto> showtimes,
            List<RevenueDayDto> revenueByDay,
            List<PeriodSummaryDto> periodSummaries) { }

    public record PeriodSummaryDto(
            String period,
            BigDecimal revenue,
            long ticketsIssued,
            long screenings,
            long films,
            long screeningsOnSale) { }

    public record ShowtimeDto(
            long screeningId,
            String time,
            String filmTitle,
            String roomName,
            long soldSeats,
            long totalSeats,
            String status) { }

    public record RevenueDayDto(String date, BigDecimal revenue) { }
}
