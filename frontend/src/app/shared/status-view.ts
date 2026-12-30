import { TransactionStatus } from '../core/models/transaction.models';
import { IconName } from './components/icon';

export interface StatusView {
  label: string;
  hint: string;
  icon: IconName;
  tone: 'good' | 'bad' | 'waiting' | 'started' | 'unknown';
  chartColor: string;
}

/** How each backend status is shown. The backend says INITIALED and SUSPENDED. */
export const STATUS_VIEWS: Record<TransactionStatus, StatusView> = {
  SUCCESS: {
    label: 'Success',
    hint: 'The money has moved.',
    icon: 'success',
    tone: 'good',
    chartColor: '#0aac23',
  },
  FAILED: {
    label: 'Failed',
    hint: 'The bank marked this payment as failed.',
    icon: 'failed',
    tone: 'bad',
    chartColor: '#dc3c3d',
  },
  SUSPENDED: {
    label: 'Pending',
    hint: 'The bank is still confirming the result (SUSPENDED).',
    icon: 'waiting',
    tone: 'waiting',
    chartColor: '#fbb315',
  },
  INITIALED: {
    label: 'Initialized',
    hint: 'The bank has recorded the payment and is processing it (INITIALED).',
    icon: 'started',
    tone: 'started',
    chartColor: '#257de0',
  },
};

export const UNKNOWN_STATUS: StatusView = {
  label: 'Unknown',
  hint: 'The bank returned a status this app does not know.',
  icon: 'info',
  tone: 'unknown',
  chartColor: '#666666',
};
