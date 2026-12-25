package com.happypuppy.puppybounce.ui

import com.happypuppy.puppybounce.sim.ControlPreset
import com.happypuppy.puppybounce.sim.Ruleset
import com.happypuppy.puppybounce.sim.WorldConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Glyph-accurate typography and layout guard tests parsing real `arcade_ui.fnt` glyph advances.
 * Verifies token ranges, <= 1.00 crispness ceiling, widened card dimensions, card containment,
 * >= 48u touch targets, text fit inside buttons/pills/cards, and zero vertical/horizontal overlap
 * across all Puppy Bounce screens.
 */
class UiTypographyAndLayoutTest {

    private data class FontMetrics(val advances: Map<Int, Int>) {
        fun widthOf(text: String, scale: Float): Float =
            text.sumOf { ch -> advances[ch.code] ?: error("Missing glyph '$ch' (${ch.code}) in arcade_ui.fnt") } * scale
    }

    private fun loadFontMetrics(): FontMetrics {
        val candidates = listOf(
            File("src/main/assets/fonts/arcade_ui.fnt"),
            File("app/src/main/assets/fonts/arcade_ui.fnt"),
        )
        val fntFile = candidates.firstOrNull { it.exists() }
            ?: error("arcade_ui.fnt not found from ${File(".").absolutePath}")

        val advances = HashMap<Int, Int>()
        val idRegex = Regex("""\bid=(\d+)""")
        val advRegex = Regex("""\bxadvance=(-?\d+)""")
        fntFile.forEachLine { line ->
            if (line.startsWith("char ")) {
                val id = idRegex.find(line)?.groupValues?.get(1)?.toIntOrNull()
                val adv = advRegex.find(line)?.groupValues?.get(1)?.toIntOrNull()
                if (id != null && adv != null) {
                    advances[id] = adv
                }
            }
        }
        assertTrue("Expected >= 90 ASCII glyphs in arcade_ui.fnt, found ${advances.size}", advances.size >= 90)
        return FontMetrics(advances)
    }

    private fun lineTop(centerY: Float, scale: Float): Float =
        centerY + BounceTypography.ARCADE_FONT_CAP_HEIGHT * scale * 0.5f

    private fun lineBottom(centerY: Float, scale: Float): Float =
        centerY - BounceTypography.ARCADE_FONT_CAP_HEIGHT * scale * 0.5f - BounceTypography.ARCADE_FONT_DESCENT * scale

    private fun assertButtonsValid(screen: String, card: HitRect, rects: List<HitRect>) {
        val viewport = HitRect(0f, 0f, WorldConstants.VIRTUAL_W, WorldConstants.VIRTUAL_H)
        assertTrue("$screen card $card must fit inside 960x540 viewport", viewport.containsRect(card))

        for (i in rects.indices) {
            val r = rects[i]
            assertTrue("$screen button[$i] width ${r.w} < 48", r.w >= BounceTheme.TOUCH_MIN)
            assertTrue("$screen button[$i] height ${r.h} < 48", r.h >= BounceTheme.TOUCH_MIN)
            assertTrue("$screen button[$i] $r must be inside card $card", card.containsRect(r))
            for (j in i + 1 until rects.size) {
                assertFalse("$screen button[$i] $r overlaps button[$j] ${rects[j]}", r.overlaps(rects[j]))
            }
        }
    }

    private fun assertFitsInside(
        metrics: FontMetrics,
        label: String,
        text: String,
        scale: Float,
        containerWidth: Float,
        minHorizontalPadding: Float = 16f,
    ) {
        val renderedW = metrics.widthOf(text, scale)
        val maxW = containerWidth - minHorizontalPadding * 2f
        assertTrue(
            "$label '$text' at scale=$scale width=${"%.1f".format(renderedW)} exceeds max=${"%.1f".format(maxW)} (container=$containerWidth)",
            renderedW <= maxW,
        )
    }

