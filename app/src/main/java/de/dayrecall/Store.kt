package de.dayrecall

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID

data class Note(val id: String, val text: String, val created: Long, val done: Boolean = false, val deleted: Boolean = false, val pending: Boolean = false)

class Store(context: Context): SQLiteOpenHelper(context.applicationContext, "notes.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) { db.execSQL("CREATE TABLE notes (id TEXT PRIMARY KEY, text TEXT NOT NULL, created INTEGER NOT NULL, done INTEGER NOT NULL DEFAULT 0, deleted INTEGER NOT NULL DEFAULT 0, pending INTEGER NOT NULL DEFAULT 0)") }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    fun add(text: String, pending: Boolean = false): Note {
        val note = Note(UUID.randomUUID().toString(), text.trim().take(2000), System.currentTimeMillis(), pending = pending)
        insert(note); return note
    }
    fun insert(note: Note) {
        require(note.text.isNotBlank())
        val values = ContentValues().apply { put("id", note.id); put("text", note.text); put("created", note.created); put("done", if(note.done) 1 else 0); put("deleted", if(note.deleted) 1 else 0); put("pending", if(note.pending) 1 else 0) }
        writableDatabase.insertWithOnConflict("notes", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }
    fun list(): List<Note> = readableDatabase.rawQuery("SELECT id,text,created,done,deleted,pending FROM notes WHERE deleted=0 ORDER BY created DESC", null).use { c ->
        buildList { while(c.moveToNext()) add(Note(c.getString(0), c.getString(1), c.getLong(2), c.getInt(3)==1, c.getInt(4)==1, c.getInt(5)==1)) }
    }
    fun done(id: String, done: Boolean) = update(id, ContentValues().apply { put("done", if(done) 1 else 0) })
    fun edit(id: String, text: String) = update(id, ContentValues().apply { put("text", text.trim().take(2000)) })
    fun delete(id: String) = update(id, ContentValues().apply { put("deleted",1); put("text", ""); put("pending",0) })
    fun transmitted(id: String) = update(id, ContentValues().apply { put("pending",0) })
    private fun update(id: String, values: ContentValues) { writableDatabase.update("notes", values, "id=?", arrayOf(id)) }
}

fun isWatch(context: Context) = context.packageManager.hasSystemFeature("android.hardware.type.watch")
fun prefs(context: Context) = context.getSharedPreferences("dayrecall", Context.MODE_PRIVATE)
