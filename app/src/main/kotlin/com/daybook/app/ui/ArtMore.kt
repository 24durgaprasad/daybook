package com.daybook.app.ui

import androidx.compose.ui.graphics.Color

private val moreInk = Color(0xFF14231F)
private val moreWhite = Color(0xFFFFFFFF)
private val moreCream = Color(0xFFFFF4DC)
private val moreCreamShade = Color(0xFFEBCFA0)
private val moreCoral = Color(0xFFFF6B4A)
private val moreCoralLight = Color(0xFFFF9C80)
private val moreCoralDark = Color(0xFFC43D28)
private val moreRed = Color(0xFFF4533F)
private val moreRedLight = Color(0xFFFF9384)
private val moreRedDark = Color(0xFFB92C2E)
private val moreBlue = Color(0xFF3B86F2)
private val moreBlueLight = Color(0xFF7DB2FB)
private val moreBlueDark = Color(0xFF1F55A8)
private val moreBluePale = Color(0xFFBBD5F8)
private val moreNavy = Color(0xFF16335F)
private val moreGreen = Color(0xFF2E9468)
private val moreGreenLight = Color(0xFF6CC79C)
private val moreGreenDark = Color(0xFF17553F)
private val moreYellow = Color(0xFFFFCB45)
private val moreYellowLight = Color(0xFFFFE58F)
private val moreYellowDark = Color(0xFFE2951D)
private val moreOrange = Color(0xFFFF8330)
private val moreOrangeLight = Color(0xFFFFB067)
private val moreOrangeDark = Color(0xFFD9541C)
private val moreBrown = Color(0xFF7A3B1E)
private val morePurple = Color(0xFF9676EE)
private val morePurpleLight = Color(0xFFB9A2FA)
private val morePurpleDark = Color(0xFF6443BD)
private val morePurpleDeep = Color(0xFF45298F)
private val moreWood = Color(0xFFFFDDAC)

private const val moreHeart = "M53 98C38 87 15 69 15 44C15 28 27 17 41 17C49 17 56 21 60 28C64 21 71 17 79 17C93 17 105 28 105 44C105 69 82 87 67 98C62 101.500 58 101.500 53 98Z"

private fun ArtScope.moreShadow(x: Float, y: Float, rx: Float, scale: Float) {
    group(sx = scale, px = x, py = y) { oval(x, y, rx, 4.5f, moreInk, .12f) }
}

