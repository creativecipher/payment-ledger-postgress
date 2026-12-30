import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

/** Account numbers are whole numbers in the backend (Long). */
export const accountNumber: ValidatorFn = ({ value }): ValidationErrors | null => {
  const text = String(value ?? '').trim();
  if (!text) return null;
  return /^\d+$/.test(text) && Number(text) > 0 && Number.isSafeInteger(Number(text))
    ? null
    : { accountNumber: true };
};

/** Same rules as the backend: above zero, and at most 2 decimals. */
export const paymentAmount: ValidatorFn = ({ value }): ValidationErrors | null => {
  const text = String(value ?? '').trim();
  if (!text) return null;
  if (!/^-?(\d+\.?\d*|\.\d+)$/.test(text)) return { notNumeric: true };
  if (Number(text) <= 0) return { notPositive: true };
  if (!/^\d*\.?\d{0,2}$/.test(text)) return { tooManyDecimals: true };
  // Beyond this, a JavaScript number can no longer hold every 2-decimal amount exactly.
  if (Number(text) >= 1e13) return { tooLarge: true };
  return null;
};

/** For the whole form: the sender and receiver must not be the same account. */
export const differentAccounts: ValidatorFn = (form: AbstractControl): ValidationErrors | null => {
  const from = String(form.get('fromAccount')?.value ?? '').trim();
  const to = String(form.get('toAccount')?.value ?? '').trim();
  return from && to && Number(from) === Number(to) ? { sameAccount: true } : null;
};