    @Test
    fun `all typography tokens respect crispness ceiling and target ranges`() {
        for ((name, scale) in BounceTypography.allScales) {
            assertTrue("$name ($scale) must be > 0", scale > 0f)
            assertTrue("$name ($scale) must be <= 1.00 to avoid upscaling 36px atlas", scale <= BounceTypography.MAX_SCALE)
        }

        // Modal/screen titles: 0.66 - 0.72
        assertTrue(BounceTypography.MODAL_TITLE in 0.66f..0.72f)
        // Split About app name (0.68) + version (0.42)
        assertEquals(0.68f, BounceTypography.ABOUT_APP_NAME, 0.001f)
        assertEquals(0.42f, BounceTypography.ABOUT_VERSION, 0.001f)
        // Primary CTAs: 0.56 - 0.60
        assertTrue(BounceTypography.PRIMARY_CTA in 0.56f..0.60f)
        // Settings/Menu/StageSelect buttons: 0.50 - 0.54
        assertTrue(BounceTypography.BUTTON_LABEL in 0.50f..0.54f)
        assertTrue(BounceTypography.SETTINGS_BUTTON in 0.50f..0.54f)
        // Subtitles/headers/body/trust/footer: 0.42 - 0.44
        assertTrue(BounceTypography.SECTION_HEADER in 0.42f..0.44f)
        assertTrue(BounceTypography.SUBTITLE in 0.42f..0.44f)
        assertTrue(BounceTypography.BODY in 0.42f..0.44f)
        assertTrue(BounceTypography.TRUST_PILL in 0.42f..0.44f)
        assertTrue(BounceTypography.FOOTER in 0.42f..0.44f)
    }

    @Test
    fun `BounceSprites enforces linear filtering and fractional glyph positioning`() {
        val candidates = listOf(
            File("src/main/java/com/happypuppy/puppybounce/render/BounceSprites.kt"),
            File("app/src/main/java/com/happypuppy/puppybounce/render/BounceSprites.kt"),
        )
        val src = (candidates.firstOrNull { it.exists() } ?: error("BounceSprites.kt not found")).readText()
        assertTrue("Expected Linear texture filter on arcade_ui font", src.contains("setFilter(TextureFilter.Linear, TextureFilter.Linear)"))
        assertTrue("Expected setUseIntegerPositions(false) on arcade_ui font", src.contains("setUseIntegerPositions(false)"))
    }

    @Test
    fun `Title modal card width, touch targets, and label fit`() {
        val metrics = loadFontMetrics()
        val m = TitleModalLayout(WorldConstants.VIRTUAL_W * 0.5f, WorldConstants.VIRTUAL_H * 0.5f)
        assertEquals(660f, m.card.w, 0.01f)
        assertButtonsValid("Title", m.card, m.interactiveRects)

        assertFitsInside(metrics, "Title hero", "PUPPY BOUNCE", BounceTypography.HERO_TITLE, m.card.w, 160f)
        assertFitsInside(metrics, "Title subtitle", TitleModalLayout.SUBTITLE, BounceTypography.SUBTITLE, m.card.w, 24f)
        for (i in Ruleset.entries.indices) {
            assertFitsInside(metrics, "Title ruleset ${Ruleset.entries[i]}", Ruleset.entries[i].displayName, BounceTypography.SETTINGS_BUTTON, m.rulesetRects[i].w, 12f)
        }
        assertFitsInside(metrics, "Title stats pill", "BEST: 999999   RESCUED: 9999", BounceTypography.SUBTITLE, m.statsPillRect.w, 16f)
        assertFitsInside(metrics, "Title play CTA", "PLAY CLASSIC 1984", BounceTypography.PRIMARY_CTA, m.playRect.w, 16f)
        assertFitsInside(metrics, "Title chapters", "CHAPTERS (15)", BounceTypography.BUTTON_LABEL, m.chaptersRect.w, 16f)
        assertFitsInside(metrics, "Title how to", "HOW TO PLAY", BounceTypography.BUTTON_LABEL, m.howToRect.w, 16f)
        assertFitsInside(metrics, "Title settings", "SETTINGS", BounceTypography.BUTTON_LABEL, m.settingsRect.w, 16f)
        assertFitsInside(metrics, "Title about", "ABOUT", BounceTypography.BUTTON_LABEL, m.aboutRect.w, 16f)

        assertTrue("Title must sit above subtitle", lineBottom(m.titleY, BounceTypography.HERO_TITLE) > lineTop(m.subtitleY, BounceTypography.SUBTITLE) + 4f)
        assertTrue("Subtitle must sit above ruleset tabs", lineBottom(m.subtitleY, BounceTypography.SUBTITLE) > m.rulesetRects[0].top + 4f)
        assertTrue("Ruleset tabs must sit above stats pill", m.rulesetRects[0].y > m.statsPillRect.top + 4f)
        assertTrue("Stats pill must sit above Play CTA", m.statsPillRect.y > m.playRect.top + 4f)
    }

