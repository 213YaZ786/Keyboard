import com.android.build.api.variant.ApplicationVariant

plugins {
    id("com.android.application")
    kotlin("plugin.serialization") version "2.4.21"
    kotlin("plugin.compose") version "2.4.21"
    // Screens drawn on the JVM and compared, Roborazzi's README setup
    // (https://github.com/takahirom/roborazzi/blob/main/README.md): the suite's version, written out here since this
    // build has no version catalogue (HeliBoard's Gradle files).
    id("io.github.takahirom.roborazzi") version "1.81.0"
}

android {
    // API 37.1 or newer, which Material 3 1.5.0 compiles against: AGP 9's compileSdk spec with its minor level
    // (https://developer.android.com/build/releases/gradle-plugin#compileSdk), as the suite's apps (Modules' "Liquid glass, as built").
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.yaz.keyboard"
        minSdk = 31
        targetSdk = 37
        versionCode = 20261207
        versionName = "2026.12.7"
        ndk {
            abiFilters.clear()
            abiFilters.addAll(listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64"))
        }
        // c++_static as HeliBoard's Application.mk: one native library (the dictionary engine) needs no shared runtime
        // https://developer.android.com/ndk/guides/cpp-support#static_runtimes
        externalNativeBuild {
            cmake {
                arguments("-DANDROID_STL=c++_static")
            }
        }
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        // Authorities follow the application id, so this app installs beside HeliBoard and its debug build.
        resValue("string", "clipboard_provider_authority", "com.yaz.keyboard.clipprovider")
        resValue("string", "gesture_data_provider_authority", "com.yaz.keyboard.provider")
        resValue("string", "animated_provider_authority", "com.yaz.keyboard.animated") // Keyboard: animated emoji sent as images
    }

    signingConfigs {
        create("release") {
            val storeFilePath = providers.gradleProperty("keyboard.storeFile").orNull
            if (storeFilePath != null) {
                storeFile = file(storeFilePath)
                storePassword = providers.gradleProperty("keyboard.storePassword").orNull
                keyAlias = providers.gradleProperty("keyboard.keyAlias").orNull
                keyPassword = providers.gradleProperty("keyboard.keyPassword").orNull
            }
        }
    }

    buildTypes {
        release {
            // Only attached when the signing properties are supplied, so a
            // local build without a keystore still produces an unsigned APK.
            if (providers.gradleProperty("keyboard.storeFile").isPresent) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = false
            isShrinkResources = false
            isDebuggable = false
            isJniDebuggable = false
        }
        create("nouserlib") { // same as release, but does not allow the user to provide a library
            isMinifyEnabled = false
            isShrinkResources = false
            isDebuggable = false
            isJniDebuggable = false
        }
        debug {
            isMinifyEnabled = false
            isJniDebuggable = false
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            resValue("string", "clipboard_provider_authority", "com.yaz.keyboard.debug.clipprovider")
            resValue("string", "gesture_data_provider_authority", "com.yaz.keyboard.debug.provider")
            resValue("string", "animated_provider_authority", "com.yaz.keyboard.debug.animated")
        }
        create("runTests") { // build variant for running tests on CI that skips tests known to fail
            isMinifyEnabled = false
            isJniDebuggable = false
        }
        create("debugNoMinify") { // for faster builds in IDE
            isDebuggable = true
            isMinifyEnabled = false
            isJniDebuggable = false
            signingConfig = signingConfigs.getByName("debug")
            applicationIdSuffix = ".debug"
            isDefault = true
        }
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
        compose = true
        resValues = true
        aidl = true // Translator's service interface (kit translate), https://developer.android.com/reference/tools/gradle-api/com/android/build/api/dsl/BuildFeatures#aidl()
    }

    externalNativeBuild {
        // CMake, as Scribe-Android (app/build.gradle.kts): ndk-build cannot take a path with a space
        cmake {
            path = File("src/main/jni/CMakeLists.txt")
        }
    }
    // Keyboard: no ndkVersion pin, the plugin's default NDK as SMS and Calculator (installed on GitHub's runners)

    packaging {
        jniLibs {
            // shrinks APK by 3 MB, zipped size unchanged
            useLegacyPackaging = true
        }
    }

    // Screens drawn on the JVM by Robolectric and compared by Roborazzi (its README's setup), as the suite's apps'
    // testOptions. Not taken: isReturnDefaultValues (HeliBoard's tests run on Robolectric or plain Kotlin).
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperties["robolectric.pixelCopyRenderMode"] = "hardware"
                it.maxHeapSize = "4096m"
                // Robolectric on JDK 17 and later (https://robolectric.org/getting-started/).
                it.jvmArgs(
                    "--add-opens=java.base/java.lang=ALL-UNNAMED",
                    "--add-opens=java.base/java.util=ALL-UNNAMED",
                    "--add-opens=java.base/java.io=ALL-UNNAMED",
                    "--add-opens=java.base/java.net=ALL-UNNAMED",
                    "--add-opens=java.base/java.security=ALL-UNNAMED",
                    "--add-opens=java.base/java.text=ALL-UNNAMED",
                    "--add-opens=java.base/jdk.internal.access=ALL-UNNAMED",
                    "--add-opens=java.desktop/java.awt.font=ALL-UNNAMED",
                    "--add-opens=jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED"
                )
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // see https://github.com/HeliBorg/HeliBoard/issues/477
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    namespace = "helium314.keyboard.latin"
    lint {
        abortOnError = true
    }
}

