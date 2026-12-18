# Suqi: plan status

Legend: [x] done and tested by execution · [~] written, never compiled or run · [ ] not done

Backend evidence: 21 PHPUnit tests / 125 assertions on MariaDB 10.11 (not MySQL 8), every `v1/` route called as
anonymous, guest, buyer, owner and admin with no 5xx, and 24 parallel checkouts (no oversell, promo limit held).
Android: **not compiled** (no Android SDK or Google Maven in the build sandbox). Kotlin syntax check only.

## Phase 0: foundations
- [x] First real run of the API (migrate, seed, routes)
- [x] `env()` moved to `config/suqi.php`; `config:cache` works
- [x] Fixed: `AdminOpsController::user()` collided with the base controller, a PHP fatal on every admin users/shops/disputes route
- [x] Fixed: `setup.sh` had CRLF line endings and could not run
- [~] Duplicate `com/example` tree removed
- [~] GitHub Actions for the API and the app, Dependabot for both (Pest replaced by PHPUnit)
- [x] Pint (`pint.json`, enforced in CI)
- [ ] Larastan (needs a PHPStan binary I could not download), staging server, MySQL 8 run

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
- [~] App: Account security screen (devices, link/unlink methods, add email, change password, join/create staff invites)

## Phase 3: remote integration
- [~] Errors, timeouts and HTTP failures become the normal envelope; app reacts to SUSPENDED, MAINTENANCE, RATE_LIMITED, SESSION_LOST
- [~] Local images in request bodies are compressed and uploaded automatically
- [~] Idempotency keys, FCM token registration, logout, private images through Coil
- [~] Lists auto-fetch every page (up to 1,000 rows) in the network layer
- [~] Real infinite scroll (30 per page) on My orders, Notifications and Category listing; other lists still use the auto-merge
- [x] Laravel to Moshi contract tests: `tools/gen_contract.py` reads the Kotlin data classes and Retrofit interfaces (60 models, 176 endpoints); every API response in every test is checked with Moshi's rules (missing field, null for non-null, wrong type). 59 of 60 models are exercised (the 60th is unused by the app), guarded by `ZContractCoverageTest`; app CI fails if the contract file is stale

## Phase 4: flavors
- [~] `dev` / `staging` / `prod`; only `dev` uses the builtin backend and demo mode
- [~] Builtin backend moved behind a dev-only factory; R8 enabled for release and should strip it and the demo data from staging/prod (check the APK)

## Phase 5: business hardening
- [x] Images re-encoded (strips EXIF), dimension limit, `nosniff`
- [x] Queued FCM + Telegram bot notifications (delivery itself untested)
- [x] Flash-sale price at checkout (live window only, cap enforced under lock); buyer dispute endpoint (14 days, one per order)
- [x] N+1 check: lists run 7 queries or fewer for 40 rows, guarded by a test
- [~] Buyer "Report a problem" button and sheet on order details (live server only)
- [x] Catalog cache: categories, banners, popular searches (5-10 min; category/banner edits show immediately), tested
- [x] Video/GIF uploads checked by file content (MP4/MOV/WebM signature, GIF header, 5 MB / 4 MP / 200 frames), tested
- [ ] Real video transcoding or virus scanning (needs ffmpeg/ClamAV on the server)

## Phase 6: infrastructure and launch
- [x] `/v1/health`, `/v1/health/ready`
- [~] Dockerfile, compose, nginx, Caddy TLS, backup script, runbook, k6 script (none run here)
- [ ] Restore drill, Sentry (needs an account), release signing, legal text, translation review, run k6, pilot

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
