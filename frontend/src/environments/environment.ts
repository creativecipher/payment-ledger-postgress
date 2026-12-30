/**
 * Production settings.
 *
 * apiUrl is a same-origin path on purpose. The API gateway rejects the browser's CORS preflight
 * requests, so the web server that hosts this app must forward /api/* to the gateway.
 */
export const environment = {
  production: true,
  apiUrl: '/api',
  /** The backend sends plain amounts with no currency, so the display currency is set here. */
  currency: 'INR',
  locale: 'en-IN',
};
