package com.daybook.app.ui

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

private val moneyInk = Color(0xFF14231F)
private val moneyCream = Color(0xFFFFF3D6)
private val moneyCreamDark = Color(0xFFEBCF9C)
private val moneyGold = Color(0xFFFFC93C)
private val moneyGoldLight = Color(0xFFFFE27A)
private val moneyGoldDark = Color(0xFFE08A1B)
private val moneyGoldDeep = Color(0xFFC57012)
private val moneyRupee = Color(0xFF9A5310)

private val moneyWallet = Color(0xFF1B7F58)
private val moneyWalletLight = Color(0xFF35A075)
private val moneyWalletDark = Color(0xFF0C4A35)
private val moneyWalletInside = Color(0xFF115F43)
private val moneyStitch = Color(0xFF7CD3A6)
private val moneyMint = Color(0xFF79D9A8)
private val moneyMintDark = Color(0xFF3FA377)
private val moneyCardBlue = Color(0xFF6FA5FF)
private val moneyCardBand = Color(0xFF1B2F63)
private val moneyCoral = Color(0xFFFF7A4D)

private val moneyMug = Color(0xFFFF7A3D)
private val moneyMugDark = Color(0xFFC94C1C)
private val moneyMugLight = Color(0xFFFFA671)
private val moneyCoffee = Color(0xFF55291A)
private val moneyCoffeeLight = Color(0xFF7D4229)
private val moneyCookie = Color(0xFFE3A254)
private val moneyCookieDark = Color(0xFFB87330)

private val moneyCar = Color(0xFF5FA8FB)
private val moneyCarLight = Color(0xFF9CCBFF)
private val moneyCarDark = Color(0xFF1F5CAD)
private val moneyCarShade = Color(0xFF3B82DC)
private val moneyGlass = Color(0xFFDDF0FF)
private val moneyTyre = Color(0xFF1C2B3F)
private val moneyHub = Color(0xFFD5E2EF)
private val moneySpoke = Color(0xFF7F95AC)

private val moneyBag = Color(0xFFFF9FBD)
private val moneyBagLight = Color(0xFFFFC2D4)
private val moneyBagSide = Color(0xFFF2704F)
private val moneyBagFold = Color(0xFFC44A30)
private val moneyBlush = Color(0xFFFF6F98)
private val moneyFace = Color(0xFF6B1F3A)
private val moneyHandleBack = Color(0xFF3F5550)

private val moneyWall = Color(0xFF63B391)
private val moneyWallLight = Color(0xFF85CBAC)
private val moneyWallDark = Color(0xFF3E8C6C)
private val moneyRoof = Color(0xFF1F5C48)
private val moneyRoofLight = Color(0xFF34795F)
private val moneyLeaf = Color(0xFF2F8A62)
private val moneyLeafLight = Color(0xFF52AD80)
private val moneyTrunk = Color(0xFF7A4A2C)
private val moneySun = Color(0xFFFFB92E)
private val moneySunRay = Color(0xFFF29A1F)

private const val MONEY_HEART = "M0 9.500C-5 5.500-11 1.500-11-4C-11-10.500-3-12 0-6C3-12 11-10.500 11-4C11 1.500 5 5.500 0 9.500Z"

private fun ArtScope.moneyShadow(x: Float, y: Float, rx: Float, ry: Float, grow: Float) =
    oval(x, y, rx * grow, ry * grow, moneyInk, .13f)