    @Test
    fun `Stage Select modal card width, touch targets, and label fit`() {
        val metrics = loadFontMetrics()
        val m = StageSelectModalLayout(WorldConstants.VIRTUAL_W * 0.5f, WorldConstants.VIRTUAL_H * 0.5f)
        assertEquals(760f, m.card.w, 0.01f)
        assertButtonsValid("StageSelect", m.card, m.interactiveRects)

        assertFitsInside(metrics, "StageSelect title", "SELECT CHAPTER & WAVE", BounceTypography.MODAL_TITLE, m.card.w, 24f)
        for (ch in StageSelectModalLayout.CHAPTER_TITLES.indices) {
            val rect = m.chapterLabelRects[ch]
            assertTrue("Chapter label rect inside card", m.card.containsRect(rect))
            assertFitsInside(metrics, "Chapter $ch", StageSelectModalLayout.CHAPTER_TITLES[ch], BounceTypography.BUTTON_LABEL, rect.w, 16f)
            for (w in 0 until 3) {
                val btn = m.stageButtons[ch * 3 + w]
                assertFalse("Chapter pill overlaps wave button", rect.overlaps(btn))
                assertFitsInside(metrics, "Stage LOCK", "LOCK", BounceTypography.BUTTON_LABEL, btn.w, 12f)
                assertFitsInside(metrics, "Stage W${w + 1}", "W${w + 1}", BounceTypography.BUTTON_LABEL, btn.w, 12f)
            }
        }
        assertFitsInside(metrics, "StageSelect BACK", "BACK", BounceTypography.PRIMARY_CTA, m.backRect.w, 16f)
        assertTrue("Title sits above row 0", lineBottom(m.titleY, BounceTypography.MODAL_TITLE) > m.stageButtons[0].top + 8f)
    }

    @Test
    fun `Settings modal card width, touch targets, headers, and label fit`() {
        val metrics = loadFontMetrics()
        val m = SettingsModalLayout(WorldConstants.VIRTUAL_W * 0.5f, WorldConstants.VIRTUAL_H * 0.5f)
        assertTrue("Settings card width ${m.card.w} must be in 780..800", m.card.w in 780f..800f)
        assertButtonsValid("Settings", m.card, m.interactiveRects)

        assertFitsInside(metrics, "Settings title", "SETTINGS", BounceTypography.MODAL_TITLE, m.card.w, 24f)
        assertFitsInside(metrics, "Audio header", "AUDIO & FEEDBACK", BounceTypography.SECTION_HEADER, m.card.w, 28f)
        assertFitsInside(metrics, "Controls header", "TOUCH CONTROL PRESET", BounceTypography.SECTION_HEADER, m.card.w, 28f)
        assertFitsInside(metrics, "Access header", "ACCESSIBILITY & DATA", BounceTypography.SECTION_HEADER, m.card.w, 28f)

        assertFitsInside(metrics, "Music toggle", "MUSIC: OFF", BounceTypography.SETTINGS_BUTTON, m.musicRect.w, 16f)
        assertFitsInside(metrics, "SFX toggle", "SFX: OFF", BounceTypography.SETTINGS_BUTTON, m.sfxRect.w, 16f)
        assertFitsInside(metrics, "Haptics toggle", "HAPTICS: OFF", BounceTypography.SETTINGS_BUTTON, m.hapticsRect.w, 16f)
        for (i in ControlPreset.entries.indices) {
            assertFitsInside(metrics, "Preset ${ControlPreset.entries[i]}", ControlPreset.entries[i].label, BounceTypography.SETTINGS_BUTTON, m.presetRects[i].w, 16f)
        }
        assertFitsInside(metrics, "Motion toggle", "REDUCED MOTION: OFF", BounceTypography.SETTINGS_BUTTON, m.motionRect.w, 16f)
        assertFitsInside(metrics, "Motion system", "REDUCED MOTION: SYSTEM", BounceTypography.SETTINGS_BUTTON, m.motionRect.w, 16f)
        assertFitsInside(metrics, "Reset btn", "RESET PROGRESS", BounceTypography.SETTINGS_BUTTON, m.resetRect.w, 16f)
        assertFitsInside(metrics, "About btn", "ABOUT PUPPY BOUNCE", BounceTypography.SETTINGS_BUTTON, m.aboutRect.w, 16f)
        assertFitsInside(metrics, "Done CTA", "DONE", BounceTypography.PRIMARY_CTA, m.doneRect.w, 16f)

        // Vertical separation checks
        assertTrue("Title above audio header", lineBottom(m.titleY, BounceTypography.MODAL_TITLE) > lineTop(m.audioHeaderY, BounceTypography.SECTION_HEADER) + 6f)
        assertTrue("Audio header above audio row", lineBottom(m.audioHeaderY, BounceTypography.SECTION_HEADER) > m.musicRect.top + 4f)
        assertTrue("Audio row above controls header", m.musicRect.y > lineTop(m.controlsHeaderY, BounceTypography.SECTION_HEADER) + 6f)
        assertTrue("Controls header above presets row", lineBottom(m.controlsHeaderY, BounceTypography.SECTION_HEADER) > m.presetRects[0].top + 4f)
        assertTrue("Presets row above access header", m.presetRects[0].y > lineTop(m.accessHeaderY, BounceTypography.SECTION_HEADER) + 6f)
        assertTrue("Access header above access row", lineBottom(m.accessHeaderY, BounceTypography.SECTION_HEADER) > m.motionRect.top + 4f)
    }

