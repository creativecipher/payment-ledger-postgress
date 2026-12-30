import { AppError, SERVER_MESSAGE } from '../errors/app-error';
import { ApiResponse } from '../models/api.models';

/** Leaves out empty filters, because the backend reads an empty value as a wrong one. */
export function toParams(query: object): Record<string, string | number> {
  return Object.fromEntries(
    Object.entries(query).filter(([, value]) => value !== null && value !== ''),
  );
}

/** An answer without a result must look like an error, never like "you have nothing". */
export function requireResult<T>({ result }: ApiResponse<T>): T {
  if (result === null || result === undefined) throw new AppError('server', SERVER_MESSAGE);
  return result;
}
