package com.daybook.app.ui

import androidx.compose.ui.graphics.Color

private val lifeInk = Color(0xFF11221E)
private val lifeWhite = Color(0xFFFFFFFF)
private val lifeCream = Color(0xFFFFF6E2)
private val lifeCreamDeep = Color(0xFFEBD9B6)
private val lifeForest = Color(0xFF1C4A3D)
private val lifeForestDeep = Color(0xFF123229)
private val lifePine = Color(0xFF2B6350)
private val lifeMint = Color(0xFF5FC79B)
private val lifeTickGreen = Color(0xFF1F9663)
private val lifeYellow = Color(0xFFFFCB4D)
private val lifeYellowPale = Color(0xFFFFE08A)
private val lifeAmber = Color(0xFFE79A22)
private val lifeOrange = Color(0xFFFF7A3D)
private val lifeCaseLight = Color(0xFF9BCB68)
private val lifeCase = Color(0xFF6FA84F)
private val lifeCaseSide = Color(0xFF3B7136)
private val lifeCaseShade = Color(0xFF5E9643)
private val lifeCoral = Color(0xFFFF7759)
private val lifeCoralLight = Color(0xFFFF9C80)
private val lifeCoralDeep = Color(0xFFD94F38)
private val lifeCoralDark = Color(0xFF9E3426)
private val lifeSteel = Color(0xFFC9D8D6)
private val lifeSteelDeep = Color(0xFF93A9A7)
private val lifeGlassDeep = Color(0xFF123A66)
private val lifeGlass = Color(0xFF2567B8)
private val lifeGlassLight = Color(0xFF5BA6F5)
private val lifeGlassPale = Color(0xFFBFE0FF)
private val lifeLilac = Color(0xFFB9A8F2)
private val lifeViolet = Color(0xFF7C62D8)
private val lifeVioletDeep = Color(0xFF9A88DC)
private val lifeLine = Color(0xFFD5CCF3)

/** A tick whose two arms are drawn one after the other as `p` goes from 0 to 1. */
private fun ArtScope.lifeTick(x: Float, y: Float, s: Float, p: Float, color: Color) {
    val a = (p * 3f).coerceIn(0f, 1f)
    val b = (p * 1.5f - .5f).coerceIn(0f, 1f)
    group(x - 4.7f * s, y - .4f * s, 45f, s, s, 0f, 0f) {
        if (a > 0f) box(-1.4f, -1.4f, 4.6f * a + 2.8f, 2.8f, 1.4f, color)
    }
    group(x - 1.45f * s, y + 2.85f * s, -45f, s, s, 0f, 0f) {
        if (b > 0f) box(-1.4f, -1.4f, 8.6f * b + 2.8f, 2.8f, 1.4f, color)
    }
}

internal fun ArtScope.briefcase() {
    val body = pop(0f, .45f)
    val bob = wave(1)
    oval(61f, 105f, 40f * body, 5f, lifeInk, .12f)
    group(2.5f, bob * 1.2f, -9f + bob * 1.2f, 1f, 1f, 60f, 100f) {
        group(0f, (1f - pop(.4f, .75f)) * 28f - wave(1, .15f) * 1.2f, 9f, body, body, 82f, 60f) {
            box(69f, 15f, 32f, 50f, 4f, lifeCreamDeep)
            box(66f, 14f, 32f, 50f, 4f, lifeCream)
            box(71f, 22f, 12f, 3.4f, 1.7f, lifeCaseLight)
            box(71f, 29f, 18f, 3.4f, 1.7f, lifeCreamDeep)
        }
        group(0f, (1f - pop(.25f, .55f)) * 16f, 0f, body, body, 50f, 50f) {
            stroke("M37 50V36Q37 28 45 28H59Q67 28 67 36V50", lifeForestDeep, 8f)
            stroke("M36 48V35Q36 27 44 27H57Q65 27 65 35", lifePine, 4.5f)
        }
        group(0f, 0f, 0f, body, body, 60f, 100f) {
            box(17f, 46f, 91f, 57f, 12f, lifeCaseSide)
            fill("M14 56H103L104 60V87Q104 99 92 99H25Q13 99 13 87V60Z", lifeCase)
            fill("M13 82C40 88 78 88 104 82V87Q104 99 92 99H25Q13 99 13 87Z", lifeCaseShade)
            fill("M13 58C37 70 80 70 104 58V62.500C80 75 37 75 13 62.500Z", lifeCaseShade)
            fill("M13 59V54Q13 42 25 42H92Q104 42 104 54V59C80 71 37 71 13 59Z", lifeCaseLight)
            stroke("M20 52Q21 48.500 25 48.500H38", lifeWhite, 3f, .5f)
            stroke("M20.500 76V85", lifeCaseLight, 4f)
        }
        val clasp = pop(.5f, .8f)
        group(0f, 0f, 0f, clasp, clasp, 58.5f, 68f) {
            box(50f, 60f, 18f, 18f, 5f, lifeAmber)
            box(49f, 58f, 18f, 17f, 5f, lifeYellow)
            box(52f, 60.5f, 8f, 2.6f, 1.3f, lifeYellowPale)
            circle(58f, 67.5f, 2.4f, lifeCoralDark)
        }
    }
    val badge = pop(.7f, .95f)
    group(0f, -wave(1, .15f) * 1.6f, 0f, badge, badge, 95f, 26f) {
        circle(96.5f, 27.5f, 12f, lifeForest)
        circle(95f, 26f, 12f, lifeTickGreen)
        lifeTick(95f, 26f, 1.25f, pop(.8f, 1f), lifeWhite)
    }
    sparkle(17f, 31f, 7f * badge, .2f)
    sparkle(109f, 55f, 4.5f * badge, .05f)
}

