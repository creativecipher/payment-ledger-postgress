import { HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { token, transaction } from '../../../testing/fixtures';
import { provideTestApp } from '../../../testing/providers';
import { AuthenticationService } from './authentication.service';
import { SessionStore } from './session.store';
import { TransactionStore } from './transaction.store';

const KEY = 'payment-ledger.references.7';

describe('TransactionStore', () => {
  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({ providers: provideTestApp() });
    TestBed.inject(SessionStore).start(token(7));
  });
  afterEach(() => TestBed.inject(SessionStore).clear());

  it('saves only references, never amounts or accounts', () => {
    TestBed.inject(TransactionStore).save(transaction());
    expect(JSON.parse(sessionStorage.getItem(KEY)!)).toEqual([{ transCode: 'ref-1' }]);
  });

  it('reads saved references again from the backend, and one failure hides nothing else', () => {
    sessionStorage.setItem(KEY, JSON.stringify([{ transCode: 'gone' }, { transCode: 'ref-1' }]));
    const store = TestBed.inject(TransactionStore);
    const network = TestBed.inject(HttpTestingController);
    network
      .expectOne('/api/trans/transCode/gone')
      .flush({ statusCode: 404, msg: 'x' }, { status: 404, statusText: 'x' });
    network
      .expectOne('/api/trans/transCode/ref-1')
      .flush({ statusCode: 200, msg: 'x', result: transaction({ transStatus: 'SUSPENDED' }) });
    expect(store.transactions().length).toBe(1);
    expect(store.unsettled().length).toBe(1);
  });

  it('takes a newer status only for payments sent from this tab', () => {
    const store = TestBed.inject(TransactionStore);
    store.save(transaction({ transStatus: 'SUSPENDED' }));
    store.update(transaction());
    store.update(transaction({ transCode: 'opened-only' }));
    expect(store.unsettled()).toEqual([]);
    expect(store.transactions().length).toBe(1);
  });

  it('warns about a similar payment unless the earlier one failed', () => {
    const store = TestBed.inject(TransactionStore);
    const details = { fromAccount: 11, toAccount: 22, amount: 250.5 };
    store.save(transaction({ transStatus: 'FAILED' }));
    expect(store.findSimilar(details)).toBeNull();
    store.save(transaction());
    expect(store.findSimilar(details)?.transCode).toBe('ref-1');
    expect(store.findSimilar({ ...details, amount: 1 })).toBeNull();
  });

  it('forgets everything on logout but keeps references when the session expires', () => {
    const store = TestBed.inject(TransactionStore);
    const auth = TestBed.inject(AuthenticationService);
    store.save(transaction());
    auth.endExpiredSession();
    expect(store.transactions()).toEqual([]);
    expect(sessionStorage.getItem(KEY)).not.toBeNull();

    TestBed.inject(SessionStore).start(token(7));
    auth.logout();
    expect(sessionStorage.getItem(KEY)).toBeNull();
  });
});
