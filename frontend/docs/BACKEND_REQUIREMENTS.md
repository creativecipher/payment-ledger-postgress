# What the backend needs

Found by reading `jars-postgress` and calling it through the gateway on 29 December 2026. Every
screen now has the APIs it needs: accounts, transaction history, ledger, totals and status counts
were added the same day. These points are still open.

## Missing fields on a transaction

- **Description**: not accepted by `create-transaction`, so the form field is disabled.
- **Failure reason**: returned once when a payment is refused, but not saved.
- **Last updated date**: not saved.

## Problems to fix

1. **The gateway rejects CORS preflight requests** (HTTP 403), even for login. This only matters if
   the frontend is to call the gateway directly.
2. **Errors have no codes.** The app recognises "insufficient balance" and similar errors by their
   text, so changing a message can change what the app shows.
3. **A taken email or phone number gives a plain 500** on registration. A 409 with a reason would
   let the app say which one is taken.
4. **An expired token gives 403 with no body.** The usual answer is 401.
5. **`create-account` returns the new account number only inside a sentence.**
6. **Dates have no time zone and amounts have no currency.** The app assumes the server and browser
    share a time zone, and shows rupees (`currency` in `src/environments`).
7. **The new lists have no database indexes.** `ledger_audit.account_id`, `transactions.from_acc`
   and `transactions.to_acc` need one before the tables grow large.
