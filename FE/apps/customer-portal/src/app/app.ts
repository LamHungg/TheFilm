import { isPlatformBrowser } from '@angular/common';
import {
  AfterViewInit,
  Component,
  DestroyRef,
  ElementRef,
  HostListener,
  NgZone,
  PLATFORM_ID,
  ViewChild,
  inject,
  signal,
} from '@angular/core';
import { NavigationEnd, Router, RouterModule } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { filter, map } from 'rxjs/operators';
import { NavbarComponent, FooterComponent } from '@the-film/shared/ui';

const REVEAL_SELECTOR = [
  '.thefilm-movie-card',
  '.spotlight-card',
  '.step-card',
  '.promo-card-light',
  '.promo-card-dark',
  '.find-cinema-bar',
  '.support-cta-box',
  '.cinema-item-card',
  '.cinema-schedule-block',
  '.reviews-header-card',
  '.comment-composer-card',
  '.comment-item',
  '.tier-progress-card',
  '.tier-spec-card',
  '.voucher-row-card',
  '.ticket-card',
  '.faq-item',
  '.channel-card',
  '.chatbot-card',
  '.surface-card',
  '.profile-hero-header',
  '.thefilm-quick-booking',
  '.features-block',
].join(', ');

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RouterModule, NavbarComponent, FooterComponent],
  templateUrl: './app.html',
  styleUrl: './app.scss',
})
export class App implements AfterViewInit {
  title = 'customer-portal';
  private readonly router = inject(Router);
  private readonly platformId = inject(PLATFORM_ID);
  private readonly ngZone = inject(NgZone);
  private readonly destroyRef = inject(DestroyRef);
  private readonly isBrowser = isPlatformBrowser(this.platformId);

  @ViewChild('mainContent') private mainContentRef?: ElementRef<HTMLElement>;

  readonly isRouteAnimating = signal(false);
  readonly scrollProgress = signal(0);
  readonly showBackToTop = signal(false);
  readonly scrollDirection = signal<'up' | 'down'>('down');

  private lastScrollY = 0;
  private routeAnimTimer: ReturnType<typeof setTimeout> | null = null;
  private intersectionObserver: IntersectionObserver | null = null;
  private mutationObserver: MutationObserver | null = null;
  private observedElements = new WeakSet<Element>();
  private scanRafId: number | null = null;

  isAdminRoute = toSignal(
    this.router.events.pipe(
      filter((e): e is NavigationEnd => e instanceof NavigationEnd),
      map((e) => e.urlAfterRedirects.startsWith('/admin'))
    ),
    {
      initialValue:
        typeof window !== 'undefined'
          ? window.location.pathname.startsWith('/admin')
          : false,
    }
  );

  constructor() {
    this.destroyRef.onDestroy(() => {
      if (this.routeAnimTimer) clearTimeout(this.routeAnimTimer);
      if (this.scanRafId !== null && this.isBrowser) {
        cancelAnimationFrame(this.scanRafId);
      }
      this.intersectionObserver?.disconnect();
      this.mutationObserver?.disconnect();
    });
  }

  ngAfterViewInit(): void {
    if (!this.isBrowser) return;

    this.lastScrollY = window.scrollY || 0;
    this.updateScrollMetrics();
    this.initScrollReveal();

    const navSub = this.router.events
      .pipe(filter((e): e is NavigationEnd => e instanceof NavigationEnd))
      .subscribe(() => {
        this.triggerRouteEnter();
        this.scheduleRevealScan();
      });

    this.destroyRef.onDestroy(() => navSub.unsubscribe());
  }

  onRouteActivate(): void {
    if (!this.isBrowser) return;
    this.triggerRouteEnter();
    this.scheduleRevealScan();
  }

  onRouteAnimationEnd(): void {
    this.isRouteAnimating.set(false);
    if (this.routeAnimTimer) {
      clearTimeout(this.routeAnimTimer);
      this.routeAnimTimer = null;
    }
  }

