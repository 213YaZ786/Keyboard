// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

// Robolectric's recipes for content observers and providers:
// https://github.com/robolectric/robolectric/blob/master/robolectric/src/test/java/org/robolectric/shadows/ShadowContentResolverTest.java
// https://github.com/robolectric/robolectric/blob/master/robolectric/src/test/java/org/robolectric/android/controller/ContentProviderControllerTest.java
// The code tested: HeliBoard's 4034b46 (StuffReceiver, ExpandableDictionaryUtils)
// https://raw.githubusercontent.com/HeliBorg/HeliBoard/4034b46bb601271a77957fe083944fe719f3c239/app/src/main/java/helium314/keyboard/latin/StuffReceiver.kt
import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Looper
import android.provider.BaseColumns
import android.provider.ContactsContract
import android.provider.UserDictionary.Words
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.ShadowBinaryDictionaryUtils
import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.ShadowInputMethodService
import helium314.keyboard.ShadowLocaleManagerCompat
import helium314.keyboard.latin.dictionary.AppsBinaryDictionary
import helium314.keyboard.latin.dictionary.ContactsBinaryDictionary
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.dictionary.ExpandableBinaryDictionary
import helium314.keyboard.latin.dictionary.ExpandableDictionaryUtils
import helium314.keyboard.latin.dictionary.UserBinaryDictionary
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [
    ShadowLocaleManagerCompat::class,
    ShadowInputMethodManager2::class,
    ShadowInputMethodService::class,
    ShadowKeyboardSwitcher::class,
    ShadowBinaryDictionaryUtils::class,
])
class DictionaryReloadTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    // dictionaries that only carry a name: ExpandableDictionaryUtils decides on it alone
    private class NamedDictionary(context: Context, name: String, type: String) :
        ExpandableBinaryDictionary(context, "$name.en", Locale.ENGLISH, type, null) {
        override fun loadInitialContentsLocked() {}
    }

    private val contacts = NamedDictionary(app, ContactsBinaryDictionary.NAME, Dictionary.TYPE_CONTACTS)
    private val apps = NamedDictionary(app, AppsBinaryDictionary.NAME, Dictionary.TYPE_APPS)
    private val personal = NamedDictionary(app, UserBinaryDictionary.NAME, Dictionary.TYPE_USER)

    // the system's contacts: one person, so the count changes from the 0 ContactsUtils starts with
    class FakeContactsProvider : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor {
            val columns = projection ?: arrayOf(BaseColumns._ID)
            val cursor = MatrixCursor(columns)
            if (uri.toString().startsWith(ContactsContract.Contacts.CONTENT_URI.toString()))
                cursor.addRow(columns.map {
                    when (it) {
                        ContactsContract.Contacts.DISPLAY_NAME -> "Marie Curie"
                        else -> 1L
                    }
                })
            return cursor
        }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
    }

    @BeforeTest fun setup() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS)
        Robolectric.setupContentProvider(FakeContactsProvider::class.java, ContactsContract.AUTHORITY)
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        shadowOf(app.packageManager).addResolveInfoForIntent(launcherIntent, ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = "com.example.notes"
                name = "com.example.notes.Main"
                nonLocalizedLabel = "Example Notes"
                applicationInfo = ApplicationInfo().apply { packageName = "com.example.notes" }
            }
        })
        app.prefs().edit()
            .putBoolean(Settings.PREF_USE_CONTACTS, true)
            .putBoolean(Settings.PREF_USE_APPS, true)
            .putBoolean(Settings.PREF_KEY_USE_PERSONALIZED_DICTS, true)
            .commit()
    }

    private fun markAllUpToDate() {
        ExpandableDictionaryUtils.setHasUpdated(contacts)
        ExpandableDictionaryUtils.setHasUpdated(apps)
        ExpandableDictionaryUtils.setHasUpdated(personal)
        assertFalse(ExpandableDictionaryUtils.needsUpdate(contacts))
        assertFalse(ExpandableDictionaryUtils.needsUpdate(apps))
        assertFalse(ExpandableDictionaryUtils.needsUpdate(personal))
    }

    private fun waitFor(what: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + 5000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            if (what()) return true
            Thread.sleep(20)
        }
        return what()
    }

    @Test fun contactsChangeMarksContactsOutOfDate() {
        Robolectric.setupService(LatinIME::class.java)
        markAllUpToDate()
        app.contentResolver.notifyChange(ContactsContract.Contacts.CONTENT_URI, null)
        assertTrue(waitFor { ExpandableDictionaryUtils.needsUpdate(contacts) })
        assertFalse(ExpandableDictionaryUtils.needsUpdate(apps))
        assertFalse(ExpandableDictionaryUtils.needsUpdate(personal))
    }

    @Test fun packageAddedMarksAppsOutOfDate() {
        Robolectric.setupService(LatinIME::class.java)
        markAllUpToDate()
        app.sendBroadcast(Intent(Intent.ACTION_PACKAGE_ADDED, Uri.parse("package:com.example.notes")))
        assertTrue(waitFor { ExpandableDictionaryUtils.needsUpdate(apps) })
        assertFalse(ExpandableDictionaryUtils.needsUpdate(contacts))
        assertFalse(ExpandableDictionaryUtils.needsUpdate(personal))
    }

    @Test fun personalWordMarksPersonalDictionaryOutOfDate() {
        Robolectric.setupService(LatinIME::class.java)
        markAllUpToDate()
        app.contentResolver.notifyChange(Words.CONTENT_URI, null)
        assertTrue(waitFor { ExpandableDictionaryUtils.needsUpdate(personal) })
        assertFalse(ExpandableDictionaryUtils.needsUpdate(contacts))
        assertFalse(ExpandableDictionaryUtils.needsUpdate(apps))
    }

    @Test fun dictionaryResetRegistersTheObserversOnce() {
        val latinIME = Robolectric.setupService(LatinIME::class.java)
        fun observers(uri: Uri) = shadowOf(app.contentResolver).getContentObservers(uri).size
        assertEquals(1, observers(Words.CONTENT_URI))
        assertEquals(1, observers(ContactsContract.Contacts.CONTENT_URI))
        latinIME.resetDictionaryFacilitator(Locale.ENGLISH)
        latinIME.resetDictionaryFacilitator(Locale.ENGLISH)
        assertEquals(1, observers(Words.CONTENT_URI))
        assertEquals(1, observers(ContactsContract.Contacts.CONTENT_URI))
    }
}
