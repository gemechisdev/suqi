# Suqi: plan status

Legend: [x] done and tested by execution · [~] written, never compiled or run · [ ] not done

Backend evidence: 15 PHPUnit tests / 74 assertions on MariaDB 10.11 (not MySQL 8), every `v1/` route called as
anonymous, guest, buyer, owner and admin with no 5xx, and 24 parallel checkouts (no oversell, promo limit held).
Android: **not compiled** (no Android SDK or Google Maven in the build sandbox). Kotlin syntax check only.

## Phase 0: foundations
- [x] First real run of the API (migrate, seed, routes)
- [x] `env()` moved to `config/suqi.php`; `config:cache` works
- [x] Fixed: `AdminOpsController::user()` collided with the base controller, a PHP fatal on every admin users/shops/disputes route
- [x] Fixed: `setup.sh` had CRLF line endings and could not run
- [~] Duplicate `com/example` tree removed
- [~] GitHub Actions for the API and the app, Dependabot for both (Pest replaced by PHPUnit)
- [ ] Pint, Larastan, staging server, MySQL 8 run

## Phase 1: security
- [x] Demo auth and OTP removed
- [x] Cancelled orders cannot be revived by resubmit
- [x] Staff role matrix (manage / orders / catalog)
- [x] Promo limit locked inside the order transaction
- [x] Receipts and verification documents must be the caller's own uploads
- [x] Guest/auth/refresh throttles; indexes; `page`/`per` with `meta` (default 100, not 30, until the app loads more)
- [ ] Play Integrity

## Phase 2: authentication
- [x] Telegram OIDC (PKCE code exchange; ID token + nonce also accepted), verified against a fake JWKS with real RSA signatures
- [ ] **Telegram with a real bot** (needs your BotFather credentials): `sub` stability, phone claim, redirect back into the app
- [x] Email + password (code verify, reset, lockout), refresh rotation with reuse detection, sessions, guest merge
- [x] Staff invite codes; admin password + TOTP
- [x] Google and link/unlink endpoints (Google token path has no test)
- [~] App: encrypted token store, auth header, refresh, sign-in screen, Telegram and Google sign-in, admin TOTP field
- [ ] App screens: device list, linking methods, "add an email" prompt, creating staff invites, change password, delete OTP code from the dev screen

## Phase 3: remote integration
- [~] Errors, timeouts and HTTP failures become the normal envelope; app reacts to SUSPENDED, MAINTENANCE, RATE_LIMITED, SESSION_LOST
- [~] Local images in request bodies are compressed and uploaded automatically
- [~] Idempotency keys, FCM token registration, logout, private images through Coil
- [ ] Load-more in lists, dispatch-info screen, Laravel to Moshi contract tests

## Phase 4: flavors
- [~] `dev` / `staging` / `prod`; only `dev` uses the builtin backend and demo mode
- [ ] Move builtin backend and seed data to `src/dev` (they are still **compiled into prod**)

## Phase 5: business hardening
- [x] Images re-encoded (strips EXIF), dimension limit, `nosniff`
- [x] Queued FCM + Telegram bot notifications (delivery itself untested)
- [ ] Flash-sale price at checkout (your decision), buyer disputes (your decision), N+1 cleanup, catalog cache, video/GIF hardening

## Phase 6: infrastructure and launch
- [x] `/v1/health`, `/v1/health/ready`
- [~] Dockerfile, compose, nginx (never built)
- [ ] TLS, backups + restore drill, Sentry, R8 release build, legal text, translation review, k6, pilot

## Deviations from the plan
1. **The app does not use Telegram's Android SDK.** It has no `nonce` support, so the planned `{idToken, nonce}` call would fail, and it needs a GitHub token to install. The app runs PKCE in a Custom Tab and the server exchanges the code with the secret.
2. Admins are created with `php artisan suqi:admin` (not seeded with a first-login password).
3. Token and interceptor handling replaces the planned `CallAdapter`.
4. Keystore AES-GCM instead of Tink.
5. `register` verification also requires the password, so someone else cannot swap theirs in.

## Your steps, in order
1. @BotFather > your bot > Login Widget: register the Android package `et.suqi.app` + SHA-256 (`./gradlew signingReport`) and the redirect `https://app<CLIENT_ID>-login.tg.dev/tglogin`.
2. API `.env`: `TELEGRAM_CLIENT_ID`, `TELEGRAM_CLIENT_SECRET`, `TELEGRAM_REDIRECT_URIS`, mail settings, `APP_URL` (must be the same host the app calls).
3. `./setup.sh`, `php artisan migrate --seed`, `php artisan suqi:admin you@example.com`.
4. App `~/.gradle/gradle.properties`: `suqi.telegramClientId`, `suqi.googleWebClientId`, `suqi.stagingUrl`. Add `google-services.json` for push.
5. Build `./gradlew assembleStagingDebug testDevDebugUnitTest` and send me the errors.
