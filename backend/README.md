# TripMate Backend

Backend API for the Login and Register screens in `frontend/App.tsx`. The Android development build calls this backend for Google sign-in, email/password login, registration, and email OTP verification.

## Formatting and backend checks

Java sources use google-java-format 1.37.0 with AOSP indentation. From the repository root, run `python scripts/format-backend.py` to format or add `--check` to verify. Set Java 26 in `JAVA_HOME`, or pass `--java-home`. The script verifies the official formatter's SHA-256 and caches it under ignored `outputs/tools`; the application has no formatter runtime dependency.

Use `scripts/test-trips.ps1` for the full PostgreSQL regression suite. It creates disposable databases with random passwords, restores process environment variables and removes its containers. `-Tests 'SocialPersistenceTest,QueryEfficiencyTest'` selects targeted tests. Profile/avatar tests also accept `PROFILE_TEST_DATABASE_PASSWORD`; the script and CI no longer require trust authentication.

The backend CI checks formatting, runs Maven verify against dedicated PostgreSQL services and rejects skipped tests. Refactoring details and measured query counts are in [BACKEND_REFACTOR_PLAN.md](../docs/BACKEND_REFACTOR_PLAN.md).

For `prod`, configure a private `JWT_SECRET` of at least 32 characters. The public development fallback and logging OTP sender are rejected. SMTP defaults to 5-second connection/read/write timeouts; override with `MAIL_CONNECTION_TIMEOUT_MS`, `MAIL_READ_TIMEOUT_MS` and `MAIL_WRITE_TIMEOUT_MS` if needed.

## Local email configuration

`scripts/run-backend.ps1` reads email settings directly from `backend/.env`:

```dotenv
EMAIL_MODE=smtp
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=your-gmail-address@gmail.com
MAIL_PASSWORD=YOUR_GMAIL_APP_PASSWORD
MAIL_FROM=your-gmail-address@gmail.com
```

These settings take precedence over `personal/gmail-smtp.env`. Use `EMAIL_MODE=log`
for development OTPs in the terminal. SMTP mode requires all five `MAIL_*` fields;
incomplete configuration stops startup. Restart the backend after changes.
The helper also reads `SERVER_PORT`, `DATABASE_URL`, `DATABASE_USERNAME` and
`DATABASE_PASSWORD` from this file. It does not start a local database.

## Database (shared Supabase)

The team shares one Supabase PostgreSQL database. Flyway creates and upgrades the schema
when the backend starts; never edit an applied migration, add a new `V<n>` instead.
Use the **Session pooler** (port 5432) from the dashboard's Connect panel, not the
transaction pooler (port 6543), which Flyway and JDBC prepared statements do not support.

```dotenv
DATABASE_URL=jdbc:postgresql://<pooler-host>:5432/postgres?sslmode=require
DATABASE_USERNAME=postgres.<project-ref>
DATABASE_PASSWORD=<database password, share privately>
```

## Stack

- Java 26
- Spring Boot 4.1.1 and Spring Security 7.1.1
- PostgreSQL with Flyway migrations and Hibernate `ddl-auto=validate`
- JWT access tokens (15 minutes by default) and rotating, hashed refresh tokens (30 days by default)
- Google ID token verification through the Google API client
- Resend SMTP in production; a logging sender is used locally so no email provider is required

The version choices are recorded in `pom.xml`. Use the Maven Wrapper so the Maven version is consistent:

```powershell
cd backend
.\mvnw.cmd test
.\mvnw.cmd spring-boot:run
```

## Database

The default local connection matches `backend/database/DBEAVER_LOCAL.md`:

| Variable | Default | Purpose |
| --- | --- | --- |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5433/tripmate_erd` | PostgreSQL JDBC URL |
| `DATABASE_USERNAME` | `tripmate` | Database user |
| `DATABASE_PASSWORD` | empty | Set locally; never commit it |

Flyway applies `src/main/resources/db/migration/V1__identity.sql` and `V2__password_reset.sql`. The second migration adds password reset challenges without changing existing identity data.

## Push notifications (FCM)

The backend pushes new chat messages, incoming friend requests and accepted requests through Firebase Cloud Messaging. Without credentials it logs `Push disabled` and keeps running.

1. Get the Firebase service account JSON for project `tripmate-52045` from the team over a private channel. It is a secret: never commit it. `backend/secrets/` is Git-ignored.
2. Set `FIREBASE_CREDENTIALS_PATH` in `backend/.env` to the file path.
3. Start with `./scripts/run-backend.ps1`. Running `mvnw` directly does not read `backend/.env`, so the variable is not loaded.
4. The startup log should contain `Push enabled: Firebase credentials loaded`.

The app and the backend must use the same Firebase project, because a device token can only be used with the credentials of the project that issued it. Device tokens live in the shared database, so the backend that handles a message is the one that sends its push.

## Environment

Copy values into the process environment rather than committing a secret:

| Variable | Default | Notes |
| --- | --- | --- |
| `JWT_SECRET` | development placeholder | Use a random value of at least 32 characters outside local development |
| `ACCESS_TOKEN_TTL` | `15m` | TripMate access token lifetime |
| `REFRESH_TOKEN_TTL` | `30d` | Refresh token family lifetime |
| `EMAIL_MODE` | `log` | Set `smtp` for Gmail or Resend SMTP |
| `MAIL_HOST` | `smtp.resend.com` | Resend SMTP host |
| `MAIL_PORT` | `587` | STARTTLS port |
| `MAIL_USERNAME` | `resend` | Resend SMTP username |
| `MAIL_PASSWORD` | empty | Resend API key/password, supplied through secret storage |
| `MAIL_FROM` | `no-reply@tripmate.local` | Verified sender in production |
| `GOOGLE_WEB_CLIENT_ID` | empty | OAuth web client ID used as the ID token audience |
| `FIREBASE_CREDENTIALS_PATH` | empty | Path to the Firebase service account JSON used for chat push (FCM). Empty disables push; never commit the file |

With `EMAIL_MODE=log`, the backend logs the recipient, expiry and OTP for local development only. It must not be enabled in a shared or production environment.

For local Gmail SMTP, run `./scripts/setup-gmail-smtp.ps1` from the repository root in PowerShell. It prompts once for a Gmail App Password and saves the sender address and password in the Git-ignored `personal/gmail-smtp.env`. Later `./scripts/run-backend.ps1` calls automatically load that file and enable Gmail SMTP. Use `-Email address@gmail.com` for another sender, or `-Replace` to rotate the stored App Password. Do not commit or share the file. If the file is absent, the backend helper retains `EMAIL_MODE=log` and prints development OTP codes to its terminal.

## Friend API

Authenticated `GET /api/v1/users/lookup-by-phone?phone=...` and `GET /api/v1/users/lookup?friendCode=...` return only user ID, display name, avatar media ID, and current relationship (`NONE`, `SELF`, `FRIEND`, `INCOMING_PENDING`, or `OUTGOING_PENDING`). `GET /api/v1/users/me/friend-code` returns the current user's code and QR payload. Phone numbers are unique after formatting and Vietnam `+84`/`0` normalization, but are not SMS verified. Flyway V5 rejects existing normalized duplicates; resolve them before deployment.

`POST /api/v1/friend-requests` takes `recipientId` and optional `message` (at most 500 characters). A repeated request in either direction returns the existing pending request; it never auto-accepts. `GET /api/v1/friend-requests?direction=INCOMING|OUTGOING` lists requests (default `status=PENDING`). `POST /api/v1/friend-requests/{requestId}/accept|reject|cancel` processes a request with role checks and repeat-safe results. `GET /api/v1/friends` lists friends; `DELETE /api/v1/friends/{userId}` removes a friendship. Lists use `limit` and an opaque `cursor`. Flyway V6 creates the social tables. Phone/code lookup and friend-request creation are rate limited per user.

## Direct messaging API

Five authenticated REST operations are implemented under `/api/v1/direct-conversations`: POST opens/reuses a conversation with a current friend, GET lists conversations, GET/POST `/{id}/messages` reads/sends text, and PUT `/{id}/read` advances the caller's read sequence. Sending supports `clientMessageId` retries, messages use contiguous string sequences, and unread counts exclude outgoing messages. Unfriend preserves history but blocks sending. Flyway V7 adds the chat tables. Frontend integration uses these APIs and native WebSocket/STOMP at `/ws` for realtime events; groups, push and attachments remain outside this slice. See [API examples and PostgreSQL test instructions](../docs/api/DIRECT_MESSAGING.md).

WebSocket authenticates bearer tokens in STOMP CONNECT and permits only `/user/queue/events`. Committed message/read events go to both participants; SEND and other destinations are rejected. Account/device binding is checked before delivery and for idle sessions. The simple broker supports one backend instance; reverse proxies must forward WebSocket Upgrade at `/ws`. Reconnect recovery reads durable history through REST. No additional database migration is needed for WebSocket. Integration tests run an isolated server with real STOMP clients and storage/auth doubles; they do not touch application accounts.

## Authentication API

Base URL: `http://localhost:8080/api/v1`.