/** A standing coin; `face` runs from 1 (front on) to 0 (edge on). */
private fun ArtScope.moneyCoin(x: Float, y: Float, r: Float, face: Float = 1f) {
    val rx = r * face
    val edge = r * (.13f + .12f * (1 - face))
    oval(x + edge, y, rx, r, moneyGoldDark)
    box(x, y - r, edge, r * 2, 0f, moneyGoldDark)
    oval(x, y, rx, r, moneyGoldLight)
    oval(x, y, rx * .91f, r * .91f, moneyGold)
    if (face > .12f) group(x, y, 0f, face * r / 20, r / 20, 0f, 0f) {
        stroke("M-13.500-3.500A14 14 0 0 1-3.500-13.500", moneyGoldLight, 2.6f)
        stroke("M13.500 3.500A14 14 0 0 1 3.500 13.500", moneyGoldDark, 1.6f, .55f)
        stroke("M-6-8.500H7M-6-3H7M-6-8.500H-2.500C4-8.500 4 2.500-2.500 2.500H-6L3.500 10.500", moneyRupee, 3f)
    }
}

/** A coin lying flat, its top centred on (x, y). */
private fun ArtScope.moneyDisc(x: Float, y: Float, s: Float = 1f) = group(x, y, 0f, s, s, 0f, 0f) {
    fill("M-34 0V11C-34 17-19 22 0 22C19 22 34 17 34 11V0Z", moneyGoldDark)
    fill("M10 9V21.500C24 20.200 34 16.500 34 11V0Z", moneyGoldDeep)
    stroke("M-27 11V15.500M-19 13.500V18M-10 15V19.500M0 15.500V20", moneyGoldDeep, 1.8f, .7f)
    oval(0f, 0f, 34f, 11f, moneyGoldLight)
    oval(0f, .6f, 28.5f, 8.2f, moneyGold)
    stroke("M-22-1.500C-18-5-10-6.500-2-6.700", moneyCream, 1.8f, .8f)
}

internal fun ArtScope.wallet() {
    val body = pop(0f, .4f)
    val blue = pop(.25f, .65f)
    val cream = pop(.35f, .75f)
    val tab = pop(.5f, .85f)
    val coin = pop(.6f, 1f)
    moneyShadow(62f, 111f, 44f, 5f, body)
    group(0f, wave(1) * 1.2f, -8f, body, body, 60f, 106f) {
        box(23f, 42f, 80f, 62f, 11f, moneyWalletDark)
        box(20f, 39f, 78f, 40f, 10f, moneyWalletInside)
        if (blue > 0f) group(0f, 32 * (1 - blue) + wave(1, .1f) * 1.2f, -12f, px = 60f, py = 50f) {
            box(29f, 9f, 64f, 50f, 6f, moneyCardBlue)
            box(29f, 18f, 64f, 9f, 0f, moneyCardBand)
        }
        if (cream > 0f) group(0f, 24 * (1 - cream) + wave(1, .3f), -1f, px = 60f, py = 50f) {
            box(28f, 27f, 64f, 44f, 6f, moneyCreamDark)
            box(27f, 25.5f, 64f, 44f, 6f, moneyCream)
            circle(75f, 35.500f, 5.2f, moneyCoral)
            circle(82f, 35.500f, 5.2f, moneyGold)
            stroke("M35 34H52", moneyCreamDark, 3f)
        }
        fill("M18 55C18 49 22 46 27 46H42C46 46 47 52 52 52H66C71 52 72 46 76 46H89C95 46 99 49 99 55V92C99 98 95 102 89 102H28C22 102 18 98 18 92Z", moneyWallet)
        stroke("M24 60V56C24 53 25.500 52 28 52H37", moneyWalletLight, 3f)
        stroke("M45 96H49M53 96H57M61 96H65M69 96H73M77 96H81M85 96H88M93 91V88M93 58V55M88 52H85M81 52H78M24 66V69", moneyStitch, 1.6f)
        group(0f, 0f, 0f, tab, 1f, 108f, 74f) {
            box(74f, 66f, 34f, 20f, 10f, moneyWalletDark)
            box(74f, 63.500f, 34f, 20f, 10f, moneyMintDark)
            box(74f, 62f, 34f, 18.500f, 9.2f, moneyMint)
            circle(84f, 72f, 5f, moneyWallet)
            circle(84f, 71f, 4.4f, moneyCream)
        }
    }
    group(0f, 0f, 7 * wave(1, .1f) - 8, coin, coin, 27f, 84f) { moneyCoin(26f, 85f + wave(1, .2f) * 1.2f, 19f) }
    sparkle(102f, 23f, 10f, .25f)
    sparkle(12f, 13f, 6f, .6f)
}

