import { ChangeDetectorRef, Component, ElementRef, HostListener, OnInit, OnDestroy, ViewChild, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable, catchError, forkJoin, of } from 'rxjs';
import jsQR from 'jsqr';
import {
  AdminOpsService,
  CinemaAdminDto,
  CounterSaleResponse,
  FnbProductDto,
  ScreeningAdminDto,
  ScreeningSeatDto,
  TicketAdminDto,
  TicketScanResult,
} from '../../services/admin-ops.service';

type CounterPayMethod = 'CASH' | 'QR';

@Component({
  selector: 'thefilm-admin-ticketing',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './admin-ticketing.component.html',
  styleUrl: './admin-ticketing.component.scss',
})
export class AdminTicketingComponent implements OnInit, OnDestroy {
  private readonly adminOps = inject(AdminOpsService);
  private readonly cdr = inject(ChangeDetectorRef);
  @ViewChild('filmSearchInput') private filmSearchInput?: ElementRef<HTMLInputElement>;
  @ViewChild('qrVideo') private qrVideoRef?: ElementRef<HTMLVideoElement>;

  activeTab = 0;
  cameraActive = false;
  cameraError = '';
  cameraStatus = '';
  lastScanMode: 'VALIDATE' | 'SCAN' = 'SCAN';
  recentScans: Array<{
    at: string;
    mode: 'VALIDATE' | 'SCAN';
    result: string;
    ticketNumber?: string;
    filmTitle?: string;
    seatLabel?: string;
    message: string;
  }> = [];
  private mediaStream: MediaStream | null = null;
  private qrPollTimer: ReturnType<typeof setInterval> | null = null;
  private lastDecodedQr = '';
  private lastDecodedAt = 0;
  cinemas: CinemaAdminDto[] = [];
  selectedCinemaId: number | null = null;
  screenings: ScreeningAdminDto[] = [];
  seats: ScreeningSeatDto[] = [];
  selectedFilmId: number | null = null;
  filmMenuOpen = false;
  filmSearchQuery = '';
  filmPosterErrors = new Set<number>();
  filmPosters = new Map<number, string>();
  selectedScreeningId: number | null = null;
  selectedSeats = new Set<number>();
  fnbProducts: FnbProductDto[] = [];
  selectedFnb = new Map<number, number>();
  loadingFnb = false;
  seatBusy = false;
  private holdOrderId: number | null = null;
  private holdToken: string | null = null;
  private seatPollTimer: ReturnType<typeof setInterval> | null = null;
  private seatVersion = 0;
  private readonly holdExpiries = new Map<number, number>();
  paymentMethod: CounterPayMethod = 'CASH';
  memberPhone = '';
  cashReceived = 0;
  cashReceivedText = '';
  pendingQrSale: CounterSaleResponse | null = null;
  checkingCounterPayment = false;
  counterPaymentMessage = '';
  private counterPaymentPollTimer: ReturnType<typeof setInterval> | null = null;
  loadingCinemas = true;
  loadingCatalog = false;
  loadingSeats = false;
  submittingSale = false;
  errorMessage = '';
  noticeMessage = '';
  idempotencyKey = this.newIdempotencyKey();
  completedSale: CounterSaleResponse | null = null;

  ticketCodeInput = '';
  isChecking = false;
  scanResult: TicketScanResult | null = null;
  lookupTerm = '';
  lookupLoading = false;
  lookupDone = false;
  lookupError = '';
  foundTickets: TicketAdminDto[] = [];

  ngOnInit(): void {
    this.loadCinemas();
    this.seatPollTimer = setInterval(() => this.refreshSeatStatuses(), 2000);
  }

  ngOnDestroy(): void {
    if (this.seatPollTimer) clearInterval(this.seatPollTimer);
    this.stopCounterPaymentPolling();
    this.stopCamera();
    this.releaseSelection();
  }

  private releaseSelection(): void {
    this.seatVersion++;
    const ids = [...this.selectedSeats];
    if (!this.pendingQrSale && ids.length && this.selectedScreeningId && this.holdOrderId && this.holdToken) {
      this.adminOps.releaseCounterSeats(this.selectedScreeningId, this.holdOrderId, this.holdToken, ids).subscribe({ error: () => {} });
    }
    this.selectedSeats.clear();
    this.holdExpiries.clear();
    this.holdOrderId = null;
    this.holdToken = null;
  }

