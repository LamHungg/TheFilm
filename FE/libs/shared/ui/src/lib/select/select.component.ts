import { CommonModule } from '@angular/common';
import {
  ChangeDetectorRef,
  Component,
  ElementRef,
  forwardRef,
  HostListener,
  Input,
  inject,
} from '@angular/core';
import { ControlValueAccessor, NG_VALUE_ACCESSOR } from '@angular/forms';

export interface SelectOption<T = unknown> {
  value: T;
  label: string;
}

/** Shared accessible dropdown component replacing native <select> across customer screens. */
@Component({
  selector: 'thefilm-select',
  standalone: true,
  imports: [CommonModule],
  providers: [
    {
      provide: NG_VALUE_ACCESSOR,
      useExisting: forwardRef(() => SelectComponent),
      multi: true,
    },
  ],
  template: `
    <div
      class="thefilm-select"
      [class.variant-chip]="variant === 'chip'"
      [class.open]="isOpen"
      [class.has-value]="variant === 'chip' && hasActiveValue"
      [class.is-disabled]="disabled"
    >
      <button
        type="button"
        class="select-trigger"
        [id]="inputId || null"
        [disabled]="disabled"
        [attr.aria-label]="ariaLabel || placeholder"
        aria-haspopup="listbox"
        [attr.aria-expanded]="isOpen"
        (click)="toggle()"
      >
        <span class="select-value">{{ displayLabel }}</span>
        <span class="select-chevron" aria-hidden="true">
          <svg
            xmlns="http://www.w3.org/2000/svg"
            width="15"
            height="15"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="2.2"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <path d="m6 9 6 6 6-6" />
          </svg>
        </span>
      </button>

      <ul
        class="select-menu"
        role="listbox"
        [attr.aria-label]="ariaLabel || placeholder"
        *ngIf="isOpen"
      >
        <li
          *ngFor="let opt of options"
          role="option"
          [attr.aria-selected]="isSelected(opt)"
        >
          <button
            type="button"
            class="select-option"
            [class.active]="isSelected(opt)"
            (click)="choose(opt)"
          >
            <span>{{ opt.label }}</span>
            <span class="check" *ngIf="isSelected(opt)" aria-hidden="true">✓</span>
          </button>
        </li>
      </ul>
    </div>
  `,
  styles: [
    `
      :host {
        display: block;
        position: relative;
      }

      .thefilm-select {
        position: relative;
        width: 100%;
      }

      .select-trigger {
        width: 100%;
        height: 42px;
        padding: 0 12px 0 14px;
        display: inline-flex;
        align-items: center;
        justify-content: space-between;
        gap: 10px;
        border: 1px solid var(--border-light, #dadfe8);
        border-radius: 8px;
        background-color: var(--bg-subtle, #f3f3f3);
        color: var(--text-dark, #333333);
        font-family: var(--font-family, 'Roboto', 'Inter', sans-serif);
        font-size: 13.5px;
        font-weight: 500;
        text-align: left;
        cursor: pointer;
        outline: none;
        transition: border-color 0.15s ease, background-color 0.15s ease, box-shadow 0.15s ease;
      }

      .select-trigger:hover:not(:disabled) {
        border-color: #cbd5e1;
      }

      .select-trigger:focus-visible,
      .thefilm-select.open .select-trigger {
        border-color: var(--border-focus, #118eea);
        background-color: #ffffff;
        box-shadow: 0 0 0 3px rgba(17, 142, 234, 0.14);
      }

      .select-trigger:disabled {
        opacity: 0.6;
        cursor: not-allowed;
      }

      .select-value {
        flex: 1;
        min-width: 0;
        overflow: hidden;
        text-overflow: ellipsis;
        white-space: nowrap;
        line-height: 1.25;
      }

      .select-chevron {
        display: inline-flex;
        align-items: center;
        justify-content: center;
        color: var(--text-muted, #5a637a);
        flex-shrink: 0;
      }

      .select-chevron svg {
        display: block;
        transition: transform 0.2s cubic-bezier(0.4, 0, 0.2, 1);
      }

      .thefilm-select.open .select-chevron {
        color: var(--primary, #1a2c50);
      }

      .thefilm-select.open .select-chevron svg {
        transform: rotate(180deg);
      }

      /* Chip variant (Filter pill comboboxes in /movies) */
      .thefilm-select.variant-chip {
        width: auto;
      }

      .thefilm-select.variant-chip .select-trigger {
        width: auto;
        height: 36px;
        padding: 0 12px 0 14px;
        gap: 8px;
        border-radius: 999px;
        border: 1px solid #bfdbfe;
        background-color: var(--primary-light, #ebf5ff);
        color: var(--primary, #1a2c50);
        font-size: 12px;
        font-weight: 700;
        letter-spacing: 0.04em;
      }

      .thefilm-select.variant-chip .select-chevron {
        color: var(--primary, #1a2c50);
      }

      .thefilm-select.variant-chip .select-trigger:hover:not(:disabled) {
        background-color: #dbeafe;
        border-color: #93c5fd;
      }

      .thefilm-select.variant-chip.has-value .select-trigger {
        background-color: var(--primary, #1a2c50);
        border-color: var(--primary, #1a2c50);
        color: #ffffff;
      }

      .thefilm-select.variant-chip.has-value .select-chevron {
        color: #ffffff;
      }

      .select-menu {
        position: absolute;
        top: calc(100% + 6px);
        left: 0;
        z-index: 60;
        min-width: max(100%, 200px);
        max-height: 260px;
        overflow-y: auto;
        margin: 0;
        padding: 6px;
        list-style: none;
        border: 1px solid var(--border-light, #dadfe8);
        border-radius: 10px;
        background: #ffffff;
        box-shadow: 0 12px 28px rgba(15, 23, 42, 0.14);
      }

      .select-option {
        width: 100%;
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 10px;
        padding: 9px 12px;
        border: 0;
        border-radius: 6px;
        background: transparent;
        color: var(--text-dark, #333333);
        font-family: var(--font-family, 'Roboto', 'Inter', sans-serif);
        font-size: 13.5px;
        font-weight: 400;
        text-align: left;
        cursor: pointer;
        transition: background-color 0.12s ease, color 0.12s ease;
      }

      .select-option:hover {
        background: #f1f5f9;
      }

      .select-option.active {
        background: var(--primary-light, #ebf5ff);
        color: var(--primary, #1a2c50);
        font-weight: 600;
      }

      .select-option .check {
        color: var(--primary, #1a2c50);
        font-size: 13px;
        font-weight: 700;
        flex-shrink: 0;
      }
    `,
  ],
})
export class SelectComponent implements ControlValueAccessor {
  private readonly elementRef = inject(ElementRef<HTMLElement>);
  private readonly cdr = inject(ChangeDetectorRef);

