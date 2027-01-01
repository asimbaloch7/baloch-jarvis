package com.balochcoder.assistant.data

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.balochcoder.assistant.domain.Entry
import com.balochcoder.assistant.domain.Kind
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/**
 * Run on a disposable emulator/test device, not the daily-use installation.
 * Each fixture has a unique database and preference name, never the user's data.
 * Uses real Android Keystore and SQLite, rather than JVM mocks.
 */
@RunWith(AndroidJUnit4::class)
class StorageMigrationTest {
    private class Fixture(base:Context):ContextWrapper(base),AutoCloseable {
        private val prefix="migration-test-"+UUID.randomUUID()
        private val dir=File(base.cacheDir,prefix).apply{mkdirs()}
        override fun getApplicationContext():Context=this
        override fun getDatabasePath(name:String):File=File(dir,name)
        override fun getSharedPreferences(name:String?,mode:Int):SharedPreferences=baseContext.getSharedPreferences(prefix+"-"+name,mode)
        override fun close(){
            baseContext.deleteSharedPreferences(prefix+"-jarvis_routines_v1")
            dir.deleteRecursively()
        }
    }
    private fun fixture()=Fixture(InstrumentationRegistry.getInstrumentation().targetContext)

    private fun oldDatabase(ctx:Fixture, invalid:Boolean=false) {
        SQLiteDatabase.openOrCreateDatabase(ctx.getDatabasePath("assistant.db"),null).use{db->
            db.execSQL("""CREATE TABLE entries(id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, project TEXT NOT NULL, due INTEGER, done INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL)""")
            db.execSQL("CREATE INDEX idx_due ON entries(kind,done,due)")
            db.execSQL("INSERT INTO entries VALUES (1,'TASK',?,?,?,12345,1,111)",arrayOf("Legacy title","Legacy body","Legacy project"))
            if(invalid)db.execSQL("INSERT INTO entries VALUES (2,'MEMORY',?,?,?,NULL,0,222)",arrayOf("Oversized","q".repeat(48001),""))
            db.version=1
        }
    }
    @Test fun versionOneMigrationPreservesFieldsAndMetadata()=fixture().use{ctx->
        oldDatabase(ctx)
        Store(ctx).use{store->
            val row=store.get(1)!!
            assertEquals(Entry(1,Kind.TASK,"Legacy title","Legacy body","Legacy project",12345,true,111),row)
            assertEquals(2,store.readableDatabase.version)
            store.readableDatabase.rawQuery("SELECT title,body,project FROM entries WHERE id=1",null).use{c->
                assertTrue(c.moveToFirst());assertTrue(c.getString(0).startsWith("v2:"))
                assertFalse(c.getString(0).contains("Legacy"));assertEquals("",c.getString(1));assertEquals("",c.getString(2))
            }
            val id=store.add(Entry(0,Kind.MEMORY,"New title","Private note"))
            assertEquals("Private note",store.get(id)?.body)
            store.complete(id,true);assertTrue(store.get(id)!!.done)
            store.remove(id);assertNull(store.get(id))
        }
        Store(ctx).use{assertEquals("Legacy title",it.get(1)?.title)}
    }
    @Test fun failedMigrationRollsBackWithoutResettingOriginalRows()=fixture().use{ctx->
        oldDatabase(ctx,true)
        Store(ctx).use{store->assertThrows(Exception::class.java){store.all()}}
        SQLiteDatabase.openDatabase(ctx.getDatabasePath("assistant.db").path,null,SQLiteDatabase.OPEN_READONLY).use{db->
            assertEquals(1,db.version)
            db.rawQuery("SELECT title FROM entries WHERE id=1",null).use{c->assertTrue(c.moveToFirst());assertEquals("Legacy title",c.getString(0))}
            db.rawQuery("SELECT COUNT(*) FROM entries",null).use{c->assertTrue(c.moveToFirst());assertEquals(2,c.getInt(0))}
        }
    }
    @Test fun freshDatabaseEncryptsNewRows()=fixture().use{ctx->
        Store(ctx).use{store->
            val id=store.add(Entry(0,Kind.MEMORY,"A safe note","سلام","test"))
            assertEquals("سلام",store.get(id)?.body)
            store.readableDatabase.rawQuery("SELECT title,body,project FROM entries",null).use{c->
                assertTrue(c.moveToFirst());assertTrue(c.getString(0).startsWith("v2:"));assertEquals("",c.getString(1));assertEquals("",c.getString(2))
            }
        }
    }
    @Test fun legacyRoutineMigratesAndCanBeReadAfterReopen()=fixture().use{ctx->
        val prefs=ctx.getSharedPreferences("jarvis_routines_v1",Context.MODE_PRIVATE)
        assertTrue(prefs.edit().putString("custom_routines","""[{"name":"Test calculator","commands":["open calculator"]}]""").commit())
        assertEquals("Test calculator",RoutineStore(ctx).custom().single().name)
        assertTrue(prefs.getString("custom_routines","")!!.startsWith("v2:"))
        assertEquals(listOf("open calculator"),RoutineStore(ctx).custom().single().commands)
    }
}
