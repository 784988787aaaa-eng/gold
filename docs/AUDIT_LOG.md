# AUDIT LOG — الدفتر الذكي (`ana`)

Live per-file/per-module tracker.

**Legend:** `Healthy` (no edit needed) | `Improved` (fixed & verified) | `New` (created & verified) | `Unverified` (needs real device)

| Module / File | Area | Status | Finding / Action | Verification |
|---|---|---|---|---|
| `app/src/main/res/font/cairo*.ttf` | Typography | Improved | Replaced single static 33KB weight-400 file with official Google Fonts Cairo v31 static weights `400/500/600/700` (~366KB total). | `testDebugUnitTest` ✅ |
| `ui/theme/Type.kt` | Typography | Improved | Mapped `Normal`/`Medium`/`SemiBold`/`Bold`/`ExtraBold` to real static font resources; kept `letterSpacing = 0.sp`. | `TypographyAndContentContractTest` ✅ |
| `ui/theme/Color.kt` | Design/Contrast | Improved | Fixed dark-mode primary contrast (`#9F90FF` + `#1A103D` onPrimary), tertiary text contrast (`#666666` light / `#9E9E9E` dark), added security gradient & error tokens. | `testDebugUnitTest` ✅ |
| `ui/theme/DialogTokens.kt` | Design/Motion | Improved | Derived durations/radii/spacing from `MizanAnimationTokens`/`MizanRadii`/`MizanSpacing`; raised `buttonHeight` to `48.dp`; updated KDoc. | `WindowMotionContractTest` ✅ |
| `ui/components/MizanAnimatedDialog.kt` | Design/Motion | Improved | Synced stale KDoc to canonical `160ms / 120ms` tokens. | `WindowMotionContractTest` ✅ |
| `ui/screens/AppLockScreen.kt` | UI/Colors | Improved | Replaced 2 raw `Color(0x...)` with `SecurityGradientTop`/`SecurityGradientBottom`. | grep=0, tests ✅ |
| `ui/screens/security/components/SecuritySetupForm.kt` | UI/Colors | Improved | Replaced 2 raw `Color(0xFF10B981)` with `FinancialSelectionGreen`. | grep=0, tests ✅ |
| `ui/screens/security/lock/PasscodeKeypadContent.kt` | UI/Colors | Improved | Replaced 2 raw error colors with `SecurityErrorAccent`/`SecurityErrorContainer`. | grep=0, tests ✅ |
| `ui/screens/habayeb/components/CustomerAutoCommunicationSection.kt` | UI/Colors/Strings | Improved | Replaced raw green with `WhatsAppLightGreen` and moved hardcoded Arabic labels to `strings.xml`. | grep=0, tests ✅ |
| `ui/screens/habayeb/components/SmartAutoCommunicationToggles.kt` | UI/Colors/Strings | Improved | Replaced raw colors with theme tokens, moved Arabic labels to `strings.xml`, increased vertical tap padding slightly. | grep=0, tests ✅ |
| `ui/screens/habayeb/components/CustomerHistoryFilterSheet.kt` | UI/Strings | Improved | Moved hardcoded duration label to `R.string.habayeb_filter_selected_duration`. | grep=0, tests ✅ |
| `app/src/main/res/values/strings.xml` | Microcopy/Hygiene | Improved | Removed 30 dead `admin_*`/`drawer_admin_licenses_label` strings; added auto-comm, filter, and backup notification strings. | `TypographyAndContentContractTest` ✅ |
| `README.md` | Docs | Improved | Reconciled `.sna` as current backup extension (noting legacy `.slb` import support). | Reviewed ✅ |
| `domain/model/FinancialPolicy.kt` | Financial | Healthy | Exact `BigDecimal` (`HALF_EVEN`, scale `4`, rateScale `12`), zero-rate rejection, currency isolation intact. | Financial suites ✅ |
| `res/drawable/ic_notification_backup.xml` | Notifications | New | Added 24dp monochrome vector drawable for Android status bar backup notifications. | Resources build ✅ |
| `platform/notifications/BackupNotificationManager.kt` | Notifications | Improved | Switched to monochrome icon, string resources, and safe `PendingIntent` (`resolveActivity` check + `MainActivity` fallback). | `testDebugUnitTest` ✅ |
| `work/DailyBackupWorker.kt` | Backup/Strings | Improved | Moved all notification titles/texts to `strings.xml`. | `testDebugUnitTest` ✅ |
| `data/backup/BackupScheduler.kt` | Backup/Work | Improved | Switched `ExistingPeriodicWorkPolicy.UPDATE` → `KEEP` to avoid resetting 23:55 timer on every cold start. | `DailyBackupContractTest` ✅ |
| `data/backup/BackupEngine.kt` | Backup | Improved | Pre-restore snapshot writes to `backups/safety/pre_restore_latest.sna` instead of overwriting daily backup; logs failure. | `BackupRestoreIntegrationTest` ✅ |
| `data/cloud/CloudArchiveStore.kt` | Cloud/Hygiene | Improved | Throws `CloudOperationException` on folder lookup errors instead of creating duplicate folders; logs delete failures. | `CloudArchiveSyncComprehensiveSuiteTest` ✅ |
| `ui/components/PrivacyPolicyDialog.kt` | Security/Hygiene | Improved | Disabled unused JS, DOM storage, file access, content access in WebView; logged intent failures. | `testDebugUnitTest` ✅ |
| `platform/security/AppSecurityManager.kt` | Security/Hygiene | Improved | Migrated `MasterKeys.getOrCreate` → `MasterKey.Builder`; removed dead `hasAdminPin`/`validateAdminPin`/`PREF_ADMIN_PIN_HASH`. | `AuthenticationSecurityComprehensiveTest` ✅ |
| `data/serialization/pdf/MasterBookletPdfEngine.kt` | Hygiene | Improved | Logged close failures instead of empty `catch (t: Throwable) {}`. | `testDebugUnitTest` ✅ |
| `ui/viewmodel/HabayebFinanceViewModel.kt` | Hygiene | Improved | Logged auto-communication enqueue failures instead of empty catch. | `testDebugUnitTest` ✅ |
| `data/repository/TrashJsonSerializer.kt` | Hygiene | Improved | Logged malformed `BigDecimal` parse warnings instead of empty catch. | `TrashPersistenceExhaustiveContractTest` ✅ |
| `app/proguard-rules.pro` | Build/R8 | Improved | Removed `-verbose` flag. | Release build ✅ |
| `data/license/LicenseStore.kt` | Licensing/Security | Improved | Preserved monotonic `lastSeenAt` in `clearAccountSession()`; added `Log.w` on `MODE_PRIVATE` fallback. | `LocalLicenseSecurityContractTest` ✅ |
| `platform/license/LicenseCrypto.kt` | Licensing/Security | Improved | Replaced raw missing-asset crash with clear Arabic `IllegalStateException`. | `LocalLicenseSecurityContractTest` ✅ |
| `tools/license-activator/*` | Licensing Tool | Improved | Zero-dep offline Arabic RTL activator (`core.mjs`, `server.mjs`, `cli.mjs`, `ui/index.html`, `.gitignore`, `README.md`, `test/core.test.mjs`). Phase 8: added `escapeHtml()`, copy feedback, `URL.revokeObjectURL`, `Origin` check, registry parse warning. | `npm test` 5/5 incl. Java ECDSA ✅ |
| `data/serialization/excel/SingleCustomerExcelEngine.kt` | Financial/Excel | Improved | Fixed totals row column 9 formula `H$txLastDataRow-I$txLastDataRow` → `H$txTotalsRow-I$txTotalsRow`. | `Phase8HardeningContractTest` |
| `data/serialization/excel/AllCustomersExcelEngine.kt` | Financial/Excel | Improved | Guarded `SUMIF`/`SUM` and `autoFilterRef` when `customers.isEmpty()` to prevent `E8:E7` inverted range. | `Phase8HardeningContractTest` |
| `ui/viewmodel/FinanceViewModel.kt` | Trash/Work | Improved | Unified auto-cleanup keys via `TrashCleanupWorker.getPeriodDurationMillis`; scheduled/canceled periodic worker on setting change. | `Phase8HardeningContractTest` |
| `TrashCleanupWorker.kt` | Trash/Copy | Improved | Fixed log wording `سلة المهملات` → `سلة المحذوفات`. | `Phase8HardeningContractTest` |
| `ui/screens/settings/components/GeneralSettingsCard.kt` | Settings/Financial | Improved | Replaced free-text `OutlinedTextField` with 3 fixed canonical currency chips (`ر.ي` / `ر.س` / `$`, `48.dp` min height). | `KeyboardInputSurfaceMatrixContractTest` |
| `domain/usecase/habayeb/HabayebTransactionUseCase.kt` + `ui/viewmodel/HabayebFinanceViewModel.kt` | Notifications/Accuracy | Improved | Added `addHabayebTransactionReturningId` so auto-communication targets the created `txId` instead of `maxByOrNull(timestamp)`. | `Phase8HardeningContractTest` |
| `domain/notifications/BusinessNamePrefixer.kt` | Notifications/SMS | Improved | Removed WhatsApp `*` bold markers when `isRichText = false`; updated `SearchAndCommunicationAutomationTest`. | `Phase8HardeningContractTest` |
| `data/backup/PublicBackupStore.kt` + `ui/viewmodel/BackupSyncViewModel.kt` + `cloudflare/README.md` | Backup/Consistency | Improved | Switched month folder to `yyyy-MM` (no cross-year collision); unified root folder name to `الدفتر الذكي برو` across Android, Cloudflare, strings, and docs. | `Phase8HardeningContractTest` |
| `ui/screens/security/lock/LockHapticHelper.kt` | Security/UX | Improved | Removed dead `&& false` condition so Android Q+ genuinely emits `EFFECT_TICK`. | `SecurityPerformanceContractTest` |
| `ui/screens/license/LicenseDialog.kt` + `ui/screens/settings/components/SettingsDeveloperFooter.kt` | Hygiene/Config | Improved | Replaced hardcoded `774004399`/`967774004399` with `R.string.support_phone_number` / `R.string.support_whatsapp_number`; guarded intent launch. | `Phase8HardeningContractTest` |
| `app/src/main/assets/privacy.html` | Privacy/Offline | Improved | Removed external Google Fonts `@import` so WebView works 100% offline. | `Phase8HardeningContractTest` |
| `data/backup/BackupCrypto.kt` + `data/cloud/CloudConnectionStore.kt` + `platform/license/DeviceIdentity.kt` | Security/Docs | Improved | Documented `WRAP_SEED` portability trade-off honestly (no breaking change to existing `.sna` restore) and added `Log.w` on `MODE_PRIVATE` fallbacks. | Reviewed |
| `ui/components/CurrencySettingsDialog.kt`, `BusinessProfilePhonesSection.kt`, `CategoryOptionsPanel.kt` | Accessibility/Strings | Improved | Moved remaining 4 hardcoded Arabic `contentDescription` strings to `strings.xml`. | grep=0 |
| `data/serialization/pdf/PdfColors.kt` | Design/Docs | Healthy | Intentionally consumes `MizanDocumentColors` (print-friendly `#0F4C43` emerald palette separate from `#4B36A2` app chrome). No defect; untouched. | Reviewed ✅ |
| `MainActivity.kt` / `AppContainer.kt` / `LicenseRepository.kt` | Core | Healthy | Clean DI, startup splash condition, mutex-protected trial gate. | `testDebugUnitTest` ✅ |
| Real-device IME / Biometrics / Dark-mode visual QA | Device QA | Unverified | Headless VM cannot render OEM keyboards, physical fingerprint sensors, or live notification trays. | Manual checklist in final report |