  @Input() options: SelectOption[] = [];
  @Input() placeholder = 'Chọn...';
  @Input() variant: 'default' | 'chip' = 'default';
  @Input() ariaLabel = '';
  @Input() inputId = '';
  @Input() disabled = false;

  value: unknown = '';
  isOpen = false;

  private onChange: (val: unknown) => void = () => undefined;
  private onTouched: () => void = () => undefined;

  get hasActiveValue(): boolean {
    return this.value !== '' && this.value !== null && this.value !== undefined;
  }

  get displayLabel(): string {
    const matched = this.options.find((opt) => opt.value === this.value);
    return matched ? matched.label : this.placeholder;
  }

  isSelected(opt: SelectOption): boolean {
    return opt.value === this.value;
  }

  toggle(): void {
    if (this.disabled) return;
    this.isOpen = !this.isOpen;
    if (!this.isOpen) this.onTouched();
  }

  choose(opt: SelectOption): void {
    this.value = opt.value;
    this.isOpen = false;
    this.onChange(this.value);
    this.onTouched();
  }

  @HostListener('document:click', ['$event'])
  onDocumentClick(event: Event): void {
    if (this.isOpen && !this.elementRef.nativeElement.contains(event.target as Node)) {
      this.isOpen = false;
      this.onTouched();
    }
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.isOpen) {
      this.isOpen = false;
      this.onTouched();
    }
  }

  writeValue(val: unknown): void {
    this.value = val;
    this.cdr.markForCheck();
  }

  registerOnChange(fn: (val: unknown) => void): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }

  setDisabledState(isDisabled: boolean): void {
    this.disabled = isDisabled;
    this.cdr.markForCheck();
  }
}
