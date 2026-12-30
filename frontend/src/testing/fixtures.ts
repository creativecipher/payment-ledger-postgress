import { HistoryTransaction, Transaction } from '../app/core/models/transaction.models';

export function transaction(changes: Partial<Transaction> = {}): Transaction {
  return {
    trasId: 1,
    transCode: 'ref-1',
    fromAccount: 11,
    toAccount: 22,
    amount: 250.5,
    transStatus: 'SUCCESS',
    transType: 'TRANSFER',
    transCreatedAt: '2026-12-29T10:00:00.1234567',
    ...changes,
  };
}

/** One page of the history, as the backend sends it. */
export function historyPage(items: Partial<HistoryTransaction>[], total = items.length) {
  const rows = items.map((item) => ({ ...transaction(), direction: null, ...item }));
  return {
    statusCode: 200,
    msg: 'x',
    result: { items: rows, total, page: 1, pageCount: Math.ceil(total / 10) || 1 },
  };
}

/** An unsigned token with the claims the backend puts in a real one. */
export function token(customerId = 7, secondsLeft = 600): string {
  const payload = { sub: 'anita@example.com', customerId, exp: Date.now() / 1000 + secondsLeft };
  return `header.${btoa(JSON.stringify(payload)).replace(/=+$/, '')}.signature`;
}

export function errorBody(status: number, message: string) {
  return { timestamp: '2026-12-29T10:00:00', status, error: 'Error', message, path: '/x' };
}
