package it.pccalcio.manager.ui

import it.pccalcio.domain.CareerTurn

internal const val LIME = 0xFFA2D324.toInt()
internal const val FIELD_GREEN = 0xFF86AA1C.toInt()
internal const val DARK_GREEN = 0xFF186914.toInt()
internal const val DEEP_BLUE = 0xFF004975.toInt()
internal const val INDIGO = 0xFF202896.toInt()
internal const val PANEL_BLUE = 0xFF10698E.toInt()
internal const val SAND = 0xFFB6AA96.toInt()

internal fun RetroCanvas.banner(game: ManagerGameView, turn: CareerTurn.Hub? = null, clubTone: Int = PANEL_BLUE) {
    frame(Box(1, 10, 638, 33), FIELD_GREEN)
    fill(Box(2, 11, 636, 1), PAPER)
    fill(Box(2, 41, 636, 1), WHITE)
    shade(Box(53, 20, 101, 15), DARK_GREEN)
    val corners = listOf(18 to 43, 35 to 5, 58 to 15, 41 to 53)
    polygon(SHADOW, *corners.map { (x, y) -> x + 2 to y + 2 }.toTypedArray())
    polygon(LIME, *corners.toTypedArray(), outline = WHITE)
    line(27, 24, 50, 34, WHITE)
    polygon(LIME, 34 to 11, 44 to 15, 41 to 22, 31 to 18, outline = WHITE)
    polygon(LIME, 37 to 37, 47 to 41, 44 to 48, 34 to 44, outline = WHITE)
    oval(Box(35, 25, 7, 9), WHITE)
    oval(Box(36, 26, 5, 7), LIME)
    football(Box(107, 5, 15, 15))
    text("Campionato", Box(57, 11, 70, 15), 14, bold = true, shadow = DARK_GREEN)
    text("Manager", Box(63, 24, 60, 15), 14, bold = true, shadow = DARK_GREEN)
    turn?.let {
        listOf(it.fixture.homeId, it.fixture.awayId).forEachIndexed { index, id ->
            val tile = Box(168 + 147 * index, 17, 137, 20)
            checker(tile, FIELD_GREEN, clubTone)
            fill(tile.copy(h = 1), LIME)
            fill(tile.copy(y = tile.bottom - 1, h = 1), LIME)
            text(game.club(id).name, tile.inset(2), 13, align = Align.CENTER, bold = true, shadow = BLACK)
        }
        val day = Box(463, 17, 120, 19)
        frame(day, DARK_GREEN)
        text("GIORNATA", day.inset(1), 16, align = Align.CENTER, face = Face.HEADING)
        val digits = Box(589, 17, 39, 19)
        checker(digits, DEEP_BLUE, DARK_GREEN)
        val matchday = if (it.isPlayoff) it.progress.completedMatchdays else it.fixture.matchday
        text(matchday.toString(), digits, 17, YELLOW, Align.CENTER, face = Face.MATCHDAY)
    }
}

internal fun RetroCanvas.football(box: Box) {
    fun p(x: Int, y: Int) = (box.x + x * box.w / 20) to (box.y + y * box.h / 20)
    oval(box, BLACK)
    oval(box.inset(1), PAPER)
    oval(Box(box.x + box.w / 5, box.y + box.h / 6, box.w * 3 / 5, box.h * 3 / 5), WHITE)
    polygon(BLACK, p(7, 6), p(12, 5), p(15, 9), p(12, 13), p(7, 11))
    polygon(SHADOW, p(2, 6), p(4, 7), p(4, 11), p(1, 13), p(1, 8))
    polygon(SHADOW, p(15, 2), p(18, 5), p(18, 8), p(16, 7), p(14, 4))
    polygon(SHADOW, p(7, 15), p(12, 15), p(14, 18), p(8, 19), p(5, 18))
}

internal fun RetroCanvas.leagueWordmark(x: Int, y: Int) {
    listOf(FIELD_GREEN, WHITE, RED).forEachIndexed { index, color ->
        val left = x + index * 26
        val top = y + if (index == 1) -3 else 1
        polygon(color, left to top, (left + 12) to (top - 2), (left + 26) to top,
            (left + 22) to (top + 20), (left + 9) to (top + 18), (left - 4) to (top + 20))
    }
    football(Box(x - 31, y - 9, 34, 34))
    text("PC CALCIO", Box(x - 7, y - 3, 94, 25), 23, YELLOW, Align.CENTER,
        face = Face.WORDMARK, shadow = BLACK, outline = BLACK)
}

internal fun RetroCanvas.managerGoldTitle(box: Box, size: Int) {
    val title = "PC CALCIO"
    savedClip(box) {
        text(title, box.copy(x = box.x + 10, y = box.y + 5), size, SHADOW, Align.CENTER, face = Face.WORDMARK)
        for (depth in 8 downTo 1) {
            text(title, box.copy(x = box.x + depth, y = box.y + depth / 3), size,
                if (depth > 4) 0xFF795100.toInt() else 0xFFAC7100.toInt(), Align.CENTER, face = Face.WORDMARK)
        }
        val colors = listOf(0xFFFFDF37.toInt(), 0xFFF7B600.toInt(), 0xFFCF8E00.toInt(), 0xFFA77000.toInt())
        colors.forEachIndexed { index, color ->
            val y = box.y + index * box.h / colors.size
            val bottom = box.y + (index + 1) * box.h / colors.size
            savedClip(Box(box.x, y, box.w, bottom - y)) {
                text(title, box, size, color, Align.CENTER, face = Face.WORDMARK)
            }
        }
    }
}

