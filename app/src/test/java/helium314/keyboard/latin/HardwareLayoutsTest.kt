// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.latin

import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.input.InputManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.xmlpull.v1.XmlPullParser

// Source: the pattern of this app's own Robolectric tests (EmojiFirstTest); what is read back is what Android's
// KeyboardLayoutManager reads (visitAllKeyboardLayouts, visitKeyboardLayoutsInPackage):
// https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/main/services/core/java/com/android/server/input/KeyboardLayoutManager.java
// The expected keys are copied from xkeyboard-config's symbols/dz, "azerty-oss" and "ber":
// https://gitlab.freedesktop.org/xkeyboard-config/xkeyboard-config/-/raw/master/symbols/dz
@RunWith(RobolectricTestRunner::class)
class HardwareLayoutsTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val androidNs = "http://schemas.android.com/apk/res/android"

    // xkb position -> key of AOSP's French map (keyboard_layout_french.kcm: its "map key" lines and its key names)
    private val positions = mapOf(
        "TLDE" to "GRAVE",
        "AE01" to "1", "AE02" to "2", "AE03" to "3", "AE04" to "4", "AE05" to "5", "AE06" to "6",
        "AE07" to "7", "AE08" to "8", "AE09" to "9", "AE10" to "0", "AE11" to "MINUS", "AE12" to "EQUALS",
        "AD01" to "A", "AD02" to "Z", "AD03" to "E", "AD04" to "R", "AD05" to "T", "AD06" to "Y",
        "AD07" to "U", "AD08" to "I", "AD09" to "O", "AD10" to "P", "AD11" to "LEFT_BRACKET", "AD12" to "RIGHT_BRACKET",
        "AC01" to "Q", "AC02" to "S", "AC03" to "D", "AC04" to "F", "AC05" to "G", "AC06" to "H",
        "AC07" to "J", "AC08" to "K", "AC09" to "L", "AC10" to "M", "AC11" to "APOSTROPHE", "BKSL" to "BACKSLASH",
        "LSGT" to "PLUS", "AB01" to "W", "AB02" to "X", "AB03" to "C", "AB04" to "V", "AB05" to "B", "AB06" to "N",
        "AB07" to "COMMA", "AB08" to "SEMICOLON", "AB09" to "PERIOD", "AB10" to "SLASH",
    )

    // dz "azerty-oss": z Z ẓ Ẓ and the nine others, the levels base, shift, ralt, shift+ralt
    private val azertyOss = mapOf(
        "AD02" to listOf('z'.code, 'Z'.code, 0x1E93, 0x1E92),
        "AD04" to listOf('r'.code, 'R'.code, 0x1E5B, 0x1E5A),
        "AD05" to listOf('t'.code, 'T'.code, 0x1E6D, 0x1E6C),
        "AD09" to listOf('o'.code, 'O'.code, 0x025B, 0x0190),
        "AC02" to listOf('s'.code, 'S'.code, 0x1E63, 0x1E62),
        "AC03" to listOf('d'.code, 'D'.code, 0x1E0D, 0x1E0C),
        "AC05" to listOf('g'.code, 'G'.code, 0x01E7, 0x01E6),
        "AC06" to listOf('h'.code, 'H'.code, 0x1E25, 0x1E24),
        "AB03" to listOf('c'.code, 'C'.code, 0x010D, 0x010C),
        "AB04" to listOf('v'.code, 'V'.code, 0x0263, 0x0194),
    )

    // dz "ber": every key, the levels as written there (dead_* as the combining mark)
    private val ber = mapOf(
        "TLDE" to listOf(0xB2, 0xB3, 0xB9, 0x0327),
        "AE01" to listOf(0x26, 0x31, 0x030C, 0x0328),
        "AE02" to listOf(0xE9, 0x32, 0x7E, 0xC9),
        "AE03" to listOf(0x22, 0x33, 0x23, 0x0306),
        "AE04" to listOf(0x27, 0x34, 0x7B, 0x2014),
        "AE05" to listOf(0x28, 0x35, 0x5B, 0x2013),
        "AE06" to listOf(0x2D, 0x36, 0x7C, 0x2011),
        "AE07" to listOf(0xE8, 0x37, 0x60, 0xC8),
        "AE08" to listOf(0x5F, 0x38, 0x5C, 0x2122),
        "AE09" to listOf(0xE7, 0x39, 0x5E, 0xC7),
        "AE10" to listOf(0xE0, 0x30, 0x40, 0xC0),
        "AE11" to listOf(0x29, 0xB0, 0x5D, 0x2260),
        "AE12" to listOf(0x3D, 0x2B, 0x7D, 0xB1),
        "AD01" to listOf(0x2D30),
        "AD02" to listOf(0x2D63, 0x2D65, 0x2D64),
        "AD03" to listOf(0x2D3B, 0x2D66),
        "AD04" to listOf(0x2D54, 0x2D55),
        "AD05" to listOf(0x2D5C, 0x2D5F, 0x2D5D),
        "AD06" to listOf(0x2D62),
        "AD07" to listOf(0x2D53),
        "AD08" to listOf(0x2D49),
        "AD09" to listOf(0x2D44, 0x2D67),
        "AD10" to listOf(0x2D43),
        "AD11" to listOf(0x2D6F),
        "AD12" to listOf(0x24, 0xA3, 0xF8, 0xD8),
        "AC01" to listOf(0x2D47, 0x2D48),
        "AC02" to listOf(0x2D59, 0x2D5A),
        "AC03" to listOf(0x2D37, 0x2D39, 0x2D38, 0x2D3A),
        "AC04" to listOf(0x2D3C),
        "AC05" to listOf(0x2D33, 0x2D35, 0x2D34, 0x2D36),
        "AC06" to listOf(0x2D40, 0x2D41, 0x2D42),
        "AC07" to listOf(0x2D4A, 0x2D4B, 0x2D4C),
        "AC08" to listOf(0x2D3D, 0x2D3F, 0x2D3E),
        "AC09" to listOf(0x2D4D),
        "AC10" to listOf(0x2D4E),
        "AC11" to listOf(0xF9, 0x25, 0x0301, 0xD9),
        "BKSL" to listOf(0x2A, 0xB5, 0x0300, 0x0304),
        "LSGT" to listOf(0x3C, 0x3E, 0x2264, 0x2265),
        "AB01" to listOf(0x2D61),
        "AB02" to listOf(0x2D45, 0x2D46),
        "AB03" to listOf(0x2D5B, 0x2D5E),
        "AB04" to listOf(0x2D56, 0x2D57, 0x2D58, 0x2D60),
        "AB05" to listOf(0x2D31, 0x2D32, 0x2D52),
        "AB06" to listOf(0x2D4F, 0x2D50, 0x2D51),
        "AB07" to listOf(0x2C, 0x3F, 0xBF, 0x2026),
        "AB08" to listOf(0x3B, 0x2E, 0xD7, 0x22C5),
        "AB09" to listOf(0x3A, 0x2F, 0xF7, 0x2215),
        "AB10" to listOf(0x21, 0xA7, 0xA1, 0x2212),
    )

    // the levels of a table row, as the .kcm names them
    private val levels = listOf("base", "shift", "ralt", "shift+ralt")

    // KeyCharacterMap.java's addCombining table, the ones a .kcm may use
    private val androidCombining = setOf(
        0x0300, 0x0301, 0x0302, 0x0303, 0x0304, 0x0306, 0x0308, 0x030C, 0x0323, 0x0327, 0x0328,
    )

    private class Layout(val name: String, val raw: Int)

    private fun declaredLayouts(): List<Layout> {
        val intent = Intent(InputManager.ACTION_QUERY_KEYBOARD_LAYOUTS)
        val receivers = context.packageManager.queryBroadcastReceivers(intent, PackageManager.GET_META_DATA)
        val ours = receivers.single { it.activityInfo.packageName == context.packageName }
        assertEquals("helium314.keyboard.latin.hardware.InputDeviceReceiver", ours.activityInfo.name)
        val resId = ours.activityInfo.metaData.getInt(InputManager.META_DATA_KEYBOARD_LAYOUTS)
        assertNotEquals(0, resId)
        val result = mutableListOf<Layout>()
        context.resources.getXml(resId).use { p ->
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                if (p.eventType == XmlPullParser.START_TAG && p.name == "keyboard-layout") {
                    result += Layout(
                        p.getAttributeValue(androidNs, "name"),
                        p.getAttributeResourceValue(androidNs, "keyboardLayout", 0),
                    )
                }
            }
        }
        return result
    }

    private fun rawText(name: String): String {
        val id = context.resources.getIdentifier(name, "raw", context.packageName)
        assertNotEquals("raw/$name", 0, id)
        return context.resources.openRawResource(id).bufferedReader().use { it.readText() }
    }

    // key NAME { behaviour: 'c' } blocks; "shift, capslock:" names two behaviours; '\uXXXX', '\\' and '\'' escapes
    private fun parseKcm(text: String): Map<String, Map<String, Int>> {
        val keys = mutableMapOf<String, MutableMap<String, Int>>()
        var current: MutableMap<String, Int>? = null
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.startsWith("#") || line.isEmpty()) continue
            val start = Regex("""^key\s+(\w+)\s*\{$""").find(line)
            if (start != null) { current = keys.getOrPut(start.groupValues[1]) { mutableMapOf() }; continue }
            if (line == "}") { current = null; continue }
            val level = Regex("""^([a-z+, ]+):\s*'(.*)'$""").find(line) ?: continue
            val c = unescape(level.groupValues[2])
            for (behaviour in level.groupValues[1].split(',')) current!![behaviour.trim()] = c
        }
        return keys
    }

    private fun unescape(s: String): Int = when {
        s.startsWith("\\u") -> s.substring(2).toInt(16)
        s == "\\\\" -> '\\'.code
        s == "\\'" -> '\''.code
        else -> { assertEquals(1, s.codePointCount(0, s.length)); s.codePointAt(0) }
    }

    @Test
    fun `the receiver is found with two layouts whose files open`() {
        val layouts = declaredLayouts()
        assertEquals(
            listOf("keyboard_layout_berber_algeria_latin", "keyboard_layout_berber_algeria_tifinagh"),
            layouts.map { it.name },
        )
        for (layout in layouts) {
            assertNotEquals(0, layout.raw)
            assertTrue(context.resources.openRawResource(layout.raw).use { it.available() > 0 })
        }
    }

    @Test
    fun `azerty-oss keys read back from the Latin file`() {
        val keys = parseKcm(rawText("keyboard_layout_berber_algeria_latin"))
        for ((position, expected) in azertyOss) {
            val key = keys[positions.getValue(position)]
            assertNotNull(position, key)
            expected.forEachIndexed { i, c -> assertEquals("$position ${levels[i]}", c, key!![levels[i]]) }
        }
    }

    @Test
    fun `ber keys read back from the Tifinagh file`() {
        val keys = parseKcm(rawText("keyboard_layout_berber_algeria_tifinagh"))
        for ((position, expected) in ber) {
            val key = keys[positions.getValue(position)]
            assertNotNull(position, key)
            expected.forEachIndexed { i, c -> assertEquals("$position ${levels[i]}", c, key!![levels[i]]) }
            for (i in expected.size until levels.size) assertEquals("$position ${levels[i]} absent", null, key!![levels[i]])
        }
        assertEquals(ber.size, keys.size)
    }

    @Test
    fun `every combining mark is one Android's KeyCharacterMap takes`() {
        for (name in listOf("keyboard_layout_berber_algeria_latin", "keyboard_layout_berber_algeria_tifinagh")) {
            for ((key, levelsOfKey) in parseKcm(rawText(name))) {
                for ((level, c) in levelsOfKey) {
                    if (c in 0x0300..0x036F) assertTrue("$name $key $level U+%04X".format(c), c in androidCombining)
                }
            }
        }
    }
}
