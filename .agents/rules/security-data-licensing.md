---
trigger: always_on
description: Security, backup integrity, notifications, and offline-first asymmetric licensing rules
---

# Security, Backup & Licensing Rules

1. **Asymmetric offline-first licensing:**
   - Main app (`:app`) contains **public keys only** (`ECDSA P-256` / `SLK1` in `app/src/main/assets/license_local_ec_public.pem`).
   - **Never** embed private keys, admin passcodes, or signing secrets in `:app`, `cloudflare/`, or Git.
   - License logic must stay decoupled from user financial data: expiration/revocation must **never** delete, corrupt, or trap user records; users can still view/export/backup their data safely.
   - Guard time-limited/trial licenses against clock rollback (`lastSeenAt` must **never** be cleared by `clearAccountSession()` or sign-out).
   - Validate device codes strictly (`SLD-XXXX-XXXX-XXXX` with Mod-32 check character).
2. **Backup & restore safety:**
   - Always validate envelope schema, MIME, version, SHA-256 checksum, and payload structure **before** entering any destructive Room transaction.
   - Never clobber the user's existing daily automatic backup silently when creating a pre-restore safety snapshot; write restore rollback snapshots separately or cleanly in a temp/safety path.
   - Restore runs atomically inside `database.withTransaction` and preserves installation-local flags (`isFirstLaunch`, `onboardingShown`, passcode/recovery settings) and license state.
   - Reconcile backup extension terminology consistently (`.sna` vs `.slb` — accept legacy import if documented, present one clear name to users).
3. **Notifications:**
   - Check `POST_NOTIFICATIONS` permission on Android 13+ (API 33+).
   - Use a valid monochrome small icon for notifications and safe `PendingIntent` (`FLAG_IMMUTABLE`) pointing to an existing activity (never crash with `ActivityNotFoundException`).
   - Avoid pushing periodic backup timers forward on every cold start (`ExistingPeriodicWorkPolicy.KEEP` unless schedule changed).
4. **Least privilege & storage safety:**
   - Use `MasterKey.Builder` (avoid deprecated `MasterKeys.getOrCreate`).
   - Validate external inputs/file paths, avoid silent exception swallowing that hides corruption or security errors, and keep `android:allowBackup="false"`.
   - Never log tokens, PIN hashes, recovery phrases, or user financial payloads.
