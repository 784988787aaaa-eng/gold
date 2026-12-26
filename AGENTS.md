# AGENTS.md — الدفتر الذكي (`ana`)

Permanent engineering constitution for the **Al-Daftar Al-Thaki (الدفتر الذكي)** native Android repository (`com.smartledger.aldaftar`).

## Stack & Verified Environment
- **Language / UI:** Kotlin `2.2.10`, Jetpack Compose (BOM `2024.09.00`), Material 3, RTL Arabic (`localeFilters = ["ar"]`)
- **Build:** AGP `9.1.1`, Gradle `9.3.1` (invoke via `bash ./gradlew`), Java `17` target / JDK `21` runtime, KSP `2.3.10`
- **SDK:** `minSdk = 24`, `targetSdk = 36`, `compileSdk = 36.1` (`android.nonTransitiveRClass = true`)
- **Persistence:** Room `2.7.0` (`aldaftar_clean.db`, schema v1, WAL mode, **no legacy migrations**), DataStore Preferences `1.1.7`, EncryptedSharedPreferences (`security-crypto 1.1.0-alpha06`)
- **Background & Paging:** WorkManager `2.10.0`, Paging 3 `3.3.6`, Coroutines `1.10.2`
- **Security & Auth:** Biometric `1.2.0-alpha05`, Play Services Auth `21.2.0`, Cloudflare Worker proxy (`cloudflare/`) for Google Drive & Account License
- **Tests:** 100 unit/contract/Robolectric test files under `app/src/test/`, 3 runtime tests under `app/src/androidTest/`, JUnit 4, Robolectric `4.16.1`, Roborazzi `1.59.0`
- **Typography:** 4 local static Google Fonts Cairo v31 `.ttf` weights under `app/src/main/res/font/`: `cairo.ttf` (`400`), `cairo_medium.ttf` (`500`), `cairo_semibold.ttf` (`600`), `cairo_bold.ttf` (`700`) (~366 KB total)

## Repository Layout
- `app/src/main/java/com/smartledger/aldaftar/`
  - `data/` — `local/` (Room entities, DAOs, converters), `repository/`, `backup/` (`.sna` portable AES-GCM envelope, legacy `.slb` import, `Documents/الدفتر الذكي برو/YYYY-MM/`), `cloud/`, `license/`, `account/`, `serialization/` (PDF, Excel XLSX, CSV)
  - `domain/` — `model/`, `usecase/habayeb/`, `license/`, `business/`, `communication/`, `notifications/`, `HashUtils.kt`, `MathEvaluator.kt`
  - `platform/` — `license/` (`DeviceIdentity`, `LicenseCrypto`), `security/`, `notifications/`, `contacts/`
  - `presentation/formatters/` — `AppDateTimeFormatter.kt`, `WesternDigits.kt`
  - `ui/` — `theme/`, `components/`, `navigation/`, `root/`, `state/`, `viewmodel/`, `helper/`, `screens/` (`habayeb`, `settings`, `security`, `trash`, `business`, `license`, `AppLockScreen`, `BackupRestoreBottomSheet`, `CalculatorDialog`)
  - `work/` — `DailyBackupWorker.kt`, `LicenseVerificationWorker.kt` (+ root `TrashCleanupWorker.kt`)
- `app/src/main/assets/` — `license_endpoint.txt`, `license_local_ec_public.pem`, `privacy.html` (100% offline)
- `cloudflare/` — Cloudflare Worker backend for OAuth/Google Drive & ACCOUNT licensing (`DRIVE_ROOT = "الدفتر الذكي برو"`)
- `tools/license-activator/` — Completed zero-dependency offline Arabic RTL Companion License Activator App (isolated from `:app` APK; `npm test` 5/5 passing)

## Non-Negotiable Rules
1. **Branch discipline:** All changes happen on `audit/production-hardening`. Never push untested code to `main`.
2. **Financial zero-regression:** Never alter calculation semantics (`BigDecimal`, exchange direction, currency isolation, rounding, recurring snapshots) without characterization tests passing 100%.
3. **Surgical edits:** Leave clean, accurate files untouched. Log every module status in `docs/AUDIT_LOG.md`.
4. **Zero hardcoding:** Colors, radii, spacing, typography, motion durations, and user-facing strings live in `ui/theme/` tokens and `res/values/strings.xml`.
5. **No private keys in app or Git:** App ships **public keys only** (`assets/license_local_ec_public.pem`). Private keys are generated locally by the owner and never committed.
6. **Build hygiene contracts:** Respect `BuildHygieneContractTest` (no `MIGRATION_1_2/2_3/3_4`, no `SOFT_INPUT_STATE_ALWAYS_VISIBLE`, no private key PEM headers, no hardcoded admin secrets).
7. **Arabic canonical terms:** Respect `TypographyAndContentContractTest` (`letterSpacing = 0.sp`, `العميل` not `الزبون`, `سلة المحذوفات` not `سلة المهملات`, `سداد` not `تسديد`, `مصفّى`, `العملة الافتراضية`, `الأصدقاء`).
8. **Western digits invariant:** Respect `WesternDigitsContractTest` for all numeric formatting/display.

## Commands
```bash
# Unit & contract tests (Robolectric included)
bash ./gradlew testDebugUnitTest --build-cache --no-daemon

# Android Lint
bash ./gradlew lintDebug --build-cache --no-daemon

# Debug APK
bash ./gradlew assembleDebug --build-cache --no-daemon

# Release APK (unsigned if keystore props omitted)
bash ./gradlew assembleRelease --build-cache --no-daemon

# Companion License Activator tests
npm test --prefix tools/license-activator
```
> **Cloud CI / HTTP 429 note:** If Maven Central returns `HTTP 429`, pass an **external** `--init-script <scratch>/maven-mirror.init.gradle.kts` redirecting `repo.maven.apache.org/maven2` and `repo1.maven.org/maven2` to `https://maven-central.storage-download.googleapis.com/maven2/` without modifying repo Gradle files.

## Persistent Memory Files
- Plan & phase tracker: `docs/MASTER_PLAN.md`
- Per-file audit tracker: `docs/AUDIT_LOG.md`
- Non-tech merchant QA & negative review prevention: `docs/USER_QA_REPORT.md`
- Modular rules: `.agents/rules/*.md`
- Specialized workflows: `.agents/skills/*/SKILL.md`
