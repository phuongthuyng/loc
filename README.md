# Lộc

[![CI](https://github.com/phuongthuyng/loc/actions/workflows/ci.yml/badge.svg)](https://github.com/phuongthuyng/loc/actions/workflows/ci.yml)

Digital banking and payment platform for the Vietnamese market: a mobile app and a website for customers, a portal for shops, a portal for the employees of the bank, and the backend behind them. The backend covers customer accounts, a double-entry ledger, money transfers, a payment gateway for shops, daily payouts, reconciliation with the bank statement, debit cards, savings, a wallet, bill payments, shared expenses, paying later, and spending reports. Everything that reaches another bank or a card terminal goes through a bank simulator that can reject, delay, lose or repeat its answers. No real money or real bank is involved.

![Home, transfer, QR code and card screens of the mobile app](docs/screenshots/app.png)

![Overview page of the website](docs/screenshots/overview.png)

![Overview page of the shop portal](docs/screenshots/shop.png)

![Reconciliation page of the staff portal](docs/screenshots/staff.png)

![Transfer flow](docs/diagrams/05-luong-chuyen-tien.png)

## Features

- **Accounts:** registration in the app with a phone number, a one-time code and a citizen card, PIN login, rotating refresh tokens, balance and statement.
- **Ledger:** every movement is a balanced journal entry. PostgreSQL triggers refuse unbalanced entries and any change to past ones.
- **Transfers inside Lộc:** settled in one database transaction.
- **Transfers to other banks:** the money is put on hold, sent through Kafka, and booked only when the bank confirms.
- **No double payments:** a repeated `Idempotency-Key` returns the first result; the same key with different content is refused.
- **Unclear answers:** a timeout becomes `UNKNOWN`, never `FAILED`. The hold stays while the worker asks the bank again with the same reference.
- **Wallet:** a second balance for daily spending, topped up from the account or from a linked bank. A payment that the wallet cannot cover asks for another source, it never takes the rest from the account by itself.
- **Bills and phone top-up:** the money is held until the provider confirms. Bills can pay themselves up to a limit that the customer sets.
- **Shared expenses:** debts between members are netted, so a group always settles with fewer payments than it has members. A cash payment counts once the receiver confirms it. Friends without an account can see the expenses through an invitation link.
- **Paying later:** a small loan for shopping in one, three or six installments. The shop is paid at once and the debt has its own ledger account. The limit comes from income, account history and a simulated credit bureau. A refund lowers the debt from the last installment backwards.
- **Vouchers and cashback:** the bank carries the discount in its own ledger account, and a refund cancels cashback that was not paid out yet.
- **Signed callbacks:** HMAC-SHA256, a five-minute time window, duplicate detection and an amount check.

### Mobile app

- **Screens:** opening an account, home, transfers, saved recipients, QR scanner, own QR code, transactions with search, cards, savings, jars, wallet, bills, phone top-up, vouchers, shared expenses, paying later, spending, budgets, disputes, notifications, profile and security. In Vietnamese, for Android and iOS.
- **Sign-in:** the phone remembers the customer and asks for the PIN only. Fingerprint or face unlock is optional, and moving money still needs the PIN. The app locks after five minutes without use.
- **On the phone:** the PIN is never stored. The refresh token goes into the keychain or keystore only while biometric unlock is on. PINs and transfer amounts are typed on the app's own keys.
- **Scanner:** reads VietQR codes and the payment links of shops, from the camera, a picture or the clipboard. A link that finds the app locked opens after the sign-in.
- **Card number:** shown for 30 seconds, hidden from screenshots, and gone as soon as the app leaves the screen.
- **Opening an account:** a one-time code, photos of both sides of the citizen card and of the face, a check of the details, then a PIN. A forgotten PIN is replaced the same way.
- **Approvals:** transfers, orders and sign-ins that start on the website can be approved on the phone.
- **Devices:** a list of where the account is signed in, with a remote sign-out. Changing the PIN signs all other devices out.

### Website

- **New customers:** the website sends them to the app, where the citizen card can be read.
- **Customer pages:** overview, statement with CSV download, transfers, VietQR code to receive money, cards, savings, jars, spending and budgets, for desktop and mobile. In Vietnamese.
- **Shop portal:** sales of the week, orders with refunds, payment links, payouts, API keys, webhook log and staff. Each role only sees the pages it may use.
- **Checkout page:** a shop sends its buyer to `/pay/{id}` to pay by VietQR, from a Lộc account or in installments.
- **Session:** the browser only holds `HttpOnly` cookies. The Next.js server adds the token, renews it once for all waiting requests, forwards a fixed list of API paths and refuses writes from other sites.
- **Lost answers:** if the result of a payment did not arrive, sending the form again reuses the same `Idempotency-Key`.

### Staff portal

- **Pages:** overview, applications of customers and shops, customers, shops and their payouts, transfers, journal, disputes, approvals, reconciliation, audit log and staff. In Vietnamese.
- **By role:** the menu and the buttons follow the permissions of the employee, and the API checks each of them again.
- **Two people:** a risky step only sends a request. Its author can withdraw it, but only another admin can approve it.
- **Session:** an `HttpOnly`, `SameSite=Strict` cookie that ends after 15 minutes without use. nginx serves the static files and forwards nothing but the staff API.
- **New employees:** a one-time invitation code, a password of their own, and a QR code for the authenticator app.

### Identity checks

- **Automatic or by hand:** a face that matches the card by at least 90% passes. Anything less certain, and every name on the watchlist, waits for an employee.
- **Photos:** encrypted in the database, shown only to the employees who review them, and every look is written to the audit log.
- **Guessing:** a one-time code ends after a few wrong tries, and simple PINs are refused.
- **Simulated:** no text message is sent and no real identity provider is asked. The demo shows the code on the screen, and the last two digits of the card number choose the result.

### Cards

- **Virtual debit cards:** up to five per customer. The number is encrypted, the security code is never stored, and both are shown only after the PIN.
- **Hold, then capture:** an approved payment holds the money. The shop takes it later, takes less, or lets it go, and a forgotten hold ends after seven days.
- **Limits:** each channel (online, store, ATM) can be turned off or limited per day. Payments sent at the same moment can never pass the limit together. Raising a limit needs the PIN, lowering it does not.
- **Lost or guessed:** a card can be frozen or replaced at once, and five wrong codes freeze it.

### Savings

- **Term deposits:** 1, 3, 6 or 12 months, paid out or renewed on the last day. A renewed term starts on the day the last one ended and gets the rate of that day, even if the worker was down. Closing early pays 0.1% a year.
- **Jars:** money put aside for a goal, by hand, every month, or by rounding each payment up to the next 10,000 VND.

### Spending

- **Categories:** card and shop payments are sorted by merchant code or name. A customer can correct one and have the choice remembered. Transfers to people and cash are shown apart.
- **Budgets:** an amount per category and month, with a warning from 80%. Past months keep the budget they had.
- **Built from events:** the reports read Kafka events behind the payments, so they can lag a little but never slow a payment down. Repeated or late events give the same result.

### Payment gateway

- **Shops:** four roles (owner, manager, accountant, staff) checked on every request. API keys are stored as hashes, shown once, and can be revoked at once.
- **Payments:** one payment per order, paid by VietQR or from a Lộc account. A new try has to wait until the previous one is known to have failed.
- **Fees:** the shop receives the amount minus the fee, booked in the same journal entry.
- **Payment links:** a link stays open from five minutes to 30 days, and can be closed and opened again without a second payment.
- **Refunds:** partial or full, held in the shop's wallet until the bank confirms. Refunds sent at the same time can never exceed the payment together.
- **Late money:** if the bank confirms a try it had already refused, the money is booked as owed to the payer and the shop is not paid twice.
- **Webhooks:** signed with HMAC-SHA256, tried up to five times over about two and a half hours, with a log of every try and a manual resend. Addresses inside private networks are refused.

### Payouts to shops

- **Daily payout:** sales minus fees, refunds and corrections. Money paid through a bank counts only after the bank statement has shown it.
- **Automatic or not:** payouts below 100,000,000 VND go out by themselves. Larger ones, and those of a shop with an open mismatch, need two employees.
- **Never paid twice:** a payment, refund or correction can belong to one payout only, enforced by the database. An order the bank lost is sent again with the same reference, at most three times.
- **Failed payouts:** the money returns to the shop's wallet. A new try needs two employees and gets a new reference.

### Reconciliation

Every day after 06:00 the worker compares the bank statement with the orders and the ledger. What agrees is cleared. Everything else becomes an open item, and no past entry is ever changed:

| Result | Meaning | Possible fix, after a second person agrees |
| --- | --- | --- |
| `LEDGER_ONLY` | Booked by Lộc, not on the statement | Reverse the transfer, or book the difference |
| `BANK_ONLY` | On the statement, no matching order | Book the difference |
| `AMOUNT_DIFFERS` | Both have it with different amounts | Book the difference |
| `NO_ANSWER` | No result from the bank for 24 hours | Mark as failed and release the money |

### Staff

- **Sign-in:** password and a six-digit authenticator code. A code works once, and five wrong tries lock the account for 15 minutes.
- **Roles:** support, operations, application reviewer, fraud analyst, accountant and admin. The role is read on every request, so a change works at once.
- **Two people for risky actions:** suspending a shop, large payouts, corrections, reversals and role changes. Nobody can approve their own request.
- **Audit log:** who did what, when and why, including refused attempts. The database rejects changes to it.
- **Disputes:** a customer questions a transfer, an employee looks into it, and a transfer inside Lộc can be reversed with an opposite journal entry if the receiver still has the money.

## Transfer states

| From | To |
| --- | --- |
| `CREATED` | `PROCESSING`, `FAILED` |
| `PROCESSING` | `PENDING`, `SUCCEEDED`, `FAILED`, `UNKNOWN` |
| `PENDING` | `SUCCEEDED`, `FAILED`, `UNKNOWN` |
| `UNKNOWN` | `SUCCEEDED`, `FAILED` |
| `SUCCEEDED` | `REVERSED`, only by two employees |

A payment try and a refund use `PROCESSING`, `UNKNOWN`, `SUCCEEDED` and `FAILED` with the same rule: no answer is not a failure.

## Webhook signature

```
Loc-Signature: t=<unix time>,v1=<hex HMAC-SHA256 of "t.body" with the webhook secret>
```

| Event | Sent when |
| --- | --- |
| `payment.succeeded` | The order is paid |
| `payment.failed` | The order expired without being paid |
| `refund.succeeded` | The bank confirmed the refund |
| `refund.failed` | The bank refused it and the money is back in the wallet |
| `settlement.paid` | The bank confirmed the payout |
| `settlement.failed` | The payout failed and the money is back in the wallet |

## Tech

Java 21, Spring Boot 4.1, Spring Modulith, PostgreSQL 18, Kafka 4.2, Flyway, Testcontainers, Docker Compose, GitHub Actions.

Website: Next.js 16, React 19, TypeScript, Tailwind CSS 4, SWR, Vitest, Playwright.

Mobile app: Expo SDK 58, React Native 0.88, Expo Router, TypeScript, SWR, Vitest, Playwright.

Staff portal: React 19, Vite 8, React Router 8, TypeScript, Tailwind CSS 4, SWR, nginx.

The backend is one application split into modules (`identity`, `kyc`, `corebanking`, `ledger`, `transaction`, `payee`, `paymentgateway`, `weborder`, `reconciliation`, `dispute`, `card`, `savings`, `wallet`, `offers`, `billing`, `groups`, `paylater`, `finance`, `notification`, `staff`, `backoffice`, `bank`, `outbox`), and a test checks that modules only use each other's public types. The same image runs as the API and as the worker.

## Run

Requires Docker.

```sh
cp .env.example .env
docker compose up --build --wait
```

The website is at http://localhost:3000, the staff portal at http://localhost:3001 and the API documentation at http://localhost:8080/docs. Set `LOC_WEB_PORT`, `LOC_ADMIN_PORT` and `LOC_PORT` in `.env` to use other ports.

### Mobile app on a phone

It runs in Expo Go on a phone in the same network:

```sh
cd mobile && npm ci && npm start
```

Its development server passes API requests on to `API_URL`, which is http://localhost:8080 unless set. A release build needs `EXPO_PUBLIC_API_URL`.

These exist only when `LOC_DEMO_ENABLED` is true:

- `POST /api/v1/demo/deposits` adds test money to an account.
- `POST /api/v1/demo/merchants/{id}/approval` lets an owner approve their own shop. The shop portal has a button for it.
- One employee per role and a second admin, all with the password in `LOC_DEMO_STAFF_PASSWORD`: `quan.do`, `thao.hoang` (admins), `chi.le` (operations), `trang.phan` (reviewer), `bao.tran` (fraud), `my.nguyen` (accountant) and `anh.ta` (support), each `@loc.example`. `GET /api/v1/staff/auth/demo-code?email=` returns the current code, and the sign-in page of the staff portal fills it in.
- Reconciliation can be started for the current day, which also starts the payouts.

`compose.yaml` also sets `LOC_PAY_LATER_MIN_MONTHS` to 0, so a new customer can get a pay-later limit without three months of history.

The last two digits of the receiving account number choose how the simulated bank behaves. For VietQR payments and refunds it is the last two digits of the amount:

| Ends with | Bank behaviour | Final state |
| --- | --- | --- |
| `01` | Rejects at once | `FAILED` |
| `02` | Accepts, then rejects by callback | `FAILED` |
| `03` | Pays, never calls back | `SUCCEEDED` |
| `04` | Pays, answers after the timeout | `SUCCEEDED` |
| `05` | Loses the first request | `SUCCEEDED` |
| `06` | Sends the same callback twice | `SUCCEEDED`, booked once |
| `07` | Pays, but the statement shows 1,000 less | `SUCCEEDED`, then `AMOUNT_DIFFERS` |
| `08` | Pays, but it is missing from the statement | `SUCCEEDED`, then `LEDGER_ONLY` |
| `09` | Pays, but the statement shows it twice | `SUCCEEDED`, then `BANK_ONLY` |
| other | Accepts, then confirms by callback | `SUCCEEDED` |

The simulator is also the card terminal, on port 18090 (`LOC_BANK_PORT`). `channel` is `ONLINE`, `STORE` or `ATM`:

```sh
curl http://localhost:18090/card-payments -H 'Content-Type: application/json' -d '{"cardNumber": "...", "expiry": "...",
  "securityCode": "...", "channel": "ONLINE", "merchantName": "Highlands Coffee", "categoryCode": "5814", "amount": 59000}'
```

An approved payment is captured a moment later. With an amount ending in `02` the shop gives up and the hold is released, and with `03` it never comes back. `POST /card-payments/{networkRef}/refunds` returns money.

## Test

Requires Java 21, Maven, Node.js 22 and Docker.

```sh
mvn -f backend/pom.xml verify
mvn -f bank-simulator/pom.xml verify
cd web && npm ci && npm test
npx playwright install chromium && npm run e2e
cd ../admin && npm ci && npm test && npm run e2e
cd ../mobile && npm ci && npm test && npm run build:web && npm run e2e
```

The Playwright tests need the running stack. Those of the mobile app use its web build at the size of a phone, so the camera, biometric unlock and secure storage are not covered by them. The backend tests run against real PostgreSQL and Kafka containers. One of them sends 100 transfers at once from an account that can pay for 14, and checks that exactly 14 succeed. Another sends 20 refunds at once for a payment that allows three, and a third closes the same day of a shop 20 times and checks that it is paid once.

## Design

[docs/diagrams](docs/diagrams) holds the architecture, database and flow diagrams, in Vietnamese. They describe the whole planned platform. Fraud alerts, exchange rates and fees are not built yet.
