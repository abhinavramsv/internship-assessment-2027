# Transaction Processing Engine (Go)

This is a small card authorization service, a simplified version of what a payment switch does. You send it a withdrawal or top-up for a card, it checks the card and PIN, updates the balance, and records the attempt whether it goes through or not.

I kept it to Go's standard library as the assessment asked, so there's no framework and no database. Everything lives in memory and resets when the server restarts.

## Getting started

You'll need Go 1.22 or newer. I rely on the newer `http.ServeMux` patterns like `POST /api/transaction` and `{cardNumber}`, which older versions don't support.

```bash
cd golang-transaction-engine
go run main.go
```

The server listens on `http://localhost:8080`. There's no home page, so opening that URL in a browser just gives a 404. Use the API paths below.

Two cards are loaded at startup:

| Card | Holder | PIN | Balance | Status |
|---|---|---|---|---|
| 4123456789012345 | John Doe | 1234 | 1000 | ACTIVE |
| 4987654321098765 | Jane Smith | 4321 | 500 | BLOCKED |

I added the blocked card so the "card must be ACTIVE" rule can actually be tested.

## API

### POST /api/transaction

```json
{
  "cardNumber": "4123456789012345",
  "pin": "1234",
  "type": "withdraw",
  "amount": 200
}
```

The checks run in this order and stop at the first failure:

| Check | Code | Message |
|---|---|---|
| Body isn't valid JSON | 30 | Invalid request format (HTTP 400) |
| Card doesn't exist | 05 | Invalid card |
| Card isn't ACTIVE | 62 | Card blocked |
| PIN hash doesn't match | 06 | Invalid PIN |
| Type isn't withdraw or topup | 12 | Invalid transaction type |
| Amount is 0 or less | 13 | Invalid amount |
| Withdrawal is more than the balance | 99 | Insufficient balance |
| Everything passes | 00 | (returns the new balance) |

Codes 00, 05, 06 and 99 come from the assessment. For the cases it didn't specify, I used the matching ISO 8583 response codes that card networks use: 12 for an invalid transaction, 13 for an invalid amount, 30 for a format error and 62 for a restricted card. I gave the blocked card its own code rather than reusing 05, so support staff can tell "this card doesn't exist" apart from "this card exists but is blocked".

A successful reply looks like this:
```json
{ "status": "SUCCESS", "respCode": "00", "balance": 800 }
```
and a failed one like this:
```json
{ "status": "FAILED", "respCode": "06", "message": "Invalid PIN" }
```

Declined transactions still come back as HTTP 200. The request was processed fine; the answer was just no. That's how payment switches usually behave. I only use HTTP error codes when the request itself can't be handled (400 for broken JSON, 404 for an unknown card on the balance endpoint).

### GET /api/card/balance/{cardNumber}

```json
{ "balance": 900, "cardHolder": "John Doe", "cardNumber": "4123456789012345", "status": "ACTIVE" }
```
An unknown card returns 404.

### GET /api/card/transactions/{cardNumber}

This returns every attempt for that card, including the failed ones:
```json
[
  {
    "transactionId": "TXN0001",
    "cardNumber": "4123456789012345",
    "type": "withdraw",
    "amount": 200,
    "status": "SUCCESS",
    "respCode": "00",
    "timestamp": "2026-12-04T02:17:17.25+05:30"
  }
]
```
A card with no history returns `[]` rather than `null`. Go encodes a nil slice as `null`, so I replace it with an empty one before replying.

## Testing

### Unit tests

```bash
go test -v ./...
go test -race ./...     # also checks for data races
```

`main_test.go` covers every validation rule and response code, checks that a failed attempt is logged without touching the balance, that the balance endpoint returns 404 for an unknown card and never leaks PIN data, and that an empty history is `[]`. It also fires 50 concurrent withdrawals at one card and checks the balance ends exactly right. When I removed the mutex to check this test, the race detector flagged it straight away.

These run automatically on every push through GitHub Actions.

### Against the running server

With the server running, `test.sh` (Linux, macOS, Git Bash) or `test.ps1` (Windows PowerShell) runs all 13 cases in one go:

```bash
bash test.sh
```
```powershell
powershell -ExecutionPolicy Bypass -File test.ps1
```

Restart the server before re-running. Balances carry over between runs, so the expected numbers only match on a fresh start.

To try a single request by hand:
```bash
curl -X POST http://localhost:8080/api/transaction \
  -H "Content-Type: application/json" \
  -d '{"cardNumber":"4123456789012345","pin":"1234","type":"withdraw","amount":200}'

curl http://localhost:8080/api/card/balance/4123456789012345
curl http://localhost:8080/api/card/transactions/4123456789012345
```
Change the PIN to `0000`, the type to `transfer`, the amount to `0` or `99999`, or use the blocked card, to see each failure.

For Postman, import `postman_collection.json` and run the requests in order on a fresh server.

### What I saw

I ran the full set on Windows 11 and on Linux, and every case matched: 800 after the withdrawal, 900 after the top-up, then codes 05, 62, 06, 12, 13, 13, 99 and 30, the balance, the 404 and the history.

![test.ps1 output on Windows](screenshots/test-results-windows.png)

The history jumps from TXN0002 to TXN0005. That's expected: TXN0003 and TXN0004 were the unknown-card and blocked-card attempts, so they're stored under those card numbers, not John's.

I also fired 50 withdrawals of 10 at the same card at the same time, starting from 900, and the balance ended at exactly 400. That's how I confirmed the lock works.

## A few design notes

- **Concurrency.** Go's HTTP server handles each request in its own goroutine, so two withdrawals can hit the same card at once. Without a lock, both could read the same balance and both get approved. A single `sync.Mutex` makes them take turns. The read endpoints lock too, because Go maps aren't safe for concurrent reads and writes.
- **PIN security.** The PIN is hashed with SHA-256 and only hashes are compared. Neither the `Card` struct nor the `Transaction` struct has a PIN field, `PinHash` is tagged `json:"-"` so it can never appear in a response, and the one log line prints the card number, type, amount and result, never the PIN.
- **Balance as a pointer.** In the response I made `Balance` a `*float64` with `omitempty`, so it disappears from failure replies but a real balance of 0 still shows up.

## What I'd change for production

- Store money as integer paise (`int64`) instead of `float64`, to avoid rounding errors.
- Use a proper PIN mechanism (HSM / PIN blocks), since a 4-digit PIN hashed with plain SHA-256 can be brute-forced quickly.
- Mask card numbers in logs and block a card after a few wrong PINs.
- Lock per card instead of one global lock, and move to a real database.
