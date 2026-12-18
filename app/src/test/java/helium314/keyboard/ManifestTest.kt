// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard

import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Keyboard: the manifest's intent matching and the debug Store's door
// https://developer.android.com/about/versions/16/behavior-changes-16
// https://developer.android.com/guide/topics/manifest/uses-permission-element
@RunWith(RobolectricTestRunner::class)
class ManifestTest {
    private val android = "http://schemas.android.com/apk/res/android"

    private fun mainManifest() = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        .newDocumentBuilder().parse(File("src/main/AndroidManifest.xml"))

    @Test fun `the application matches intents against their filters only`() {
        val application = mainManifest().getElementsByTagName("application").item(0) as org.w3c.dom.Element
        assertEquals("enforceIntentFilter", application.getAttributeNS(android, "intentMatchingFlags"))
    }

    @Test fun `the settings activity opened by class name keeps its own flag none`() {
        val activities = mainManifest().getElementsByTagName("activity")
        val settings = (0 until activities.length).map { activities.item(it) as org.w3c.dom.Element }
            .first { it.getAttributeNS(android, "name") == "helium314.keyboard.settings.SettingsActivity2" }
        assertEquals("none", settings.getAttributeNS(android, "intentMatchingFlags"))
    }

    @Test fun `the debug build asks the debug Store's door`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        assertTrue(info.requestedPermissions!!.contains("com.yaz.store.debug.permission.DOOR"))
    }
}
