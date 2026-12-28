package pt.caixa6

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class MailRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : Worker(appContext, params) {
    override fun doWork(): Result {
        val app = applicationContext as Caixa6App
        val sapoLatch = CountDownLatch(1)
        val gmailLatch = CountDownLatch(1)

        // Independent checks: a slow SAPO source must not delay Gmail delivery.
        app.refreshAllSapoForWorker { sapoLatch.countDown() }
        app.refreshGmailForWorker { gmailLatch.countDown() }

        // Five SAPO accounts, each with a bounded 45-second complete scan.
        sapoLatch.await(240, TimeUnit.SECONDS)
        gmailLatch.await(25, TimeUnit.SECONDS)
        return Result.success()
    }
}
