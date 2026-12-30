/** The envelope every backend service puts around a normal answer (ResponseVO in Java). */
export interface ApiResponse<T> {
  statusCode: number;
  msg: string;
  result?: T | null;
}

/** One page of a list. The first page is 1. */
export interface Page<T> {
  items: T[];
  total: number;
  page: number;
  pageCount: number;
}

/** The body every backend service sends for a handled error (ErrorResponse in Java). */
export interface ApiErrorBody {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  path: string;
}
