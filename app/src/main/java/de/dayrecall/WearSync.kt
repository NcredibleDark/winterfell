package de.dayrecall

import android.content.Context
import android.net.Uri
import androidx.work.*
import com.google.android.gms.wearable.*
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.CancellationException

object WearSync {
    const val PREFIX = "/dayrecall/note/"
    fun queue(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork("wear-outbox", ExistingWorkPolicy.APPEND_OR_REPLACE, OneTimeWorkRequestBuilder<WearOutboxWorker>().build())
    }
    fun importItem(context: Context, item: DataItem): Boolean {
        if (isWatch(context) || item.uri.path?.startsWith(PREFIX) != true) return false
        return try {
            val map = DataMapItem.fromDataItem(item).dataMap
            val id = map.getString("id") ?: return false
            val body = map.getString("text")?.trim()?.take(2000) ?: return false
            val created = map.getLong("created")
            if (body.isBlank() || created <= 0 || !id.matches(Regex("[0-9a-fA-F-]{36}")) || item.uri.path != PREFIX+id) return false
            Store(context).use { it.insert(Note(id,body,created)) }
            true
        } catch (_: Exception) { false }
    }
    suspend fun pull(context: Context) {
        if(isWatch(context)) return
        val client = Wearable.getDataClient(context)
        val items = client.getDataItems(Uri.parse("wear://*${PREFIX}"), DataClient.FILTER_PREFIX).await()
        val accepted = mutableListOf<Uri>()
        try { for(item in items) if(importItem(context,item)) accepted.add(item.uri) } finally { items.release() }
        for(uri in accepted) client.deleteDataItems(uri).await()
    }
}

class WearInboxService: WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        if(isWatch(this)) return
        var imported = false
        for(event in events) if(event.type == DataEvent.TYPE_CHANGED && WearSync.importItem(this, event.dataItem)) {
            imported = true
            Wearable.getDataClient(this).deleteDataItems(event.dataItem.uri)
        }
        if(imported) WakeWorker.checkSoon(this)
    }
}

class WearOutboxWorker(context: Context, params: WorkerParameters): CoroutineWorker(context,params) {
    override suspend fun doWork(): Result {
        if(!isWatch(applicationContext)) return Result.success()
        return try {
            val client = Wearable.getDataClient(applicationContext)
            Store(applicationContext).use { store ->
                for(note in store.list().filter { it.pending }) {
                    val request = PutDataMapRequest.create(WearSync.PREFIX+note.id).apply {
                        dataMap.putString("id",note.id); dataMap.putString("text",note.text); dataMap.putLong("created",note.created)
                    }.asPutDataRequest().setUrgent()
                    client.putDataItem(request).await()
                    store.transmitted(note.id)
                }
            }
            Result.success()
        } catch(e: CancellationException) { throw e } catch(_: Exception) { Result.retry() }
    }
}