internal fun ArtScope.camera() {
    val body = pop(0f, .45f)
    val sway = wave(1)
    oval(61f, 104f, 42f * body, 5f, lifeInk, .12f)
    group(0f, sway * 1f, -6f + sway * 1f, body, body, 60f, 98f) {
        val top = pop(.25f, .55f)
        group(0f, (1f - top) * 14f) {
            box(20f, 31f, 17f, 14f, 4f, lifeForestDeep)
            box(20f, 29.5f, 17f, 6f, 3f, lifeOrange)
            fill("M44 42L49 26Q50.500 22 55 22H72Q76 22 77.500 26L83 46H44Z", lifeCreamDeep)
            fill("M40 42L45 26Q46.500 22 51 22H68Q72 22 73.500 26L79 46H40Z", lifeCream)
            box(50f, 27f, 19f, 9f, 3f, lifeForest)
            box(52f, 29f, 15f, 5f, 1.8f, lifeYellowPale)
        }
        box(17f, 41f, 92f, 59f, 12f, lifeForestDeep)
        fill("M13 55H105V84Q105 96 93 96H25Q13 96 13 84Z", lifeForest)
        fill("M13 57V49Q13 37 25 37H93Q105 37 105 49V57Z", lifeCream)
        box(13f, 57f, 92f, 3f, 0f, lifeForestDeep, .5f)
        box(18f, 65f, 11f, 24f, 4.5f, lifePine)
        stroke("M20 47Q21 43 25 43H31", lifeWhite, 3f)
    }
    val lens = pop(.35f, .75f)
    group(0f, sway * 1f, -6f + sway * 1f, 1f, 1f, 60f, 98f) {
        group(0f, 0f, 0f, lens, lens, 60f, 68f) {
            circle(62.5f, 70.5f, 28f, lifeForestDeep)
            circle(60f, 68f, 28f, lifeSteelDeep)
            circle(59.3f, 67.2f, 27f, lifeSteel)
            circle(60f, 68f, 22.5f, lifeForestDeep)
            circle(60f, 68f, 19f, lifeGlassDeep)
            circle(60f, 68f, 15f, lifeGlass)
            circle(63f, 71.5f, 9f, lifeGlassLight, .55f)
            val glint = wave(1, .1f)
            circle(53f + glint * 1.8f, 61f - glint * .8f, 5.6f, lifeGlassPale)
            circle(67.5f - glint * 1.5f, 76f + glint * .8f, 2.4f, lifeWhite)
        }
        val dot = pop(.7f, .95f)
        circle(95.5f, 47.5f, 4.6f * dot, lifeCoralDeep)
        circle(95f, 47f, 3.8f * dot, lifeOrange)
    }
    val flash = pop(.75f, 1f)
    sparkle(75f, 21f, 13f * flash, .2f)
    sparkle(75f, 21f, 6f * flash, .2f, lifeYellow)
    sparkle(13f, 26f, 6f * flash, .06f)
}