internal fun ArtScope.coins() {
    val turn = ((cycle(1) - .5f) / .4f).coerceIn(0f, 1f)
    val face = abs(cos(PI * turn * turn * (3 - 2 * turn))).toFloat().coerceAtLeast(.02f)
    val lone = pop(.45f, .75f)
    val big = pop(.55f, 1f)
    moneyShadow(63f, 109f, 53f, 5.5f, pop(0f, .3f))
    for (i in 0..3) {
        val drop = pop(i * .12f, .3f + i * .12f)
        val x = if (i == 1) 48f else if (i == 2) 42f else 45f
        if (drop > 0f) moneyDisc(x, 89f - i * 12.5f - 30 * (1 - drop), drop)
    }
    moneyDisc(93f, 96f, .62f * lone)
    group(0f, wave(1) * 2.5f - 40 * (1 - big), 10f, big, big, 80f, 36f) { moneyCoin(79f, 35f, 27f, face) }
    sparkle(35f, 22f, 10f, .25f)
    sparkle(16f, 42f, 6f, .6f)
    sparkle(107f, 72f, 6.500f, .1f)
}

internal fun ArtScope.mug() {
    val cup = pop(0f, .45f)
    val handle = pop(.3f, .65f)
    val heart = pop(.5f, .85f)
    val cookie = pop(.6f, 1f)
    moneyShadow(60f, 110f, 42f - wave(1) * 1.5f, 5.5f, cup)
    for (i in 0..1) {
        val t = cycle(1, .35f + i * .3f)
        group(i * 16f, -7 * t, 0f, heart, heart, 50f, 30f) {
            stroke("M46 25C41 20 51 16 46 10", Color.White, 4f, .9f * (1 - abs(2 * t - 1)))
        }
    }
    group(0f, wave(1) * 1.8f, 6 + wave(1, .2f) * 1.5f, cup, cup, 56f, 104f) {
        group(0f, 0f, 0f, handle, handle, 82f, 68f) {
            stroke("M86 55C113 45 116 88 84 88", moneyMugDark, 10f)
            stroke("M84 52C111 42 114 85 82 85", moneyCream, 10f)
        }
        fill("M22 42V78C22 97 33 107 49 107H60C77 107 88 97 88 78V48L85 41Z", moneyMugDark)
        fill("M19 40V75C19 94 30 103.500 46 103.500H58C74 103.500 85 94 85 75V40Z", moneyMug)
        stroke("M27.500 60V77C27.500 85 31 90 36 93", moneyMugLight, 4.5f)
        oval(52f, 42.5f, 33f, 12f, moneyMugDark, .45f)
        oval(52f, 40f, 33.500f, 12f, moneyCream)
        oval(52f, 41f, 28f, 8.8f, moneyCoffee)
        group(0f, 0f, wave(2) * 2, px = 52f, py = 42f) {
            stroke("M31 43C36 47.500 45 48.500 53 48.300", moneyCoffeeLight, 2.2f)
            group(55f, 41.5f, -8f, .85f * heart, .42f * heart, 0f, 0f) { fill(MONEY_HEART, moneyCreamDark) }
        }
        val beat = heart * (1.3f + wave(2) * .05f)
        group(53f, 75f, 0f, beat, beat, 0f, 0f) { fill(MONEY_HEART, moneyCream) }
    }
    group(0f, 0f, wave(1, .4f) * 3, cookie, cookie, 22f, 97f) {
        circle(23f, 97.500f, 15f, moneyCookieDark)
        circle(21.5f, 95.500f, 15f, moneyCookie)
        stroke("M11 93C12 88 16 85 20 84.500", moneyCreamDark, 2.6f)
        circle(19f, 92f, 2.8f, moneyCoffee)
        circle(28.5f, 90f, 2.4f, moneyCoffee)
        circle(26.500f, 100f, 3f, moneyCoffee)
        circle(15.500f, 101f, 2.4f, moneyCoffee)
    }
    sparkle(14f, 36f, 9f, .25f)
    sparkle(106f, 26f, 7.5f, .6f)
}

