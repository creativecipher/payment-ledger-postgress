import { HttpErrorResponse } from '@angular/common/http';
import { errorBody } from '../../../testing/fixtures';
import { SERVER_MESSAGE, toAppError } from './app-error';

describe('toAppError', () => {
  const map = (status: number, message?: string) =>
    toAppError(
      new HttpErrorResponse({ status, error: message ? errorBody(status, message) : null }),
    );

  // The messages are the ones account-service and transaction-service really send.
  const cases: [number, string, string][] = [
    [400, 'Account has Insufficient balance for transfer!', 'insufficientBalance'],
    [400, 'Customer Account not found with id 99', 'invalidAccount'],
    [400, 'Destination account is not ACTIVE.', 'invalidAccount'],
    [400, 'Transaction code is already used for a different transfer.', 'duplicate'],
    [400, 'A request processing loop is already active for transaction reference: x', 'duplicate'],
    [400, 'Transfer amount limit exceed!', 'validation'],
    [403, 'You can only open an account for yourself.', 'forbidden'],
  ];
  for (const [status, message, kind] of cases) {
    it(`maps "${message}" to ${kind}`, () => expect(map(status, message).kind).toBe(kind as never));
  }

  it('reports a lost connection', () => expect(map(0).kind).toBe('network'));

  it('never shows the text of a server error', () => {
    const error = map(500, 'NullPointerException at com.coder.Secret.java:42');
    expect(error.kind).toBe('server');
    expect(error.message).toBe(SERVER_MESSAGE);
  });

  it('replaces filler text with a useful sentence', () =>
    expect(map(400, 'An unexpected bad request error occurred.').message).not.toContain(
      'unexpected',
    ));

  it('hides errors that did not come from the backend', () =>
    expect(toAppError(new Error('boom')).message).toBe(SERVER_MESSAGE));
});
