# MASTER PLAN — الدفتر الذكي (`ana`) Production Hardening

**Branch:** `audit/production-hardening`
**Baseline:** `99` test suites, `362` unit/contract/Robolectric tests passing (`0` failures).

---

## Phase 0 — Discovery, Governance & Plan ✅
- [x] Full read-only scan (`248` main `.kt`, `100` test `.kt`, `3` androidTest `.kt`, `cloudflare/`, `app/src/main/assets/`, `res/`).
- [x] Isolated branch `audit/production-hardening` created from `main`.
- [x] `AGENTS.md`, 4 `.agents/rules/*.md`, 6 `.agents/skills/*/SKILL.md`, `docs/MASTER_PLAN.md`, `docs/AUDIT_LOG.md`, `docs/USER_QA_REPORT.md` committed (`825f747`).

## Phase 1 — Build Baseline & Zero-Regression Safety Net ✅
- [x] Diagnosed Gradle/Robolectric HTTP 429 rate-limit on Maven Central; bypassed cleanly via external scratch init-script pointing to Google Maven Central mirror (zero repo build-file pollution).
- [x] Verified full baseline: **99 suites, 362 tests, 0 failures, 0 errors, 0 skipped**.

## Phase 2 — Design System, Typography, Dark Contrast, Motion & Arabic RTL ✅
- [x] Replaced single-weight `res/font/cairo.ttf` (33 KB, 400-only) with official Google Fonts Cairo v31 static `.ttf` weights: `400` (`cairo.ttf`), `500` (`cairo_medium.ttf`), `600` (`cairo_semibold.ttf`), `700` (`cairo_bold.ttf`) — API 24+ crisp hierarchy (`366 KB` total).
- [x] Updated `ui/theme/Type.kt` to map real weights (preserving `letterSpacing = 0.sp`).
- [x] Fixed WCAG AA contrast in `ui/theme/Color.kt` (`BrandPrimaryDark = #9F90FF` + `BrandOnPrimaryDark = #1A103D`, `NeutralTextTertiaryLight = #666666`, `NeutralTextSecondaryDark = #B5B5B5`, `NeutralTextTertiaryDark = #9E9E9E`).
- [x] Unified `MizanDialogTokens` motion constants with `MizanAnimationTokens`, aligned `buttonHeight` to `MizanTouchTarget.minimum` (`48.dp`), updated stale KDoc in `DialogTokens.kt` and `MizanAnimatedDialog.kt`.
- [x] Eliminated **all 9 raw `Color(0x...)`** outside `ui/theme/` (`AppLockScreen`, `SecuritySetupForm`, `PasscodeKeypadContent`, `CustomerAutoCommunicationSection`, `SmartAutoCommunicationToggles`). Verified `0` remaining.
- [x] Eliminated **all 6 hardcoded Arabic `text = "` UI strings** into `res/values/strings.xml` (`CustomerAutoCommunicationSection`, `SmartAutoCommunicationToggles`, `CustomerHistoryFilterSheet`). Verified `0` remaining.
- [x] Removed 30 dead `admin_*` / `drawer_admin_licenses_label` strings from `strings.xml`.
- [x] Reconciled `README.md` `.slb` → `.sna` (legacy `.slb` import noted).

## Phase 3 — Financial Core & Data Integrity Verification ✅
- [x] Verified `FinancialPolicy.kt` (`BigDecimal`, `HALF_EVEN`, `scale = 4`, `rateScale = 12`, zero-rate rejection, currency isolation, historical snapshot validation).
- [x] All financial contract/golden/stress/Room tests passed (`FullThreeCurrencyLifecycleContractTest`, `FinancialGoldenScenarioIntegrationTest`, `MasterFinancialDomainInvariantsTestSuiteTest`, `StressAndThousandTransactionsInvariantsTest`, `TransactionConcurrencyAndAtomicityTest`, `RateEntryToConversionRegressionTest`). Zero regression.

## Phase 4 — Backup, Restore, Notifications & Scheduling Hardening ✅
- [x] Added crisp monochrome 24dp vector icon `res/drawable/ic_notification_backup.xml` (replacing 240dp PNG `ic_splash_logo` in status bar).
- [x] Hardened `BackupNotificationManager.kt`: monochrome icon, string resources for channel name/description, safe `PendingIntent` (`FLAG_IMMUTABLE`) with `resolveActivity` check and fallback to `MainActivity`.
- [x] Migrated `DailyBackupWorker.kt` notification titles/bodies to `res/values/strings.xml`.
- [x] Fixed `BackupScheduler.kt`: `ExistingPeriodicWorkPolicy.UPDATE` → `KEEP` so cold starts no longer reset the 23:55 daily backup timer.
- [x] Hardened `BackupEngine.kt`: pre-restore safety snapshot now writes to `backups/safety/pre_restore_latest.sna` instead of overwriting today's daily automatic backup.

## Phase 5 — Architecture, Code Hygiene & Performance ✅
- [x] Hardened `PrivacyPolicyDialog.kt` WebView (`javaScriptEnabled = false`, `domStorageEnabled = false`, `allowFileAccess = false`, `allowContentAccess = false` — `privacy.html` has 0 scripts).
- [x] Modernized `AppSecurityManager.kt`: migrated deprecated `MasterKeys.getOrCreate` → `MasterKey.Builder`, removed dead `hasAdminPin`, `validateAdminPin`, `PREF_ADMIN_PIN_HASH`, and unused `HashUtils` import.
- [x] Cleaned **all 7 empty `catch` blocks** across `PrivacyPolicyDialog`, `HabayebFinanceViewModel`, `MasterBookletPdfEngine` (2), `CloudArchiveStore` (2), `TrashJsonSerializer`.
- [x] Fixed `CloudArchiveStore.kt` drive folder lookup to throw `CloudOperationException` on lookup failures instead of silently creating duplicate folders on Google Drive.
- [x] Removed `-verbose` flag from `app/proguard-rules.pro`.