private fun ArtScope.moneyWheel(x: Float, y: Float, s: Float) = group(x, y, cycle(4) * 360, s, s, 0f, 0f) {
    circle(0f, 0f, 13f, moneyTyre)
    circle(0f, 0f, 7.5f, moneyHub)
    stroke("M-5.500 0H5.500M0-5.500V5.500", moneySpoke, 2.4f)
    circle(0f, 0f, 2.2f, moneyTyre)
}

internal fun ArtScope.car() {
    val road = pop(0f, .3f)
    val drive = pop(.05f, .5f)
    val case = pop(.5f, .8f)
    val wind = pop(.6f, 1f)
    group(wave(1) * 3, 0f, 0f, wind, wind, 98f, 24f) {
        fill("M84 32C78 32 76 23 84 21.500C85 12 98 11 100 19C107 16 114 23 110 29C109 31 107 32 105 32Z", Color.White, .85f)
    }
    box(60 - 54 * road, 101f, 108 * road, 3f, 1.5f, moneyCarShade, .45f)
    for (i in 0..5) {
        val x = i * 24 - 24 * cycle(4) + 4
        val from = x.coerceIn(6f, 114f)
        val to = (x + 14).coerceIn(6f, 114f)
        if (to > from) box(from, 108f, (to - from) * road, 3f, 1.5f, Color.White, .9f)
    }
    for (i in 0..2) {
        val x = if (i == 1) 3f else 8f
        val long = (15 + wave(2, .25f + i * .3f) * 4) * wind
        if (long > 0f) box(x, 42f + i * 9, long - i * 3, 3.4f, 1.7f, moneyCarShade, .75f)
    }
    if (drive <= 0f) return
    group(-70 * (1 - drive.coerceAtMost(1f)), 0f, 0f, drive.coerceAtMost(1f), px = 60f, py = 102f) {
        moneyShadow(64f, 102f, 46f, 4.5f, 1f)
        group(0f, wave(3) * .8f, -4 + wave(2, .2f) * .6f, px = 64f, py = 90f) {
            group(0f, 0f, 0f, case, case, 60f, 33f) {
                stroke("M54 17V13H66V17", moneyInk, 3f)
                box(43f, 16f, 36f, 18f, 4f, moneyMugDark)
                box(41f, 15f, 36f, 18f, 4f, moneyMug)
                box(48f, 15f, 5f, 18f, 0f, moneyCream)
                box(65f, 15f, 5f, 18f, 0f, moneyCream)
            }
            stroke("M42 34.500H80", moneyTyre, 3f)
            fill("M25 64L37 41C39.500 36.500 42 35 47 35H75C80 35 83 36.500 86 41L100 64Z", moneyCarDark)
            fill("M34 60L42 44.500C43 42.500 44.500 41.500 47 41.500H58.500V60Z", moneyGlass)
            fill("M64 41.500H74C77 41.500 78.500 42.500 80 44.500L90 60H64Z", moneyGlass)
            fill("M46 41.500H53L44 60H37Z", Color.White, .75f)
            fill("M71 41.500H75L69 53.500L66 60H64V56Z", Color.White, .75f)
            fill("M18 70C18 61 22 58 30 58H95C107 59 114 65 114 75V86C114 91 111 94 106 94H26C20 94 18 91 18 86Z", moneyCar)
            fill("M18 83H114V86C114 91 111 94 106 94H26C20 94 18 91 18 86Z", moneyCarShade)
            stroke("M28 62.500H56", moneyCarLight, 3f)
            stroke("M61.200 63V82", moneyCarShade, 1.6f)
            stroke("M67 69H74", moneyCarDark, 3f)
            box(103f, 66f, 10.5f, 9f, 4.5f, moneyGoldLight)
            box(18f, 66f, 6.500f, 11f, 3f, moneyCoral)
            stroke("M108 87H114.500M17.500 87H23", moneySpoke, 4f)
            circle(38f, 91f, 15f, moneyCarDark)
            circle(93f, 91f, 15f, moneyCarDark)
            moneyWheel(38f, 92f, 1f)
            moneyWheel(93f, 92f, 1f)
        }
    }
    sparkle(26f, 20f, 8f, .25f)
}

