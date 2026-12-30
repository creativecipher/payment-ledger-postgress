/** GET /account/{accountId}/summary */
export interface AccountSummary {
  totalCredits: number;
  totalDebits: number;
  /** Payments that moved money. Failed payments have no ledger entry. */
  totalTransactions: number;
  /** The last six months, oldest first. */
  monthly: MonthlyActivity[];
}

export interface MonthlyActivity {
  /** For example 2026-12 */
  month: string;
  credits: number;
  debits: number;
}