dependencies {
    // androidx
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.autofill:autofill:1.3.0")
    implementation("androidx.viewpager2:viewpager2:1.1.0")
    implementation("androidx.lifecycle:lifecycle-process:2.9.4") // the update kit's ProcessLifecycleOwner, Modules' catalogue version
    implementation("androidx.fragment:fragment:1.8.9") // registerForActivityResult needs Fragment 1.3+ (lint InvalidFragmentVersionForActivityResult)

    // kotlin
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("com.github.bumptech.glide:gifdecoder:5.0.10") // run only inside the isolated DecoderService (safemedia kit), Modules' catalogue version

    // compose
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    // versions of Modules' catalogue (shared/base/root/gradle/libs.versions.toml), minSdk 31
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.graphics:graphics-shapes:1.1.0") // Modules' EmptyZone and SunnyShape
    // The links kit's LinkSheet: its harmonized Caution colour (com.materialkolor.blend.Blend), the catalogue's version
    implementation("com.materialkolor:material-color-utilities:6.1.0")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    "debugNoMinifyImplementation"("androidx.compose.ui:ui-tooling")
    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("com.google.zxing:core:3.5.4") // a clip's QR code (point 32), Apache-2.0, the version Contacts uses
    implementation("sh.calvin.reorderable:reorderable:3.1.0") // for easier re-ordering
    implementation("com.github.skydoves:colorpicker-compose:1.3.0") // for user-defined colors
    // Easter eggs (point 21): Konfetti's View version (ISC, https://github.com/DanielMartinus/Konfetti), 2.2.0. Reads nothing,
    // sends nothing; its core module comes with it.
    implementation("nl.dionsegijn:konfetti-xml:2.2.0")

    // test
    testImplementation(kotlin("test"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit")
    testImplementation("org.mockito:mockito-core:5.25.0")
    testImplementation("org.robolectric:robolectric:4.18.1") // the suite's version, as Roborazzi 1.81.0's
    testImplementation("androidx.test:runner:1.7.0")
    testImplementation("androidx.test:core:1.7.0")
    // Screens on the JVM, Roborazzi's "Add dependencies" (core functions and Jetpack Compose), the suite's versions:
    // https://github.com/takahirom/roborazzi/blob/main/README.md#L195-L203
    // not ported: roborazzi-junit-rule (the tests call captureRoboImage themselves, as the suite's)
    testImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.81.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.81.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest") // the test's ComponentActivity
}