  private refreshSeatStatuses(): void {
    const screeningId = this.selectedScreeningId;
    const version = this.seatVersion;
    if (!screeningId || this.loadingSeats || this.loadingCatalog || this.seatBusy || this.submittingSale) return;
    this.adminOps.getTicketingSeats(screeningId).subscribe({ next: (seats) => {
      if (this.selectedScreeningId !== screeningId || this.seatVersion !== version || this.seatBusy || this.submittingSale) return;
      if (this.pendingQrSale) {
        this.seats = seats;
        this.cdr.markForCheck();
        return;
      }
      for (const id of this.selectedSeats) {
        if ((this.holdExpiries.get(id) ?? 0) <= Date.now() || !seats.some((seat) => seat.showSeatId === id && seat.status === 'HELD')) {
          this.selectedSeats.delete(id);
          this.holdExpiries.delete(id);
          this.errorMessage = 'Ghế giữ đã hết hạn hoặc không còn khả dụng. Vui lòng chọn lại.';
        }
      }
      if (!this.selectedSeats.size) { this.holdOrderId = null; this.holdToken = null; }
      this.seats = seats;
      this.cdr.markForCheck();
    }, error: () => {} });
  }

  loadCinemas(): void {
    this.loadingCinemas = true;
    this.errorMessage = '';
    this.adminOps.getTicketingCinemas().subscribe({
      next: (cinemas) => {
        this.cinemas = cinemas.filter((cinema) => cinema.status === 'ACTIVE');
        this.selectedCinemaId = this.cinemas[0]?.cinemaId ?? null;
        this.loadingCinemas = false;
        this.loadCatalog();
        this.cdr.markForCheck();
      },
      error: (err) => {
        this.loadingCinemas = false;
        this.cinemas = [];
        this.selectedCinemaId = null;
        this.screenings = [];
        this.seats = [];
        this.errorMessage = err?.error?.error?.message || (err?.name === 'TimeoutError'
          ? 'Tải danh sách rạp quá thời gian chờ. Hãy thử tải lại.'
          : 'Không tải được danh sách rạp được phân quyền. Hãy thử tải lại.');
        this.cdr.markForCheck();
      },
    });
  }

  refreshCatalog(): void {
    if (this.loadingCinemas || this.loadingCatalog || this.submittingSale) return;
    this.releaseSelection();
    if (!this.cinemas.length) this.loadCinemas();
    else this.loadCatalog();
  }

  get availableScreenings(): ScreeningAdminDto[] {
    const now = Date.now();
    return this.screenings.filter((screening) =>
      screening.filmId === this.selectedFilmId &&
      Date.parse(screening.startsAt) > now && screening.status === 'ON_SALE');
  }

  get filmsForSale(): Array<{ filmId: number; titleLocal: string; posterUri: string | null }> {
    const available = this.screenings.filter((screening) =>
      Date.parse(screening.startsAt) > Date.now() && screening.status === 'ON_SALE');
    return [...new Map(available.map((screening) => [screening.filmId,
      { filmId: screening.filmId, titleLocal: screening.filmTitle || `Phim #${screening.filmId}`,
        posterUri: screening.posterUri || this.filmPosters.get(screening.filmId) || null }])).values()];
  }

  get selectedFilm(): { filmId: number; titleLocal: string; posterUri: string | null } | null {
    return this.filmsForSale.find((film) => film.filmId === this.selectedFilmId) ?? null;
  }

  get filmPickerDisabled(): boolean {
    return this.loadingCinemas || this.loadingCatalog || this.seatBusy || !!this.pendingQrSale || !this.filmsForSale.length;
  }

  get filteredFilmsForSale(): Array<{ filmId: number; titleLocal: string; posterUri: string | null }> {
    const query = this.filmSearchQuery.trim().toLocaleLowerCase();
    return query
      ? this.filmsForSale.filter((film) => film.titleLocal.toLocaleLowerCase().includes(query))
      : this.filmsForSale;
  }

  toggleFilmMenu(): void {
    if (this.filmPickerDisabled) return;
    this.filmMenuOpen = !this.filmMenuOpen;
    this.filmSearchQuery = '';
    if (this.filmMenuOpen) setTimeout(() => this.filmSearchInput?.nativeElement.focus());
  }

  chooseFilm(filmId: number): void {
    this.filmMenuOpen = false;
    this.filmSearchQuery = '';
    this.onFilmChange(filmId);
  }

  onFilmSearch(event: Event): void {
    this.filmSearchQuery = (event.target as HTMLInputElement).value;
  }