private fun moreEase(from: Float, to: Float, v: Float): Float {
    val x = ((v - from) / (to - from)).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

internal fun ArtScope.heart() {
    val lub = wave(5).coerceIn(0f, 1f)
    val dub = wave(5, .68f).coerceIn(0f, 1f)
    val beat = 1f + lub * lub * lub * .06f + dub * dub * dub * .035f
    val s = pop(0f, .5f) * beat
    moreShadow(61f, 110f, 27f, pop(0f, .4f) * beat)
    group(turn = -7f, sx = s, py = 64f) {
        group(x = 3f, y = 4.5f) { fill(moreHeart, moreRedDark) }
        fill(moreHeart, moreRed)
        stroke("M26 45C25.500 35 32 27.500 41 27", moreRedLight, 6f)
        circle(51.5f, 29.5f, 3f, moreRedLight)
        val line = pop(.4f, .8f)
        group(sx = line, px = 28f, py = 58f) {
            stroke("M28 60H42L50 45L61 75L69 55L73 60H92", moreRedDark, 6.5f, .55f)
            stroke("M28 57H42L50 42L61 72L69 52L73 57H92", moreCream, 6.5f)
        }
    }
    val small = pop(.65f, 1f)
    group(x = 101f, y = 17f + wave(1) * 2.5f, turn = 16f + wave(1, .2f) * 6f, sx = small * .2f, px = 0f, py = 0f) {
        group(x = -57f, y = -56f) { fill(moreHeart, moreRedDark) }
        group(x = -60f, y = -60f) { fill(moreHeart, moreCoral) }
    }
    sparkle(14f, 20f, 8f * small, .2f)
    sparkle(108f, 88f, 6f * small, .65f)
}

internal fun ArtScope.calendar() {
    val s = pop(0f, .4f)
    moreShadow(62f, 109f, 42f, s)
    group(y = wave(1) * -1.2f, turn = -6f + wave(1) * 1.2f, sx = s, py = 100f) {
        box(19f, 24f, 88f, 80f, 14f, moreBlueDark)
        box(14f, 20f, 88f, 80f, 14f, moreWhite)
        fill("M14 43V34C14 26 20 20 28 20H88C96 20 102 26 102 34V43Z", moreBlue)
        stroke("M22 34C22 30 25 27.500 29 27.500H40", moreBlueLight, 4f)
        val r = pop(.3f, .6f)
        for (x in listOf(37f, 58f, 79f)) {
            circle(x, 31f, 5f * r, moreBlueDark)
            group(x = x, y = 20f + (r - 1f) * 14f, sx = 1f, sy = r, px = 0f, py = 0f) {
                stroke("M0 -7V9", moreNavy, 6f)
                stroke("M-1 -7V-1", moreBlueLight, 2f)
            }
        }
        for (row in 0..2) for (col in 0..4) {
            val at = .35f + (row + col) * .04f
            val d = pop(at, at + .3f)
            val mark = row == 1 && col == 2
            val hidden = row == 2 && col == 4
            if (!mark && !hidden) box(28.5f + col * 15f - 4.5f * d, 55f + row * 15f - 4.5f * d, 9f * d, 9f * d, 3f * d, moreBluePale)
        }
        val m = pop(.65f, .95f) * (1f + wave(2) * .05f)
        group(sx = m, px = 58.5f, py = 70f) {
            circle(59.5f, 71.5f, 10.5f, moreCoralDark)
            circle(58.5f, 70f, 10.5f, moreCoral)
            stroke("M53.500 70.500L57 74L63.500 66.500", moreWhite, 3.6f)
        }
        group(sx = pop(.55f, .9f) * (1f + wave(1, .1f) * .12f), px = 102f, py = 100f) {
            fill("M79 100.500L102.500 77V90C102.500 96 98 100.500 92 100.500Z", moreBlueDark)
            fill("M79 100V84C79 79.500 81.500 77 86 77H102Z", moreBlueLight)
            stroke("M84 88V85C84 83 85 82 87 82H90", moreWhite, 2.4f, .7f)
        }
    }
    val g = pop(.75f, 1f)
    sparkle(110f, 38f, 7f * g, .2f)
    sparkle(8f, 74f, 6f * g, .6f)
}

internal fun ArtScope.target() {
    val s = pop(0f, .4f)
    moreShadow(58f, 110f, 38f, s)
    group(sy = s, sx = 1f, py = 108f) {
        stroke("M38 82L29 107", moreBrown, 8f)
        stroke("M74 82L83 107", moreBrown, 8f)
        stroke("M37 98H76", moreYellowDark, 6f)
    }
    group(turn = wave(3) * .7f, sx = s, px = 54f, py = 58f) {
        circle(59f, 61f, 42f, moreCoralDark)
        circle(54f, 58f, 42f, moreCoral)
        val a = pop(.2f, .5f)
        val b = pop(.3f, .6f)
        val c = pop(.4f, .7f)
        circle(54f, 58f, 32f * a, moreCream)
        circle(54f, 58f, 22f * b, moreCoral)
        circle(54f, 58f, 12.5f * c, moreCream)
        circle(54f, 58f, 5.5f * c, moreCoralDark)
        stroke("M17.500 51C20 39 27 29.500 37 24.500", moreCoralLight, 4.5f, a)
    }
    val fly = pop(.6f, .95f)
    val far = (1f - fly) * 75f
    group(x = 54f + far, y = 58f - far * .87f, turn = -41f + wave(3, .5f) * 1.4f, sx = if (fly > 0f) 1f else 0f, px = 0f, py = 0f) {
        group(turn = 14f, px = 0f, py = 0f) { stroke("M4 1H30", moreInk, 4.5f, .16f) }
        stroke("M2 0H54", moreGreenDark, 5.5f)
        stroke("M8 -1H40", moreGreen, 1.8f)
        fill("M41 0L48.500 -9.500C49.500 -10.700 50.500 -11 52 -11H65C67 -11 67.700 -9.500 66.500 -8L60 0Z", moreGreen)
        fill("M41 0L48.500 9.500C49.500 10.700 50.500 11 52 11H65C67 11 67.700 9.500 66.500 8L60 0Z", moreGreenDark)
        stroke("M51 -6.500H58", moreGreenLight, 2.4f)
    }
    val g = pop(.8f, 1f)
    sparkle(16f, 18f, 8f * g, .2f)
    sparkle(107f, 72f, 6f * g, .6f)
}

internal fun ArtScope.flame() {
    val s = pop(0f, .45f)
    moreShadow(60f, 110f, 32f, s * (1f + wave(2) * .04f))
    group(turn = 3f + wave(2) * 1.8f, sx = s * (1f - wave(3) * .015f), sy = s * (1f + wave(3) * .03f), py = 107f) {
        group(x = 4f, y = 2f) { fill(moreFlame, moreOrangeDark) }
        fill(moreFlame, moreOrange)
        stroke("M28 78C27 69 30 62 34.500 55", moreOrangeLight, 5f)
        val i = pop(.25f, .65f)
        group(turn = wave(2, .3f) * -2f, sx = i * (1f + wave(3, .4f) * .02f), sy = i * (1f + wave(3, .25f) * .04f - .04f), py = 103f) {
            fill("M62.500 39C67 53 86 62 86 82C86 96 75 103 60 103C45 103 35 95 35 82C35 71 42 67 45 58C46 55.500 49 55.500 50 58L52 62C57 57 58 50 56 42C55 37 61 34.500 62.500 39Z", moreYellow)
            stroke("M43 82C43 77 45.500 74 48 70.500", moreYellowLight, 4f)
        }
        val f = pop(.6f, .9f)
        val blink = if (cycle(1, .5f) in .28f..(.31f)) .15f else 1f
        group(sx = f, px = 61f, py = 83f) {
            oval(50f, 80f, 3.4f, 4.4f * blink, moreBrown)
            oval(72f, 80f, 3.4f, 4.4f * blink, moreBrown)
            oval(43.5f, 88f, 4f, 2.6f, moreCoral, .6f)
            oval(78.5f, 88f, 4f, 2.6f, moreCoral, .6f)
            stroke("M54 86.500C56 92.500 66 92.500 68 86.500", moreBrown, 3.6f)
        }
    }
    val g = pop(.7f, 1f)
    val up = cycle(1, .45f)
    circle(97f + wave(2) * 2f, 44f - up * 34f, 4.2f * g * (1f - up * .6f) * (up * 12f).coerceIn(0f, 1f), moreOrange, (1f - up) * 6f)
    val up2 = cycle(1, .1f)
    circle(19f + wave(2, .4f) * 2f, 56f - up2 * 34f, 3.6f * g * (1f - up2 * .6f) * (up2 * 12f).coerceIn(0f, 1f), moreYellowDark, (1f - up2) * 6f)
    sparkle(22f, 24f, 7f * g, .2f)
}

private const val moreFlame = "M62.500 7C70 28 101 41 101 73C101 95 84 107 60 107C36 107 19 94 19 72C19 56 28 50 32 37C33 33.500 37 33.500 39 36.500C41 40 43 42 45 44C54 36 57 23 54.500 9.500C53.500 3 60.500 1.500 62.500 7Z"

internal fun ArtScope.gift() {
    val s = pop(0f, .4f)
    val up = wave(2).coerceIn(0f, 1f)
    val hop = up * up
    moreShadow(63f, 109f, 42f, s)
    group(turn = -5f, sx = s, sy = s * (1f - hop * .02f), py = 104f) {
        fill("M80 52L94 55C97 55.700 98 57 98 60V93C98 96 97 97.500 95 98.500L82 106H76Z", morePurpleDark)
        fill("M20 52H85V97C85 102 81 106 76 106H29C24 106 20 102 20 97Z", morePurple)
        fill("M20 52H85V63H20Z", morePurpleDeep, .45f)
        box(45f, 52f, 15f, 54f, 0f, moreYellow)
        box(56f, 52f, 4f, 54f, 0f, moreYellowDark)
        stroke("M28 73V92", morePurpleLight, 4.5f)
    }
    val lid = pop(.3f, .65f)
    group(y = (lid - 1f) * 40f - hop * 8f, turn = -5f + hop * 6f, sx = if (lid > 0f) 1f else 0f, py = 104f) {
        fill("M83 39L99 42C102 42.600 103 44 103 47V51C103 54 102 55 100 56L88 60H83Z", morePurpleDark)
        box(14f, 39f, 76f, 21f, 7f, morePurpleLight)
        box(44f, 39f, 17f, 21f, 0f, moreYellow)
        box(56.5f, 39f, 4.5f, 21f, 0f, moreYellowDark)
        stroke("M22 46H33", moreWhite, 3.6f, .75f)
        val b = pop(.55f, .9f)
        group(sx = b, sy = b * (1f + wave(2, .9f) * .04f), px = 53f, py = 40f) {
            fill("M56 41C58 25 70 11 82 14C94 17 91 33 80 37C73 40 64 41 56 41Z", moreYellowDark)
            fill("M50 41C48 25 36 11 24 14C12 17 15 33 26 37C33 40 42 41 50 41Z", moreYellow)
            fill("M63 34C67 26 74 20 79 22C84 24 81 30 75 32C71 33.500 67 34 63 34Z", moreOrangeDark, .6f)
            fill("M43 34C39 26 32 20 27 22C22 24 25 30 31 32C35 33.500 39 34 43 34Z", moreYellowDark)
            box(44.5f, 28f, 17f, 15f, 6f, moreYellowDark)
            box(43.5f, 27f, 16f, 14.5f, 6f, moreYellow)
            stroke("M48 32.500H51.500", moreYellowLight, 3f)
        }
    }
    val g = pop(.75f, 1f)
    circle(107f, 34f - hop * 4f, 3.2f * g, moreCoral)
    circle(9f, 72f - hop * 3f, 2.8f * g, moreCoral)
    sparkle(104f, 17f, 8f * g, .2f)
    sparkle(9f, 88f, 6f * g, .6f)
}

internal fun ArtScope.note() {
    val s = pop(0f, .4f)
    moreShadow(58f, 110f, 40f, s)
    // The pencil goes back to the start of the last line and writes it again.
    val c = cycle(1)
    val back = moreEase(.12f, .3f, c)
    val written = if (c < .3f) 1f else moreEase(.32f, .85f, c)
    val fade = if (c < .3f) 1f - back else 1f
    val at = if (c < .3f) 1f - back else written
    val lift = 4f * back * (1f - back)
    val busy = if (c > .32f && c < .85f) 1f else 0f
    group(x = 3f, turn = -6f, sx = s * .95f, py = 100f) {
        box(19f, 18f, 80f, 90f, 12f, moreCoralDark)
        box(22f, 16f, 76f, 88f, 11f, moreCreamShade)
        box(15f, 13f, 80f, 88f, 11f, moreCream)
        fill("M26 13H33V101H26C20 101 15 96 15 90V24C15 18 20 13 26 13Z", moreCoral)
        val r = pop(.3f, .6f)
        for (i in 0..4) {
            group(sx = r, px = 20f, py = 25f + i * 16f) {
                circle(24f, 25f + i * 16f, 3.6f, moreCoralDark)
                box(9f, 22.5f + i * 16f, 16f, 5f, 2.5f, moreInk)
            }
        }
        box(43f, 27f, 30f * pop(.35f, .6f), 7f, 3.5f, moreCoral)
        box(43f, 43f, 42f * pop(.42f, .67f), 5f, 2.5f, moreCreamShade)
        box(43f, 55f, 36f * pop(.49f, .74f), 5f, 2.5f, moreCreamShade)
        box(43f, 67f, 42f * pop(.56f, .81f), 5f, 2.5f, moreCreamShade)
        box(43f, 79f, (5f + 23f * written) * pop(.7f, 1f), 5f, 2.5f, moreGreen, fade)
    }
    val p = pop(.55f, .95f)
    group(
        x = 50f + 22f * at + (1f - p) * 40f, y = 81.5f - 2.5f * at - lift * 6f + wave(20) * busy - (1f - p) * 40f,
        turn = -50f + wave(10) * busy * 2f, sx = if (p > 0f) 1f else 0f, px = 0f, py = 0f,
    ) {
        stroke("M7 8L27 14", moreInk, 9f, .1f)
        fill("M1 -1.500L15 -8V8L1 1.500C0 1 0 -1 1 -1.500Z", moreWood)
        fill("M1 -1.500L6.500 -4V4L1 1.500C0 1 0 -1 1 -1.500Z", moreInk)
        fill("M15 -8H50V8H15L12.500 4L15 0L12.500 -4Z", moreGreen)
        fill("M12.500 4L14 2.500H50V8H15Z", moreGreenDark)
        stroke("M19 -4.500H45", moreGreenLight, 2.6f)
        box(49f, -8f, 6f, 16f, 0f, moreYellow)
        fill("M55 -8H59C63 -8 65 -5 65 0C65 5 63 8 59 8H55Z", moreCoral)
        fill("M55 3H64.500C63.500 6.500 62 8 59 8H55Z", moreCoralDark)
    }
    val g = pop(.75f, 1f)
    sparkle(109f, 84f, 7f * g, .2f)
    sparkle(106f, 14f, 6f * g, .6f)
}
