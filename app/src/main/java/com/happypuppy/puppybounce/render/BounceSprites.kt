package com.happypuppy.puppybounce.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.Texture.TextureFilter
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.happypuppy.puppybounce.sim.PuppyBreed

/**
 * Centralized Texture & BitmapFont loader/disposer for Puppy Bounce.
 */
class BounceSprites {
    private val allTextures = ArrayList<Texture>(48)

    val font: BitmapFont = BitmapFont(Gdx.files.internal("fonts/arcade_ui.fnt")).apply {
        region.texture.setFilter(TextureFilter.Linear, TextureFilter.Linear)
        setUseIntegerPositions(false)
    }

    val happyPuppyLogo: Texture = loadTexture("images/happy_puppy_logo.png")

    val bgTreehouseYard: Texture = loadTexture("sprites/bg_treehouse_yard.png")
    val bgBakeryBalcony: Texture = loadTexture("sprites/bg_bakery_balcony.png")
    val bgBoardwalkPier: Texture = loadTexture("sprites/bg_boardwalk_pier.png")
    val bgStarlightBarn: Texture = loadTexture("sprites/bg_starlight_barn.png")
    val bgCloudtopCarnival: Texture = loadTexture("sprites/bg_cloudtop_carnival.png")

    val rescuerBarnabyIdle: Texture = loadTexture("sprites/rescuer_barnaby_idle.png")
    val rescuerBarnabyBounce: Texture = loadTexture("sprites/rescuer_barnaby_bounce.png")
    val rescuerPipIdle: Texture = loadTexture("sprites/rescuer_pip_idle.png")
    val rescuerPipBounce: Texture = loadTexture("sprites/rescuer_pip_bounce.png")
    val marshmallowNormal: Texture = loadTexture("sprites/marshmallow_normal.png")
    val marshmallowSquish: Texture = loadTexture("sprites/marshmallow_squish.png")

    val treehouseWall: Texture = loadTexture("sprites/treehouse_wall.png")
    val rascalToss: Texture = loadTexture("sprites/rascal_toss.png")
    val rascalGiggle: Texture = loadTexture("sprites/rascal_giggle.png")
    val rescueWagon: Texture = loadTexture("sprites/rescue_wagon.png")
    val mamaBiscuitCatch: Texture = loadTexture("sprites/mama_biscuit_catch.png")
    val mamaBiscuitCheer: Texture = loadTexture("sprites/mama_biscuit_cheer.png")
    val mamaBiscuitBat: Texture = loadTexture("sprites/mama_biscuit_bat.png")

    val pupBiscuitFly: Texture = loadTexture("sprites/pup_biscuit_fly.png")
    val pupBiscuitHappy: Texture = loadTexture("sprites/pup_biscuit_happy.png")
    val pupBiscuitNap: Texture = loadTexture("sprites/pup_biscuit_nap.png")

    val pupFluffyFly: Texture = loadTexture("sprites/pup_fluffy_fly.png")
    val pupFluffyHappy: Texture = loadTexture("sprites/pup_fluffy_happy.png")
    val pupFluffyNap: Texture = loadTexture("sprites/pup_fluffy_nap.png")

    val pupCorgiFly: Texture = loadTexture("sprites/pup_corgi_fly.png")
    val pupCorgiHappy: Texture = loadTexture("sprites/pup_corgi_happy.png")
    val pupCorgiNap: Texture = loadTexture("sprites/pup_corgi_nap.png")

    val pupPugFly: Texture = loadTexture("sprites/pup_pug_fly.png")
    val pupPugHappy: Texture = loadTexture("sprites/pup_pug_happy.png")
    val pupPugNap: Texture = loadTexture("sprites/pup_pug_nap.png")

    val flowerCushionIdle: Texture = loadTexture("sprites/flower_cushion_idle.png")
    val flowerCushionBoing: Texture = loadTexture("sprites/flower_cushion_boing.png")
    val confettiBalloon1: Texture = loadTexture("sprites/confetti_balloon_1.png")
    val confettiBalloon2: Texture = loadTexture("sprites/confetti_balloon_2.png")
    val pickupSqueakyBone: Texture = loadTexture("sprites/pickup_squeaky_bone.png")

    val fxDandelionPuff: Texture = loadTexture("sprites/fx_dandelion_puff.png")
    val fxHeartSparkle: Texture = loadTexture("sprites/fx_heart_sparkle.png")
    val fxConfettiBurst: Texture = loadTexture("sprites/fx_confetti_burst.png")
    val fxZzzBubble: Texture = loadTexture("sprites/fx_zzz_bubble.png")
    val hudNapPillowOpen: Texture = loadTexture("sprites/hud_nap_pillow_open.png")
    val hudNapPillowSnooze: Texture = loadTexture("sprites/hud_nap_pillow_snooze.png")

    private fun loadTexture(path: String): Texture {
        val tex = Texture(Gdx.files.internal(path)).apply {
            setFilter(TextureFilter.Linear, TextureFilter.Linear)
        }
        allTextures.add(tex)
        return tex
    }

    fun backdropForChapter(chapter: Int): Texture = when (chapter) {
        1 -> bgTreehouseYard
        2 -> bgBakeryBalcony
        3 -> bgBoardwalkPier
        4 -> bgStarlightBarn
        else -> bgCloudtopCarnival
    }

    fun puppyFly(breed: PuppyBreed): Texture = when (breed) {
        PuppyBreed.BISCUIT -> pupBiscuitFly
        PuppyBreed.FLUFFY -> pupFluffyFly
        PuppyBreed.CORGI -> pupCorgiFly
        PuppyBreed.PUG -> pupPugFly
    }

    fun puppyHappy(breed: PuppyBreed): Texture = when (breed) {
        PuppyBreed.BISCUIT -> pupBiscuitHappy
        PuppyBreed.FLUFFY -> pupFluffyHappy
        PuppyBreed.CORGI -> pupCorgiHappy
        PuppyBreed.PUG -> pupPugHappy
    }

    fun puppyNap(breed: PuppyBreed): Texture = when (breed) {
        PuppyBreed.BISCUIT -> pupBiscuitNap
        PuppyBreed.FLUFFY -> pupFluffyNap
        PuppyBreed.CORGI -> pupCorgiNap
        PuppyBreed.PUG -> pupPugNap
    }

    fun dispose() {
        for (i in 0 until allTextures.size) {
            allTextures[i].dispose()
        }
        allTextures.clear()
        font.dispose()
    }
}