  @HostListener('window:scroll')
  onWindowScroll(): void {
    if (!this.isBrowser) return;
    this.updateScrollMetrics();
  }

  scrollToTop(): void {
    if (!this.isBrowser) return;
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  private triggerRouteEnter(): void {
    this.isRouteAnimating.set(false);
    if (this.routeAnimTimer) clearTimeout(this.routeAnimTimer);
    requestAnimationFrame(() => {
      this.isRouteAnimating.set(true);
      this.routeAnimTimer = setTimeout(() => {
        this.isRouteAnimating.set(false);
        this.routeAnimTimer = null;
      }, 380);
    });
  }

  private updateScrollMetrics(): void {
    const y = Math.max(0, window.scrollY || window.pageYOffset || 0);
    const maxScroll = Math.max(
      0,
      document.documentElement.scrollHeight - window.innerHeight
    );
    const progress = maxScroll > 0 ? Math.min(1, y / maxScroll) : 0;

    if (Math.abs(y - this.lastScrollY) > 4) {
      this.scrollDirection.set(y > this.lastScrollY ? 'down' : 'up');
      this.lastScrollY = y;
    }

    this.scrollProgress.set(progress);
    this.showBackToTop.set(y > 280);
  }

  private initScrollReveal(): void {
    if (typeof IntersectionObserver === 'undefined') return;
    const container = this.mainContentRef?.nativeElement;
    if (!container) return;

    this.ngZone.runOutsideAngular(() => {
      this.intersectionObserver = new IntersectionObserver(
        (entries) => {
          for (const entry of entries) {
            const el = entry.target as HTMLElement;
            if (entry.isIntersecting) {
              el.classList.remove('tf-reveal-from-bottom', 'tf-reveal-from-top');
              el.classList.add('tf-reveal-visible');
            } else {
              el.classList.remove('tf-reveal-visible');
              el.style.transitionDelay = '0ms';
              if (entry.boundingClientRect.bottom < 0) {
                el.classList.remove('tf-reveal-from-bottom');
                el.classList.add('tf-reveal-from-top');
              } else if (entry.boundingClientRect.top > window.innerHeight) {
                el.classList.remove('tf-reveal-from-top');
                el.classList.add('tf-reveal-from-bottom');
              }
            }
          }
        },
        {
          threshold: 0.02,
          rootMargin: '0px 0px -20px 0px',
        }
      );

      this.mutationObserver = new MutationObserver(() => {
        this.scheduleRevealScan();
      });
      this.mutationObserver.observe(container, { childList: true, subtree: true });

      this.scanRevealElements();
    });
  }

  private scheduleRevealScan(): void {
    if (!this.isBrowser) return;
    if (this.scanRafId !== null) cancelAnimationFrame(this.scanRafId);
    this.scanRafId = requestAnimationFrame(() => {
      this.scanRafId = null;
      this.scanRevealElements();
    });
  }

  private scanRevealElements(): void {
    const container = this.mainContentRef?.nativeElement;
    if (!container || !this.intersectionObserver) return;

    const candidates = container.querySelectorAll(REVEAL_SELECTOR);
    let newlyObservedIndex = 0;

    candidates.forEach((node) => {
      if (this.observedElements.has(node)) return;
      this.observedElements.add(node);

      const el = node as HTMLElement;
      el.classList.add('tf-reveal');

      const rect = el.getBoundingClientRect();
      const isInViewport = rect.top < window.innerHeight * 0.98 && rect.bottom > 0;
      const isAboveViewport = rect.bottom <= 0;

      if (isInViewport) {
        el.classList.add('tf-reveal-visible');
      } else if (isAboveViewport) {
        el.classList.add('tf-reveal-from-top');
      } else {
        const delayMs = Math.min(180, (newlyObservedIndex % 4) * 50);
        el.style.transitionDelay = `${delayMs}ms`;
        el.classList.add('tf-reveal-from-bottom');
        newlyObservedIndex++;
      }

      this.intersectionObserver!.observe(el);
    });
  }
}