## Phase 6 — Security Hardening, Local Licensing & Companion Activator App ✅
- [x] Fixed clock-rollback bypass in `LicenseStore.kt` (`clearAccountSession()` no longer clears monotonic `lastSeenAt`).
- [x] Hardened `LicenseCrypto.kt` missing `license_account_public.pem` error with clear Arabic `IllegalStateException`.
- [x] Built standalone, zero-dependency, offline-first **Companion License Activator App** in `tools/license-activator/` (completely isolated from `:app` APK):
  - `core.mjs`, `server.mjs` (`127.0.0.1:4177`, strict CSP, never exposes private key to browser), `cli.mjs`, `ui/index.html` (Arabic RTL, light/dark, offline), `.gitignore`, `README.md`.
  - Automated `npm test`: **5/5 passing**, including real Java `SHA256withECDSA` cross-language verification matching Android `LicenseCrypto.kt`.

## Phase 7 — Final Build & QA Verification ✅
- [x] Full unit/Robolectric test suite green (`99` suites, `362/362` passing, `0` failures).
- [x] Activator test suite green (`5/5` passing, including Java `SHA256withECDSA` cross-language verification).
- [x] `assembleDebug`, `minifyReleaseWithR8`, `lintVitalRelease`, and `assembleRelease` all passed (`BUILD SUCCESSFUL`).
- [ ] Real-device visual/IME/biometric/notification/Play-Store QA items documented honestly in final report (`Unverified` on headless VM).

## Phase 8 — Independent Audit Bug Fixes & Final Hardening ⏳
- [x] **Excel math bug (`SingleCustomerExcelEngine.kt`):** Fixed totals row balance formula `H$txLastDataRow-I$txLastDataRow` → `H$txTotalsRow-I$txTotalsRow`.
- [x] **Excel empty list (`AllCustomersExcelEngine.kt`):** Guarded `SUMIF`/`SUM` and `autoFilterRef` against inverted `E8:E7` range when `customers.isEmpty()`.
- [x] **Trash auto-cleanup (`FinanceViewModel.kt`, `TrashCleanupWorker.kt`):** Unified period keys via `TrashCleanupWorker.getPeriodDurationMillis(period)`, triggered `TrashCleanupWorker.schedulePeriodicCleanup(...)` on setting update, and fixed canonical log term `سلة المحذوفات`.
- [x] **Default currency safety (`GeneralSettingsCard.kt`):** Replaced free-text `OutlinedTextField` with 3 fixed canonical chips (`ر.ي` / `ر.س` / `$`) and updated `KeyboardInputSurfaceMatrixContractTest`.
- [x] **Backdated transaction notice (`HabayebTransactionUseCase.kt`, `HabayebFinanceViewModel.kt`):** Returned actual created `txId` and looked up by ID instead of `allTxs.maxByOrNull { it.timestamp }`.
- [x] **SMS formatting (`BusinessNamePrefixer.kt`):** Removed WhatsApp `*` bold markers when `isRichText = false` and updated `SearchAndCommunicationAutomationTest`.
- [x] **Unified backup paths (`PublicBackupStore.kt`, `CloudArchiveStore.kt`, `BackupSyncViewModel.kt`, `strings.xml`, `README.md`, `cloudflare/README.md`):** Added year (`yyyy-MM`) to month folder to prevent cross-year collisions and unified root folder name to `الدفتر الذكي برو`.
- [x] **Haptics (`LockHapticHelper.kt`):** Removed dead `&& false` guard so Android Q+ genuinely uses `VibrationEffect.EFFECT_TICK`.
- [x] **Support phone centralization (`LicenseDialog.kt`, `SettingsDeveloperFooter.kt`):** Replaced hardcoded `774004399`/`967774004399` with `R.string.support_phone_number` / `R.string.support_whatsapp_number`.
- [x] **100% offline privacy (`privacy.html`):** Removed external Google Fonts `@import`.
- [x] **Activator security (`tools/license-activator/ui/index.html`, `server.mjs`, `core.mjs`):** Added `escapeHtml()` on all `innerHTML` interpolations, clipboard copy feedback, `URL.revokeObjectURL`, `Origin` CSRF guard on non-GET routes, and warning log on malformed `registry.json`.
- [x] **Honest crypto docs & fallback logging (`BackupCrypto.kt`, `LicenseStore.kt`, `CloudConnectionStore.kt`, `DeviceIdentity.kt`, `README.md`):** Documented `WRAP_SEED` portability trade-off truthfully (keeping restore compatibility intact) and added `Log.w` on `MODE_PRIVATE` fallbacks.
- [x] **Remaining accessibility strings (`CurrencySettingsDialog.kt`, `BusinessProfilePhonesSection.kt`, `CategoryOptionsPanel.kt`, `BackupSyncViewModel.kt`):** Moved last 4 hardcoded Arabic `contentDescription` strings and cloud upload notification strings to `strings.xml`.
- [x] **Regression tests (`Phase8HardeningContractTest.kt`):** Added unit/Robolectric/static contracts covering every Phase 8 fix.

### Future Optional Enhancement (Backlog)
- **User-passphrase backup encryption (optional opt-in):** Keep the current passwordless portable `.sna` envelope as default so non-technical merchants never lose backups across phones; optionally add a secondary AES-GCM mode keyed with Argon2id/PBKDF2 from a user-chosen passphrase for merchants who request secret-at-rest protection on Google Drive.