    @Test
    fun `About modal dimensions, trust pill, split title and version, and label fit`() {
        val metrics = loadFontMetrics()
        val m = AboutModalLayout(WorldConstants.VIRTUAL_W * 0.5f, WorldConstants.VIRTUAL_H * 0.5f)
        assertEquals(620f, m.card.w, 0.01f)
        assertEquals(430f, m.card.h, 0.01f)
        assertEquals(500f, m.trustPillRect.w, 0.01f)
        assertButtonsValid("About", m.card, m.interactiveRects)
        assertTrue("Trust pill inside card", m.card.containsRect(m.trustPillRect))

        assertFitsInside(metrics, "About name", AboutModalLayout.APP_NAME, BounceTypography.ABOUT_APP_NAME, m.card.w, 24f)
        assertFitsInside(metrics, "About version", "v10.20.30 (999)", BounceTypography.ABOUT_VERSION, m.card.w, 24f)
        assertFitsInside(metrics, "About trust", AboutModalLayout.TRUST_TEXT, BounceTypography.TRUST_PILL, m.trustPillRect.w, 24f)
        assertFitsInside(metrics, "About tagline", AboutModalLayout.TAGLINE, BounceTypography.FOOTER, m.card.w, 24f)
        assertFitsInside(metrics, "About footer", AboutModalLayout.FOOTER, BounceTypography.FOOTER, m.card.w, 24f)
        assertFitsInside(metrics, "About privacy", "PRIVACY POLICY", BounceTypography.BUTTON_LABEL, m.privacyRect.w, 16f)
        assertFitsInside(metrics, "About rate", "RATE ON PLAY", BounceTypography.BUTTON_LABEL, m.rateRect.w, 16f)
        assertFitsInside(metrics, "About close", "CLOSE", BounceTypography.PRIMARY_CTA, m.closeRect.w, 16f)

        // Vertical stack non-overlap
        assertTrue("Logo fits inside card top", m.logoBottomY + m.logoH <= m.card.top - 12f)
        assertTrue("Logo above app name", m.logoBottomY > lineTop(m.appNameY, BounceTypography.ABOUT_APP_NAME) + 6f)
        assertTrue("App name above version", lineBottom(m.appNameY, BounceTypography.ABOUT_APP_NAME) > lineTop(m.versionY, BounceTypography.ABOUT_VERSION) + 6f)
        assertTrue("Version above trust pill", lineBottom(m.versionY, BounceTypography.ABOUT_VERSION) > m.trustPillRect.top + 4f)
        assertTrue("Trust pill above tagline", m.trustPillRect.y > lineTop(m.taglineY, BounceTypography.FOOTER) + 8f)
        assertTrue("Tagline above footer", lineBottom(m.taglineY, BounceTypography.FOOTER) > lineTop(m.footerY, BounceTypography.FOOTER) + 6f)
        assertTrue("Footer above link buttons", lineBottom(m.footerY, BounceTypography.FOOTER) > m.privacyRect.top + 8f)
    }

