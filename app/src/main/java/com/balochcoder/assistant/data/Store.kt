package com.balochcoder.assistant.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.balochcoder.assistant.domain.*
import javax.crypto.SecretKey

interface EntryRepository {
    fun all(): List<Entry>
    fun add(entry: Entry): Long
    fun complete(id: Long, done: Boolean)
    fun remove(id: Long)
    fun get(id: Long): Entry?
}

/**
 * v2 encrypts every user-entered title/body/project in place. Metadata stays indexed and readable.
 * SQLiteOpenHelper wraps migrations in a transaction; any error rolls back v1 without deleting it.
 * No plaintext fallback or destructive downgrade.
 */
class Store(context: Context) : SQLiteOpenHelper(context.applicationContext, "assistant.db", null, 2), EntryRepository {
    companion object {
        // Several Android components open independent helpers. Serialize open/migration within this process.
        private val openLock=Any()
    }
    override fun getWritableDatabase(): SQLiteDatabase = synchronized(openLock){super.getWritableDatabase()}
    override fun getReadableDatabase(): SQLiteDatabase = synchronized(openLock){super.getReadableDatabase()}
    private val app = context.applicationContext
    private var cachedKey: SecretKey? = null
    private var migrated = false
    private fun key(create: Boolean = false): SecretKey =
        cachedKey ?: PersonalDataKey.get("baloch_jarvis_entries_aes_v2", create).also { cachedKey = it }
    init { setWriteAheadLoggingEnabled(true) }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.rawQuery("PRAGMA secure_delete=ON",null).use{it.moveToFirst()}
    }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE entries(id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, project TEXT NOT NULL, due INTEGER, done INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL)""")
        db.execSQL("CREATE INDEX idx_due ON entries(kind,done,due)")
        key(true)
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        check(oldVersion == 1 && newVersion == 2) { "Unsupported migration." }
        val secret = key(true)
        // Paged migration: encrypt in bounded batches, and never overwrite a row until encryption succeeds.
        var lastId = 0L
        while (true) {
            val batch = db.query("entries", arrayOf("id","kind","title","body","project"), "id>?",
                arrayOf(lastId.toString()), null, null, "id ASC", "100").use { c ->
                buildList {
                    while (c.moveToNext()) {
                        val id = c.getLong(0)
                        val kind = Kind.valueOf(c.getString(1))
                        add(id to EntryCipher.encrypt(EntryCipher.Fields(c.getString(2),c.getString(3),c.getString(4)),secret,app.packageName,id,kind))
                    }
                }
            }
            if (batch.isEmpty()) break
            for ((id, encrypted) in batch) {
                val changed = db.update("entries", ContentValues().apply {
                    put("title", encrypted); put("body",""); put("project","")
                }, "id=?", arrayOf(id.toString()))
                check(changed == 1)
                lastId = id
            }
        }
        migrated = true
    }
    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        // Best effort only: older plaintext WAL pages and filesystem recovery are not guaranteed erased.
        if(migrated && !db.isReadOnly && db.isWriteAheadLoggingEnabled)runCatching{db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)",null).use{it.moveToFirst()}}
    }
    // No automatic key or database replacement if encrypted content cannot be read.
    private fun query(where: String? = null, args: Array<String>? = null, limit: String? = null, search: String? = null): List<Entry> =
        readableDatabase.query("entries", null, where, args, null, null, "created DESC, id DESC", if(search==null)limit else null).use { c ->
            buildList {
                while(c.moveToNext()) {
                    val id=c.getLong(0); val kind=Kind.valueOf(c.getString(1))
                    val fields=EntryCipher.decrypt(c.getString(2),key(),app.packageName,id,kind)
                    if(search!=null&&!fields.title.contains(search,true)&&!fields.body.contains(search,true))continue
                    add(Entry(id, kind, fields.title,fields.body,fields.project,
                        if(c.isNull(5)) null else c.getLong(5), c.getInt(6)==1, c.getLong(7)))
                    if(search!=null&&limit!=null&&size>=limit.toInt())break
                }
            }
        }
    override fun all() = query()
    fun recent(kind:Kind?=null,limit:Int=10,search:String?=null,pendingOnly:Boolean=false):List<Entry>{
        val clauses=mutableListOf<String>(); val args=mutableListOf<String>()
        if(kind!=null){clauses.add("kind=?");args.add(kind.name)}
        if(pendingOnly)clauses.add("done=0")
        return query(clauses.takeIf{it.isNotEmpty()}?.joinToString(" AND "),args.toTypedArray(),limit.coerceIn(1,50).toString(),search?.take(100)?.takeUnless{it.isBlank()})
    }
    fun pendingReminders(now:Long=System.currentTimeMillis()) = query("kind=? AND done=0 AND due>?",arrayOf(Kind.REMINDER.name,now.toString()))
    override fun get(id: Long) = query("id=?",arrayOf(id.toString())).firstOrNull()
    override fun add(entry: Entry): Long {
        val db=writableDatabase
        val secret=key()
        db.beginTransaction()
        try {
            // Use temporary empty fields; plaintext is never written. Roll back if encryption fails.
            val id=db.insertOrThrow("entries", null, ContentValues().apply {
                put("kind",entry.kind.name); put("title",""); put("body",""); put("project","")
                if(entry.due == null) putNull("due") else put("due",entry.due)
                put("done",if(entry.done) 1 else 0); put("created",entry.created)
            })
            val record=EntryCipher.encrypt(EntryCipher.Fields(entry.title,entry.body,entry.project),secret,app.packageName,id,entry.kind)
            check(db.update("entries",ContentValues().apply{put("title",record)},"id=?",arrayOf(id.toString()))==1)
            db.setTransactionSuccessful()
            return id
        } finally { db.endTransaction() }
    }
    override fun complete(id: Long, done: Boolean) {
        // Authenticate existing text before mutating metadata.
        check(get(id)!=null)
        check(writableDatabase.update("entries", ContentValues().apply { put("done",if(done) 1 else 0) }, "id=?",arrayOf(id.toString()))==1)
    }
    override fun remove(id: Long) { writableDatabase.delete("entries","id=?",arrayOf(id.toString())) }
}
