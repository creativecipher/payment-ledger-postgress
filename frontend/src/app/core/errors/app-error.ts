import { HttpErrorResponse } from '@angular/common/http';
import { ApiErrorBody } from '../models/api.models';

export type AppErrorKind =
  | 'network'
  | 'validation'
  | 'insufficientBalance'
  | 'invalidAccount'
  | 'duplicate'
  | 'unauthorized'
  | 'forbidden'
  | 'notFound'
  | 'server';

/** The only error type the rest of the app handles. `message` is always safe to show. */
export class AppError extends Error {
  constructor(
    readonly kind: AppErrorKind,
    message: string,
    readonly status = 0,
    /** The raw backend body, for services that need more than the message. Never shown. */
    readonly body: unknown = null,
  ) {
    super(message);
    this.name = 'AppError';
  }
}

/** The backend has no error codes, so the reason can only be told from its message text. */
const REASONS: { pattern: RegExp; kind: AppErrorKind; message?: string }[] = [
  {
    pattern: /insufficient balance/i,
    kind: 'insufficientBalance',
    message: 'The sender account does not have enough balance for this payment.',
  },
  { pattern: /account not found|not active/i, kind: 'invalidAccount' },
  {
    pattern: /already used|already active/i,
    kind: 'duplicate',
    message: 'A payment with this reference has already been sent.',
  },
  {
    pattern: /limit exceed/i,
    kind: 'validation',
    message: 'The amount is above the transfer limit set by the bank.',
  },
];

export const NETWORK_MESSAGE =
  'We could not reach the bank. Check your connection and that the backend is running.';
export const SERVER_MESSAGE = 'Something went wrong on the server. Please try again later.';

/** The gateway answers 401 without a token, and an empty 403 for an invalid or expired one. */
export function isSessionRejected(error: HttpErrorResponse): boolean {
  return error.status === 401 || (error.status === 403 && !error.error);
}

export function toAppError(error: unknown): AppError {
  if (error instanceof AppError) return error;
  if (!(error instanceof HttpErrorResponse)) return new AppError('server', SERVER_MESSAGE);

  const { status, error: body } = error;
  if (status === 0) return new AppError('network', NETWORK_MESSAGE, 0, body);
  // A 5xx message can carry internals, so it is never shown.
  if (status >= 500) return new AppError('server', SERVER_MESSAGE, status, body);
  if (status === 401)
    return new AppError('unauthorized', 'Please sign in to continue.', status, body);

  const text = backendMessage(body);
  const reason = REASONS.find(({ pattern }) => pattern.test(text));
  if (reason) return new AppError(reason.kind, reason.message ?? text, status, body);
  if (status === 403) {
    return new AppError('forbidden', text || 'You are not allowed to do this.', status, body);
  }
  if (status === 404) {
    return new AppError('notFound', text || 'We could not find what you asked for.', status, body);
  }
  return new AppError('validation', text || 'The bank did not accept this request.', status, body);
}

/** Returns the backend's sentence, or nothing when it is only a generic filler. */
function backendMessage(body: unknown): string {
  const { message, msg } = (body ?? {}) as Partial<ApiErrorBody> & { msg?: string };
  const text = (message ?? msg ?? '').toString().trim();
  return /^An unexpected/i.test(text) ? '' : text;
}