1. `POST /auth/register` accepts `email`, `password`, `displayName`, `phone`, and `installationId`. It returns `202` with `verificationId`, `expiresAt`, and `resendAvailableAt`; the OTP expires after three minutes. A new request for the same email replaces an unfinished challenge. It does not create a user or session yet.
2. `POST /auth/register/verify` accepts `verificationId` and the six digit `otp`. A correct, unexpired code is single-use. It returns `201` with the TripMate access token, refresh token, device ID, and profile.
3. `POST /auth/register/resend` accepts `verificationId`. Resends only after the cooldown and rotates the stored OTP hash.
4. `POST /auth/register/cancel` accepts `verificationId` and deletes an unfinished challenge. Missing or already completed challenges are safe no-ops. Expired challenges are also removed by a periodic cleanup job.
5. `POST /auth/login` accepts email/password and `installationId`. Manual accounts can log in only after email verification.
6. `POST /auth/google` accepts a Google `idToken` and `installationId`. The backend verifies the token signature, audience, issuer, expiry, subject and `email_verified`, then issues TripMate tokens. If the verified Google email matches an active manual account, the Google identity is linked to that user ID without changing its password or phone. An account already linked to a different Google subject returns `GOOGLE_IDENTITY_CONFLICT`.
7. `POST /auth/refresh` rotates a single-use refresh token. Reuse revokes the whole token family.
8. `POST /auth/logout` requires the bearer access token, revokes refresh tokens for the current device and increments its binding version.
9. `GET /users/me` requires the bearer access token and returns the profile, including `phone` when available.
10. `POST /auth/password-reset/request` accepts an existing account `email`, sends a six digit OTP, and returns `resetId`, `expiresAt`, and `resendAvailableAt`. Unknown emails return `EMAIL_NOT_FOUND`; repeat requests within the cooldown return `OTP_RESEND_TOO_SOON`.
11. `POST /auth/password-reset/confirm` accepts `resetId`, `otp`, and `newPassword` (8–128 characters). A valid OTP is single-use, changes the password, and invalidates all prior access and refresh tokens. The user must log in again.
12. `POST /auth/change-password` requires a bearer access token and accepts `currentPassword` and `newPassword`. The user is taken from the authenticated session. It verifies the current password, rejects unchanged passwords, hashes the new password, and invalidates all device bindings and refresh tokens in one transaction. Returns `204`; log in again afterwards. New passwords require 8–128 characters and at most 72 UTF-8 bytes (BCrypt limit). Errors include `CURRENT_PASSWORD_INCORRECT`, `PASSWORD_UNCHANGED`, `PASSWORD_TOO_LONG`, and `PASSWORD_CHANGE_UNAVAILABLE` for Google accounts without a known local password. Attempts use the existing auth rate limit.

Successful JSON responses use `{ "data": ..., "requestId": ... }`; errors use `{ "requestId": ..., "error": { "code", "message", "details", "context" } }`. The complete wire contract and examples are in [`docs/api/openapi.json`](../docs/api/openapi.json).

## Local request examples