    @Test
    fun `How To Play modal card width, touch targets, and all 6 lines fit`() {
        val metrics = loadFontMetrics()
        val m = HowToPlayModalLayout(WorldConstants.VIRTUAL_W * 0.5f, WorldConstants.VIRTUAL_H * 0.5f)
        assertEquals(780f, m.card.w, 0.01f)
        assertButtonsValid("HowToPlay", m.card, m.interactiveRects)
        assertTrue("Panel inside card", m.card.containsRect(m.panelRect))
        assertFalse("Panel overlaps CTA", m.panelRect.overlaps(m.gotItRect))

        assertFitsInside(metrics, "HowTo title", "HOW TO PLAY", BounceTypography.MODAL_TITLE, m.card.w, 24f)
        assertFitsInside(metrics, "HowTo CTA", "GOT IT!", BounceTypography.PRIMARY_CTA, m.gotItRect.w, 16f)

        val maxLineW = m.panelRect.right - m.lineTextX - 16f
        for (i in HowToPlayModalLayout.LINES.indices) {
            val line = HowToPlayModalLayout.LINES[i]
            val w = metrics.widthOf(line, BounceTypography.BODY)
            assertTrue("HowTo line ${i + 1} width $w exceeds $maxLineW", w <= maxLineW)
            val y = m.lineStartY - i * m.linePitch
            assertTrue("HowTo line ${i + 1} top inside panel", lineTop(y, BounceTypography.BODY) < m.panelRect.top - 8f)
            assertTrue("HowTo line ${i + 1} bottom inside panel", lineBottom(y, BounceTypography.BODY) > m.panelRect.y + 8f)
            if (i > 0) {
                val prevY = m.lineStartY - (i - 1) * m.linePitch
                assertTrue("HowTo line $i overlaps line ${i + 1}", lineBottom(prevY, BounceTypography.BODY) > lineTop(y, BounceTypography.BODY) + 8f)
            }
        }
    }

