/** GET /account/my-accounts */
export interface Account {
  accountId: number;
  accountType: 'CURRENT' | 'SAVINGS' | 'CHECKING' | 'SALARY';
  accountStatus: 'ACTIVE' | 'FROZEN' | 'CLOSED';
  balance: number;
  bankName: string;
}
