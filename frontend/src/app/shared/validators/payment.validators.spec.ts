import { FormControl, FormGroup } from '@angular/forms';
import { accountNumber, differentAccounts, paymentAmount } from './payment.validators';

describe('payment validators', () => {
  const errorOf = (validator: typeof paymentAmount, value: string) =>
    Object.keys(validator(new FormControl(value)) ?? {})[0] ?? '';

  const amounts: [string, string][] = [
    ['250.50', ''],
    ['0.01', ''],
    ['.5', ''],
    ['0', 'notPositive'],
    ['0.00', 'notPositive'],
    ['-5', 'notPositive'],
    ['abc', 'notNumeric'],
    ['1e3', 'notNumeric'],
    ['1,000', 'notNumeric'],
    ['1.2.3', 'notNumeric'],
    ['10.125', 'tooManyDecimals'],
    ['10000000000000', 'tooLarge'],
  ];
  for (const [value, expected] of amounts) {
    it(`amount "${value}" gives ${expected || 'no error'}`, () =>
      expect(errorOf(paymentAmount, value)).toBe(expected));
  }

  const accounts: [string, string][] = [
    ['12', ''],
    [' 12 ', ''],
    ['0', 'accountNumber'],
    ['-1', 'accountNumber'],
    ['1.5', 'accountNumber'],
    ['12a', 'accountNumber'],
    ['99999999999999999999', 'accountNumber'],
  ];
  for (const [value, expected] of accounts) {
    it(`account "${value}" gives ${expected || 'no error'}`, () =>
      expect(errorOf(accountNumber, value)).toBe(expected));
  }

  const pair = (fromAccount: string, toAccount: string) =>
    new FormGroup(
      { fromAccount: new FormControl(fromAccount), toAccount: new FormControl(toAccount) },
      differentAccounts,
    );

  it('refuses the same account on both sides, however it is typed', () => {
    expect(pair('5', '5').hasError('sameAccount')).toBeTrue();
    expect(pair('5', ' 05').hasError('sameAccount')).toBeTrue();
  });

  it('accepts different or missing accounts', () => {
    expect(pair('5', '6').valid).toBeTrue();
    expect(pair('', '').valid).toBeTrue();
  });
});