    @Test
    fun `Pause, Stage Clear, Naptime Over, and Confirm Reset modals fit cleanly`() {
        val metrics = loadFontMetrics()
        val cx = WorldConstants.VIRTUAL_W * 0.5f
        val cy = WorldConstants.VIRTUAL_H * 0.5f

        // Paused
        val pause = PausedModalLayout(cx, cy)
        assertButtonsValid("Paused", pause.card, pause.interactiveRects)
        assertFitsInside(metrics, "Pause title", "PAUSED", BounceTypography.MODAL_TITLE, pause.card.w, 24f)
        assertFitsInside(metrics, "Pause score", "SCORE: 999999", BounceTypography.SUBTITLE, pause.card.w, 24f)
        assertFitsInside(metrics, "Pause resume", "RESUME", BounceTypography.PRIMARY_CTA, pause.resumeRect.w, 16f)
        assertFitsInside(metrics, "Pause restart", "RESTART WAVE", BounceTypography.BUTTON_LABEL, pause.restartRect.w, 16f)
        assertFitsInside(metrics, "Pause settings", "SETTINGS", BounceTypography.BUTTON_LABEL, pause.settingsRect.w, 16f)
        assertFitsInside(metrics, "Pause menu", "MAIN MENU", BounceTypography.BUTTON_LABEL, pause.menuRect.w, 16f)
        assertTrue("Pause title above score", lineBottom(pause.titleY, BounceTypography.MODAL_TITLE) > lineTop(pause.scoreY, BounceTypography.SUBTITLE) + 6f)
        assertTrue("Pause score above resume", lineBottom(pause.scoreY, BounceTypography.SUBTITLE) > pause.resumeRect.top + 6f)

        // Stage Clear
        val clear = StageClearModalLayout(cx, cy)
        assertButtonsValid("StageClear", clear.card, clear.interactiveRects)
        assertFitsInside(metrics, "Clear title", "WAVE CLEAR!", BounceTypography.MODAL_TITLE, clear.card.w, 140f)
        assertFitsInside(metrics, "Clear sub", "Ch.5 Wave 3: Cloudtop Carnival", BounceTypography.SUBTITLE, clear.card.w, 24f)
        assertFitsInside(metrics, "Clear stats", "Rescued 12 Pups   Score: 999999", BounceTypography.SETTINGS_BUTTON, clear.card.w, 24f)
        assertFitsInside(metrics, "Clear bonus", "WIDE AWAKE! +250 & 1 Pillow Fluffed", BounceTypography.SUBTITLE, clear.card.w, 24f)
        assertFitsInside(metrics, "Clear next", "PLAY FINALE AGAIN", BounceTypography.PRIMARY_CTA, clear.nextRect.w, 16f)
        assertFitsInside(metrics, "Clear menu", "MAIN MENU", BounceTypography.BUTTON_LABEL, clear.menuRect.w, 16f)

        // Naptime Over
        val nap = NaptimeOverModalLayout(cx, cy)
        assertEquals(640f, nap.card.w, 0.01f)
        assertButtonsValid("NaptimeOver", nap.card, nap.interactiveRects)
        assertFitsInside(metrics, "Nap title", NaptimeOverModalLayout.TITLE, BounceTypography.MODAL_TITLE, nap.card.w, 24f)
        assertFitsInside(metrics, "Nap body 1", NaptimeOverModalLayout.BODY_LINE_1, BounceTypography.BODY, nap.card.w, 24f)
        assertFitsInside(metrics, "Nap body 2", NaptimeOverModalLayout.BODY_LINE_2, BounceTypography.BODY, nap.card.w, 24f)
        assertFitsInside(metrics, "Nap score", "SCORE: 999999   BEST: 999999", BounceTypography.SETTINGS_BUTTON, nap.card.w, 24f)
        assertFitsInside(metrics, "Nap rescued", "Puppies Rescued This Run: 999", BounceTypography.SUBTITLE, nap.card.w, 24f)
        assertFitsInside(metrics, "Nap again", "PLAY AGAIN", BounceTypography.PRIMARY_CTA, nap.againRect.w, 16f)
        assertFitsInside(metrics, "Nap menu", "MAIN MENU", BounceTypography.BUTTON_LABEL, nap.menuRect.w, 16f)
        assertTrue("Nap body 1 above body 2", lineBottom(nap.bodyLine1Y, BounceTypography.BODY) > lineTop(nap.bodyLine2Y, BounceTypography.BODY) + 4f)
        assertTrue("Nap body 2 above snooze panel", lineBottom(nap.bodyLine2Y, BounceTypography.BODY) > nap.snoozePanelRect.top + 4f)

        // Confirm Reset
        val confirm = ConfirmResetModalLayout(cx, cy)
        assertEquals(580f, confirm.card.w, 0.01f)
        assertButtonsValid("ConfirmReset", confirm.card, confirm.interactiveRects)
        assertFitsInside(metrics, "Confirm title", ConfirmResetModalLayout.TITLE, BounceTypography.MODAL_TITLE, confirm.card.w, 24f)
        assertFitsInside(metrics, "Confirm body 1", ConfirmResetModalLayout.BODY_LINE_1, BounceTypography.BODY, confirm.card.w, 24f)
        assertFitsInside(metrics, "Confirm body 2", ConfirmResetModalLayout.BODY_LINE_2, BounceTypography.BODY, confirm.card.w, 24f)
        assertFitsInside(metrics, "Confirm cancel", "CANCEL", BounceTypography.PRIMARY_CTA, confirm.cancelRect.w, 16f)
        assertFitsInside(metrics, "Confirm reset", "RESET", BounceTypography.PRIMARY_CTA, confirm.resetRect.w, 16f)
        assertTrue("Confirm title above body 1", lineBottom(confirm.titleY, BounceTypography.MODAL_TITLE) > lineTop(confirm.bodyLine1Y, BounceTypography.BODY) + 8f)
        assertTrue("Confirm body 1 above body 2", lineBottom(confirm.bodyLine1Y, BounceTypography.BODY) > lineTop(confirm.bodyLine2Y, BounceTypography.BODY) + 4f)
        assertTrue("Confirm body 2 above buttons", lineBottom(confirm.bodyLine2Y, BounceTypography.BODY) > confirm.cancelRect.top + 12f)
    }

