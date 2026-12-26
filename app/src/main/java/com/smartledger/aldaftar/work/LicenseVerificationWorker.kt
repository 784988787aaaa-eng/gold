package com.smartledger.aldaftar.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * Legacy no-op stub kept so any previously queued periodic job from older installs completes
 * cleanly without making any network calls. Licensing is strictly offline/local (`SLK1`).
 */
class LicenseVerificationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = Result.success()
}