internal fun ArtScope.shoe() {
    val sole = pop(0f, .4f)
    val upper = pop(.2f, .55f)
    val step = wave(2).coerceAtLeast(0f)
    val push = (-wave(2)).coerceAtLeast(0f)
    val lines = pop(.75f, 1f)
    for (i in 0..2) {
        val o = cycle(2, .5f + i * .08f) - .5f
        val long = if (i == 1) 16f else 11f
        box((if (i == 1) 3f else 8f) - o * 12f, 58f + i * 10f, long * lines, 4f, 2f, lifeTickGreen, .75f * (1f - 4f * o * o))
    }
    oval(65f, 103f, (43f - step * 5f) * sole, 5f, lifeInk, .12f)
    group(step * 1.5f, -step * 5f, -7f - step * 5f + push * 3f, .93f, .93f, 100f, 104f) {
        group(0f, (1f - upper) * -20f, 0f, upper, upper, 64f, 88f) {
            fill("M23 48C30 38 46 39 60 42L56 56H34Z", lifeCoralDark)
            fill("M50 50L59 31Q61 26.500 66 28L74 30.500Q78 32 77 36L73 52Z", lifeCoralDark)
            fill("M50 48L57 32Q59 27.500 64 29L69 30.500L62 48Z", lifeCoralDeep)
            fill("M20 90V56Q19 43 26 42C34 42 39 53 49 50.500C56 48.500 59 42 64 38.500Q68 36 71.500 39.500L81 49.500C88 57 97 59 105 64Q114 70 114 90Z", lifeCoral)
            fill("M20 90V56Q19 43 26 42C29.500 42 32 44 34.500 46C32 60 35 75 43 90Z", lifeCoralDeep)
            fill("M89 90C87 76 92 66 102 62.500L105 64Q114 70 114 90Z", lifeCream)
            fill("M49 90L61 61H69L58 90ZM63 90L74 65H81L73 90Z", lifeCream)
            stroke("M26 49V62", lifeCoralLight, 3.6f)
        }
        val lace = pop(.5f, .8f)
        group(0f, 0f, 0f, lace, lace, 72f, 48f) {
            stroke("M60 48L70.500 41.500M67 54.500L77 48M74.500 61L84 54.500", lifeWhite, 4.4f)
        }
        group(0f, 0f, 0f, sole, sole, 64f, 94f) {
            fill("M18 90H117Q116 101 104 101H28Q18 101 18 92Z", lifeForest)
            fill("M18 87Q18 80 25 80C44 82 54 86 70 85C86 84 98 80 110 80Q117 81 117 88Q117 95 110 95H25Q18 95 18 89Z", lifeWhite)
            fill("M18 90Q42 93 67 92T117 89Q116 96 110 96H25Q18 96 18 90Z", lifeMint)
        }
    }
    sparkle(100f, 30f, 8f * lines, .2f)
    sparkle(41f, 22f, 5f * lines, .06f)
}

