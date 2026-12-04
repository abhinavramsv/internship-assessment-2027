# Banking POC: Transaction Routing and Card Validation (Java)

This is a small banking system split into two Spring Boot services that talk to each other over REST, with a web UI for two roles.

- **System 1** (`system1-gateway`, port 8081) is the front door. It accepts withdrawals and top-ups on `/transaction`, checks the request, and forwards only cards starting with `4` (Visa) to System 2. It logs every transaction and serves the web pages.
- **System 2** (`system2-card-service`, port 8082) owns the cards. On `/process` it checks that the card exists, verifies the PIN hash, checks the balance and updates it.

```
                     POST /transaction                 POST /process
  curl / Postman  ─────────────────────▶  SYSTEM 1  ─────────────────────▶  SYSTEM 2
  Browser (UI)    ◀─────────────────────  :8081     ◀─────────────────────  :8082
                                          │                                 │
                            check fields, amount, type           card exists? PIN hash matches?
                            only cards starting with 4           enough balance? update it
                            log every attempt (H2)               cards stored encrypted (H2)
```

I split it this way because it mirrors how real payments work: a gateway that validates and routes, and a card issuer that holds the accounts. System 1 logs everything because it's the only part that sees requests rejected before they reach System 2, such as missing fields or an unsupported card range.

**Stack:** Java 17+, Spring Boot 3.3, Spring Web, Spring Data JPA with H2 (in-memory), Spring Security (form login, BCrypt), Thymeleaf for the pages, and JUnit 5, Mockito and MockMvc for tests. I went with Thymeleaf rather than React to keep everything in Java and simple to run: one Maven command per service, no separate frontend build.

## Running it

You'll need Java 17 or newer and Maven 3.9+. Check with `java --version` and `mvn -v`.

Start System 2 first, then System 1, each in its own terminal:

```bash
cd java-banking-poc/system2-card-service
mvn spring-boot:run
```
```bash
cd java-banking-poc/system1-gateway
mvn spring-boot:run
```

Wait for `Tomcat started on port 8082` and `Tomcat started on port 8081`. The first run takes a few minutes while Maven downloads its dependencies. You can also open each folder in an IDE and run `CardServiceApplication`, then `GatewayApplication`.

System 2 starts with two cards:

| Card | Holder | PIN | Balance |
|---|---|---|---|
| 4123456789012345 | John Doe | 1234 | 1000.00 |
| 4111111111111111 | Jane Smith | 4321 | 500.00 |

Any card that doesn't start with 4, such as `5123456789012345`, is rejected by System 1 before it ever reaches System 2.

## Using the UI

Go to **http://localhost:8081** and log in:

| Role | Username | Password | What you see |
|---|---|---|---|
| Super Admin | `admin` | `admin123` | Every transaction in the system, with approved and declined totals |
| Customer | `john` | `john123` | Your masked card, balance, your own history, and a top-up form |
| Customer | `jane` | `jane123` | The same, for Jane's card |

A customer can't open the admin page and the admin can't open the customer page; both get a 403. A top-up from the customer page goes through exactly the same System 1 → System 2 path as an API call, so it shows up in the admin view too.

## API

### POST /transaction (System 1)

```json
{
  "card_number": "4123456789012345",
  "pin": "1234",
  "amount": 200,
  "type": "withdraw"
}
```

Approved:
```json
{ "status": "APPROVED", "message": "Transaction approved", "balance": 800.00 }
```
Declined:
```json
{ "status": "DECLINED", "message": "Invalid PIN" }
```

The possible decline reasons, and which system decides each one:

| Situation | Decided by | Message |
|---|---|---|
| A field is missing | System 1 | `card_number is required` (or `pin`, `amount`, `type`) |
| Amount is 0 or negative | System 1 | `Amount must be greater than 0` |
| Type isn't withdraw or topup | System 1 | `Type must be withdraw or topup` |
| Card doesn't start with 4 | System 1 | `Card range not supported` |
| Card not found | System 2 | `Invalid card` |
| Wrong PIN | System 2 | `Invalid PIN` |
| Not enough money (withdraw) | System 2 | `Insufficient balance` |
| System 2 is down | System 1 | `Card system unavailable` |

Approved and declined transactions both come back as HTTP 200, with the outcome in `status`. Broken JSON gets a 400.

### POST /process (System 2)

This takes the same request and gives the same response. System 1 calls it internally, but you can call it directly for testing.

### POST /balance (System 2)

```json
{ "card_number": "4123456789012345" }
```
```json
{ "card_holder": "John Doe", "masked_card_number": "412345******2345", "balance": 1000.00 }
```
An unknown card gets a 404. I put the card number in the body instead of the URL because URLs tend to end up in access logs.

## Trying it with curl

`test.sh` runs every case against System 1 (needs bash; on Windows use Git Bash). A few individual examples:

