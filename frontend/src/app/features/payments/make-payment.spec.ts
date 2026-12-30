import { HttpTestingController } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { token, transaction } from '../../../testing/fixtures';
import { provideTestApp } from '../../../testing/providers';
import { PaymentFlow } from '../../core/services/payment-flow';
import { SessionStore } from '../../core/services/session.store';
import { MakePayment } from './make-payment';

const POST_URL = '/api/trans/create-transaction';
const ACCOUNTS_URL = '/api/account/my-accounts';

describe('MakePayment', () => {
  let fixture: ComponentFixture<MakePayment>;
  let network: HttpTestingController;

  beforeEach(async () => {
    sessionStorage.clear();
    TestBed.configureTestingModule({ imports: [MakePayment], providers: provideTestApp() });
    TestBed.inject(SessionStore).start(token());
    network = TestBed.inject(HttpTestingController);
    await open();
  });
  afterEach(() => {
    network.verify();
    fixture.destroy();
    TestBed.inject(SessionStore).clear();
  });

  const open = async () => {
    fixture = TestBed.createComponent(MakePayment);
    answerAccounts(1000);
    await fixture.whenStable();
  };
  const answerAccounts = (balance: number) =>
    network.expectOne(ACCOUNTS_URL).flush({
      statusCode: 200,
      msg: 'x',
      result: [
        { accountId: 11, accountType: 'SAVINGS', accountStatus: 'ACTIVE', balance, bankName: 'B' },
        {
          accountId: 12,
          accountType: 'SALARY',
          accountStatus: 'FROZEN',
          balance: 5,
          bankName: 'B',
        },
      ],
    });
  const root = () => fixture.nativeElement as HTMLElement;
  const dialog = () => root().querySelector('dialog')!;
  const click = async (label: string) => {
    const button = [...root().querySelectorAll('button')].find((b) =>
      b.textContent!.includes(label),
    );
    button!.click();
    await fixture.whenStable();
  };
  const fill = async (fromAccount: string, toAccount: string, amount: string) => {
    fixture.componentInstance.form.patchValue({ fromAccount, toAccount, amount });
    await click('Review payment');
  };

  it('offers the customer’s own accounts and blocks the ones that are not active', () => {
    const options = [...root().querySelectorAll<HTMLOptionElement>('#from option')];
    expect(options.map((option) => option.value)).toEqual(['', '11', '12']);
    expect(options[1].textContent).toContain('1,000.00');
    expect(options[2].disabled).toBeTrue();
  });

  it('explains every missing field and does not ask for confirmation', async () => {
    await fill('', '', '');
    expect(root().textContent).toContain('Choose the sender account.');
    expect(root().textContent).toContain('Enter the receiver account.');
    expect(root().textContent).toContain('Enter an amount.');
    expect(dialog().open).toBeFalse();
  });

  it('refuses equal accounts and a zero amount', async () => {
    await fill('11', '11', '0');
    expect(root().textContent).toContain('must be different accounts');
    expect(root().textContent).toContain('greater than zero');
    expect(dialog().open).toBeFalse();
  });

  it('shows the details and sends nothing until they are confirmed', async () => {
    await fill('11', '22', '250.5');
    expect(dialog().open).toBeTrue();
    expect(dialog().textContent).toContain('250.50');
    await click('Cancel');
    expect(dialog().open).toBeFalse();
    network.expectNone(POST_URL);
  });

  it('sends one payment, however often it is confirmed', async () => {
    await fill('11', '22', '250.5');
    await click('Pay now');
    fixture.componentInstance.confirm();
    fixture.componentInstance.submit();
    TestBed.inject(PaymentFlow).pay({ fromAccount: 11, toAccount: 22, amount: 250.5 });

    // expectOne fails when there is more than one.
    expect(network.expectOne(POST_URL).request.body.amount).toBe(250.5);
  });

  it('shows the reference the backend confirmed', async () => {
    await fill('11', '22', '250.5');
    await click('Pay now');
    expect(root().textContent).toContain('Waiting for the bank');
    expect(root().textContent).not.toContain('Payment successful');

    const call = network.expectOne(POST_URL);
    const { transCode } = call.request.body;
    call.flush({ statusCode: 201, msg: 'x', result: transaction({ transCode }) });
    await fixture.whenStable();
    expect(root().textContent).toContain('Payment successful');
    expect(root().textContent).toContain(transCode);

    // The balance is read again after a payment.
    answerAccounts(749.5);
    await click('New payment');
    expect(root().querySelector('#from')!.textContent).toContain('749.50');
  });

  it('sends a lost payment again with the same reference, and only when asked', async () => {
    await fill('11', '22', '250.5');
    await click('Pay now');
    const first = network.expectOne(POST_URL);
    const { transCode } = first.request.body;
    first.error(new ProgressEvent('error'));
    network
      .expectOne(`/api/trans/transCode/${transCode}`)
      .flush({ statusCode: 404, msg: 'x' }, { status: 404, statusText: 'x' });
    await fixture.whenStable();
    network.expectNone(POST_URL);

    await click('Send again');
    expect(network.expectOne(POST_URL).request.body.transCode).toBe(transCode);
  });

  it('keeps showing the payment after leaving the page and coming back', async () => {
    await fill('11', '22', '250.5');
    await click('Pay now');
    fixture.destroy();
    await open();
    expect(root().querySelector('form')).toBeNull();
    expect(root().textContent).toContain('Waiting for the bank');
    network.expectOne(POST_URL);
  });
});