internal fun ArtScope.bag() {
    val body = pop(0f, .45f)
    val paper = pop(.3f, .65f)
    val handles = pop(.4f, .75f)
    val face = pop(.6f, 1f)
    val open = (abs(cycle(1) - .55f) / .03f).coerceIn(.12f, 1f)
    moneyShadow(63f, 110f, 45f, 5f, body)
    group(0f, 0f, -5 + wave(1) * 2.5f, body, body, 60f, 108f) {
        group(0f, 0f, 0f, 1f, handles, 60f, 46f) {
            stroke("M52 46V30C52 9 80 9 80 30V46", moneyHandleBack, 5f)
        }
        group(0f, 24 * (1 - paper)) {
            fill("M27 48L31 31L41 38L49 27L58 37L69 29L74 39L86 34L90 52Z", moneyGoldLight)
            fill("M58 37L69 29L74 39L86 34L90 52H62Z", moneyGold)
        }
        fill("M80 45L96 49C98 49.500 99 50.500 99.200 52.500L104 98C104.200 100 103.500 101 102 102L88 109Z", moneyBagSide)
        fill("M80 45L96 49C98 49.500 99 50.500 99.200 52.500L104 98C104.200 100 103.500 101 102 102L93 77Z", moneyBagFold)
        fill("M25 48.500C25.200 46 26.500 45 29 45H80C82.500 45 83.500 46 83.800 48.500L90 105C90.200 108 89 109 86.500 109H21C18 109 17 107.500 17.200 105Z", moneyBag)
        fill("M25 48.500C25.200 46 26.500 45 29 45H80C82.500 45 83.500 46 83.800 48.500L84.200 52H24.600Z", moneyBagLight)
        stroke("M27.500 60L25 85", moneyBagLight, 3.4f)
        circle(39f, 54f, 3.4f, moneyFace, .55f)
        circle(67f, 54f, 3.4f, moneyFace, .55f)
        group(0f, 0f, 0f, 1f, handles, 53f, 54f) {
            stroke("M39 54V34C39 11 67 11 67 34V54", moneyInk, 5.4f)
        }
        group(0f, 0f, 0f, face, face, 54f, 82f) {
            oval(33.5f, 85f, 6f, 3.8f, moneyBlush, .75f)
            oval(75.5f, 85f, 6f, 3.8f, moneyBlush, .75f)
            oval(41f, 76f, 4f, 5f * open, moneyFace)
            oval(68f, 76f, 4f, 5f * open, moneyFace)
            if (open > .9f) {
                circle(42.4f, 74f, 1.4f, Color.White)
                circle(69.4f, 74f, 1.4f, Color.White)
            }
            stroke("M43 87C47 96.500 62 96.500 66 87", moneyFace, 4f)
        }
    }
    sparkle(17f, 30f, 9f, .25f)
    sparkle(106f, 28f, 7.5f, .65f)
}

