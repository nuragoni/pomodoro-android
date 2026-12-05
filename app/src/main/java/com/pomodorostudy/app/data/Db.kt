package com.pomodorostudy.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.pomodorostudy.app.core.SessionRecord
import java.io.File

/** SQLite store. Every insert is committed immediately (autosave). Rollback journal => the .db file is self-contained for backups. */
class Db(private val ctx: Context) : SQLiteOpenHelper(ctx, NAME, null, 1) {
    companion object { const val NAME = "pomodoro.db" }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE sessions (id INTEGER PRIMARY KEY AUTOINCREMENT, date TEXT NOT NULL, start_ts INTEGER NOT NULL,
            end_ts INTEGER NOT NULL, type TEXT NOT NULL, planned INTEGER NOT NULL, actual INTEGER NOT NULL, status TEXT NOT NULL)""")
        db.execSQL("CREATE INDEX idx_sessions_date ON sessions(date)")
    }
    override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {}

    fun add(r: SessionRecord): SessionRecord {
        val v = ContentValues().apply {
            put("date", r.date); put("start_ts", r.startTs); put("end_ts", r.endTs); put("type", r.type)
            put("planned", r.planned); put("actual", r.actual); put("status", r.status)
        }
        return r.copy(id = writableDatabase.insertOrThrow("sessions", null, v))
    }

    fun all(): List<SessionRecord> {
        val out = ArrayList<SessionRecord>()
        readableDatabase.rawQuery("SELECT id,date,start_ts,end_ts,type,planned,actual,status FROM sessions ORDER BY start_ts", null).use { c ->
            while (c.moveToNext()) out += SessionRecord(c.getLong(0), c.getString(1), c.getLong(2), c.getLong(3), c.getString(4), c.getInt(5), c.getInt(6), c.getString(7))
        }
        return out
    }

    fun resetStats() { writableDatabase.execSQL("DELETE FROM sessions") }

    fun file(): File = ctx.getDatabasePath(NAME)

    /** Copies the database into [out]. */
    fun backupTo(out: java.io.OutputStream) { close(); file().inputStream().use { it.copyTo(out) } }

    /** Validates then replaces the database from [input]. Caller must reload data afterwards. */
    fun restoreFrom(input: java.io.InputStream) {
        val tmp = File(ctx.cacheDir, "restore.db")
        tmp.outputStream().use { input.copyTo(it) }
        val chk = SQLiteDatabase.openDatabase(tmp.path, null, SQLiteDatabase.OPEN_READONLY)
        try {
            chk.rawQuery("SELECT count(*) FROM sqlite_master WHERE name='sessions'", null).use { c ->
                c.moveToFirst(); if (c.getInt(0) != 1) throw IllegalArgumentException("This file is not a Pomodoro Study backup.")
            }
        } finally { chk.close() }
        close()
        tmp.copyTo(file(), overwrite = true)
        File(file().path + "-journal").delete()
    }
}
