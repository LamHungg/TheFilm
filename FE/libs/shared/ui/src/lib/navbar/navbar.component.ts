import { Component, HostListener, PLATFORM_ID, inject } from '@angular/core';
import { CommonModule, isPlatformBrowser } from '@angular/common';
import { RouterModule, Router } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { AuthService } from '@the-film/customer/data-access';

@Component({
  selector: 'thefilm-navbar',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule],
  templateUrl: './navbar.component.html',
  styleUrl: './navbar.component.scss',
})
export class NavbarComponent {
  private readonly platformId = inject(PLATFORM_ID);
  private readonly isBrowser = isPlatformBrowser(this.platformId);

  isMobileMenuOpen = false;
  searchQuery = '';
  loginErrorMessage = '';
  isScrolled = false;
  scrollDirection: 'up' | 'down' = 'up';
  private lastScrollY = 0;
  private authNavigationPending = false;

  constructor(
    private router: Router,
    readonly authService: AuthService,
  ) {}

  @HostListener('window:scroll')
  onWindowScroll(): void {
    if (!this.isBrowser) return;
    const y = Math.max(0, window.scrollY || window.pageYOffset || 0);
    this.isScrolled = y > 18;
    if (Math.abs(y - this.lastScrollY) > 4) {
      this.scrollDirection = y > this.lastScrollY ? 'down' : 'up';
      this.lastScrollY = y;
    }
  }

  login(): void {
    this.closeMobileMenu();
    this.loginErrorMessage = '';
    if (this.router.url.split(/[?#]/, 1)[0] === '/auth') return;
    if (this.authNavigationPending) return;

    this.authNavigationPending = true;
    void this.router.navigate(['/auth'])
      .then((navigated) => {
        if (!navigated && this.router.url.split(/[?#]/, 1)[0] !== '/auth') {
          this.loginErrorMessage = 'Không thể mở trang đăng nhập. Vui lòng thử lại.';
        }
      })
      .catch(() => {
        this.loginErrorMessage = 'Không thể mở trang đăng nhập. Vui lòng thử lại.';
      })
      .finally(() => {
        this.authNavigationPending = false;
      });
  }

  logout(): void {
    this.closeMobileMenu();
    this.authService.logout();
  }

  toggleMobileMenu(): void {
    this.isMobileMenuOpen = !this.isMobileMenuOpen;
  }

  closeMobileMenu(): void {
    this.isMobileMenuOpen = false;
  }

  onSearch(): void {
    if (this.searchQuery.trim()) {
      this.router.navigate(['/movies'], { queryParams: { q: this.searchQuery.trim() } });
    }
  }
}
