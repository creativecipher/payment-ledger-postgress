export type EntryType = 'DEBIT' | 'CREDIT';

/** One line of GET /account/{accountId}/ledger */
export interface LedgerEntry {
  auditLog: number;
  accountId: number;
  transCode: string;
  entryType: EntryType;
  amount: number;
  balanceBefore: number;
  balanceAfter: number;
  /** Server local time without a zone. */
  ledgerAuditCreatedAt: string;
}

export interface LedgerQuery {
  entryType: EntryType | '';
  fromDate: string;
  toDate: string;
  page: number;
  size: number;
}
