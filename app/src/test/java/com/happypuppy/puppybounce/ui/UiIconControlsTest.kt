package com.happypuppy.puppybounce.ui

import com.happypuppy.puppybounce.sim.WorldConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.max

class UiIconControlsTest {

    private fun resolveAppDir(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        return if (File(cwd, "src/main/java").exists()) cwd else File(cwd, "app")
    }

    private fun loadFontAdvances(): Map<Int, Int> {
        val fntFile = File(resolveAppDir(), "src/main/assets/fonts/arcade_ui.fnt")
        val advances = HashMap<Int, Int>()
        val idRegex = Regex("""\bid=(\d+)""")
        val advRegex = Regex("""\bxadvance=(-?\d+)""")
        fntFile.forEachLine { line ->
            if (line.startsWith("char ")) {
                val id = idRegex.find(line)?.groupValues?.get(1)?.toIntOrNull()
                val adv = advRegex.find(line)?.groupValues?.get(1)?.toIntOrNull()
                if (id != null && adv != null) advances[id] = adv
            }
        }
        return advances
    }

    private fun widthOf(advances: Map<Int, Int>, text: String, scale: Float): Float =
        text.sumOf { ch -> advances[ch.code] ?: 16 } * scale

    private fun rectGap(a: HitRect, b: HitRect): Float {
        val dx = max(0f, max(a.x - b.right, b.x - a.right))
        val dy = max(0f, max(a.y - b.top, b.y - a.top))
        return max(dx, dy)
    }

    @Test
    fun registryIsPureKotlinWithNoAndroidOrGdxImports() {
        val src = File(
            resolveAppDir(),
            "src/main/java/com/happypuppy/puppybounce/ui/BounceUiControls.kt",
        ).readText()
        assertFalse("BounceUiControls.kt must not import android.*", src.contains("import android."))
        assertFalse("BounceUiControls.kt must not import com.badlogic.gdx.*", src.contains("import com.badlogic.gdx."))
    }

    @Test
    fun allControlsHaveUniqueIdsDescriptionsAndTouchFloor() {
        val ids = BounceUiControls.ALL.map { it.id }
        assertEquals("Control IDs must be unique", ids.size, ids.toSet().size)
        assertTrue("Registry must cover all icon controls", BounceUiControls.ALL.size >= 18)
        for (spec in BounceUiControls.ALL) {
            assertTrue("${spec.id} contentDescription must be non-blank", spec.contentDescription.isNotBlank())
            assertTrue("${spec.id} minWidth >= 48", spec.minWidth >= BounceUiControls.MIN_TOUCH_TARGET)
            assertTrue("${spec.id} minHeight >= 48", spec.minHeight >= BounceUiControls.MIN_TOUCH_TARGET)
        }
    }

    @Test
    fun modalCloseXButtonsStayInsideCardsClearContentAndKeep8uGap() {
        val cx = WorldConstants.VIRTUAL_W * 0.5f
        val cy = WorldConstants.VIRTUAL_H * 0.5f

        val settings = SettingsModalLayout(cx, cy)
        assertTrue("Settings X inside card", settings.card.containsRect(settings.closeXRect))
        assertTrue("Settings X clears title", settings.closeXRect.x - cx >= 200f)
        assertFalse("Settings X clears haptics row", settings.closeXRect.overlaps(settings.hapticsRect))
        assertTrue("Settings X gap >= 8 above haptics row", rectGap(settings.closeXRect, settings.hapticsRect) >= BounceUiControls.MIN_GAP)

        val howTo = HowToPlayModalLayout(cx, cy)
        assertTrue("HowTo X inside card", howTo.card.containsRect(howTo.closeXRect))
        assertTrue("HowTo X clears title", howTo.closeXRect.x - cx >= 200f)
        assertFalse("HowTo X clears info panel", howTo.closeXRect.overlaps(howTo.panelRect))
        assertTrue("HowTo X gap >= 8 above info panel", rectGap(howTo.closeXRect, howTo.panelRect) >= BounceUiControls.MIN_GAP)

        val about = AboutModalLayout(cx, cy)
        assertTrue("About X inside card", about.card.containsRect(about.closeXRect))
        assertTrue("About X clears logo", about.closeXRect.x - cx >= 180f)
        assertFalse("About X clears trust pill", about.closeXRect.overlaps(about.trustPillRect))
    }

    @Test
    fun iconPlusLabelButtonsClearLeadingIconsWithoutOverflow() {
        val advances = loadFontAdvances()
        val cx = WorldConstants.VIRTUAL_W * 0.5f
        val cy = WorldConstants.VIRTUAL_H * 0.5f

        fun assertIconClearsText(label: String, scale: Float, rect: HitRect) {
            val iconRight = rect.x + BounceUiControls.ICON_INSET_X + 10f
            val w = widthOf(advances, label, scale)
            val textCenterX = rect.centerX + BounceUiControls.ICON_TEXT_SHIFT_X
            val textLeft = textCenterX - w * 0.5f
            val textRight = textCenterX + w * 0.5f
            assertTrue("'$label' left ($textLeft) must clear icon right ($iconRight)", textLeft >= iconRight + 4f)
            assertTrue("'$label' right ($textRight) must clear button right (${rect.right})", textRight <= rect.right - 8f)
        }

        val settings = SettingsModalLayout(cx, cy)
        assertIconClearsText("MUSIC: OFF", BounceTypography.SETTINGS_BUTTON, settings.musicRect)
        assertIconClearsText("SFX: OFF", BounceTypography.SETTINGS_BUTTON, settings.sfxRect)
        assertIconClearsText("HAPTICS: OFF", BounceTypography.SETTINGS_BUTTON, settings.hapticsRect)
        assertIconClearsText("REDUCED MOTION: OFF", BounceTypography.SETTINGS_BUTTON, settings.motionRect)
        assertIconClearsText("REDUCED MOTION: SYSTEM", BounceTypography.SETTINGS_BUTTON, settings.motionRect)
        assertIconClearsText("ABOUT PUPPY BOUNCE", BounceTypography.SETTINGS_BUTTON, settings.aboutRect)

        val title = TitleModalLayout(cx, cy)
        assertIconClearsText("HOW TO PLAY", BounceTypography.BUTTON_LABEL, title.howToRect)
        assertIconClearsText("SETTINGS", BounceTypography.BUTTON_LABEL, title.settingsRect)
        assertIconClearsText("ABOUT", BounceTypography.BUTTON_LABEL, title.aboutRect)

        val pause = PausedModalLayout(cx, cy)
        assertIconClearsText("RESTART WAVE", BounceTypography.BUTTON_LABEL, pause.restartRect)
        assertIconClearsText("SETTINGS", BounceTypography.BUTTON_LABEL, pause.settingsRect)
        assertIconClearsText("MAIN MENU", BounceTypography.BUTTON_LABEL, pause.menuRect)

        val stageSelect = StageSelectModalLayout(cx, cy)
        assertIconClearsText("BACK", BounceTypography.PRIMARY_CTA, stageSelect.backRect)
    }
}
