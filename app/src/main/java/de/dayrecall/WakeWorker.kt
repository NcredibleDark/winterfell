package de.dayrecall

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.work.*
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object HealthAccess {
    val sleep = HealthPermission.getReadPermission(SleepSessionRecord::class)
    const val background = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"
    fun client(context: Context): HealthConnectClient? = if(HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) HealthConnectClient.getOrCreate(context) else null
    fun backgroundAvailable(client: HealthConnectClient) = client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
}

object ReminderNotifications {
    const val CHANNEL = "wake-reminders"
    private const val ID = 101
    fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)
    fun setup(context: Context) { manager(context).createNotificationChannel(NotificationChannel(CHANNEL,"Erinnerungen nach dem Schlaf",NotificationManager.IMPORTANCE_HIGH).apply { description = "Offene Erinnerungen nach dem Aufwachen" }) }
    fun allowed(context: Context): Boolean { setup(context); return manager(context).areNotificationsEnabled() && manager(context).getNotificationChannel(CHANNEL).importance != NotificationManager.IMPORTANCE_NONE }
    fun send(context: Context, notes: List<Note>, silent: Boolean = false, test: Boolean = false) {
        setup(context)
        val open = PendingIntent.getActivity(context,0,Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val body = notes.joinToString("\n") { "• ${it.text}" }.take(3500)
        val notification = Notification.Builder(context,CHANNEL)
            .setSmallIcon(R.drawable.ic_notification).setContentTitle(if(test) "DayRecall – Test" else "Guten Morgen! ${notes.size} offene Erinnerungen")
            .setContentText(notes.firstOrNull()?.text?.take(100) ?: "Keine offenen Erinnerungen")
            .setStyle(Notification.BigTextStyle().bigText(body.ifBlank { "Deine Erinnerungen erscheinen hier." }))
            .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(silent).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setCategory(Notification.CATEGORY_REMINDER).build()
        manager(context).notify(if(test) 102 else ID,notification)
    }
}

class WakeWorker(context: Context, params: WorkerParameters): CoroutineWorker(context,params) {
    override suspend fun doWork(): Result {
        if(isWatch(applicationContext)) return Result.success()
        return try {
            try { WearSync.pull(applicationContext) } catch(e: CancellationException) { throw e } catch(_: Exception) { }
            check(applicationContext, false)
            Result.success()
        } catch(e: CancellationException) { throw e } catch(e: Exception) {
            prefs(applicationContext).edit().putString("status","Abruf fehlgeschlagen: ${e.javaClass.simpleName}").apply()
            Result.retry()
        }
    }
    companion object {
        private val mutex = Mutex()
        fun schedule(context: Context) {
            if(!isWatch(context)) WorkManager.getInstance(context).enqueueUniquePeriodicWork("wake-periodic",ExistingPeriodicWorkPolicy.KEEP,PeriodicWorkRequestBuilder<WakeWorker>(15,TimeUnit.MINUTES).build())
        }
        fun checkSoon(context: Context) {
            if(!isWatch(context)) WorkManager.getInstance(context).enqueueUniqueWork("wake-now",ExistingWorkPolicy.APPEND_OR_REPLACE,OneTimeWorkRequestBuilder<WakeWorker>().build())
        }
        suspend fun check(context: Context, foreground: Boolean): String = mutex.withLock {
            val p = prefs(context)
            fun status(value: String): String { p.edit().putString("status",value).apply(); return value }
            val client = HealthAccess.client(context) ?: return@withLock status("Health Connect nicht verfügbar")
            val granted = client.permissionController.getGrantedPermissions()
            if(HealthAccess.sleep !in granted) return@withLock status("Schlafzugriff noch nicht erlaubt")
            if(!foreground && (!HealthAccess.backgroundAvailable(client) || HealthAccess.background !in granted)) return@withLock status("Hintergrundzugriff fehlt")
            val now = System.currentTimeMillis()
            val sessions = mutableListOf<SleepWindow>()
            var token: String? = null
            do {
                val result = client.readRecords(ReadRecordsRequest(SleepSessionRecord::class, timeRangeFilter = TimeRangeFilter.between(Instant.ofEpochMilli(now-72*WakePolicy.HOUR), Instant.ofEpochMilli(now)), pageToken = token))
                sessions += result.records.map { SleepWindow(it.startTime.toEpochMilli(),it.endTime.toEpochMilli(),it.metadata.dataOrigin.packageName) }
                token = result.pageToken
            } while(!token.isNullOrEmpty())
            p.edit().putLong("lastCheck",now).putString("sources",sessions.map { it.source }.distinct().joinToString()).apply()
            val selectedSource = p.getString("source", "").orEmpty()
            val candidates = if(selectedSource.isBlank()) sessions else sessions.filter { it.source == selectedSource }
            val last = p.getLong("lastWake",0)
            val decision = WakePolicy.choose(candidates,now,last) ?: return@withLock status("Noch kein abgeschlossener Hauptschlaf gefunden")
            val sleep = decision.sleep
            p.edit().putLong("detectedEnd",sleep.end).apply()
            val notes = Store(context).use { it.list().filter { n -> WakePolicy.eligible(n.created,n.done,n.deleted,sleep.start) }.sortedBy { it.created } }
            if(notes.isEmpty()) return@withLock status("Hauptschlaf erkannt · keine offenen Erinnerungen davor")
            if(!ReminderNotifications.allowed(context)) return@withLock status("Benachrichtigungen bitte erlauben")
            val notified = if(decision.sameWake) p.getStringSet("notifiedIds",emptySet())!!.toSet() else emptySet()
            val newNotes = notes.filter { it.id !in notified }
            if(newNotes.isEmpty()) return@withLock status("Für diesen Schlaf bereits erinnert")
            ReminderNotifications.send(context,notes,silent = decision.sameWake)
            p.edit().putLong("lastWake",maxOf(last,sleep.end)).putStringSet("notifiedIds",notified+notes.map { it.id }).apply()
            status("Erinnerung gesendet · ${notes.size} offen")
        }
    }
}
