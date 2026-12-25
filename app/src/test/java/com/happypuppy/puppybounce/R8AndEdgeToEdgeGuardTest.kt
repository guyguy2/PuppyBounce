package com.happypuppy.puppybounce

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class R8AndEdgeToEdgeGuardTest {
    private fun resolveAppDir(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        return if (File(cwd, "proguard-rules.pro").exists()) cwd else File(cwd, "app")
    }

    @Test
    fun proguardRulesAvoidBlanketLibgdxKeepWildcards() {
        val proguardRules = File(resolveAppDir(), "proguard-rules.pro").readText()
        val activeLines = proguardRules.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .joinToString("\n")

        assertTrue(
            "proguard-rules.pro must not keep com.badlogic.gdx.backends.android.**",
            !activeLines.contains("com.badlogic.gdx.backends.android.**"),
        )
        assertTrue(
            "proguard-rules.pro must not keep com.badlogic.gdx.graphics.**",
            !activeLines.contains("com.badlogic.gdx.graphics.**"),
        )
        assertTrue(
            "proguard-rules.pro must not keep com.badlogic.gdx.utils.**",
            !activeLines.contains("com.badlogic.gdx.utils.**"),
        )
        assertTrue(
            "proguard-rules.pro must not suppress all libGDX warnings with -dontwarn com.badlogic.gdx.**",
            !activeLines.contains("-dontwarn com.badlogic.gdx.**"),
        )
        assertTrue(
            "proguard-rules.pro must preserve JNI native methods and descriptors",
            activeLines.contains("-keepclasseswithmembernames,includedescriptorclasses") &&
                activeLines.contains("native <methods>;"),
        )
    }

    @Test
    fun api35StylesOmitDeprecatedBarColorsAndUseAlwaysCutout() {
        val stylesV35File = File(resolveAppDir(), "src/main/res/values-v35/styles.xml")
        assertTrue("values-v35/styles.xml must exist", stylesV35File.exists())
        val stylesV35Xml = stylesV35File.readText()

        assertTrue(
            "values-v35/styles.xml must override PuppyBounceTheme.Base",
            stylesV35Xml.contains("PuppyBounceTheme.Base"),
        )
        assertTrue(
            "values-v35/styles.xml must set windowBackground",
            stylesV35Xml.contains("android:windowBackground"),
        )
        assertTrue(
            "values-v35/styles.xml must set always cutout mode",
            stylesV35Xml.contains("always"),
        )
        assertTrue(
            "values-v35/styles.xml must omit deprecated statusBarColor",
            !stylesV35Xml.contains("android:statusBarColor"),
        )
        assertTrue(
            "values-v35/styles.xml must omit deprecated navigationBarColor",
            !stylesV35Xml.contains("android:navigationBarColor"),
        )
    }

    @Test
    fun androidManifestDeclaresGameCategoryAndSmallestScreenSize() {
        val manifestXml = File(resolveAppDir(), "src/main/AndroidManifest.xml").readText()
        assertTrue(
            "AndroidManifest.xml must declare android:appCategory=\"game\" for Android 16 large screens",
            manifestXml.contains("""android:appCategory="game""""),
        )
        assertTrue(
            "AndroidLauncher configChanges must include smallestScreenSize",
            manifestXml.contains("smallestScreenSize"),
        )
    }

    @Test
    fun androidLauncherPrivacyPolicyUrlMatchesStoreListing() {
        val appDir = resolveAppDir()
        val repoRoot = if (File(appDir, "docs/store-assets/store_listing.md").exists()) {
            appDir
        } else {
            appDir.parentFile ?: appDir
        }
        val storeListing = File(repoRoot, "docs/store-assets/store_listing.md").readText()
        val urlRegex = Regex("""Privacy Policy URL:\*\*\s*`(https://[^`]+)`""")
        val expectedUrl = urlRegex.find(storeListing)?.groupValues?.get(1)
            ?: error("Could not locate Privacy Policy URL in docs/store-assets/store_listing.md")

        val launcherSrc = File(
            appDir,
            "src/main/java/com/happypuppy/puppybounce/AndroidLauncher.kt",
        ).readText()
        assertTrue(
            "AndroidLauncher.kt must reference published Privacy Policy URL $expectedUrl",
            launcherSrc.contains(expectedUrl),
        )
        assertTrue(
            "AndroidLauncher.kt must not reference dead happypuppyapps.github.io URL",
            !launcherSrc.contains("happypuppyapps.github.io/puppy-bounce/privacy.html"),
        )
    }

    @Test
    fun androidLauncherCachesSystemReducedMotionInsteadOfPerFrameIpc() {
        val launcherSrc = File(
            resolveAppDir(),
            "src/main/java/com/happypuppy/puppybounce/AndroidLauncher.kt",
        ).readText()
        assertTrue(
            "AndroidLauncher.kt must not bind ::readSystemReducedMotion directly to systemReducedMotionProvider",
            !launcherSrc.contains("systemReducedMotionProvider = ::readSystemReducedMotion"),
        )
        assertTrue(
            "AndroidLauncher.kt must refresh cachedSystemReducedMotion in onResume()",
            launcherSrc.contains("override fun onResume()") &&
                launcherSrc.contains("cachedSystemReducedMotion"),
        )
    }
}
