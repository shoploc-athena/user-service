# user-service

Accounts, authentication and loyalty service of the ShopLoc platform.

## Status

Skeleton only: the Spring Boot project builds and exposes the Actuator health endpoint. Business features will be added in later iterations.

## Tech stack

- Java 21
- Spring Boot (Web, Actuator)
- Maven (wrapper included)

## Prerequisites

- JDK 21
- Git

## Build and test

```bash
./mvnw -B verify
```

## Run locally

```bash
./mvnw spring-boot:run
```

The service listens on port 8080 by default. Check that it is up:

```bash
curl http://localhost:8080/actuator/health
```

Expected response: `{"status":"UP"}`

## Merchant Registration

`POST /api/users/merchants` (public endpoint) with `{ "email": "...", "password": "...", "firstName": "...", "lastName": "...", "storeName": "...", "storeAddress": "..." }`.

**Request validation:**
- `email`: required, valid email format, max 255 chars. Trimmed and lowercased before storage.
- `password`: required, 12–72 chars. UTF-8 encoding must not exceed 72 bytes.
- `firstName`, `lastName`: required, max 100 chars each.
- `storeName`: required, max 150 chars.
- `storeAddress`: required, max 255 chars.

**Responses:**
- `201`: `{ requestId, status: "PENDING" }` — merchant account created, pending association approval.
- `400`: validation error (see `errors` array with field names and messages).
- `409`: email already exists, `code` = `EMAIL_ALREADY_EXISTS`.

The email is trimmed and lowercased on both registration and login for consistency. Invalid email formats (e.g., with leading/trailing spaces) are rejected at validation layer.

## Authentication

`POST /api/users/auth/login` with `{ "email": "...", "password": "..." }`.

* `200`: `{ accessToken, tokenType: "Bearer", expiresIn }` (`expiresIn` in seconds)
* `401`: wrong email or password (same answer in both cases)
* `403`: account not allowed to log in, with `code` = `ACCOUNT_PENDING` (for a merchant: also
  `merchantRequestStatus` and `refusalReason`) or `ACCOUNT_DISABLED`

The token is signed with HS256 and carries `sub`, `city`, `role`, `permissions`, `iat`, `exp`.

Required environment variables (the service refuses to start without them):

| Variable | Description |
|---|---|
| `JWT_SECRET` | Secret shared by all services, at least 32 bytes. Never commit it. |
| `CITY` | City of this instance, written in every token and checked on each request. |
| `JWT_EXPIRATION_MINUTES` | Optional, 15 by default. |

## Merchant Subscription Request Validation

Association agents with the `VALIDATE_MERCHANTS` permission can list and review merchant subscription requests.

### List merchant requests

`GET /api/users/merchant-requests?status=PENDING&page=0&size=20`

**Query parameters:**
- `status` (optional, default: `PENDING`): filter by status — `PENDING`, `ACCEPTED`, or `REFUSED`
- `page` (optional, default: 0): page number (0-indexed)
- `size` (optional, default: 20): items per page, capped at 50

**Responses:**
- `200`: paginated list of merchant requests (sorted by creation date, oldest first)
- `401`: unauthorized — no valid JWT
- `403`: forbidden — missing `VALIDATE_MERCHANTS` permission

**Response fields (per request):**
- `id`: UUID of the subscription request
- `firstName`, `lastName`: merchant's name
- `storeName`: name of the store
- `storeAddress`: store address
- `status`: current status (`PENDING`, `ACCEPTED`, `REFUSED`)
- `createdAt`: request creation timestamp
- `reviewedAt`: review timestamp (null if not yet reviewed)
- `refusalReason`: reason for refusal if status is `REFUSED` (null otherwise)

No sensitive data (email, password hash) is ever exposed.

**Example:**
```bash
curl -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/api/users/merchant-requests?status=PENDING&size=20"
```

### Get merchant request detail

`GET /api/users/merchant-requests/{id}`

**Responses:**
- `200`: request details (same fields as list endpoint)
- `401`: unauthorized — no valid JWT
- `403`: forbidden — missing `VALIDATE_MERCHANTS` permission
- `404`: request not found

**Example:**
```bash
curl -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/api/users/merchant-requests/550e8400-e29b-41d4-a716-446655440000"
```

## First association account initialization

On first startup, the service automatically creates the association admin account if the following environment variables are provided:

- `ASSOCIATION_ADMIN_EMAIL`: email of the association admin
- `ASSOCIATION_ADMIN_PASSWORD`: password (minimum 12 characters required)

**Important:** These variables must never be committed. Set them in your local `.env` file or via your deployment platform. See [shoploc-infra documentation](https://github.com/shoploc-athena/shoploc-infra) for setup instructions.

Example:
```bash
export ASSOCIATION_ADMIN_EMAIL="admin@association.local"
export ASSOCIATION_ADMIN_PASSWORD="SecurePassphrase123!"
./mvnw spring-boot:run
```

The account is created once and never modified on subsequent startups. If the credentials are absent or the password is too short, no account is created and the service starts normally.

## Branching and commits

- `main`: release branch only.
- `develop`: integration branch (default).
- `feature/GLOP-xx-short-description`: one branch per Jira ticket.
- Commit messages follow Conventional Commits and include the ticket, for example `feat(user): add health check [GLOP-12]`.

All changes go through a pull request with one approval.

## Part of ShopLoc

This repository is one microservice of the ShopLoc platform, under the `shoploc-athena` organization.
