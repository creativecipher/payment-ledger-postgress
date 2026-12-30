import { HttpTestingController, TestRequest } from '@angular/common/http/testing';
import { Type } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { historyPage } from '../../testing/fixtures';
import { provideTestApp } from '../../testing/providers';
import { HistoryTransaction } from '../core/models/transaction.models';
import { Dashboard } from './dashboard/dashboard';
import { Ledger } from './ledger/ledger';
import { TransactionHistory } from './transactions/transaction-history';

const account = { accountType: 'SAVINGS', accountStatus: 'ACTIVE', bankName: 'B' };
const ACCOUNTS = [
  { ...account, accountId: 11, balance: 1000 },
  { ...account, accountId: 12, balance: 25 },
];
const summary = (totalCredits: number) => ({
  totalCredits,
  totalDebits: 20,
  totalTransactions: 3,
  monthly: [{ month: '2026-12', credits: 10, debits: 20 }],
});
const entry = {
  auditLog: 1,
  accountId: 11,
  transCode: 'ref-1',
  entryType: 'DEBIT',
  amount: 250.5,
  balanceBefore: 1000,
  balanceAfter: 749.5,
  ledgerAuditCreatedAt: '2026-12-29T10:00:00',
};

describe('pages', () => {
  let network: HttpTestingController;
  let fixture: ComponentFixture<unknown>;
  let root: HTMLElement;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({ providers: provideTestApp() });
    network = TestBed.inject(HttpTestingController);
  });

  async function open(page: Type<unknown>): Promise<void> {
    fixture = TestBed.createComponent(page);
    root = fixture.nativeElement;
    await fixture.whenStable();
  }

  /** The one waiting call to this path. */
  const call = (path: string): TestRequest => network.expectOne(({ url }) => url === `/api${path}`);

  async function answer(path: string, result: unknown): Promise<void> {
    call(path).flush({ statusCode: 200, msg: 'x', result });
    await fixture.whenStable();
  }

  async function fail(path: string): Promise<void> {
    call(path).flush(null, { status: 500, statusText: 'x' });
    await fixture.whenStable();
  }

  async function choose(selector: string, value: string): Promise<void> {
    const select = root.querySelector<HTMLSelectElement>(selector)!;
    select.value = value;
    select.dispatchEvent(new Event('change'));
    await fixture.whenStable();
  }

  const cards = () => root.querySelector('.cards')!.textContent!;

  describe('dashboard', () => {
    beforeEach(() => open(Dashboard));

    it('shows the balance and totals of one account at a time', async () => {
      await answer('/account/my-accounts', ACCOUNTS);
      await answer('/account/11/summary', summary(1234.5));
      expect(cards()).toContain('1,000.00');
      expect(cards()).toContain('1,234.50');
      expect(root.querySelector('app-bar-chart')!.textContent).toContain('Dec 2026');

      await choose('.account-select', '12');
      expect(cards()).toContain('25.00');
      expect(cards()).not.toContain('1,234.50');
      await answer('/account/12/summary', summary(7));
      expect(cards()).toContain('7.00');
    });

    it('shows no number for what could not be loaded, and tries again', async () => {
      await answer('/account/my-accounts', ACCOUNTS);
      await fail('/account/11/summary');
      expect(cards().match(/Not available/g)!.length).toBe(3);

      root.querySelector<HTMLButtonElement>('[role=alert] button')!.click();
      await answer('/account/11/summary', summary(5));
      expect(cards()).toContain('5.00');
    });

    it('hides an old balance when it cannot be loaded', async () => {
      await fail('/account/my-accounts');
      expect(cards()).toContain('Could not load');
      expect(cards()).not.toMatch(/\d/);
    });

    it('shows the newest transactions and counts the statuses', async () => {
      const history = call('/trans/my-transactions');
      expect(history.request.params.get('size')).toBe('5');
      history.flush(historyPage([{ trasId: 41, direction: 'CREDIT' }]));
      await answer('/trans/my-status-counts', {
        SUCCESS: 8,
        SUSPENDED: 0,
        INITIALED: 0,
        FAILED: 2,
      });
      expect(root.querySelector('app-transaction-table')!.textContent).toContain('41');
      expect(root.querySelector('app-bar-chart')!.textContent).toContain('8');
    });
  });

  describe('ledger', () => {
    const page = { items: [entry], total: 11, page: 1, pageCount: 2 };
    const cell = (label: string) =>
      root.querySelector(`[data-label="${label}"]`)!.textContent!.trim();

    beforeEach(async () => {
      await open(Ledger);
      await answer('/account/my-accounts', ACCOUNTS);
    });

    it('shows the backend’s running balance and keeps debit and credit apart', async () => {
      await answer('/account/11/ledger', page);
      expect(cell('Debit')).toContain('250.50');
      expect(cell('Credit')).toBe('');
      expect(cell('Running balance')).toContain('749.50');
    });

    it('asks for the next page, and removes the old entries when the account changes', async () => {
      await answer('/account/11/ledger', page);
      root.querySelector<HTMLButtonElement>('app-pager button:last-child')!.click();
      const next = call('/account/11/ledger');
      expect(next.request.params.get('page')).toBe('2');

      await choose('#account', '12');
      expect(next.cancelled).toBeTrue();
      expect(root.querySelector('app-ledger-table')).toBeNull();
      const other = call('/account/12/ledger');
      expect(other.request.params.get('page')).toBe('1');
    });

    it('shows an error instead of an empty ledger', async () => {
      await fail('/account/11/ledger');
      expect(root.querySelector('[role=alert]')).not.toBeNull();
      expect(root.textContent).not.toContain('No ledger entries yet');
    });
  });

  describe('history', () => {
    const PATH = '/trans/my-transactions';
    const answerWith = async (items: Partial<HistoryTransaction>[], total?: number) => {
      const request = call(PATH);
      request.flush(historyPage(items, total));
      await fixture.whenStable();
      return request.request.params;
    };
    const pause = () => new Promise((done) => setTimeout(done, 320));

    beforeEach(() => open(TransactionHistory));

    it('asks for the newest first and leaves empty filters out', async () => {
      const params = await answerWith([]);
      expect(params.keys().sort()).toEqual(['page', 'size', 'sortBy', 'sortDirection']);
      expect(params.get('sortBy')).toBe('transCreatedAt');
      expect(params.get('sortDirection')).toBe('DESC');
      expect(root.textContent).toContain('No transactions yet');
    });

    it('shows which way the money moved', async () => {
      await answerWith([
        { transCode: 'a', direction: 'DEBIT' },
        { transCode: 'b', direction: 'CREDIT' },
        { transCode: 'c', direction: null, transStatus: 'FAILED' },
      ]);
      const amounts = [...root.querySelectorAll('[data-label="Amount"]')].map(
        (amount) => amount.querySelector('.side')?.textContent ?? '',
      );
      expect(amounts).toEqual(['Debit', 'Credit', '']);
    });

    it('sends the filters once, after typing stops, and starts at page 1 again', async () => {
      await answerWith([{}], 30);
      root.querySelector<HTMLButtonElement>('app-pager button:last-child')!.click();
      expect((await answerWith([{}], 30)).get('page')).toBe('2');

      const input = root.querySelector<HTMLInputElement>('#min-amount')!;
      for (const value of ['5', '50']) {
        input.value = value;
        input.dispatchEvent(new Event('input'));
      }
      network.expectNone(({ url }) => url.endsWith(PATH));
      await pause();
      const params = await answerWith([]);
      expect(params.get('minAmount')).toBe('50');
      expect(params.get('page')).toBe('1');
      expect(root.textContent).toContain('No transactions match these filters');

      root.querySelector<HTMLButtonElement>('.reset button')!.click();
      await pause();
      expect((await answerWith([])).has('minAmount')).toBeFalse();
    });

    it('sorts on the backend and turns the order around on the second click', async () => {
      await answerWith([{}]);
      const amount = () =>
        [...root.querySelectorAll<HTMLButtonElement>('th button')].find((button) =>
          button.textContent!.includes('Amount'),
        )!;
      amount().click();
      expect((await answerWith([{}])).get('sortBy')).toBe('amount');
      amount().click();
      expect((await answerWith([{}])).get('sortDirection')).toBe('ASC');
    });

    it('shows an error instead of an empty history', async () => {
      await fail(PATH);
      expect(root.querySelector('[role=alert]')).not.toBeNull();
      expect(root.textContent).not.toContain('No transactions yet');
    });
  });
});
