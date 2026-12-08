import { CommonModule } from '@angular/common';
import { Component, forwardRef, Input, OnChanges } from '@angular/core';
import {
  AbstractControl,
  ControlValueAccessor,
  FormsModule,
  NG_VALIDATORS,
  NG_VALUE_ACCESSOR,
  ValidationErrors,
  Validator,
} from '@angular/forms';

@Component({
  selector: 'thefilm-date-time-picker',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './date-time-picker.component.html',
  styleUrl: './date-time-picker.component.scss',
  providers: [
    {
      provide: NG_VALUE_ACCESSOR,
      useExisting: forwardRef(() => DateTimePickerComponent),
      multi: true,
    },
    {
      provide: NG_VALIDATORS,
      useExisting: forwardRef(() => DateTimePickerComponent),
      multi: true,
    },
  ],
})
export class DateTimePickerComponent implements ControlValueAccessor, Validator, OnChanges {
  @Input() mode: 'date-time' | 'time' = 'date-time';
  @Input() compact = false;
  @Input() minTime: string | null = null;
  @Input() dateAriaLabel = 'Ngày';

  dateValue = '';
  timeValue = '';
  disabled = false;

  private onChange: (value: string) => void = () => undefined;
  private onTouched: () => void = () => undefined;
  private onValidatorChange: () => void = () => undefined;

  ngOnChanges(): void {
    this.onValidatorChange();
  }

  writeValue(value: string | null | undefined): void {
    const normalized = value || '';
    const [date = '', time = ''] = this.mode === 'time'
      ? ['', normalized]
      : normalized.split('T');
    this.dateValue = date;

    this.timeValue = /^([01]\d|2[0-3]):[0-5]\d$/.test(time) ? time : '';
  }

  registerOnChange(fn: (value: string) => void): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }

  setDisabledState(disabled: boolean): void {
    this.disabled = disabled;
  }

  validate(control: AbstractControl): ValidationErrors | null {
    const value = typeof control.value === 'string' ? control.value : '';
    if (this.mode === 'time' && this.minTime && value && value < this.minTime) {
      return { minTime: { min: this.minTime, actual: value } };
    }
    return null;
  }

  registerOnValidatorChange(fn: () => void): void {
    this.onValidatorChange = fn;
  }

  updateDate(value: string): void {
    this.dateValue = value;
    this.emitValue();
  }

  updateTime(value: string): void {
    this.timeValue = value;
    this.emitValue();
  }

  markTouched(): void {
    this.onTouched();
  }

  private emitValue(): void {
    const value = this.mode === 'time' ? this.timeValue : (this.dateValue && this.timeValue ? `${this.dateValue}T${this.timeValue}` : '');
    this.onChange(value);
    this.onValidatorChange();
  }
}
