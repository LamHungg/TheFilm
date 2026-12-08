import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { AdminOverviewDto, AdminOpsService, CinemaAdminDto } from '../../services/admin-ops.service';

interface KpiCard {
  label: string;
  value: string;
  detail: string;
}

interface TaskItem {
  title: string;
  sub: string;
  status: string;
  link: string;
}

interface ChartDay {
  day: string;
  date: string;
  value: number;
  height: number;
}

type OverviewPeriod = 'TODAY' | 'WEEK' | 'MONTH';

@Component({
  selector: 'thefilm-admin-overview',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './admin-overview.component.html',
  styleUrl: './admin-overview.component.scss',
})
export class AdminOverviewComponent implements OnInit {
  private readonly adminOps = inject(AdminOpsService);
  private readonly changeDetector = inject(ChangeDetectorRef);

  cinemas: CinemaAdminDto[] = [];
  selectedCinemaId: number | null = null;
  selectedCinemaName = '';
  loading = true;
  errorMessage = '';
  overview: AdminOverviewDto | null = null;
  selectedPeriod: OverviewPeriod = 'TODAY';
  readonly periods: Array<{ value: OverviewPeriod; label: string }> = [
    { value: 'TODAY', label: 'Hôm nay' },
    { value: 'WEEK', label: 'Tuần này' },
    { value: 'MONTH', label: 'Tháng này' },
  ];
  readonly todayLabel = new Intl.DateTimeFormat('vi-VN', {
    day: '2-digit', month: '2-digit', year: 'numeric',
  }).format(new Date());

  get kpis(): KpiCard[] {
    const summary = this.overview?.periodSummaries?.find((item) => item.period === this.selectedPeriod);
    const data = summary ?? {
      revenue: this.overview?.revenueToday ?? 0,
      ticketsIssued: this.overview?.ticketsIssuedToday ?? 0,
      screenings: this.overview?.screeningsToday ?? 0,
      films: this.overview?.filmsToday ?? 0,
      screeningsOnSale: this.overview?.screeningsOnSaleToday ?? 0,
    };
    const periodLabel = this.periods.find((item) => item.value === this.selectedPeriod)?.label.toLowerCase()
      ?? 'hôm nay';
    return [
      {
        label: `Doanh thu ${periodLabel}`,
        value: this.formatCurrency(data.revenue),
        detail: 'Đơn đã phát hành',
      },
      {
        label: `Vé phát hành ${periodLabel}`,
        value: this.formatNumber(data.ticketsIssued),
        detail: 'Vé hợp lệ hoặc đã sử dụng',
      },
      {
        label: `Suất chiếu ${periodLabel}`,
        value: this.formatNumber(data.screenings),
        detail: `${this.formatNumber(data.films)} phim có lịch chiếu`,
      },
      {
        label: 'Suất đang mở bán',
        value: this.formatNumber(data.screeningsOnSale),
        detail: `Trong lịch chiếu ${periodLabel}`,
      },
    ];
  }

  get showtimes() {
    return this.overview?.showtimes ?? [];
  }

  get tasks(): TaskItem[] {
    const pending = this.overview?.screeningsAwaitingPublication ?? 0;
    return pending > 0 ? [{
      title: 'Suất chiếu chờ công bố',
      sub: `${this.formatNumber(pending)} suất đã xếp lịch nhưng chưa mở bán`,
      status: 'MỞ',
      link: '/admin/showtimes',
    }] : [];
  }

  get chartDays(): ChartDay[] {
    const days = this.overview?.revenueByDay ?? [];
    const max = Math.max(...days.map((day) => day.revenue), 0);
    return days.map((day) => {
      const parsed = new Date(`${day.date}T12:00:00`);
      const weekDay = new Intl.DateTimeFormat('vi-VN', { weekday: 'short' }).format(parsed);
      return {
        day: weekDay.replace('.', ''),
        date: new Intl.DateTimeFormat('vi-VN', { day: '2-digit', month: '2-digit' }).format(parsed),
        value: day.revenue,
        height: max > 0 ? Math.max(8, Math.round((day.revenue / max) * 72)) : 8,
      };
    });
  }

