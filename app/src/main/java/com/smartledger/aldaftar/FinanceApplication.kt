package com.smartledger.aldaftar

import android.app.Application
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.WorkManager
import androidx.work.Constraints
import android.content.Context
import com.smartledger.aldaftar.presentation.formatters.WesternDigits
import com.smartledger.aldaftar.ui.viewmodel.AppViewModelFactory
import com.smartledger.aldaftar.data.backup.BackupScheduler
import java.util.concurrent.TimeUnit

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class FinanceApplication : Application(), Configuration.Provider {
    companion object {
        private const val LICENSE_VERIFICATION_WORK_NAME = "smartledger_license_verification"
    }
    private val container: AppContainer by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { AppContainer(this) }
    val viewModelFactory: AppViewModelFactory by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        AppViewModelFactory(this, container)
    }

    override fun attachBaseContext(base: Context?) {
        WesternDigits.applyAppWesternLocale()
        super.attachBaseContext(base?.let { WesternDigits.wrapContextWithWesternDigits(it) })
    }

    override fun onCreate() {
        WesternDigits.applyAppWesternLocale()
        super.onCreate()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                com.smartledger.aldaftar.platform.security.AppSecurityManager.getInstance(this@FinanceApplication).warmupStorage()
                BackupScheduler(this@FinanceApplication).scheduleDaily()
                val workManager = WorkManager.getInstance(this@FinanceApplication)
                // Retire legacy periodic cloud license verification work on upgraded installs.
                workManager.cancelUniqueWork(LICENSE_VERIFICATION_WORK_NAME)
                kotlinx.coroutines.delay(5_000L)
                runCatching { container.automaticBackup.runDailyIfDue(this@FinanceApplication) }
            } catch (e: Exception) {
                android.util.Log.w("FinanceApplication", "Failed to schedule background workers", e)
            }
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(object : WorkerFactory() {
            override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker? =
                when (workerClassName) {
                    TrashCleanupWorker::class.java.name -> TrashCleanupWorker(appContext, workerParameters, container.settings, container.trash)
                    com.smartledger.aldaftar.work.DailyBackupWorker::class.java.name -> com.smartledger.aldaftar.work.DailyBackupWorker(appContext, workerParameters, container.automaticBackup)
                    else -> null
                }
        }).build()
}
