---
trigger: always_on
description: Clean architecture layering, zero dead code, lint hygiene, and performance rules
---

# Architecture, Code Hygiene & Performance Rules

1. **Layered separation:**
   - `ui/` — Compose screens, UI state, ViewModels (no raw SQL/crypto/file I/O in composables).
   - `domain/` — Pure business/financial models, policies, use cases (no Android UI dependencies).
   - `data/` — Room entities/DAOs, repositories, backup/cloud/license stores, PDF/Excel/CSV exporters.
   - `platform/` — Android Keystore, Biometrics, Notifications, Contacts, DeviceIdentity.
2. **No dead code or silent errors:**
   - Remove unused strings (e.g. legacy in-app admin panel strings), unused methods (e.g. legacy admin PIN helpers), orphan files, unused imports, and debug logs.
   - Replace empty `catch (_: Exception) {}` blocks with explicit handling, safe fallback comment (e.g. close Quietly), or structured non-sensitive warning logging.
3. **Off main thread:** Keep database bulk operations, backup encryption/decryption, PDF/Excel generation, and `EncryptedSharedPreferences` initialization on `Dispatchers.IO` / `Dispatchers.Default`.
4. **Surgical refactoring:** Only touch files with a verified defect, token drift, dead code, or contract gap. Record untouched healthy files as `Healthy (no edit)` in `docs/AUDIT_LOG.md`.
5. **No over-engineering:** Prefer small cohesive helpers and existing repository patterns over introducing new frameworks or unnecessary abstractions.
6. **Release readiness:** Keep `isMinifyEnabled = true`, `isShrinkResources = true`, and R8 keep rules minimal and accurate (especially for Room, WorkManager, Startup, and Compose).
7. **Always verify:** After every logical phase, run tests + lint + build available in the environment, fix issues introduced/uncovered, update `docs/AUDIT_LOG.md` & `docs/MASTER_PLAN.md`, and commit cleanly.
