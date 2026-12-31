# ShareCart Email Registration and Verification

## Current Registration Model

Registration is a two-phase process. A normal `users` row and password are created only after email verification.

1. Flutter sends name and email to `POST /api/v1/auth/register`.
2. Spring Boot creates or refreshes a `pending_registrations` row.
3. ShareCart emails a secure verification link and a 6-digit code.
4. Flutter verifies the address through the link or code endpoint.
5. The backend returns a short-lived, one-time `completionToken`.
6. Flutter asks the user to choose and confirm a password.
7. `POST /api/v1/auth/register/complete` creates the verified user, deletes the pending registration, and returns JWT authentication data.

## Endpoints

### Start registration

`POST /api/v1/auth/register`

```json
{
  "name": "Paul",
  "email": "paul@example.com"
}
```

Response:

```json
{
  "message": "Check your email to verify your account.",
  "email": "paul@example.com",
  "emailVerified": false,
  "completionToken": null
}
```

This endpoint does not accept or store a password.

### Verify by secure link

`GET /api/v1/auth/verify-email?token={token}`

```json
{
  "message": "Email verified. Set your password to finish creating the account.",
  "email": "paul@example.com",
  "emailVerified": true,
  "completionToken": "short-lived-one-time-token"
}
```

### Verify by 6-digit code

`POST /api/v1/auth/verify-email`

```json
{
  "email": "paul@example.com",
  "code": "483921"
}
```

The response matches the link verification response and includes `completionToken`.

### Complete registration

`POST /api/v1/auth/register/complete`

```json
{
  "completionToken": "short-lived-one-time-token",
  "password": "SecurePassword123"
}
```

Response is the standard JWT `AuthResponse`. The pending registration is deleted after the verified `users` row is created.

### Resend verification

`POST /api/v1/auth/resend-verification`

```json
{
  "email": "paul@example.com"
}
```

This works for new pending registrations and legacy unverified `users`. A previous code/token is invalidated.

## Pending Registration Storage

`pending_registrations` stores:

- email and name
- secure verification token and expiry
- hashed 6-digit verification code and expiry
- verification attempt count
- last sent time
- verified state
- one-time completion token and expiry

Passwords are not stored in this table.

The cleanup service runs hourly and removes expired pending registrations. Expired verified registrations awaiting password creation are also removed.

## Legacy Unverified Users

Existing `users` rows created before pending registration remain supported:

- registration/resend can issue a fresh link and code
- verification returns a successful response
- these users still follow the legacy login path because they already have a password

The hybrid implementation avoids repeatedly creating users for the same pending email.

## Security Controls

- Secure random verification link token
- Random 6-digit code
- Verification code stored only as a password hash
- Code expiry: 10 minutes
- Maximum 5 incorrect code attempts
- Resend cooldown: 60 seconds
- Completion token expiry: 10 minutes
- Completion token consumed by creating and deleting the pending registration
- Login JWT issued only after the final `users` row exists

## Deep Links

Production email links should use:

```text
https://sharecart.app/verify-email?token={token}
```

Flutter also supports the development/custom fallback:

```text
sharecart://verify-email?token={token}
```

Android registers both `/verify-email` App Links and the custom scheme. HTTPS production links require hosting `.well-known/assetlinks.json` with the release signing fingerprint.

## Environment Variables

- `MAILTRAP_API_TOKEN`
- `APP_MAIL_FROM`
- `APP_MAIL_FROM_NAME`
- `APP_MAIL_VERIFY_BASE_URL`
- `APP_MAIL_RESET_BASE_URL`
- `MAILTRAP_SEND_ENDPOINT`
- `APP_MAIL_VERIFICATION_EXPIRY_MINUTES`

`APP_MAIL_VERIFY_BASE_URL` should include `?token=` or `{token}`.
`APP_MAIL_RESET_BASE_URL` should target `sharecart://reset-password?token=` for
development or `https://sharecart.app/reset-password?token=` for production.

## Database Compatibility

Hibernate creates `pending_registrations` under the current `ddl-auto=update` setup. Older `users.email_verification_attempts` values are read null-safely by the service.

For a manually managed production migration, initialize old null attempt values:

```sql
UPDATE users
SET email_verification_attempts = 0
WHERE email_verification_attempts IS NULL;
```