  get sevenDayRevenue(): number {
    return this.overview?.revenueByDay.reduce((sum, day) => sum + day.revenue, 0) ?? 0;
  }

  selectPeriod(period: OverviewPeriod): void {
    this.selectedPeriod = period;
    this.changeDetector.detectChanges();
  }

  ngOnInit(): void {
    this.adminOps.getAdminOverviewCinemas().subscribe({
      next: (cinemas) => {
        this.cinemas = cinemas;
        const savedId = Number(localStorage.getItem('thefilm-admin-cinema-id'));
        const selected = cinemas.find((cinema) => cinema.cinemaId === savedId) ?? cinemas[0];
        if (!selected) {
          this.loading = false;
          this.errorMessage = 'Tài khoản chưa được phân quyền cho rạp nào.';
          this.changeDetector.detectChanges();
          return;
        }
        this.selectCinema(selected.cinemaId);
        this.changeDetector.detectChanges();
      },
      error: () => {
        this.loading = false;
        this.errorMessage = 'Không tải được danh sách rạp. Vui lòng thử tải lại.';
        this.changeDetector.detectChanges();
      },
    });
  }

  selectCinema(cinemaId: number): void {
    const cinema = this.cinemas.find((item) => item.cinemaId === Number(cinemaId));
    if (!cinema) return;
    this.selectedCinemaId = cinema.cinemaId;
    this.selectedCinemaName = cinema.cinemaName;
    localStorage.setItem('thefilm-admin-cinema-id', String(cinema.cinemaId));
    this.loadOverview();
  }

  loadOverview(): void {
    if (this.selectedCinemaId == null) return;
    this.loading = true;
    this.errorMessage = '';
    this.adminOps.getAdminOverview(this.selectedCinemaId).subscribe({
      next: (overview) => {
        this.overview = overview;
        this.loading = false;
        this.changeDetector.detectChanges();
      },
      error: () => {
        this.overview = null;
        this.loading = false;
        this.errorMessage = 'Không tải được số liệu vận hành. Vui lòng thử tải lại.';
        this.changeDetector.detectChanges();
      },
    });
  }

  downloadReport(): void {
    if (!this.overview) return;
    const rows = [
      ['Báo cáo tổng quan vận hành', this.selectedCinemaName, this.todayLabel],
      [],
      ['Chỉ số', 'Giá trị'],
      ...this.kpis.map((item) => [item.label, item.value]),
      [],
      ['Kỳ', 'Doanh thu', 'Vé phát hành', 'Suất chiếu', 'Phim', 'Suất mở bán'],
      ...(this.overview?.periodSummaries ?? []).map((item) => [
        item.period,
        this.formatCurrency(item.revenue),
        String(item.ticketsIssued),
        String(item.screenings),
        String(item.films),
        String(item.screeningsOnSale),
      ]),
      [],
      ['Giờ', 'Phim', 'Phòng', 'Ghế đã bán', 'Trạng thái'],
      ...this.showtimes.map((item) => [item.time, item.filmTitle, item.roomName,
        `${item.soldSeats}/${item.totalSeats}`, this.statusLabel(item.status)]),
      [],
      ['Ngày', 'Doanh thu'],
      ...this.chartDays.map((item) => [item.date, String(item.value)]),
    ];
    const csv = rows.map((row) => row.map((cell) => `"${String(cell ?? '').replace(/"/g, '""')}"`).join(',')).join('\r\n');
    const blob = new Blob(['\ufeff', csv], { type: 'text/csv;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.download = `thefilm-overview-${this.todayLabel.replace(/\//g, '-')}.csv`;
    anchor.click();
    URL.revokeObjectURL(url);
  }

  formatCurrency(amount: number): string {
    return new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND', maximumFractionDigits: 0 })
      .format(amount);
  }

  formatNumber(value: number): string {
    return new Intl.NumberFormat('vi-VN').format(value);
  }

  statusLabel(status: string): string {
    return ({ ON_SALE: 'Đang mở bán', SCHEDULED: 'Chờ công bố', COMPLETED: 'Đã kết thúc' } as Record<string, string>)[status]
      ?? status;
  }
}
