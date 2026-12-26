---
name: backup-restore-notifications
description: Audit AES-GCM backup/restore atomicity, integrity checksums, pre-restore safety, cloud archive sync, WorkManager scheduling, and Android notification reliability.
---

# Backup, Restore & Notifications Audit

## Procedure
1. **Backup Format & Integrity (`data/backup/`):**
   - Check envelope versioning, MIME, SHA-256 checksum, AES-GCM encryption, and portable recovery code path.
   - Verify corrupted/tampered/partial files fail cleanly **before** modifying the live Room database.
   - Ensure pre-restore safety snapshot does not silently overwrite the user's daily automatic backup file (`SMN_YYYY-MM-DD.*` / `SNA_*`).
   - Verify extension consistency (`.sna` vs `.slb`) across code, `strings.xml`, `BackupPathManager`, `CloudArchiveStore`, and `README.md`.
2. **Restore Invariants:**
   - Runs atomically inside `database.withTransaction`.
   - Preserves installation-local flags (`isFirstLaunch`, `onboardingShown`, passcode/recovery) and licensing/trial state.
3. **Scheduling (`BackupScheduler.kt`, `DailyBackupWorker.kt`):**
   - Ensure cold app launches do not endlessly reset the 24h periodic backup window (`KEEP` vs `UPDATE`).
   - Verify WorkManager survives device reboot cleanly and handles Doze gracefully.
4. **Notifications (`BackupNotificationManager.kt`):**
   - Check `POST_NOTIFICATIONS` permission on API 33+.
   - Verify small icon is monochrome/vector-safe for status bars on all Android versions.
   - Verify `PendingIntent` uses `FLAG_IMMUTABLE` and never throws `ActivityNotFoundException` if no viewer handles the custom MIME type.
   - Move hardcoded notification channel/title strings to `res/values/strings.xml`.
5. **Verify:** Run all `data/backup/` and `data/cloud/` tests plus `BackupTrashRecurringIntegrationContractTest`.