internal fun ArtScope.house() {
    val sun = pop(.55f, .95f)
    val walls = pop(0f, .4f)
    val roof = pop(.25f, .6f)
    val tree = pop(.45f, .8f)
    val warm = pop(.6f, 1f)
    group(96f, 27f, 0f, sun, sun, 0f, 0f) {
        group(turn = cycle(1) * 45, px = 0f, py = 0f) {
            stroke("M0-17V-21M0 17V21M-17 0H-21M17 0H21M12-12L14.800-14.800M-12 12L-14.800 14.800M-12-12L-14.800-14.800M12 12L14.800 14.800", moneySunRay, 3.2f)
        }
        circle(0f, 0f, 13f, moneySun)
        stroke("M-7.500-3C-6.500-6-4-7.700-1.500-8", moneyGoldLight, 3f)
    }
    moneyShadow(60f, 107f, 50f, 5f, walls)
    for (i in 0..1) {
        val t = cycle(1, .35f + i * .5f)
        circle(32f - 5 * t, 21f - 13 * t, 3f + 3.5f * t, Color.White, .85f * (1 - t) * roof)
    }
    group(0f, 0f, 0f, walls, walls, 56f, 106f) {
        group(0f, 30 * (1 - roof)) {
            box(26f, 28f, 13f, 28f, 1.5f, moneyWallDark)
            box(24f, 25f, 17f, 6f, 2f, moneyRoof)
        }
        fill("M26 56L56 28L89 56V103C89 105 88 106 86 106H29C27 106 26 105 26 103Z", moneyWallDark)
        fill("M26 56L56 28L83 53V106H29C27 106 26 105 26 103Z", moneyWall)
        stroke("M31 71V92", moneyWallLight, 3.4f)
        group(0f, -26 * (1 - roof), 0f, roof.coerceAtLeast(.01f), px = 56f, py = 30f) {
            stroke("M20 65L56 31.500L92 65", moneyWallDark, 11f)
            stroke("M18 61L56 26L94 61", moneyRoof, 11f)
            stroke("M20 57.500L54 26", moneyRoofLight, 3f)
        }
    }
    group(0f, 0f, 0f, warm, warm, 56f, 80f) {
        circle(56f, 54f, 6.500f, moneyRoof)
        circle(56f, 54f, 4.2f, moneyGoldLight)
        box(35.500f, 71f, 18f, 18f, 3.5f, moneyRoof)
        box(37.500f, 73f, 14f, 14f, 2f, moneyGold)
        box(37.500f, 73f, 14f, 14f, 2f, moneyCream, .45f + wave(1) * .3f)
        stroke("M44.500 73V87M37.500 80H51.500", moneyRoof, 2f)
        fill("M60 106V80C60 70 77 70 77 80V106Z", moneyMugDark)
        fill("M62 106V81C62 73 75 73 75 81V106Z", moneyMug)
        circle(71.500f, 91f, 1.8f, moneyGoldLight)
    }
    box(57f, 104f, 23f, 5f, 2f, moneyCream, tree.coerceAtMost(1f))
    group(0f, 0f, wave(1, .1f) * 2, tree, tree, 101f, 107f) {
        stroke("M101 105V84M101 95L106 89", moneyTrunk, 4.5f)
        circle(103f, 80f, 13f, moneyLeaf)
        circle(94f, 84f, 8f, moneyLeaf)
        circle(99.500f, 74.500f, 9.5f, moneyLeafLight)
        circle(107f, 83f, 2.4f, moneyCoral)
        circle(97f, 85f, 2.4f, moneyCoral)
    }
    group(0f, 0f, wave(1, .5f) * 1.5f, tree, tree, 20f, 107f) {
        fill("M7 107C2 102 6 94 12 95C14 87 26 88 27 95C34 95 35 104 31 107Z", moneyLeaf)
        stroke("M13 99C14 95 17 93.500 20 93.500", moneyLeafLight, 3f)
        circle(24f, 100f, 2.4f, moneyGoldLight)
        circle(12f, 103f, 2f, moneyBag)
    }
    sparkle(66f, 11f, 7.5f, .25f)
}
