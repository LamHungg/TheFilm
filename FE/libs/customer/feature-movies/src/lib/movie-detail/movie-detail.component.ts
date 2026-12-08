import { ChangeDetectorRef, Component, HostListener, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { forkJoin, of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { HttpClient } from '@angular/common/http';
import { formatVND } from '@the-film/shared/util';
import {
  AuthService,
  Movie,
  Cinema,
  Showtime,
  Order,
  CinemaService,
  BookingService,
} from '@the-film/customer/data-access';

type ReviewEligibilityState =
  | 'UNAUTHENTICATED'
  | 'CHECKING'
  | 'NO_TICKET'
  | 'SHOWTIME_NOT_ENDED'
  | 'ALREADY_REVIEWED'
  | 'ELIGIBLE';

interface DateOption {
  shortDate: string;
  weekday: string;
  fullLabel: string;
  date: string;
}

interface GroupedRoomShowtime {
  roomName: string;
  format: string;
  roomType: string;
  minPrice: number;
  maxPrice: number;
  slots: Showtime[];
}

interface CinemaScheduleGroup {
  cinema: Cinema;
  badgeLabel: string;
  badgeVariant: 'red' | 'gold' | 'navy';
  rooms: GroupedRoomShowtime[];
}

interface FilmReview {
  id: number;
  displayName: string;
  score: number;
  title: string;
  content: string;
  tags: string[];
  createdAt: string;
  verifiedPurchase: boolean;
}

const WEEKDAY_SHORT = ['CN', 'T2', 'T3', 'T4', 'T5', 'T6', 'T7'];
const WEEKDAY_FULL = [
  'Chủ Nhật',
  'Thứ Hai',
  'Thứ Ba',
  'Thứ Tư',
  'Thứ Năm',
  'Thứ Sáu',
  'Thứ Bảy',
];

@Component({
  selector: 'thefilm-movie-detail',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule],
  templateUrl: './movie-detail.component.html',
  styleUrl: './movie-detail.component.scss',
})
export class MovieDetailComponent implements OnInit {
  movie: Movie | null = null;
  cinemas: Cinema[] = [];

  availableDates: DateOption[] = [];
  selectedDate = '';

  selectedCity = '';
  isCityMenuOpen = false;
  cinemaSearch = '';
  selectedRoomType = 'ALL';
  selectedCinemaId = '';
  sortBy: 'time' | 'price' = 'time';

  allShowtimes: Showtime[] = [];
  cinemaGroups: CinemaScheduleGroup[] = [];
  expandedCinemaId = '';
  reviews: FilmReview[] = [];
  reviewAverage = 0;
  reviewCount = 0;
  reviewScore = 10;
  reviewTitle = '';
  reviewContent = '';
  selectedReviewTags: string[] = [];
  readonly quickReviewTags = [
    'Kịch bản cuốn',
    'Hình ảnh đẹp',
    'Âm thanh sống động',
    'Đáng xem',
  ];
  reviewMessage = '';
  reviewError = '';
  isSubmittingReview = false;
  reviewEligibility: ReviewEligibilityState = 'UNAUTHENTICATED';
  nextReviewAvailableAt: Date | null = null;
  eligibleTicketInfo = '';
  private hasSubmittedReview = false;

  selectedShowtime: Showtime | null = null;
  selectedSlotCinema: Cinema | null = null;
  selectedSlotRoomLabel = '';
  posterError = false;
  safeTrailerUrl: SafeResourceUrl | null = null;
  directTrailerUrl = '';
  heroBackdropUrl = '';
  isTrailerPlaying = false;

  constructor(
    private route: ActivatedRoute,
    private router: Router,
    private authService: AuthService,
    private cinemaService: CinemaService,
    private bookingService: BookingService,
    private http: HttpClient,
    private cdr: ChangeDetectorRef,
    private sanitizer: DomSanitizer
  ) {
    this.availableDates = this.buildUpcomingDates(5);
    this.selectedDate = this.availableDates[0]?.date || '';
  }

  ngOnInit(): void {
    this.route.paramMap.subscribe((params) => {
      const slug = params.get('slug') || '';
      this.posterError = false;
      this.cinemaService.getMovieBySlug(slug).subscribe((m) => {
        if (m) {
          this.movie = m;
          this.heroBackdropUrl = this.movieHeroBackdrop(m) || m.posterUrl || '';
          this.isTrailerPlaying = false;
          this.hasSubmittedReview = false;
          this.reviewMessage = '';
          this.reviewError = '';
          this.prepareTrailer(m.trailerUrl);
          this.loadReviews(m.id);
          this.checkReviewEligibility(m);
          this.loadCinemasAndShowtimes();
        } else {
          this.router.navigate(['/movies']);
        }
        this.cdr.markForCheck();
      });
    });
  }

  private buildUpcomingDates(count: number): DateOption[] {
    const today = new Date();
    const list: DateOption[] = [];
    for (let i = 0; i < count; i++) {
      const d = new Date(today.getFullYear(), today.getMonth(), today.getDate() + i);
      const day = String(d.getDate()).padStart(2, '0');
      const month = String(d.getMonth() + 1).padStart(2, '0');
      const year = d.getFullYear();
      const wdIdx = d.getDay();
      list.push({
        shortDate: `${day}/${month}`,
        weekday: WEEKDAY_SHORT[wdIdx],
        fullLabel: `${WEEKDAY_FULL[wdIdx]}, ${day} tháng ${month} năm ${year}`,
        date: `${year}-${month}-${day}`,
      });
    }
    return list;
  }

  private loadCinemasAndShowtimes(): void {
    this.cinemaService.getCinemas().subscribe((cinemas) => {
      this.cinemas = cinemas;
      this.fetchShowtimesForDate();
    });
  }

  private fetchShowtimesForDate(): void {
    if (!this.movie) return;
    this.cinemaService
      .getShowtimes(this.movie.id, undefined, this.selectedDate)
      .subscribe((sts) => {
        this.allShowtimes = sts;
        this.applyShowtimeFilter();
        this.loadSeatPricesForShowtimes(sts);
        this.cdr.markForCheck();
      });
  }

  private loadSeatPricesForShowtimes(showtimes: Showtime[]): void {
    if (showtimes.length === 0) return;
    const priceCalls = showtimes.map((st) => this.cinemaService.getScreeningSeats(st.id));
    forkJoin(priceCalls).subscribe({
      next: (seatLists) => {
        this.allShowtimes = this.allShowtimes.map((st, idx) => {
          const seats = seatLists[idx] ?? [];
          const positivePrices = seats.map((s) => s.price).filter((p) => p > 0);
          const minPrice = positivePrices.length ? Math.min(...positivePrices) : 0;
          const maxPrice = positivePrices.length ? Math.max(...positivePrices) : 0;
          return {
            ...st,
            priceStandard: seats.find((s) => s.type === 'STANDARD')?.price ?? minPrice,
            priceVip: seats.find((s) => s.type === 'VIP')?.price ?? maxPrice,
            priceCouple: seats.find((s) => s.type === 'COUPLE')?.price ?? maxPrice,
          };
        });
        this.applyShowtimeFilter();
        this.cdr.markForCheck();
      },
      error: () => {
        // Keep schedule visible even if a room price preview request fails.
      },
    });
  }

  get availableCities(): string[] {
    return Array.from(new Set(this.cinemas.map((c) => c.city).filter(Boolean)));
  }

  get selectedDateLabel(): string {
    return (
      this.availableDates.find((d) => d.date === this.selectedDate)?.fullLabel || ''
    );
  }

  get movieStatusLabel(): string {
    if (!this.movie) return 'Phim';
    if (this.movie.status === 'COMING_SOON') return 'Sắp chiếu';
    if (this.movie.status === 'NOT_SCHEDULED') return 'Sắp ra mắt';
    return this.movie.status === 'NOW_SHOWING' ? 'Phim đang chiếu' : 'Phim';
  }

  onDateChange(date: string): void {
    this.selectedDate = date;
    this.selectedShowtime = null;
    this.selectedSlotCinema = null;
    this.selectedSlotRoomLabel = '';
    this.fetchShowtimesForDate();
  }

  shiftDate(direction: -1 | 1): void {
    const idx = this.availableDates.findIndex((d) => d.date === this.selectedDate);
    if (idx === -1) return;
    const nextIdx = Math.max(0, Math.min(this.availableDates.length - 1, idx + direction));
    if (nextIdx !== idx) {
      this.onDateChange(this.availableDates[nextIdx].date);
    }
  }

  toggleCityMenu(): void {
    this.isCityMenuOpen = !this.isCityMenuOpen;
  }

  selectCity(city: string): void {
    this.selectedCity = city;
    this.isCityMenuOpen = false;
    this.applyShowtimeFilter();
  }

  @HostListener('document:click', ['$event'])
  onDocumentClick(event: Event): void {
    const target = event.target as HTMLElement | null;
    if (this.isCityMenuOpen && !target?.closest('.city-picker')) {
      this.isCityMenuOpen = false;
    }
  }

  @HostListener('document:keydown.escape')
  onEscapeKey(): void {
    this.isCityMenuOpen = false;
  }

  applyShowtimeFilter(): void {
    const keyword = this.cinemaSearch.trim().toLowerCase();

    const matchingCinemas = this.cinemas.filter((c) => {
      if (this.selectedCity && c.city !== this.selectedCity) return false;
      if (this.selectedCinemaId && c.id !== this.selectedCinemaId) return false;
      if (
        keyword &&
        !c.name.toLowerCase().includes(keyword) &&
        !c.address.toLowerCase().includes(keyword)
      ) {
        return false;
      }
      return true;
    });

    const groups: CinemaScheduleGroup[] = [];

    for (const cinema of matchingCinemas) {
      let slots = this.allShowtimes.filter((s) => s.cinemaId === cinema.id);

      if (this.selectedDate) {
        slots = slots.filter((s) => s.date === this.selectedDate);
      }

      if (this.selectedRoomType !== 'ALL') {
        slots = slots.filter(
          (s) => s.roomType === this.selectedRoomType || s.format === this.selectedRoomType
        );
      }

      if (slots.length === 0) continue;

      const sortedSlots = [...slots].sort((a, b) =>
        this.sortBy === 'price'
          ? a.priceStandard - b.priceStandard
          : a.startTime.localeCompare(b.startTime)
      );

      const roomMap = new Map<string, GroupedRoomShowtime>();
      for (const st of sortedSlots) {
        const key = `${st.format}_${st.roomName}`;
        const slotMax = Math.max(st.priceStandard, st.priceVip, st.priceCouple);
        const existing = roomMap.get(key);
        if (!existing) {
          roomMap.set(key, {
            roomName: st.roomName,
            format: st.format,
            roomType: st.roomType,
            minPrice: st.priceStandard,
            maxPrice: slotMax,
            slots: [st],
          });
        } else {
          existing.slots.push(st);
          existing.minPrice = Math.min(existing.minPrice, st.priceStandard);
          existing.maxPrice = Math.max(existing.maxPrice, slotMax);
        }
      }

      const hasGold = sortedSlots.some((s) => s.roomType === 'GOLD_CLASS');
      const brandVariant: 'red' | 'gold' | 'navy' = hasGold
        ? 'gold'
        : cinema.id === '1'
          ? 'red'
          : 'navy';

      const badgeLabel = hasGold ? 'GOLD CLASS' : 'CINEMA';

      groups.push({
        cinema,
        badgeLabel,
        badgeVariant: brandVariant,
        rooms: Array.from(roomMap.values()),
      });
    }

    this.cinemaGroups = groups;
    if (!groups.some((group) => group.cinema.id === this.expandedCinemaId)) {
      this.expandedCinemaId = '';
    }
    const currentStillVisible = this.selectedShowtime && groups
      .flatMap((g) => g.rooms).flatMap((r) => r.slots)
      .some((s) => s.id === this.selectedShowtime?.id);
    if (!currentStillVisible) {
      this.selectedShowtime = null;
      this.selectedSlotCinema = null;
      this.selectedSlotRoomLabel = '';
    }
  }

  toggleCinema(group: CinemaScheduleGroup): void {
    this.expandedCinemaId = this.expandedCinemaId === group.cinema.id ? '' : group.cinema.id;
    this.selectedCinemaId = this.expandedCinemaId;
    if (this.selectedShowtime && this.selectedSlotCinema?.id !== this.expandedCinemaId) {
      this.selectedShowtime = null;
      this.selectedSlotCinema = null;
      this.selectedSlotRoomLabel = '';
    }
  }

  get currentReturnUrl(): string {
    return this.router.url || (this.movie ? `/movies/${this.movie.slug}` : '/movies');
  }

  get currentUserName(): string {
    return this.authService.currentUser()?.displayName || 'Khán giả THEFILM';
  }

  get currentUserInitial(): string {
    return this.currentUserName.trim().charAt(0).toUpperCase() || 'T';
  }

  get scoreLabel(): string {
    if (this.reviewScore >= 10) return 'Xuất sắc';
    if (this.reviewScore >= 9) return 'Tuyệt vời';
    if (this.reviewScore >= 8) return 'Rất hay';
    if (this.reviewScore >= 7) return 'Đáng xem';
    if (this.reviewScore >= 5) return 'Khá ổn';
    return 'Chưa ấn tượng';
  }

  toggleReviewTag(tag: string): void {
    if (this.selectedReviewTags.includes(tag)) {
      this.selectedReviewTags = this.selectedReviewTags.filter((t) => t !== tag);
    } else if (this.selectedReviewTags.length < 4) {
      this.selectedReviewTags = [...this.selectedReviewTags, tag];
    }
  }

  private checkReviewEligibility(movie: Movie): void {
    this.nextReviewAvailableAt = null;
    this.eligibleTicketInfo = '';

    if (!this.authService.isAuthenticated()) {
      this.reviewEligibility = 'UNAUTHENTICATED';
      return;
    }
    if (this.hasSubmittedReview) {
      this.reviewEligibility = 'ALREADY_REVIEWED';
      return;
    }

    this.reviewEligibility = 'CHECKING';
    this.bookingService
      .getMyOrders()
      .pipe(catchError(() => of([] as Order[])))
      .subscribe((orders) => {
        this.evaluateTicketEligibility(movie, orders);
        this.cdr.markForCheck();
      });
  }

  private evaluateTicketEligibility(movie: Movie, orders: Order[]): void {
    if (this.hasSubmittedReview) {
      this.reviewEligibility = 'ALREADY_REVIEWED';
      return;
    }

    const titleTargets = new Set(
      [movie.title, movie.originalTitle]
        .map((v) => (v || '').trim().toLowerCase())
        .filter(Boolean)
    );
    const durationMinutes = movie.duration > 0 ? movie.duration : 120;
    const nowMs = Date.now();

    let hasValidTicket = false;
    let earliestPendingEndMs = Number.POSITIVE_INFINITY;
    let completedInfo = '';

    for (const order of orders) {
      if (order.status === 'CANCELLED') continue;
      for (const ticket of order.tickets ?? []) {
        const ticketFilm = (ticket.filmTitle || order.movieTitle || '').trim().toLowerCase();
        if (!ticketFilm || !titleTargets.has(ticketFilm)) continue;

        const ticketStatus = (ticket.status || '').toUpperCase();
        const isTicketActiveOrUsed =
          ticketStatus === 'VALID' ||
          ticketStatus === 'USED' ||
          (!ticketStatus &&
            (order.status === 'ISSUED' ||
              order.status === 'USED' ||
              order.status === 'CONFIRMED'));
        if (!isTicketActiveOrUsed) continue;

        hasValidTicket = true;
        const startMs = this.resolveTicketStartMs(ticket.screeningStartsAt, order);
        if (startMs === null) continue;

        const endMs = startMs + durationMinutes * 60_000;
        if (endMs <= nowMs) {
          if (!completedInfo) {
            const cinema = ticket.cinemaName || order.cinemaName || 'THEFILM';
            const seat = ticket.seatLabel ? ` · Ghế ${ticket.seatLabel}` : '';
            completedInfo = `${cinema}${seat}`;
          }
        } else if (endMs < earliestPendingEndMs) {
          earliestPendingEndMs = endMs;
        }
      }
    }

    if (!hasValidTicket) {
      this.reviewEligibility = 'NO_TICKET';
      return;
    }

    if (completedInfo) {
      this.eligibleTicketInfo = completedInfo;
      this.reviewEligibility = 'ELIGIBLE';
      return;
    }

    this.nextReviewAvailableAt = Number.isFinite(earliestPendingEndMs)
      ? new Date(earliestPendingEndMs)
      : null;
    this.reviewEligibility = 'SHOWTIME_NOT_ENDED';
  }

  private resolveTicketStartMs(screeningStartsAt: string | undefined, order: Order): number | null {
    if (screeningStartsAt) {
      const parsed = Date.parse(screeningStartsAt);
      if (Number.isFinite(parsed)) return parsed;
    }
    if (order.showDate && order.showTime) {
      const startPart = order.showTime.split('-')[0]?.trim();
      if (/^\d{2}:\d{2}$/.test(startPart)) {
        const parsed = Date.parse(`${order.showDate}T${startPart}:00`);
        if (Number.isFinite(parsed)) return parsed;
      }
    }
    return null;
  }

  private loadReviews(filmId: string): void {
    this.http.get<{ success: boolean; data: { items: FilmReview[]; averageScore: number; reviewCount: number } }>(
      `/api/v1/public/films/${encodeURIComponent(filmId)}/reviews`
    ).subscribe({
      next: (response) => {
        this.reviews = response.data?.items ?? [];
        this.reviewAverage = response.data?.averageScore ?? 0;
        this.reviewCount = response.data?.reviewCount ?? 0;
        this.cdr.markForCheck();
      },
      error: () => { this.reviews = []; this.reviewAverage = 0; this.reviewCount = 0; this.cdr.markForCheck(); },
    });
  }

  submitReview(): void {
    if (this.reviewEligibility !== 'ELIGIBLE') {
      this.reviewError = 'Bạn chỉ có thể bình luận sau khi mua vé và suất chiếu đã kết thúc.';
      return;
    }
    if (!this.movie || !this.reviewContent.trim()) {
      this.reviewError = 'Hãy nhập nội dung bình luận của bạn.';
      return;
    }
    this.isSubmittingReview = true;
    this.reviewError = '';
    this.reviewMessage = '';
    this.http.post(`/api/v1/public/films/${encodeURIComponent(this.movie.id)}/reviews`, {
      score: this.reviewScore,
      title: this.reviewTitle.trim(),
      content: this.reviewContent.trim(),
      tags: this.selectedReviewTags,
    }).subscribe({
      next: () => {
        this.reviewMessage = 'Đã đăng bình luận của bạn.';
        this.reviewTitle = '';
        this.reviewContent = '';
        this.selectedReviewTags = [];
        this.hasSubmittedReview = true;
        this.reviewEligibility = 'ALREADY_REVIEWED';
        this.loadReviews(this.movie!.id);
        this.isSubmittingReview = false;
        this.cdr.markForCheck();
      },
      error: (error) => {
        const msg = error?.error?.error?.message || 'Không thể gửi bình luận lúc này. Vui lòng thử lại sau.';
        this.reviewError = msg;
        if (typeof msg === 'string' && msg.toLowerCase().includes('đã gửi đánh giá')) {
          this.hasSubmittedReview = true;
          this.reviewEligibility = 'ALREADY_REVIEWED';
        }
        this.isSubmittingReview = false;
        this.cdr.markForCheck();
      },
    });
  }

  selectSlot(cinema: Cinema, room: GroupedRoomShowtime, showtime: Showtime): void {
    this.selectedShowtime = showtime;
    this.selectedSlotCinema = cinema;
    this.selectedSlotRoomLabel = `${room.format} · ${room.roomName}`;
  }

  bookSelectedShowtime(): void {
    if (this.movie && this.selectedSlotCinema && this.selectedShowtime) {
      this.bookingService.initShowtime(this.movie, this.selectedSlotCinema, this.selectedShowtime);
      this.router.navigate(['/booking', this.selectedShowtime.id]);
    }
  }

  formatDuration(minutes: number): string {
    const hrs = Math.floor(minutes / 60);
    const mins = minutes % 60;
    return hrs > 0 ? `${hrs} giờ ${mins} phút` : `${mins} phút`;
  }

  formatPrice(p: number): string {
    return formatVND(p);
  }

  onPosterError(): void {
    this.posterError = true;
  }

  onHeroBackdropError(): void {
    const fallback = this.movie?.bannerUrl && this.movie.bannerUrl !== this.movie.posterUrl
      ? this.movie.bannerUrl
      : this.movie?.posterUrl;
    if (fallback && this.heroBackdropUrl !== fallback) {
      this.heroBackdropUrl = fallback;
      return;
    }
    this.heroBackdropUrl = '';
  }

  get heroTagline(): string {
    return this.movie?.slug === '1-ngay-con-con-me' ? 'Còn mẹ là còn tất cả!' : '';
  }

  private movieHeroBackdrop(movie: Movie): string {
    return movie.bannerUrl && movie.bannerUrl !== movie.posterUrl ? movie.bannerUrl : '';
  }

  playTrailer(): void {
    if (this.safeTrailerUrl || this.directTrailerUrl) this.isTrailerPlaying = true;
  }

  closeTrailer(): void {
    this.isTrailerPlaying = false;
  }

  private prepareTrailer(rawUrl: string): void {
    this.safeTrailerUrl = null;
    this.directTrailerUrl = '';
    if (!rawUrl) return;
    try {
      const url = new URL(rawUrl);
      if (url.protocol !== 'https:') return;
      const host = url.hostname.toLowerCase();
      let videoId = '';
      if (host === 'youtu.be') videoId = url.pathname.split('/').filter(Boolean)[0] || '';
      if (host === 'youtube.com' || host === 'www.youtube.com' || host === 'm.youtube.com') {
        videoId = url.searchParams.get('v') || url.pathname.match(/^\/(?:embed|shorts)\/([^/]+)/)?.[1] || '';
      }
      if (host === 'youtube-nocookie.com' || host === 'www.youtube-nocookie.com') {
        videoId = url.pathname.match(/^\/embed\/([^/]+)/)?.[1] || '';
      }
      if (/^[A-Za-z0-9_-]{6,20}$/.test(videoId)) {
        this.safeTrailerUrl = this.sanitizer.bypassSecurityTrustResourceUrl(
          `https://www.youtube-nocookie.com/embed/${videoId}?rel=0&autoplay=1`
        );
        return;
      }
      if (/\.(mp4|webm)(?:$|\?)/i.test(url.href)) {
        this.directTrailerUrl = url.href;
      }
    } catch {
      // Ignore malformed or insecure links; they are never embedded.
    }
  }

  get ratingUpdateLabel(): string {
    if (!this.movie?.ratingUpdatedAt) return '';
    const date = new Date(this.movie.ratingUpdatedAt);
    return Number.isNaN(date.getTime()) ? '' : date.toLocaleDateString('vi-VN');
  }
}