internal fun ArtScope.clipboard() {
    val board = pop(0f, .4f)
    val sway = wave(1)
    oval(61f, 110f, 34f * board, 4.5f, lifeInk, .12f)
    group(0f, sway * .8f, 6f + sway * 1.2f, 1f, 1f, 60f, 104f) {
        group(0f, 0f, 0f, board, board, 60f, 104f) {
            box(26f, 21f, 72f, 86f, 11f, lifeAmber)
            box(22f, 17f, 72f, 86f, 11f, lifeYellow)
            stroke("M27 42V28Q27 22 33 22", lifeYellowPale, 3f)
        }
        val paper = pop(.2f, .5f)
        group(0f, (1f - paper) * 30f, 0f, paper, paper, 58f, 60f) {
            box(31f, 28f, 56f, 68f, 5f, lifeAmber, .55f)
            box(30f, 26f, 56f, 68f, 5f, lifeCream)
            fill("M72 94L86 80V89Q86 94 81 94Z", lifeCreamDeep)
        }
        val clip = pop(.4f, .65f)
        group(0f, (1f - clip) * -18f, 0f, clip, clip, 58f, 20f) {
            circle(58f, 15f, 9f, lifeForest)
            circle(58f, 13.5f, 3.6f, lifeYellowPale)
            box(40f, 17f, 38f, 15f, 5.5f, lifeForestDeep)
            box(39f, 15f, 38f, 14f, 5.5f, lifePine)
            box(44f, 18f, 13f, 3f, 1.5f, lifeMint)
        }
        val t = cycle(1)
        for (i in 0..2) {
            val y = 45f + i * 16.5f
            val row = pop(.5f + i * .08f, .72f + i * .08f)
            // The ticks clear halfway through the loop, then come back one by one.
            val gone = ((t - .46f) / .05f).coerceIn(0f, 1f)
            val back = ((t - .58f - i * .12f) / .08f).coerceIn(0f, 1f)
            val on = if (back > 0f) back else 1f - gone
            circle(42f, y, 6.8f * row, lifeCreamDeep)
            circle(42f, y, 6.8f * row * on, lifeTickGreen)
            lifeTick(42f, y, .8f * row, if (back > 0f) back else if (gone < 1f) pop(.6f + i * .12f, .76f + i * .12f) * on else 0f, lifeWhite)
            box(53f, y - 2.6f, (if (i == 1) 20f else 26f) * row, 5.2f, 2.6f, if (i == 0) lifeOrange else lifeAmber, if (i == 0) 1f else .55f)
        }
    }
    val pen = pop(.7f, 1f)
    group((1f - pen) * 14f, wave(1, .25f) * 1.5f - 1.5f, 24f, pen, pen, 97f, 74f) {
        box(93f, 47f, 11f, 41f, 2f, lifeCoralDeep)
        box(93f, 47f, 7f, 41f, 2f, lifeCoral)
        box(93f, 43f, 11f, 9f, 4f, lifeForest)
        fill("M93 86H104L98.500 98Z", lifeCream)
        fill("M96.300 93.200H100.700L98.500 98Z", lifeInk)
    }
    sparkle(16f, 32f, 7f * pen, .2f)
    sparkle(108f, 28f, 5f * pen, .06f)
}

internal fun ArtScope.bill() {
    val sheet = pop(0f, .45f)
    val sway = wave(1)
    oval(60f, 110f, 34f * sheet, 4.5f, lifeInk, .12f)
    group(0f, sway * 1f, -7f + sway * 1.3f, 1f, 1f, 58f, 104f) {
        group(0f, 0f, 0f, 1f, sheet, 58f, 12f) {
            fill("M28 20Q28 14 34 14H88Q94 14 94 20V103.500L85.750 96.500L77.500 104.500L69.250 96.500L61 104.500L52.750 96.500L44.500 104.500L36.250 96.500L28 103.500Z", lifeVioletDeep)
            fill("M23 17Q23 11 29 11H83Q89 11 89 17V100L80.750 93L72.500 101L64.250 93L56 101L47.750 93L39.500 101L31.250 93L23 100Z", lifeWhite)
            fill("M23 31V17Q23 11 29 11H83Q89 11 89 17V31Z", lifeViolet)
            stroke("M29 22V20Q29 17 32 17H36", lifeLilac, 3f)
        }
        val head = pop(.35f, .6f)
        box(43f, 18.5f, 26f * head, 5.5f, 2.7f, lifeWhite)
        for (i in 0..2) {
            val row = pop(.42f + i * .08f, .66f + i * .08f)
            val y = 39f + i * 11f
            box(31f, y, (if (i == 1) 20f else 27f) * row, 5f, 2.5f, lifeLine)
            box(70f, y, 11f * row, 5f, 2.5f, lifeLilac)
        }
        val total = pop(.62f, .85f)
        box(31f, 73f, 50f * total, 2.2f, 1.1f, lifeLine)
        box(31f, 80f, 22f * total, 7f, 3.5f, lifeOrange)
    }
    val badge = pop(.7f, 1f)
    val pulse = badge * (1f + wave(2) * .04f)
    group(0f, 0f, 0f, pulse, pulse, 87f, 80f) {
        circle(89f, 82.5f, 20f, lifeAmber)
        circle(87f, 80f, 20f, lifeYellow)
        circle(87f, 80f, 15.5f, lifeYellowPale)
        fill("M90 66L77.500 82.500H86L83.500 94L97 76.500H88.500Z", lifeCoralDeep)
    }
    sparkle(103f, 38f, 8f * badge, .2f)
    sparkle(10f, 70f, 5f * badge, .06f)
}
