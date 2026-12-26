---
name: security-licensing-activator
description: Audit Android app security, EncryptedSharedPreferences/Keystore usage, offline-first SLK1 ECDSA P-256 local licensing, clock-rollback guards, and build/test the isolated Companion License Activator App.
---

# Security, Local Licensing & Companion Activator App

## Procedure
1. **Security Hardening Audit:**
   - Scan `app/src/main` and `cloudflare/` for secrets, private keys, hardcoded endpoints, or PII logs.
   - Replace deprecated `MasterKeys.getOrCreate` with `MasterKey.Builder` in `AppSecurityManager`.
   - Remove dead admin-PIN helpers (`hasAdminPin`, `validateAdminPin`, `PREF_ADMIN_PIN_HASH`).
   - Check `AndroidManifest.xml` permissions (least privilege) and `FileProvider` paths (`file_paths.xml`).
   - Ensure `LicenseStore.clearAccountSession()` does **not** reset `lastSeenAt` (prevents clock-rollback bypass).
   - Audit `LicenseCrypto.kt` key resolution (keyring parsing, `kid` traversal prevention, ECDSA P-256 verification, missing `license_account_public.pem` handling).
2. **Offline-First Licensing UX:**
   - Confirm expired/revoked licenses never delete or trap user financial records (view/backup/export remain accessible with polite Arabic messaging).
   - Ensure copyable `SLD-XXXX-XXXX-XXXX` device code with clear activation flow.
3. **Companion License Activator App (`tools/license-activator/`):**
   - Strictly isolated from `:app` Gradle module and APK build.
   - Generates/manages ECDSA P-256 (`secp256r1`) keypairs locally (**no real production private key committed to Git**; `.gitignore` protects local keystores/registries).
   - Exports public key PEM formatted for `app/src/main/assets/license_local_ec_public.pem` (supporting `# kid: LOCALx` rotation comments).
   - Validates `SLD-XXXX-XXXX-XXXX` Mod-32 check character identically to `DeviceIdentity.kt`.
   - Issues signed `SLK1.<b64url-payload>.<b64url-p1363-sig>` tokens (`LIFETIME` or `TRIAL` with days/expiry, `kid`, `licenseId`, `iat`, optional customer name/notes in local registry only — keeping token compact for WhatsApp/SMS!).
   - Clean, intuitive Arabic RTL UI for the owner + local issuance log (JSON/file outside Git) + copy/export token.
   - Comprehensive automated tests proving round-trip cryptographic compatibility with `app`'s `LicenseCrypto` & `DeviceIdentity` contract!
4. **Verify:** Run `BuildHygieneContractTest`, `LocalLicenseSecurityContractTest`, `AuthenticationSecurityComprehensiveTest`, plus activator app tests.
