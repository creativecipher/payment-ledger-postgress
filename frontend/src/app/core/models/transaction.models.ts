/** The backend's own status names. SUSPENDED means the result is not known yet. */
export type TransactionStatus = 'INITIALED' | 'SUSPENDED' | 'SUCCESS' | 'FAILED';

/** A transaction as the backend returns it. "trasId" is the backend's spelling. */
export interface Transaction {
  trasId: number;
  transCode: string;
  fromAccount: number;
  toAccount: number;
  amount: number;
  transStatus: TransactionStatus;
  transType: 'TRANSFER';
  /** Server local time without a zone, for example 2026-12-29T15:11:15.167 */
  transCreatedAt: string;
}

export interface PaymentDetails {
  fromAccount: number;
  toAccount: number;
  amount: number;
}

/** POST /trans/create-transaction */
export interface CreateTransactionRequest extends PaymentDetails {
  transCode: string;
  transType: 'TRANSFER';
}

/** DEBIT was sent to someone else, CREDIT was received, INTERNAL moved between own accounts. */
export type TransactionDirection = 'DEBIT' | 'CREDIT' | 'INTERNAL';

/** One row of GET /trans/my-transactions */
export interface HistoryTransaction extends Transaction {
  /** Null when no money has moved. */
  direction: TransactionDirection | null;
}

/** GET /trans/my-status-counts */
export type StatusCounts = Record<TransactionStatus, number>;

export type TransactionSortKey = 'trasId' | 'transCreatedAt' | 'amount' | 'transStatus';

/** Sent to the backend as it is. Empty filters are left out. */
export interface TransactionQuery {
  search: string;
  fromDate: string;
  toDate: string;
  status: TransactionStatus | '';
  direction: TransactionDirection | '';
  minAmount: number | null;
  maxAmount: number | null;
  sortBy: TransactionSortKey;
  sortDirection: 'ASC' | 'DESC';
  page: number;
  size: number;
}

export const DEFAULT_QUERY: TransactionQuery = {
  search: '',
  fromDate: '',
  toDate: '',
  status: '',
  direction: '',
  minAmount: null,
  maxAmount: null,
  sortBy: 'transCreatedAt',
  sortDirection: 'DESC',
  page: 1,
  size: 10,
};