    @Test
    fun `HUD bar layout has at least 48u Pause target and zero overlap on 960w and 1200w viewports`() {
        val metrics = loadFontMetrics()
        for (worldW in listOf(960f, 1200f)) {
            val hud = HudBarLayout(0f, worldW, WorldConstants.ARCADE_MAX_NAP_PILLOWS)
            assertTrue("HUD pause width >= 48", hud.pauseButtonRect.w >= BounceTheme.TOUCH_MIN)
            assertTrue("HUD pause height >= 48", hud.pauseButtonRect.h >= BounceTheme.TOUCH_MIN)

            assertFitsInside(metrics, "HUD stage", "ENDLESS", BounceTypography.HUD_PILL, hud.stagePillRect.w, 8f)
            assertFitsInside(metrics, "HUD wide", "WIDE 6s", BounceTypography.HUD_PILL, hud.widePillRect.w, 8f)
            assertFitsInside(metrics, "HUD combo", "x5", BounceTypography.HUD_LABEL, hud.comboPillRect.w, 8f)

            val rescuedHalfW = metrics.widthOf("15/15 PUPS", BounceTypography.HUD_LABEL) * 0.5f
            val scoreW = metrics.widthOf("999999", BounceTypography.HUD_SCORE)
            assertTrue("HUD wide overlaps rescued on $worldW", hud.widePillRect.right + 8f <= hud.rescuedCenterX - rescuedHalfW)
            assertTrue("HUD rescued overlaps combo on $worldW", hud.rescuedCenterX + rescuedHalfW + 8f <= hud.comboPillRect.x)
            assertTrue("HUD combo overlaps score on $worldW", hud.comboPillRect.right + 8f <= hud.scoreRightX - scoreW)
        }
    }

    @Test
    fun `all modal, HUD, and control deck hit targets meet 64u physical 48dp floor without overlap`() {
        val cx = WorldConstants.VIRTUAL_W * 0.5f
        val cy = WorldConstants.VIRTUAL_H * 0.5f
        val minPhysical = BounceTheme.PHYSICAL_TOUCH_MIN

        fun assertHitTargetsValid(screen: String, card: HitRect, hitRects: List<HitRect>) {
            for (i in hitRects.indices) {
                val r = hitRects[i]
                assertTrue("$screen hit[$i] width ${r.w} < $minPhysical", r.w >= minPhysical)
                assertTrue("$screen hit[$i] height ${r.h} < $minPhysical", r.h >= minPhysical)
                assertTrue("$screen hit[$i] $r must stay inside card $card", card.containsRect(r))
                for (j in i + 1 until hitRects.size) {
                    assertFalse("$screen hit[$i] $r overlaps hit[$j] ${hitRects[j]}", r.overlaps(hitRects[j]))
                }
            }
        }

        val title = TitleModalLayout(cx, cy)
        assertHitTargetsValid("Title", title.card, title.interactiveHitRects)
        val stage = StageSelectModalLayout(cx, cy)
        assertHitTargetsValid("StageSelect", stage.card, stage.interactiveHitRects)
        val pause = PausedModalLayout(cx, cy)
        assertHitTargetsValid("Paused", pause.card, pause.interactiveHitRects)
        val clear = StageClearModalLayout(cx, cy)
        assertHitTargetsValid("StageClear", clear.card, clear.interactiveHitRects)
        val nap = NaptimeOverModalLayout(cx, cy)
        assertHitTargetsValid("NaptimeOver", nap.card, nap.interactiveHitRects)
        val howTo = HowToPlayModalLayout(cx, cy)
        assertHitTargetsValid("HowToPlay", howTo.card, howTo.interactiveHitRects)
        val settings = SettingsModalLayout(cx, cy)
        assertHitTargetsValid("Settings", settings.card, settings.interactiveHitRects)
        val confirm = ConfirmResetModalLayout(cx, cy)
        assertHitTargetsValid("ConfirmReset", confirm.card, confirm.interactiveHitRects)
        val about = AboutModalLayout(cx, cy)
        assertHitTargetsValid("About", about.card, about.interactiveHitRects)

        val hud = HudBarLayout(0f, WorldConstants.VIRTUAL_W, WorldConstants.ARCADE_MAX_NAP_PILLOWS)
        assertTrue("HUD pauseHitRect width ${hud.pauseHitRect.w} < $minPhysical", hud.pauseHitRect.w >= minPhysical)
        assertTrue("HUD pauseHitRect height ${hud.pauseHitRect.h} < $minPhysical", hud.pauseHitRect.h >= minPhysical)

        for (worldW in listOf(960f, 1212f)) {
            val leftX = BounceControlMapping.computeWorldLeft(worldW)
            val deck = DeckLayout(leftX, worldW)
            for (i in 0..2) {
                val r = deck.laneTapHitRects[i]
                assertTrue("Deck lane[$i] width ${r.w} < $minPhysical", r.w >= minPhysical)
                assertTrue("Deck lane[$i] height ${r.h} < $minPhysical", r.h >= minPhysical)
                for (j in i + 1..2) {
                    assertFalse("Deck lane[$i] overlaps lane[$j]", r.overlaps(deck.laneTapHitRects[j]))
                }
            }
            assertTrue("Deck leftStep height < $minPhysical", deck.leftStepHitRect.h >= minPhysical)
            assertTrue("Deck rightStep height < $minPhysical", deck.rightStepHitRect.h >= minPhysical)
            assertFalse("Deck L/R step buttons overlap", deck.leftStepHitRect.overlaps(deck.rightStepHitRect))
            assertTrue("Deck dragRail height < $minPhysical", deck.dragRailHitRect.h >= minPhysical)
        }
    }

