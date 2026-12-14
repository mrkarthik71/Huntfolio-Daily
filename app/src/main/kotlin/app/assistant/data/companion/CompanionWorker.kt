package app.assistant.data.companion

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/** Wakes the companion a few times a day, including after the phone was off. Android decides the exact moment. */
@HiltWorker
class CompanionWorker @AssistedInject constructor(@Assisted context: Context, @Assisted params: WorkerParameters, private val runner: CompanionRunner) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runner.runNow()
        return Result.success()
    }

    companion object {
        private const val UNIQUE_NAME = "companion"
        private const val EVERY_HOURS = 3L

        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<CompanionWorker>(EVERY_HOURS, TimeUnit.HOURS).build(),
            )
        }
    }
}