```bash
# withdraw, approved
curl -X POST http://localhost:8081/transaction -H "Content-Type: application/json" \
  -d '{"card_number":"4123456789012345","pin":"1234","amount":200,"type":"withdraw"}'

# top-up, approved
curl -X POST http://localhost:8081/transaction -H "Content-Type: application/json" \
  -d '{"card_number":"4123456789012345","pin":"1234","amount":100,"type":"topup"}'

# wrong PIN
curl -X POST http://localhost:8081/transaction -H "Content-Type: application/json" \
  -d '{"card_number":"4123456789012345","pin":"0000","amount":100,"type":"withdraw"}'

# card range not supported
curl -X POST http://localhost:8081/transaction -H "Content-Type: application/json" \
  -d '{"card_number":"5123456789012345","pin":"1234","amount":100,"type":"withdraw"}'

# balance straight from System 2
curl -X POST http://localhost:8082/balance -H "Content-Type: application/json" \
  -d '{"card_number":"4123456789012345"}'
```

For Postman, import `postman_collection.json`. It has `system1` and `system2` variables already set, and every case above.

## Tests

```bash
cd system2-card-service && mvn test
cd ../system1-gateway && mvn test
```

Neither service needs to be running for this. System 1's tests replace System 2 with a Mockito mock, so they test validation, routing and the UI on their own.

| Test case from the assessment | Test |
|---|---|
| Successful withdrawal | `CardServiceTest.withdrawWithValidCardAndPinSucceeds` |
| Successful top-up | `CardServiceTest.topupWithValidCardAndPinSucceeds` |
| Invalid card | `CardServiceTest.invalidCardIsDeclined` |
| Invalid PIN | `CardServiceTest.invalidPinIsDeclined` |
| Insufficient balance | `CardServiceTest.insufficientBalanceIsDeclined` |
| PIN hashing and card encryption | `CardServiceTest.pinAndCardNumberAreStoredSecurely` |
| Card starting with 4 is routed | `GatewayTest.cardStartingWith4IsRoutedToSystem2` |
| Unsupported card range | `GatewayTest.unsupportedCardRangeIsDeclined` |
| Super Admin sees all transactions | `GatewayTest.superAdminSeesAllTransactions` |
| Customer sees own transactions and balance | `GatewayTest.customerSeesOwnTransactionsAndBalance` |
| Customer can top up | `GatewayTest.customerCanTopUp` |

### Results

I ran everything on Windows 11 with Java 21 and Maven 3.9.9. Both test suites passed: 6 of 6 in System 2 and 5 of 5 in System 1.

Then I started both services and tried the UI. As `john`, I topped up 100 with PIN 1234 (approved, balance 1000.00 → 1100.00), then tried again with PIN 0000 (declined, Invalid PIN, balance unchanged). Logged in as `admin`, both attempts were listed with the masked card number and the totals: 2 total, 1 approved, 1 declined.

**Super Admin view**

![Super Admin view](screenshots/super-admin-all-transactions.png)

**Customer view**

![Customer view](screenshots/customer-balance-topup.png)

## Security

- **PIN:** stored only as a SHA-256 hash. When a transaction comes in, I hash the PIN that was entered and compare the two hashes. The real PIN is never stored, logged or sent back.
- **Card numbers:** the assessment also asks for cryptography on card storage, so System 2 never stores a plain card number. Each card is kept three ways: AES-256-GCM encrypted (so the bank could recover it), a SHA-256 hash (used to look the card up, since the encrypted value is different every time), and a masked copy like `412345******2345` for display. System 1's log table only ever has the masked number and the hash.
- **Logs:** only the masked card, type, amount and result are logged.
- **Login:** Spring Security form login, passwords hashed with BCrypt, CSRF protection on all forms. The `/transaction` API is excluded from CSRF because it's called by tools, not by a browser session.
- **Top-ups:** the customer's card comes from their login on the server side, not from the form, so a customer can't top up someone else's card.
- **Concurrency:** `CardService.process` is `synchronized`, so two requests on the same card can't both read the old balance.

## Project layout

```
java-banking-poc/
├── system1-gateway/
│   └── src/main/java/com/bank/gateway/
│       ├── client/System2Client.java          calls System 2 over REST
│       ├── config/SecurityConfig.java         login, roles, users
│       ├── config/CustomerDirectory.java      which card belongs to which customer
│       ├── controller/TransactionController.java
│       ├── controller/WebController.java      login, admin and customer pages
│       ├── model/TransactionLog.java
│       ├── service/TransactionService.java    validation, routing, logging
│       └── util/CardUtils.java                SHA-256 and masking
│       (plus templates/ for the HTML pages and GatewayTest.java)
├── system2-card-service/
│   └── src/main/java/com/bank/cardservice/
│       ├── config/DataLoader.java             loads the sample cards
│       ├── controller/CardController.java     /process and /balance
│       ├── model/Card.java
│       ├── security/CryptoService.java        SHA-256, AES-GCM, masking
│       └── service/CardService.java           card, PIN and balance checks
│       (plus CardServiceTest.java)
├── screenshots/
├── postman_collection.json
└── test.sh
```

## If this were going to production

- The AES key would come from a vault or HSM, not `application.properties`.
- PINs would be handled with HSM-based PIN blocks. A 4-digit PIN hashed with SHA-256 only has 10,000 possibilities.
- The System 1 → System 2 call would be authenticated (mTLS or an API key).
- I'd add a PIN retry limit and lock per card instead of one lock for everything.
