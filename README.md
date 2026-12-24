# Lộc

[![CI](https://github.com/phuongthuyng/loc/actions/workflows/ci.yml/badge.svg)](https://github.com/phuongthuyng/loc/actions/workflows/ci.yml)

Backend of a digital banking and payment platform for the Vietnamese market. It currently covers customer accounts, a double-entry ledger and money transfers. Transfers to other banks go through a bank simulator that can reject, delay, lose or repeat its answers. No real money or real bank is involved.

![Transfer flow](docs/diagrams/05-luong-chuyen-tien.png)

## Features

- **Accounts:** registration by phone number, PIN login, rotating refresh tokens, balance and statement.
- **Ledger:** every movement is a balanced journal entry. PostgreSQL triggers refuse unbalanced entries and any change to past ones.
- **Transfers inside Lộc:** settled in one database transaction.
- **Transfers to other banks:** the money is put on hold, sent through Kafka, and booked only when the bank confirms.
- **No double payments:** a repeated `Idempotency-Key` returns the first result; the same key with different content is refused.
- **Unclear answers:** a timeout becomes `UNKNOWN`, never `FAILED`. The hold stays while the worker asks the bank again with the same reference.
- **Signed callbacks:** HMAC-SHA256, a five-minute time window, duplicate detection and an amount check.

## Transfer states

| From | To |
| --- | --- |
| `CREATED` | `PROCESSING`, `FAILED` |
| `PROCESSING` | `PENDING`, `SUCCEEDED`, `FAILED`, `UNKNOWN` |
| `PENDING` | `SUCCEEDED`, `FAILED`, `UNKNOWN` |
| `UNKNOWN` | `SUCCEEDED`, `FAILED` |

## Tech

Java 21, Spring Boot 4.1, Spring Modulith, PostgreSQL 18, Kafka 4.2, Flyway, Testcontainers, Docker Compose, GitHub Actions.

The backend is one application split into modules (`identity`, `corebanking`, `ledger`, `transaction`, `outbox`), and a test checks that modules only use each other's public types. The same image runs as the API and as the worker.

## Run

Requires Docker.

```sh
cp .env.example .env
docker compose up --build --wait
```

The API documentation is at http://localhost:8080/docs. Set `LOC_PORT` in `.env` to use another port. `POST /api/v1/demo/deposits` adds test money to an account; it exists only when `LOC_DEMO_ENABLED` is true.

The last two digits of the receiving account number choose how the simulated bank behaves:

| Ends with | Bank behaviour | Final state |
| --- | --- | --- |
| `01` | Rejects at once | `FAILED` |
| `02` | Accepts, then rejects by callback | `FAILED` |
| `03` | Pays, never calls back | `SUCCEEDED` |
| `04` | Pays, answers after the timeout | `SUCCEEDED` |
| `05` | Loses the first request | `SUCCEEDED` |
| `06` | Sends the same callback twice | `SUCCEEDED`, booked once |
| other | Accepts, then confirms by callback | `SUCCEEDED` |

## Test

Requires Java 21, Maven and Docker.

```sh
mvn -f backend/pom.xml verify
mvn -f bank-simulator/pom.xml verify
```

The backend tests run against real PostgreSQL and Kafka containers. One of them sends 100 transfers at once from an account that can pay for 14, and checks that exactly 14 succeed.

## Design

[docs/diagrams](docs/diagrams) holds the architecture, database and flow diagrams, in Vietnamese. They describe the whole planned platform, including the payment gateway, payouts, cards and savings, which are not built yet.