    @Test
    fun `HUD bar anchors cleanly to top edge across phone and tablet heights`() {
        for (worldH in listOf(540f, 600f, 720f)) {
            val hud = HudBarLayout(0f, WorldConstants.VIRTUAL_W, WorldConstants.ARCADE_MAX_NAP_PILLOWS, worldH)
            assertEquals("HUD top must match worldH=$worldH", worldH, hud.hudY + hud.hudH, 0.01f)
            assertEquals("HUD background must reach top on worldH=$worldH", worldH, hud.hudY + hud.hudBackgroundH, 0.01f)
        }

        val cutoutInsets = SafeAreaInsets(left = 68f, right = 32f, top = 16f, bottom = 0f)
        val hudWithTopCutout = HudBarLayout(0f, 1212f, WorldConstants.ARCADE_MAX_NAP_PILLOWS, 540f, cutoutInsets)
        assertEquals(540f - 16f - WorldConstants.HUD_HEIGHT, hudWithTopCutout.hudY, 0.01f)
        assertEquals(540f, hudWithTopCutout.hudY + hudWithTopCutout.hudBackgroundH, 0.01f)
    }

    @Test
    fun `HUD and control deck respect display cutout and edge-gesture safe insets`() {
        val metrics = loadFontMetrics()
        val insets = SafeAreaInsets(left = 68f, right = 36f, top = 0f, bottom = 0f)
        val worldW = 1212f
        val leftX = BounceControlMapping.computeWorldLeft(worldW)

        val hud = HudBarLayout(0f, worldW, WorldConstants.ARCADE_MAX_NAP_PILLOWS, 540f, insets)
        assertTrue("Pillows start (${hud.pillowsStartX}) must clear left inset (${insets.left})", hud.pillowsStartX >= insets.left)
        assertTrue(
            "Pause right (${hud.pauseButtonRect.right}) must clear right inset (${worldW - insets.right})",
            hud.pauseButtonRect.right <= worldW - insets.right,
        )
        val rescuedHalfW = metrics.widthOf("15/15 PUPS", BounceTypography.HUD_LABEL) * 0.5f
        val scoreW = metrics.widthOf("999999", BounceTypography.HUD_SCORE)
        assertTrue("HUD wide overlaps rescued with cutout insets", hud.widePillRect.right + 8f <= hud.rescuedCenterX - rescuedHalfW)
        assertTrue("HUD rescued overlaps combo with cutout insets", hud.rescuedCenterX + rescuedHalfW + 8f <= hud.comboPillRect.x)
        assertTrue("HUD combo overlaps score with cutout insets", hud.comboPillRect.right + 8f <= hud.scoreRightX - scoreW)

        val deck = DeckLayout(leftX, worldW, insets)
        assertTrue("Deck pad 0 clears left inset", deck.laneTapHitRects[0].x >= leftX + insets.left)
        assertTrue("Deck pad 2 clears right inset", deck.laneTapHitRects[2].right <= leftX + worldW - insets.right)
        assertTrue("Deck left step clears left inset", deck.leftStepHitRect.x >= leftX + insets.left)
        assertTrue("Deck right step clears right inset", deck.rightStepHitRect.right <= leftX + worldW - insets.right)

        assertFitsInside(metrics, "Drag knob label", "SLIDE", BounceTypography.DECK_DRAG_LABEL, BounceControlMapping.DECK_KNOB_W, 12f)
    }
}
