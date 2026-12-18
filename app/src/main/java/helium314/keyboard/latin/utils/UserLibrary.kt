// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

object UserLibrary {
    // Keyboard: HeliBoard refuses a user library in its nouserlib build type, ours refuses it in release too
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/main/java/helium314/keyboard/latin/utils/JniUtils.java#loadNativeLibrary
    @JvmStatic
    fun allowsUserLibrary(buildType: String?): Boolean = buildType != "release" && buildType != "nouserlib"
}
