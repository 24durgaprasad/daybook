package com.daybook.app.ui

import androidx.compose.ui.graphics.Color

/** The Pockets pictures, each with the pastel it sits on. */
enum class Art(val pastel: Color, val draw: ArtScope.() -> Unit) {
    WALLET(Color(0xFFC1EE9E), { wallet() }),
    COINS(Color(0xFFC3DEFF), { coins() }),
    MUG(Color(0xFFFFDDAC), { mug() }),
    CAR(Color(0xFFC9E0FF), { car() }),
    BAG(Color(0xFFFBD6DE), { bag() }),
    HOUSE(Color(0xFFCBE8D7), { house() }),
    BRIEFCASE(Color(0xFFCFEBAE), { briefcase() }),
    CAMERA(Color(0xFFFFC9B0), { camera() }),
    SHOE(Color(0xFFCBE8D7), { shoe() }),
    CLIPBOARD(Color(0xFFFFEDAA), { clipboard() }),
    BILL(Color(0xFFE2DAFF), { bill() }),
    HEART(Color(0xFFFBD6DE), { heart() }),
    CALENDAR(Color(0xFFC3DEFF), { calendar() }),
    TARGET(Color(0xFFFFC9B0), { target() }),
    FLAME(Color(0xFFFFEDAA), { flame() }),
    GIFT(Color(0xFFE2DAFF), { gift() }),
    NOTE(Color(0xFFFFEDAA), { note() }),
}

fun artFor(kind: String, category: String = ""): Art = when (kind) {
    "expense" -> when (category) {
        "food" -> Art.MUG
        "travel" -> Art.CAR
        "bills" -> Art.BILL
        "shopping" -> Art.BAG
        "health" -> Art.HEART
        "family" -> Art.HOUSE
        else -> Art.GIFT
    }
    "income" -> Art.COINS
    "work" -> Art.BRIEFCASE
    "event" -> Art.CALENDAR
    "goal" -> Art.TARGET
    "task" -> Art.CLIPBOARD
    "walk" -> Art.SHOE
    else -> Art.NOTE
}
