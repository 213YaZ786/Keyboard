// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals

// Keyboard: the backup's database holds no clip and keeps the gesture data; a restore without clips keeps the current ones
// (FlorisBoard's BackupArchiveFilter, inclClipboard* false)
// https://raw.githubusercontent.com/florisboard/florisboard/d92cf48825ef2d751c751b7f1838af9f87603ffb/app/src/main/kotlin/dev/patrickgold/florisboard/app/settings/advanced/BackupArchiveFilter.kt
@RunWith(RobolectricTestRunner::class)
class DatabaseBackupTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun count(file: java.io.File, table: String): Int =
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT COUNT(*) FROM $table", null).use { it.moveToFirst(); it.getInt(0) }
        }

    private fun seed() {
        val db = Database.getInstance(context).writableDatabase
        db.execSQL("DELETE FROM CLIPBOARD")
        db.execSQL("DELETE FROM GESTURE_DATA")
        db.execSQL("INSERT INTO CLIPBOARD (TIMESTAMP, PINNED, TEXT, SENSITIVE) VALUES (1, 0, 'secret clip', 0)")
        db.execSQL("INSERT INTO GESTURE_DATA (TIMESTAMP, WORD, EXPORTED, SOURCE_ACTIVE, DATA) VALUES (1, 'word', 0, 0, '{}')")
    }

    @Test fun `the backup copy has no clip and keeps the gesture data`() {
        seed()
        val copy = java.io.File(context.cacheDir, "backup_copy.db")
        Database.vacuumIntoWithoutClips(context, copy)
        assertEquals(0, count(copy, "CLIPBOARD"))
        assertEquals(1, count(copy, "GESTURE_DATA"))
        assertEquals(false, copy.readBytes().toString(Charsets.ISO_8859_1).contains("secret clip"))
        // the live database still holds its clip
        Database.getInstance(context).readableDatabase.rawQuery("SELECT COUNT(*) FROM CLIPBOARD", null).use {
            it.moveToFirst(); assertEquals(1, it.getInt(0))
        }
    }

    @Test fun `a restored database without clips leaves the current clips`() {
        seed()
        val restored = context.getDatabasePath(Database.NAME + "_restored")
        Database.vacuumIntoWithoutClips(context, restored)
        val dao = ClipboardDao.getInstance(context)!!
        dao.clear()
        dao.addClip(2L, false, "kept clip")
        Database.copyFromDb(restored, context)
        assertEquals(1, dao.count())
        assertEquals("kept clip", dao.getAt(0).text.toString())
    }
}