internal enum class FooterIcon { BACK, FORWARD, LOAD, SAVE, MENU, NEWS, PLAY, HANDOFF }

internal fun RetroCanvas.footerControl(
    box: Box, caption: String, icon: FooterIcon, enabled: Boolean = true, hit: Box = box,
    iconColor: Int = FIELD_GREEN, activate: () -> Unit,
) {
    if (isPressed(hit) && enabled) frame(box, WORKSPACE) else bevel(box)
    val x = box.x
    val y = box.y
    polygon(iconColor, (x + 4) to (y + 3), (x + 28) to (y + 3),
        (x + 20) to (box.bottom - 4), (x + 4) to (box.bottom - 4))
    line(x + 9, box.bottom - 5, x + 18, y + 4, WHITE)
    line(x + 13, box.bottom - 5, x + 22, y + 4, PALE)
    when (icon) {
        FooterIcon.BACK, FooterIcon.FORWARD -> {
            val center = x + 15
            val direction = if (icon == FooterIcon.BACK) -1 else 1
            val coordinates = listOf(9 to 12, 0 to 5, 0 to 9, -7 to 9, -7 to 15, 0 to 15, 0 to 19)
            polygon(SHADOW, *coordinates.map { (dx, dy) -> center + direction * dx + 1 to y + dy + 1 }.toTypedArray())
            polygon(WHITE, *coordinates.map { (dx, dy) -> center + direction * dx to y + dy }.toTypedArray())
        }

        FooterIcon.LOAD, FooterIcon.SAVE -> {
            val shell = if (icon == FooterIcon.LOAD) 0xFF173C9F.toInt() else 0xFF1535BF.toInt()
            polygon(BLACK, (x + 6) to (y + 4), (x + 21) to (y + 4), (x + 24) to (y + 7),
                (x + 24) to (y + 21), (x + 6) to (y + 21))
            fill(Box(x + 7, y + 5, 15, 15), shell)
            fill(Box(x + 10, y + 5, 9, 6), PAPER)
            fill(Box(x + 16, y + 5, 2, 4), SHADOW)
            fill(Box(x + 10, y + 14, 10, 6), WHITE)
            fill(Box(x + 11, y + 16, 8, 1), SKY)
            fill(Box(x + 11, y + 18, 8, 1), PALE)
        }
        FooterIcon.MENU, FooterIcon.NEWS -> {
            val menu = icon == FooterIcon.MENU
            frame(Box(x + 5, y + 6, 17, 17), WHITE, SHADOW)
            fill(Box(x + 7, y + 8, 13, 3), if (menu) LIME else RED)
            repeat(3) { row ->
                fill(Box(x + 7, y + 13 + 3 * row, if (row == 2) 9 else 13, 1), if (menu) DARK_GREEN else SHADOW)
                fill(Box(x + 13, y + 13 + 3 * row, 1, 1), WHITE)
            }
        }
        FooterIcon.PLAY -> football(Box(x + 9, y + 6, 15, 15))
        FooterIcon.HANDOFF -> {
            oval(Box(x + 8, y + 5, 6, 6), YELLOW)
            oval(Box(x + 16, y + 5, 6, 6), 0xFFF3A255.toInt())
            polygon(RED, (x + 8) to (y + 12), (x + 14) to (y + 12), (x + 16) to (y + 20), (x + 6) to (y + 20))
            polygon(DEEP_BLUE, (x + 16) to (y + 12), (x + 22) to (y + 12), (x + 24) to (y + 20), (x + 14) to (y + 20))
            football(Box(x + 12, y + 16, 8, 8))
        }
    }
    text(caption, Box(x + 24, y + 2, box.w - 26, box.h - 4), 12, BLACK, Align.CENTER, bold = true,
        emphasis = 0..0)
    if (enabled) target(hit, activate) else shade(box.inset(1), SHADOW)
}

internal enum class Direction(val rotation: (Int, Int) -> Pair<Int, Int>) {
    RIGHT({ x, y -> x to y }), LEFT({ x, y -> -x to y }),
    DOWN({ x, y -> -y to x }), UP({ x, y -> y to -x });
}

internal fun RetroCanvas.arrowControl(
    box: Box, direction: Direction, enabled: Boolean, alwaysShowArrow: Boolean = false, activate: () -> Unit,
) {
    if (enabled && isPressed(box)) frame(box, WORKSPACE) else bevel(box)
    val cx = box.x + box.w / 2
    val cy = box.y + box.h / 2
    val arrow = listOf(5 to 0, -1 to -5, -1 to -2, -5 to -2, -5 to 3, -1 to 3, -1 to 6)
    val ink = when {
        alwaysShowArrow -> BLACK
        enabled -> SHADOW
        else -> WORKSPACE
    }
    polygon(ink, *arrow.map { (x, y) ->
        val (dx, dy) = direction.rotation(x, y)
        cx + dx to cy + dy
    }.toTypedArray())
    if (enabled) target(box, activate) else if (!alwaysShowArrow) shade(box.inset(1), SHADOW)
}