```powershell
$base = "http://localhost:8080/api/v1"
$installationId = "00000000-0000-4000-8000-000000000002"

$register = Invoke-RestMethod "$base/auth/register" -Method Post -ContentType "application/json" -Body (@{
  email = "an@example.test"
  password = "Demo-only-password-123!"
  displayName = "Nguyen An"
  phone = "+84901234567"
  installationId = $installationId
} | ConvertTo-Json)

# Read the OTP from the backend log (EMAIL_MODE=log) or the recipient inbox (SMTP).
$otp = Read-Host 'Enter the received OTP'
$session = Invoke-RestMethod "$base/auth/register/verify" -Method Post -ContentType "application/json" -Body (@{
  verificationId = $register.data.verificationId
  otp = $otp
} | ConvertTo-Json)

Invoke-RestMethod "$base/auth/register/resend" -Method Post -ContentType "application/json" -Body (@{
  verificationId = $register.data.verificationId
} | ConvertTo-Json)

$login = Invoke-RestMethod "$base/auth/login" -Method Post -ContentType "application/json" -Body (@{
  email = "an@example.test"
  password = "Demo-only-password-123!"
  installationId = $installationId
} | ConvertTo-Json)

$google = Invoke-RestMethod "$base/auth/google" -Method Post -ContentType "application/json" -Body (@{
  # For a real request, use the ID token returned by the mobile Google SDK.
  idToken = "<google-id-token-from-mobile>"
  installationId = $installationId
} | ConvertTo-Json)

$rotated = Invoke-RestMethod "$base/auth/refresh" -Method Post -ContentType "application/json" -Body (@{
  refreshToken = $session.data.refreshToken
} | ConvertTo-Json)

$headers = @{ Authorization = "Bearer $($session.data.accessToken)" }
Invoke-RestMethod "$base/users/me" -Headers $headers
Invoke-RestMethod "$base/auth/logout" -Method Post -Headers $headers
```

The registration screen can model the API states as: `202` = show the OTP form and countdown, `422 OTP_INVALID` = keep the form and show an inline error, `410 OTP_EXPIRED` = offer resend, `429 OTP_RESEND_TOO_SOON` or `OTP_ATTEMPTS_EXCEEDED` = respect the retry window, and `201` = store the returned session. Google uses `200` for both a first-time account and a returning account, including an existing account matched by email. The client checks the returned profile's `phone`: a missing phone opens the required phone form, while an existing phone enters the app.

For Android Emulator, use `http://10.0.2.2:8080/api/v1`; for a physical device use the development computer's LAN address. Production traffic must use HTTPS.

## Google Cloud setup

Create an OAuth web client in the same Google Cloud project as the mobile credentials and set its client ID as `GOOGLE_WEB_CLIENT_ID`. Configure the Android client with package `com.tripmate.app` and every signing certificate SHA-1 used by local, internal, and release builds. The mobile client sends the resulting Google ID token to `/auth/google`; the backend never trusts a client-provided email or subject. Do not put a client secret, JWT secret, or Resend credential in the mobile app or in Git.

## Current boundaries

- Profile editing, interests, device push tokens and PostgreSQL concurrency suites are not part of this identity slice. Password reset and authenticated password change are implemented.
- Auth endpoints have a per-instance in-memory rate limit (`10` general requests or `5` OTP requests per minute per remote address). Replace it with a shared store such as Redis before running multiple backend instances.
- Google-created users initially have `phone: null`. The app requires a phone before entering its main interface; authenticated `PATCH /users/me` accepts `phone` only while it is missing (repeating the same value is safe). This records a number but does not verify ownership by SMS.
- The local logging email sender is a development adapter. Configure SMTP and a verified Resend sender before integration testing real email delivery.

## Chuyến đi và lịch trình thủ công

Luồng chuyến đi đã dùng API và PostgreSQL, hỗ trợ ngày linh hoạt/cụ thể, chỉnh lịch và tiến độ. Xem [kế hoạch và trạng thái](../docs/api/TRIP_IMPLEMENTATION_PLAN.md) và [hướng dẫn test API/UI](../docs/api/TRIP_TESTING.md). Các thao tác Android chính đã được kiểm thử; các ca còn lại ghi trong biên bản TRIP_ANDROID_ACCEPTANCE.md.
