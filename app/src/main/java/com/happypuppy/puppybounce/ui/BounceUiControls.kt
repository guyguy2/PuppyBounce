package com.happypuppy.puppybounce.ui

/**
 * Pure-Kotlin registry of Puppy Bounce icon controls per common_ui/STANDARDS.md Section 2.4.
 * Zero android.* or com.badlogic.gdx.* imports so JVM unit tests verify touch targets, gaps,
 * non-overlap, modal close clearance, and contentDescriptions deterministically.
 */
enum class BounceControlTier {
    ICON_ONLY,
    ICON_AND_LABEL,
}

enum class BounceControlGroup {
    HUD,
    TITLE,
    STAGE_SELECT,
    PAUSE,
    STAGE_CLEAR,
    NAPTIME_OVER,
    HOW_TO_PLAY,
    SETTINGS,
    ABOUT,
}

data class BounceIconControlSpec(
    val id: String,
    val contentDescription: String,
    val tier: BounceControlTier,
    val group: BounceControlGroup,
    val minWidth: Float = BounceUiControls.MIN_TOUCH_TARGET,
    val minHeight: Float = BounceUiControls.MIN_TOUCH_TARGET,
)

object BounceUiControls {
    const val MIN_TOUCH_TARGET = 48f
    const val MIN_PHYSICAL_HIT_TARGET = BounceTheme.PHYSICAL_TOUCH_MIN
    const val MIN_GAP = 8f
    const val PAUSE_BTN_W = 64f
    const val PAUSE_BTN_H = 48f
    const val CLOSE_X_SIZE = 48f
    const val ICON_INSET_X = 24f
    const val ICON_TEXT_SHIFT_X = 12f

    val ALL: List<BounceIconControlSpec> = listOf(
        BounceIconControlSpec("hud_pause", "Pause game", BounceControlTier.ICON_ONLY, BounceControlGroup.HUD, PAUSE_BTN_W, PAUSE_BTN_H),
        BounceIconControlSpec("title_how_to", "How to play", BounceControlTier.ICON_AND_LABEL, BounceControlGroup.TITLE),
        BounceIconControlSpec("title_settings", "Open settings", BounceControlTier.ICON_AND_LABEL, BounceControlGroup.TITLE),
        BounceIconControlSpec("title_about", "About Puppy Bounce", BounceControlTier.ICON_AND_LABEL, BounceControlGroup.TITLE),
        BounceIconControlSpec("stage_select_back", "Back to title", BounceControlTier.ICON_AND_LABEL, BounceControlGroup.STAGE_SELECT),
        BounceIconControlSpec("pause_restart", "Restart wave", BounceControlTier.ICON_AND_LABEL, BounceControlGroup.PAUSE),
        BounceIconControlSpec("pause_settings", "Open settings", BounceControlTier.ICON_AND_LABEL, BounceControlGroup.PAUSE),
        BounceIconControlSpec("pause_main_menu", "Main menu", BounceControlTier.ICON_AND_LABEL, BounceControlGroup.PAUSE),
        BounceIconControlSpec("stage_clear_menu", "Main menu", BounceControlTier.ICON_AND_LABEL, BounceControlGroup.STAGE_CLEAR),
        BounceIconControlSpec("naptime_menu", "Main menu", BounceControlTier.ICON_AND_LABEL, BounceControlGroup.NAPTIME_OVER),
        BounceIconControlSpec("how_to_close_x", "Close how to play", BounceControlTier.ICON_ONLY, BounceControlGroup.HOW_TO_PLAY),
        BounceIconControlSpec("settings_close_x", "Close settings", BounceControlTier.ICON_ONLY, BounceControlGroup.SETTINGS),
        BounceIconControlSpec("settings_music", "Toggle music", BounceControlTier.ICON_AND_LABEL, BounceControlGroup.SETTINGS),
        BounceIconControlSpec("settings_sfx", "Toggle sound effects", BounceControlTier.ICON_AND_LABEL, BounceControlGroup.SETTINGS),
        BounceIconControlSpec("settings_haptics", "Toggle haptics", BounceControlTier.ICON_AND_LABEL, BounceControlGroup.SETTINGS),
        BounceIconControlSpec("settings_reduced_motion", "Toggle reduced motion", BounceControlTier.ICON_AND_LABEL, BounceControlGroup.SETTINGS),
        BounceIconControlSpec("settings_about", "About Puppy Bounce", BounceControlTier.ICON_AND_LABEL, BounceControlGroup.SETTINGS),
        BounceIconControlSpec("about_close_x", "Close about", BounceControlTier.ICON_ONLY, BounceControlGroup.ABOUT),
    )
}