  onFilmSearchKeydown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && this.filteredFilmsForSale.length) {
      event.preventDefault();
      this.chooseFilm(this.filteredFilmsForSale[0].filmId);
    }
  }

  onFilmPosterError(event: Event, filmId: number): void {
    this.filmPosterErrors.add(filmId);
    (event.target as HTMLImageElement).hidden = true;
    this.cdr.markForCheck();
  }

  @HostListener('document:click')
  closeFilmMenu(): void {
    this.filmMenuOpen = false;
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    this.filmMenuOpen = false;
  }

  get pendingPublicationCount(): number {
    return this.screenings.filter((screening) =>
      Date.parse(screening.startsAt) > Date.now() && screening.status === 'SCHEDULED').length;
  }

  get seatRows(): Array<{ label: string; seats: ScreeningSeatDto[] }> {
    const rows = new Map<string, ScreeningSeatDto[]>();
    for (const seat of this.seats) {
      const label = seat.rowLabel || seat.seatCode.match(/^[A-Z]+/i)?.[0] || '?';
      rows.set(label, [...(rows.get(label) || []), seat]);
    }
    return [...rows.entries()].map(([label, seats]) => ({
      label,
      seats: seats.sort((a, b) => a.seatCode.localeCompare(b.seatCode, undefined, { numeric: true })),
    }));
  }

  get maxSeatColumns(): number {
    return Math.max(1, ...this.seatRows.map((row) => row.seats.length));
  }

  get selectedSeatItems(): ScreeningSeatDto[] {
    return this.seats.filter((seat) => this.selectedSeats.has(seat.showSeatId));
  }

  get selectedFnbItems(): Array<{ product: FnbProductDto; quantity: number }> {
    return [...this.selectedFnb.entries()].flatMap(([productId, quantity]) => {
      const product = this.fnbProducts.find((item) => item.productId === productId);
      return product && quantity > 0 ? [{ product, quantity }] : [];
    });
  }

  get selectedFnbCount(): number {
    return this.selectedFnbItems.reduce((sum, item) => sum + item.quantity, 0);
  }

  get unpricedAvailableSeatCount(): number {
    return this.seats.filter((seat) => seat.status === 'AVAILABLE' && !(Number(seat.basePrice) > 0)).length;
  }

  get subtotalPrice(): number {
    return this.selectedSeatItems.reduce((sum, seat) => sum + (seat.basePrice || 0), 0) +
      this.selectedFnbItems.reduce((sum, item) => sum + Number(item.product.unitPrice || 0) * item.quantity, 0);
  }

  get vatAmount(): number {
    const seatVat = this.selectedSeatItems.reduce((sum, seat) => sum + Math.round(((seat.basePrice || 0) * 0.08) * 100) / 100, 0);
    const fnbVat = this.selectedFnbItems.reduce((sum, item) =>
      sum + Math.round(Number(item.product.unitPrice || 0) * item.quantity * 0.08 * 100) / 100, 0);
    return seatVat + fnbVat;
  }

  get totalPrice(): number { return this.subtotalPrice + this.vatAmount; }

  get changeDue(): number { return Math.max(0, Number(this.cashReceived || 0) - this.totalPrice); }

  addFnb(product: FnbProductDto): void {
    if (this.pendingQrSale || this.submittingSale) return;
    const quantity = this.selectedFnb.get(product.productId) || 0;
    if (product.trackInventory && quantity >= Math.floor(product.availableQuantity)) return;
    if (quantity >= 99) return;
    this.selectedFnb.set(product.productId, quantity + 1);
    this.errorMessage = '';
  }

  removeFnb(product: FnbProductDto): void {
    const quantity = this.selectedFnb.get(product.productId) || 0;
    if (quantity <= 1) this.selectedFnb.delete(product.productId);
    else this.selectedFnb.set(product.productId, quantity - 1);
  }

  fnbQuantity(productId: number): number { return this.selectedFnb.get(productId) || 0; }

  canAddFnb(product: FnbProductDto): boolean {
    return !product.trackInventory || this.fnbQuantity(product.productId) < Math.floor(product.availableQuantity);
  }

  onCashReceivedInput(event: Event): void {
    const input = event.target as HTMLInputElement;
    const cursor = input.selectionStart ?? input.value.length;
    const digitsBeforeCursor = input.value.slice(0, cursor).replace(/\D/g, '').length;
    const digits = input.value.replace(/\D/g, '');
    this.cashReceived = digits ? Number(digits) : 0;
    this.cashReceivedText = digits ? this.cashReceived.toLocaleString('vi-VN') : '';
    input.value = this.cashReceivedText;

    let nextCursor = 0;
    let countedDigits = 0;
    while (nextCursor < input.value.length && countedDigits < digitsBeforeCursor) {
      if (/\d/.test(input.value[nextCursor])) countedDigits++;
      nextCursor++;
    }
    input.setSelectionRange(nextCursor, nextCursor);
  }

  get counterPaymentReference(): string {
    return this.pendingQrSale?.order.orderCode || `TFPOS-${this.idempotencyKey.replace(/-/g, '').slice(0, 16).toUpperCase()}`;
  }

  get counterPaymentQrUrl(): string {
    if (!this.pendingQrSale?.order.total) return '';
    const params = new URLSearchParams({
      amount: String(Math.round(this.pendingQrSale.order.total)),
      addInfo: this.counterPaymentReference,
      accountName: 'DANG LAM HUNG',
    });
    return `https://img.vietqr.io/image/MB-0567846199999-qr_only.png?${params.toString()}`;
  }

  get selectedScreening(): ScreeningAdminDto | undefined {
    return this.screenings.find((screening) => screening.screeningId === this.selectedScreeningId);
  }

  loadCatalog(): void {
    if (this.loadingCinemas) return;
    if (!this.selectedCinemaId) {
      this.screenings = [];
      this.seats = [];
      this.errorMessage = 'Tài khoản chưa được phân quyền vào rạp nào đang hoạt động.';
      return;
    }
    this.loadingCatalog = true;
    this.errorMessage = '';
    this.screenings = [];
    this.seats = [];
    this.filmMenuOpen = false;
    this.filmSearchQuery = '';
    this.filmPosterErrors.clear();
    this.selectedFilmId = null;
    this.selectedScreeningId = null;
    this.selectedFnb.clear();
    this.loadFnbCatalog(this.selectedCinemaId);
    const cinemaId = this.selectedCinemaId;
    forkJoin({
      screenings: this.adminOps.getTicketingScreenings(cinemaId),
      films: this.adminOps.getFilms('', 0, 100).pipe(catchError(() => of([]))),
    }).subscribe({
      next: ({ screenings, films }) => {
        this.filmPosters = new Map(films
          .filter((film) => !!film.posterUri)
          .map((film) => [film.filmId, film.posterUri as string]));
        this.screenings = screenings;
        this.loadingCatalog = false;
        this.selectedFilmId = null;
        this.selectedScreeningId = null;
        this.seats = [];
        if (!this.filmsForSale.length) {
          this.errorMessage = this.pendingPublicationCount
            ? `Có ${this.pendingPublicationCount} suất chiếu đang chờ công bố. Quầy chỉ bán suất đã công bố mở bán.`
            : 'Rạp này chưa có suất chiếu bắt đầu trong 30 ngày tới đang mở bán. Hãy tạo và công bố suất tại mục Lịch chiếu trước.';
        }
        this.cdr.markForCheck();
      },
      error: (err) => {
        this.loadingCatalog = false;
        this.errorMessage = err?.error?.error?.message || (err?.name === 'TimeoutError'
          ? 'Tải danh sách suất chiếu quá thời gian chờ. Hãy thử tải lại.'
          : 'Không tải được suất chiếu của rạp.');
        this.cdr.markForCheck();
      },
    });
  }

  private loadFnbCatalog(cinemaId: number | null): void {
    this.fnbProducts = [];
    if (!cinemaId) { this.loadingFnb = false; return; }
    this.loadingFnb = true;
    this.adminOps.getTicketingFnbProducts(cinemaId).subscribe({
      next: (products) => { this.fnbProducts = products; this.loadingFnb = false; this.cdr.markForCheck(); },
      error: () => { this.fnbProducts = []; this.loadingFnb = false; this.cdr.markForCheck(); },
    });
  }

  onCinemaChange(value: number): void {
    this.releaseSelection();
    this.filmMenuOpen = false;
    this.filmSearchQuery = '';
    this.filmPosterErrors.clear();
    this.selectedCinemaId = Number(value) || null;
    this.selectedFilmId = null;
    this.selectedScreeningId = null;
    this.selectedSeats.clear();
    this.seats = [];
    this.loadCatalog();
  }

  onFilmChange(value: number): void {
    this.releaseSelection();
    this.selectedFilmId = Number(value) || null;
    const next = this.availableScreenings[0];
    this.selectedScreeningId = next?.screeningId ?? null;
    this.selectedSeats.clear();
    this.seats = [];
    if (next) this.loadSeats(next.screeningId);
  }

  onScreeningChange(value: number): void {
    this.releaseSelection();
    this.selectedScreeningId = Number(value) || null;
    this.selectedSeats.clear();
    if (this.selectedScreeningId) this.loadSeats(this.selectedScreeningId);
  }

  loadSeats(screeningId: number): void {
    this.loadingSeats = true;
    this.errorMessage = '';
    this.adminOps.getTicketingSeats(screeningId).subscribe({
      next: (seats) => {
        this.seats = seats;
        this.selectedSeats.clear();
        this.loadingSeats = false;
        if (!seats.length) this.errorMessage = 'Suất chiếu chưa có sơ đồ ghế. Hãy cấu hình và kích hoạt sơ đồ trước.';
        else if (!seats.some((seat) => seat.status === 'AVAILABLE')) this.errorMessage = 'Suất chiếu hiện không còn ghế trống.';
        this.cdr.markForCheck();
      },
      error: (err) => {
        this.loadingSeats = false;
        this.errorMessage = err?.error?.error?.message || 'Không tải được sơ đồ ghế của suất chiếu.';
        this.cdr.markForCheck();
      },
    });
  }

  isSeatSelected(id: number): boolean { return this.selectedSeats.has(id); }

  canSelect(seat: ScreeningSeatDto): boolean {
    return (seat.status === 'AVAILABLE' || this.selectedSeats.has(seat.showSeatId)) && seat.basePrice != null && Number(seat.basePrice) > 0;
  }

  isSeatPriced(seat: ScreeningSeatDto): boolean {
    return seat.basePrice != null && Number(seat.basePrice) > 0;
  }

  toggleSeat(seat: ScreeningSeatDto): void {
    if (!this.canSelect(seat) || this.submittingSale || this.seatBusy || !this.selectedScreeningId) return;
    const selected = this.selectedSeats.has(seat.showSeatId);
    if (!selected && this.selectedSeats.size >= 8) { this.errorMessage = 'Mỗi đơn tại quầy tối đa 8 ghế.'; return; }
    this.seatBusy = true;
    this.seatVersion++;
    const screeningId = this.selectedScreeningId;
    const request: Observable<string | { salesOrderId: number; holdToken: string; expiresAt: string }> = selected && this.holdOrderId && this.holdToken
      ? this.adminOps.releaseCounterSeats(screeningId, this.holdOrderId, this.holdToken, [seat.showSeatId])
      : this.adminOps.holdCounterSeat(screeningId, this.holdOrderId, this.holdToken, [seat.showSeatId]);
    request.subscribe({ next: (result) => {
      if (selected) {
        this.selectedSeats.delete(seat.showSeatId); this.holdExpiries.delete(seat.showSeatId); seat.status = 'AVAILABLE';
        if (!this.selectedSeats.size) { this.holdOrderId = null; this.holdToken = null; }
      } else if (typeof result !== 'string') {
        this.holdOrderId = result.salesOrderId; this.holdToken = result.holdToken;
        this.selectedSeats.add(seat.showSeatId); this.holdExpiries.set(seat.showSeatId, Date.parse(result.expiresAt)); seat.status = 'HELD';
      }
      this.seatBusy = false; this.errorMessage = ''; this.cdr.markForCheck();
    }, error: (err) => {
      this.seatBusy = false; this.errorMessage = err?.error?.error?.message || 'Không thể cập nhật giữ ghế. Vui lòng thử lại.';
      this.refreshSeatStatuses(); this.cdr.markForCheck();
    } });
  }

  checkout(): void {
    if (this.paymentMethod === 'QR' && this.pendingQrSale) {
      this.checkCounterPayment();
      return;
    }
    if (!this.selectedCinemaId || !this.selectedScreeningId || !this.selectedSeats.size) {
      this.errorMessage = 'Chọn suất chiếu và ít nhất một ghế trống trước khi thu tiền.';
      return;
    }
    if (this.paymentMethod === 'CASH' && Number(this.cashReceived) < this.totalPrice) {
      this.errorMessage = 'Tiền khách đưa chưa đủ tổng thanh toán.';
      return;
    }
    this.submittingSale = true;
    this.errorMessage = '';
    this.adminOps.createCounterSale({
      screeningId: this.selectedScreeningId,
      showSeatIds: [...this.selectedSeats],
      fnbItems: this.selectedFnbItems.map(({ product, quantity }) => ({ productId: product.productId, quantity })),
      paymentMethod: this.paymentMethod,
      idempotencyKey: this.idempotencyKey,
      memberPhone: this.memberPhone.trim() || undefined,
      salesOrderId: this.holdOrderId ?? undefined,
      holdToken: this.holdToken ?? undefined,
    }).subscribe({
      next: (sale) => {
        this.submittingSale = false;
        if (this.paymentMethod === 'QR' && sale.order.status !== 'ISSUED' && sale.order.status !== 'PAID') {
          this.pendingQrSale = sale;
          this.counterPaymentMessage = 'Đang chờ ngân hàng xác nhận khoản chuyển. Vé chỉ được phát hành sau khi nhận được tiền.';
          this.startCounterPaymentPolling(sale.order.orderCode);
        } else {
          this.finishCounterSale(sale);
        }
        this.cdr.markForCheck();
      },
      error: (err) => {
        this.submittingSale = false;
        this.errorMessage = err?.error?.error?.message || 'Không hoàn tất được giao dịch. Kiểm tra trạng thái ghế hoặc tra cứu đơn trước khi thử lại.';
        this.cdr.markForCheck();
      },
    });
  }

  private finishCounterSale(sale: CounterSaleResponse): void {
    this.stopCounterPaymentPolling();
    this.pendingQrSale = null;
    this.checkingCounterPayment = false;
    this.counterPaymentMessage = '';
    this.completedSale = sale;
    this.selectedSeats.clear();
    this.selectedFnb.clear();
    this.cashReceived = 0;
    this.cashReceivedText = '';
    this.memberPhone = '';
    this.holdExpiries.clear();
    this.holdOrderId = null;
    this.holdToken = null;
    this.idempotencyKey = this.newIdempotencyKey();
    if (this.selectedScreeningId) this.loadSeats(this.selectedScreeningId);
    if (this.selectedCinemaId) this.loadFnbCatalog(this.selectedCinemaId);
  }

  private startCounterPaymentPolling(orderCode: string): void {
    this.stopCounterPaymentPolling();
    this.counterPaymentPollTimer = setInterval(() => {
      if (this.pendingQrSale?.order.orderCode !== orderCode || this.checkingCounterPayment) return;
      this.fetchCounterPaymentStatus(false);
    }, 2500);
  }

  private stopCounterPaymentPolling(): void {
    if (this.counterPaymentPollTimer) clearInterval(this.counterPaymentPollTimer);
    this.counterPaymentPollTimer = null;
  }

  checkCounterPayment(): void {
    if (!this.pendingQrSale || this.checkingCounterPayment) return;
    this.fetchCounterPaymentStatus(true);
  }

  private fetchCounterPaymentStatus(showPendingMessage: boolean): void {
    const pending = this.pendingQrSale;
    if (!pending) return;
    this.checkingCounterPayment = true;
    this.adminOps.getCounterSaleStatus(pending.order.orderCode).subscribe({
      next: (order) => {
        if (this.pendingQrSale?.order.orderCode !== pending.order.orderCode) return;
        if (order.status === 'ISSUED' || order.status === 'PAID') {
          this.finishCounterSale({ ...pending, order });
        } else if (order.status === 'EXPIRED' || order.status === 'CANCELLED') {
          this.stopCounterPaymentPolling();
          this.pendingQrSale = null;
          this.selectedSeats.clear();
          this.holdExpiries.clear();
          this.holdOrderId = null;
          this.holdToken = null;
          this.counterPaymentMessage = '';
          this.errorMessage = 'Đơn thanh toán đã hết hạn hoặc bị hủy. Vui lòng chọn ghế và tạo đơn mới.';
          if (this.selectedScreeningId) this.loadSeats(this.selectedScreeningId);
        } else if (showPendingMessage) {
          this.counterPaymentMessage = `Ngân hàng chưa xác nhận đã nhận tiền cho đơn ${pending.order.orderCode}. Sau khi chuyển khoản, hệ thống sẽ tự cập nhật và phát hành vé.`;
        }
        this.checkingCounterPayment = false;
        this.cdr.markForCheck();
      },
      error: (err) => {
        this.checkingCounterPayment = false;
        if (showPendingMessage) this.counterPaymentMessage = err?.error?.error?.message || 'Chưa kiểm tra được thanh toán. Vui lòng thử lại.';
        this.cdr.markForCheck();
      },
    });
  }

  setActiveTab(tabIndex: number): void {
    this.activeTab = tabIndex;
    if (tabIndex !== 1) {
      this.stopCamera();
    }
  }

  toggleCamera(): void {
    if (this.cameraActive) {
      this.stopCamera();
    } else {
      void this.startCamera();
    }
  }

  async startCamera(): Promise<void> {
    this.cameraError = '';
    this.cameraStatus = 'Đang kết nối camera…';
    if (!navigator.mediaDevices?.getUserMedia) {
      this.cameraError = 'Trình duyệt không hỗ trợ truy cập camera. Hãy dùng tính năng tải ảnh QR hoặc nhập mã.';
      this.cameraStatus = '';
      this.cdr.markForCheck();
      return;
    }
    try {
      this.mediaStream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: 'environment', width: { ideal: 640 }, height: { ideal: 480 } },
        audio: false,
      });
      this.cameraActive = true;
      this.cameraStatus = 'Đưa mã QR vé vào khung hình để quét tự động…';
      this.cdr.markForCheck();

      setTimeout(() => {
        const video = this.qrVideoRef?.nativeElement;
        if (!video || !this.mediaStream) return;
        video.srcObject = this.mediaStream;
        void video.play().catch(() => {});
        this.startQrFrameLoop(video);
      }, 50);
    } catch {
      this.cameraError = 'Không mở được camera. Kiểm tra quyền truy cập camera của trình duyệt.';
      this.cameraStatus = '';
      this.cameraActive = false;
      this.cdr.markForCheck();
    }
  }

  stopCamera(): void {
    if (this.qrPollTimer) {
      clearInterval(this.qrPollTimer);
      this.qrPollTimer = null;
    }
    if (this.mediaStream) {
      this.mediaStream.getTracks().forEach((track) => track.stop());
      this.mediaStream = null;
    }
    this.cameraActive = false;
    this.cameraStatus = '';
  }

  private startQrFrameLoop(video: HTMLVideoElement): void {
    if (this.qrPollTimer) clearInterval(this.qrPollTimer);
    const canvas = document.createElement('canvas');
    const ctx = canvas.getContext('2d', { willReadFrequently: true });
    this.qrPollTimer = setInterval(() => {
      if (!this.cameraActive || video.readyState < 2 || !ctx || this.isChecking) return;
      const w = video.videoWidth;
      const h = video.videoHeight;
      if (!w || !h) return;
      canvas.width = w;
      canvas.height = h;
      ctx.drawImage(video, 0, 0, w, h);
      const imageData = ctx.getImageData(0, 0, w, h);
      const decoded = jsQR(imageData.data, w, h, { inversionAttempts: 'dontInvert' });
      if (decoded?.data) {
        const now = Date.now();
        if (decoded.data === this.lastDecodedQr && now - this.lastDecodedAt < 3000) return;
        this.lastDecodedQr = decoded.data;
        this.lastDecodedAt = now;
        this.ticketCodeInput = decoded.data.trim();
        this.cameraStatus = `Đã nhận diện mã QR: ${this.ticketCodeInput.slice(0, 32)}…`;
        this.checkTicket();
        this.cdr.markForCheck();
      }
    }, 250);
  }

  onQrImageSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) return;

    this.cameraError = '';
    const img = new Image();
    const url = URL.createObjectURL(file);
    img.onload = () => {
      try {
        const canvas = document.createElement('canvas');
        canvas.width = img.width;
        canvas.height = img.height;
        const ctx = canvas.getContext('2d', { willReadFrequently: true });
        if (!ctx) {
          this.cameraError = 'Không đọc được ảnh QR.';
          this.cdr.markForCheck();
          return;
        }
        ctx.drawImage(img, 0, 0);
        const imageData = ctx.getImageData(0, 0, img.width, img.height);
        const decoded = jsQR(imageData.data, img.width, img.height, { inversionAttempts: 'attemptBoth' });
        if (!decoded?.data) {
          this.cameraError = 'Không tìm thấy mã QR hợp lệ trong ảnh đã chọn.';
          this.cdr.markForCheck();
          return;
        }
        this.ticketCodeInput = decoded.data.trim();
        this.validateTicket();
      } finally {
        URL.revokeObjectURL(url);
      }
    };
    img.onerror = () => {
      URL.revokeObjectURL(url);
      this.cameraError = 'File ảnh không hợp lệ.';
      this.cdr.markForCheck();
    };
    img.src = url;
  }

  validateTicket(): void {
    if (!this.selectedCinemaId || !this.ticketCodeInput.trim()) return;
    this.isChecking = true;
    this.lastScanMode = 'VALIDATE';
    this.scanResult = null;
    this.adminOps.validateTicket(this.ticketCodeInput.trim(), this.selectedCinemaId).subscribe({
      next: (result) => {
        this.scanResult = result;
        this.isChecking = false;
        this.pushScanHistory('VALIDATE', result);
        this.cdr.markForCheck();
      },
      error: (err) => {
        this.isChecking = false;
        this.scanResult = { result: 'ERROR', reason: err?.error?.error?.message || 'Không kết nối được dịch vụ kiểm vé.', ticket: null };
        this.pushScanHistory('VALIDATE', this.scanResult);
        this.cdr.markForCheck();
      },
    });
  }

  checkTicket(): void {
    if (!this.selectedCinemaId || !this.ticketCodeInput.trim()) return;
    this.isChecking = true;
    this.lastScanMode = 'SCAN';
    this.scanResult = null;
    this.adminOps.scanTicket(this.ticketCodeInput.trim(), this.selectedCinemaId).subscribe({
      next: (result) => {
        this.scanResult = result;
        this.isChecking = false;
        this.pushScanHistory('SCAN', result);
        if (result.result === 'ACCEPTED') {
          this.ticketCodeInput = '';
        }
        this.cdr.markForCheck();
      },
      error: (err) => {
        this.isChecking = false;
        this.scanResult = { result: 'ERROR', reason: err?.error?.error?.message || 'Không kết nối được dịch vụ soát vé.', ticket: null };
        this.pushScanHistory('SCAN', this.scanResult);
        this.cdr.markForCheck();
      },
    });
  }

  private pushScanHistory(mode: 'VALIDATE' | 'SCAN', result: TicketScanResult): void {
    const now = new Date();
    const at = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}:${String(now.getSeconds()).padStart(2, '0')}`;
    this.recentScans = [
      {
        at,
        mode,
        result: result.result,
        ticketNumber: result.ticket?.ticketNumber,
        filmTitle: result.ticket?.filmTitle,
        seatLabel: result.ticket?.seatLabel,
        message: this.scanMessageFor(result),
      },
      ...this.recentScans,
    ].slice(0, 12);
  }

  lookupTickets(): void {
    if (!this.selectedCinemaId || !this.lookupTerm.trim()) {
      this.lookupError = 'Nhập mã vé hoặc mã đơn để tra cứu.';
      return;
    }
    const term = this.lookupTerm.trim();
    const isOrderNumber = /^TF\d{8}/i.test(term);
    this.lookupLoading = true;
    this.lookupDone = false;
    this.lookupError = '';
    this.adminOps.searchTickets({
      cinemaId: this.selectedCinemaId,
      ticketNumber: isOrderNumber ? undefined : term,
      orderNumber: isOrderNumber ? term : undefined,
    }).subscribe({
      next: (tickets) => {
        this.foundTickets = tickets;
        this.lookupLoading = false;
        this.lookupDone = true;
        this.cdr.markForCheck();
      },
      error: (err) => {
        this.lookupLoading = false;
        this.lookupError = err?.error?.error?.message || 'Không tra cứu được vé.';
        this.cdr.markForCheck();
      },
    });
  }

  scanAccepted(): boolean { return this.scanResult?.result === 'ACCEPTED'; }

  paymentMethodLabel(method: CounterPayMethod | 'CARD'): string {
    return method === 'CASH' ? 'Tiền mặt' : method === 'QR' ? 'QR chuyển khoản' : 'Thẻ';
  }

  setPaymentMethod(method: CounterPayMethod): void {
    if (this.pendingQrSale) return;
    this.paymentMethod = method;
    this.errorMessage = '';
  }

  onCounterQrError(event: Event): void {
    const image = event.target as HTMLImageElement;
    if (!image.src.includes('api.qrserver.com') && this.pendingQrSale?.order.total) {
      const fallbackData = `2|99|0567846199999|DANG LAM HUNG||0|0|${Math.round(this.pendingQrSale.order.total)}|${this.counterPaymentReference}|transfer_p2p`;
      image.src = `https://api.qrserver.com/v1/create-qr-code/?size=280x280&data=${encodeURIComponent(fallbackData)}`;
    }
  }

  qrCodeUrl(qrData: string): string {
    return `https://api.qrserver.com/v1/create-qr-code/?size=250x250&data=${encodeURIComponent(qrData)}`;
  }

  get completedSeatLabels(): string {
    return (this.completedSale?.order.tickets || []).map((t) => t.seatLabel).join(', ');
  }

  get completedFnbSummary(): string {
    return (this.completedSale?.order.lines || [])
      .filter((line) => !line.screeningType)
      .map((line) => `${line.item} (x${line.quantity})`)
      .join(', ');
  }

  get completedFormatLabel(): string {
    return this.completedSale?.order.lines.find((line) => Boolean(line.screeningType))?.screeningType || '2D';
  }

  private readonly clearAdminTicketPrint = (): void => {
    document.body.classList.remove('admin-ticket-print');
  };

  printTickets(): void {
    const orderCode = this.completedSale?.order.orderCode;
    if (!orderCode) return;
    this.adminOps.downloadTicketPdf(orderCode).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `ve-${orderCode}.pdf`;
        link.click();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
      },
      error: () => {
        document.body.classList.add('admin-ticket-print');
        globalThis.addEventListener('afterprint', this.clearAdminTicketPrint, { once: true });
        globalThis.requestAnimationFrame(() => globalThis.print());
      },
    });
  }

  onScanCinemaChange(value: number): void { this.selectedCinemaId = Number(value) || null; this.scanResult = null; }

  scanMessage(): string {
    return this.scanResult ? this.scanMessageFor(this.scanResult) : '';
  }

  private scanMessageFor(scan: TicketScanResult): string {
    if (scan.result === 'INVALID' && scan.reason === 'NOT_YET_VALID') {
      return 'Vé chưa đến ngày chiếu.';
    }
    if (scan.result === 'INVALID' && scan.reason === 'ORDER_NOT_ISSUED') {
      return 'Đơn hàng chưa hoàn tất thanh toán.';
    }
    const messages: Record<string, string> = {
      ACCEPTED: this.lastScanMode === 'VALIDATE' ? 'Vé hợp lệ, sẵn sàng vào rạp.' : 'Vé hợp lệ, đã ghi nhận lượt vào.',
      ALREADY_USED: 'Vé đã được quét trước đó.',
      WRONG_CINEMA: 'Vé thuộc rạp khác.',
      CANCELLED: 'Vé đã bị hủy hoặc hoàn tiền.',
      EXPIRED: 'Vé đã hết hạn.',
      INVALID: 'Mã QR không hợp lệ hoặc vé chưa phát hành.',
      ERROR: scan.reason || 'Không thể kiểm tra vé.',
    };
    return messages[scan.result || ''] || scan.reason || 'Không xác định được trạng thái vé.';
  }

  finishOrder(): void { this.completedSale = null; this.selectedSeats.clear(); }

  newIdempotencyKey(): string {
    return globalThis.crypto?.randomUUID?.() || `POS-${Date.now()}-${Math.random().toString(36).slice(2, 12)}`;
  }
}
