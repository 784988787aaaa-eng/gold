---
name: architecture-code-hygiene
description: Audit Kotlin/Android architecture layering, remove dead code/strings/empty catches, eliminate duplication, fix lint warnings, and optimize release R8/build hygiene.
---

# Architecture & Code Hygiene Audit

## Procedure
1. **Layer Boundaries:** Inspect `ui/`, `domain/`, `data/`, `platform/` for leaked dependencies, duplicated helpers, or heavy work running on the main thread.
2. **Dead Code & Residues:**
   - Find unused `strings.xml` entries (e.g., legacy `admin_*` / `drawer_admin_licenses_label`).
   - Find unused functions/fields (e.g., legacy `AppSecurityManager.hasAdminPin`/`validateAdminPin`).
   - Remove unused imports, stale comments, and debug logs.
3. **Error Handling:** Audit every empty `catch (_: Exception) {}` or `catch (t: Throwable) {}`. Replace with explicit safe-close helper, non-sensitive logging, or proper error propagation.
4. **Resource & R8 Optimization:**
   - Inspect `app/proguard-rules.pro` and `app/build.gradle.kts` (`isMinifyEnabled`, `isShrinkResources`, `localeFilters`, packaging excludes).
   - Remove unused libraries/resources only if verified unused across `main`, `test`, and `androidTest`.
5. **Incremental Tracking:** Log each inspected file/module in `docs/AUDIT_LOG.md` as `Healthy`, `Improved`, or `Deferred (reason)`.
6. **Verify:** Run `lintDebug`, `testDebugUnitTest`, `assembleDebug`, and `assembleRelease`.
