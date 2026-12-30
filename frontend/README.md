# Payment Ledger

An Angular 20 frontend for the `jars-postgress` Spring Boot backend: sign in, pay between accounts,
and follow what happened to each payment.

## Run it

You need Node 20.19 or newer, Chrome for the tests, and the backend running with its API gateway on
port 8050.

```
npm install
npx ng serve
```

Open http://localhost:4200. `ng serve` forwards `/api/*` to `http://localhost:8050`
([proxy.conf.json](proxy.conf.json)). This is required: the gateway rejects the browser's
cross-origin (CORS) requests, so calling port 8050 from the page does not work.

To pay you need an account. The app cannot open one, so use "Create account" in the backend's
Postman collection. New accounts start with the `OPENING_BALANCE` set in `account-service/.env`, or
with 0 when it is not set.

| Command | What it does |
| --- | --- |
| `npx ng serve` | Development server |
| `npx ng test --watch=false --browsers=ChromeHeadless` | Unit tests, once |
| `npx ng build` | Production build in `dist/payment-ledger` |

In production, the web server must send `/api/*` to the gateway without the `/api` prefix, and
answer every other unknown path with `index.html`. Settings are in
[src/environments](src/environments).

## What is connected

| Feature | Backend API |
| --- | --- |
| Sign in | `POST /customer-auth/login` |
| Create a profile | `POST /customer/register-customer` |
| Profile and name | `GET /customer/{customerId}` |
| Balance, sender account list | `GET /account/my-accounts` |
| Make payment | `POST /trans/create-transaction` |
| Transaction details, payment status | `GET /trans/transCode/{transCode}` |
| Transaction history, recent transactions | `GET /trans/my-transactions` |
| Payment status chart | `GET /trans/my-status-counts` |
| Ledger | `GET /account/{accountId}/ledger` |
| Totals, monthly chart | `GET /account/{accountId}/summary` |

The backend filters, sorts, pages and adds up. The app shows its numbers as they are, and an error
where something could not be loaded. The totals, the monthly chart and the ledger are for one
account at a time. The history and the status chart cover all of the customer's accounts.

The backend does not store a description, a failure reason or a last updated date, so the app says
so in their place. That and other open points are in
[docs/BACKEND_REQUIREMENTS.md](docs/BACKEND_REQUIREMENTS.md).

## How payments stay safe

- Every payment gets its own reference (`transCode`) before it is sent. The backend pays one
  reference at most once.
- Only the backend's transaction status decides the result, never the HTTP code.
- A payment is never sent again automatically. If the answer is unclear, the app reads the status.
  "Send again" appears only when the backend has no record of the payment, and it uses the same
  reference.
- A payment in progress survives leaving the page, and the form stays locked until it has a result.
- The confirmation warns about an equal payment made earlier in the same tab.

The login token and the payment references are kept in `sessionStorage`, which is emptied when the
tab closes. Amounts and accounts are never stored in the browser.

## Structure

```
src/app/
  core/          services, HTTP interceptors, route guards, models, error mapping
  shared/        reusable components and form validators
  features/      auth, dashboard, payments, transactions, ledger, profile
  layouts/       signed-in layout and sign-in layout
src/testing/     test fixtures
```

The backend calls its statuses `INITIALED` and `SUSPENDED`. The app shows them as Initialized and
Pending.
