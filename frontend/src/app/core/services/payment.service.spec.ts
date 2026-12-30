import { HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { errorBody, token, transaction } from '../../../testing/fixtures';
import { provideTestApp } from '../../../testing/providers';
import { PaymentOutcome, PaymentService } from './payment.service';
import { SessionStore } from './session.store';

const POST_URL = '/api/trans/create-transaction';
const GET_URL = '/api/trans/transCode/ref-1';
const attempt = { transCode: 'ref-1', fromAccount: 11, toAccount: 22, amount: 250.5 };

describe('PaymentService', () => {
  let network: HttpTestingController;
  let outcome: PaymentOutcome | undefined;

  beforeEach(() => {
    sessionStorage.clear();
    outcome = undefined;
    TestBed.configureTestingModule({ providers: provideTestApp() });
    network = TestBed.inject(HttpTestingController);
    TestBed.inject(SessionStore).start(token());
    TestBed.inject(PaymentService)
      .submit(attempt)
      .subscribe((result) => (outcome = result));
  });
  // verify() also proves that no payment was sent a second time.
  afterEach(() => {
    network.verify();
    TestBed.inject(SessionStore).clear();
  });

  const answer = (status: number, body: object | null) =>
    network.expectOne({ method: 'POST', url: POST_URL }).flush(body, { status, statusText: 'x' });
  const lookup = (status: number, body: object | null) =>
    network.expectOne({ method: 'GET', url: GET_URL }).flush(body, { status, statusText: 'x' });
  const envelope = (statusCode: number, result?: object) => ({ statusCode, msg: 'x', result });

  it('sends exactly the fields the backend accepts', () => {
    const { request } = network.expectOne(POST_URL);
    expect(request.body).toEqual({ ...attempt, transType: 'TRANSFER' });
  });

  it('succeeds only when the backend status is SUCCESS', () => {
    answer(201, envelope(201, transaction()));
    expect(outcome?.kind).toBe('success');
  });

  it('does not take a 2xx answer as success when the status is not', () => {
    answer(201, envelope(201, transaction({ transStatus: 'FAILED' })));
    expect(outcome?.kind).toBe('failed');
  });

  it('is pending while the backend says SUSPENDED', () => {
    answer(202, envelope(202, transaction({ transStatus: 'SUSPENDED' })));
    expect(outcome?.kind).toBe('pending');
  });

  it('reads the status when a 202 carries an error body with no transaction', () => {
    answer(202, errorBody(202, 'Downstream execution timed out.'));
    expect(outcome).toBeUndefined();
    lookup(200, envelope(200, transaction({ transStatus: 'SUSPENDED' })));
    expect(outcome?.kind).toBe('pending');
  });

  it('explains insufficient balance', () => {
    answer(400, errorBody(400, 'Account has Insufficient balance for transfer!'));
    lookup(200, envelope(200, transaction({ transStatus: 'FAILED' })));
    expect(outcome).toEqual(
      jasmine.objectContaining({
        kind: 'failed',
        reason: jasmine.stringContaining('enough balance'),
      }),
    );
  });

  it('keeps the refusal when no record of the payment exists', () => {
    answer(400, errorBody(400, 'Customer Account not found with id 22'));
    lookup(404, envelope(404));
    expect(outcome).toEqual({
      kind: 'failed',
      reason: 'Customer Account not found with id 22',
      transaction: null,
    });
  });

  it('reads the transaction inside a repeated failure (HTTP 500)', () => {
    answer(500, envelope(500, transaction({ transStatus: 'FAILED' })));
    expect(outcome?.kind).toBe('failed');
  });

  it('looks the payment up after a server error and trusts what it finds', () => {
    answer(500, errorBody(500, 'x'));
    lookup(200, envelope(200, transaction()));
    expect(outcome?.kind).toBe('success');
  });

  it('is not failed while a duplicate request is still being processed', () => {
    answer(
      400,
      errorBody(
        400,
        'A request processing loop is already active for transaction reference: ref-1',
      ),
    );
    lookup(200, envelope(200, transaction({ transStatus: 'INITIALED' })));
    expect(outcome?.kind).toBe('pending');
  });

  it('says so when a lost request never reached the backend', () => {
    network.expectOne(POST_URL).error(new ProgressEvent('error'));
    lookup(404, envelope(404));
    expect(outcome?.kind).toBe('notRecorded');
  });

  it('claims nothing when the status cannot be read either', () => {
    network.expectOne(POST_URL).error(new ProgressEvent('error'));
    network.expectOne(GET_URL).error(new ProgressEvent('error'));
    expect(outcome?.kind).toBe('unknown');
  });

  it('notices when a reference returns a payment with other details', () => {
    answer(201, envelope(201, transaction({ amount: 1 })));
    expect(outcome?.kind).toBe('mismatch');
  });
});
