package it.pccalcio.manager.ui

import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.accessibility.AccessibilityNodeInfo
import it.pccalcio.domain.CareerArchive
import it.pccalcio.domain.CareerArchiveEntry
import it.pccalcio.domain.CareerArchiveLoad
import it.pccalcio.domain.CareerOpeningLoader
import it.pccalcio.domain.CareerPlay
import it.pccalcio.domain.CareerTurn
import it.pccalcio.domain.ManagerFlow
import it.pccalcio.domain.CareerTransfer
import it.pccalcio.domain.TacticArchive
import it.pccalcio.domain.TacticArchiveEntry
import it.pccalcio.domain.TacticalPhase
import it.pccalcio.domain.TacticalPosition
import it.pccalcio.domain.TacticalZone
import it.pccalcio.domain.TrainingArea
import it.pccalcio.manager.MainActivity
import java.nio.file.Files
import kotlin.math.abs
import kotlin.math.roundToInt

class ManagerTouchCheck(private val test: Instrumentation) {
    private val context = test.targetContext
    private val root = context.filesDir.toPath()
    private val opening = context.assets.open("seasons/1994-95.json").bufferedReader().use {
        CareerOpeningLoader.load(it.readText())
    }
    private val careers = CareerArchive(root.resolve("careers"), opening.career)
    private val flow = ManagerFlow(opening, root.resolve("careers"))
    private val tactics = TacticArchive(root.resolve("tactics"))
    private lateinit var activity: MainActivity
    private lateinit var view: View

    fun run() {
        check(careers.entries().all { it == CareerArchiveEntry.Empty } &&
            tactics.entries().all { it == TacticArchiveEntry.Empty }) { "Run gameplay checks with empty test archives" }
        var completed = false
        try {
            launch()
            tap(320, 290)
            val setup = pixel(35, 64)
            gesture(380, 453, 494, 453)
            check(pixel(35, 64) == setup) { "Releasing a touch over Ritorna fired an unrelated control" }
            tap(145, 427)
            enterName("PROVA")
            tap(445, 77)
            tap(581, 451)
            assertViewport()

            tap(444, 156)
            check(pixel(315, 63) == Color.BLACK) { "Tattiche did not open from the live Hub" }
            tap(597, 365)
            tap(341, 103)
            tap(113, 184)
            tap(453, 364)
            tap(592, 180)
            tap(531, 363)
            tap(391, 404)
            tap(320, 270)
            val original = readTactic()
            check(original.matrix.position(2, TacticalPhase.ATTACK) == TacticalPosition(4, 7)) { "Annulla did not restore the attack marker" }
            tap(612, 180)
            gesture(317, 166, 352, 160)
            tap(598, 364)
            tap(70, 434)
            tap(167, 406)
            tap(391, 404)
            tap(250, 312)
            check(readTactic() == original) { "Rejecting the overwrite changed the saved tactic" }
            tap(391, 404)
            tap(380, 312)
            tap(320, 270)
            val edited = readTactic()
            check(edited.matrix.position(2, TacticalPhase.ATTACK) == TacticalPosition(14, 1)) { "Live attack marker was not moved" }
            check(edited.matrix.position(2, TacticalPhase.DEFENCE) == TacticalPosition(1, 7)) { "Attack edit also changed defence" }
            check(edited.matrix.zone(2) == TacticalZone(1, 0, 14, 9)) { "Dragging the zone handle did not resize the selected zone" }

            tap(498, 103)
            tap(536, 404)
            val modal = pixel(140, 90)
            tap(578, 452)
            check(pixel(140, 90) == modal) { "The archive let a touch through to the return button" }
            tap(210, 156)
            tap(446, 348)
            tap(578, 452)
            tap(444, 156)
            tap(578, 452)

            tap(213, 340)
            tap(140, 145)
            tap(499, 276)
            tap(320, 274)
            tap(579, 452)
            tap(534, 340)
            tap(194, 288)
            tap(118, 315)
            tap(579, 452)

            saveCareer(0)
            val saved = (careers.load(0) as CareerArchiveLoad.Loaded).hub
            val starting = opening.setup().enterName("PROVA").selectClub(1).continueCareer(1u) as CareerTurn.Hub
            val adjusted = starting.training.adjust(TrainingArea.DEFENCE, -1).adjust(TrainingArea.MIDFIELD, 1)
            check(saved.tactic == edited && saved.training == adjusted) { "Returning to the Hub lost tactic or training changes" }
            check(saved.manager.name == "PROVA" && saved.manager.clubId == 1 && saved.fixture.matchday == 1)
            check(saved.saleListing?.playerId == starting.squads.roster(1).single { it.position == 1 }.id) {
                "Vendere did not list the selected player"
            }
            check(checkNotNull(saved.finance).credit == checkNotNull(starting.finance).credit + 100_000_000) {
                "Decisioni did not apply the confirmed loan"
            }

            val listing = saved.purchaseListings.firstOrNull()
                ?: error("The opening market was unexpectedly empty")
            val expectedPurchase = opening.career.purchase(saved, listing, listing.askingPrice) as CareerTransfer.Accepted
            tap(85, 340)
            tap(140, 145)
            tap(480, 344)
            tap(320, 274)
            tap(579, 452)
            saveCareer(0)
            val bought = (careers.load(0) as CareerArchiveLoad.Loaded).hub
            check(bought.squads.roster(1) == expectedPurchase.hub.squads.roster(1) &&
                bought.finance == expectedPurchase.hub.finance) { "Comprare did not buy the selected player at the displayed price" }

            listOf(338 to 158, 548 to 158, 184 to 190, 410 to 340)
                .forEach { (x, y) -> tap(x, y); tap(579, 452) }
            tap(391, 450)
            tap(270, 351)
            tap(446, 381)
            tap(560, 451)
            tap(580, 455)
            check(containsInk(108, 79, 186, 13, Color.BLACK, Color.WHITE) &&
                containsInk(108, 101, 146, 13, Color.BLACK, Color.WHITE) &&
                containsInk(484, 101, 130, 13, Color.BLACK, Color.WHITE)) {
                "The match report omitted public, paid, or advertising figures"
            }
            tap(580, 455)
            dismissArrival()
            saveCareer(1)
            val progressed = (careers.load(1) as CareerArchiveLoad.Loaded).hub
            check(progressed.fixture.matchday == 2) { "Continuing from the report did not advance to matchday two" }
            tap(65, 191)
            check(pixel(77, 128) == Color.BLACK) { "Classifica did not open after a published matchday" }
            tap(579, 452)
            completed = true
        } finally {
            if (!completed) removeTestArchives()
        }
    }

    fun reload() {
        val progressed = (careers.load(1) as? CareerArchiveLoad.Loaded)?.hub
        check(progressed?.manager?.name == "PROVA" && progressed.fixture.matchday == 2 &&
            (2..9).all { careers.load(it) == CareerArchiveLoad.Empty }) {
            "Run the gameplay check before the cold reload check"
        }
        try {
            launch()
            tap(320, 290)
            check(pixel(12, 64) == Color.rgb(207, 207, 207)) { "Restart did not open a blank manager setup" }
            tap(380, 452)
            tap(245, 194)
            check(containsInk(199, 273, 151, 13, Color.WHITE)) {
                "Selecting a populated slot did not display its registration timestamp"
            }
            tap(406, 204)
            tap(404, 274)
            tap(320, 274)
            dismissArrival()
            saveCareer(2)
            val reloaded = (careers.load(2) as CareerArchiveLoad.Loaded).hub
            check(reloaded.fixture == progressed.fixture && reloaded.manager == progressed.manager &&
                reloaded.tactic == progressed.tactic && reloaded.training == progressed.training) {
                "Explicit archive load did not restore the saved career"
            }
            tap(99, 448)
            tap(402, 275)
            tap(320, 290)
            tap(145, 427)
            enterName("LAZIO TEST")
            tap(575, 80)
            tap(145, 427)
            enterName("BARI TEST")
            tap(575, 310)
            tap(581, 451)
            saveCareer(3)
            val before = careers.entries()[3] as CareerArchiveEntry.Saved
            check(before.manager.clubId == 3) { "The away manager did not open the shared fixture" }
            tap(566, 449)
            dismissArrival()
            saveCareer(4)
            val after = careers.entries()[4] as CareerArchiveEntry.Saved
            check(after.manager.clubId == 15 && before.matchday == after.matchday) {
                "Avversario did not hand the same fixture to the home manager"
            }
            val home = (careers.load(4) as CareerArchiveLoad.Loaded).hub
            val originalPrice = checkNotNull(home.finance).venue.ticketPrice
            tap(535, 340)
            tap(245, 206)
            tap(579, 452)
            tap(560, 451)
            tap(580, 455)
            tap(580, 455)
            dismissArrival()
            saveCareer(5)
            val next = (careers.load(5) as CareerArchiveLoad.Loaded).hub
            check(next.fixture.matchday == 2) { "The shared match was not published" }
            val priced = if (next.manager.clubId == 15) next else checkNotNull(nextHub(step(next)))
            check(priced.manager.clubId == 15 && priced.finance?.venue?.ticketPrice == originalPrice + 5_000) {
                "Decisioni did not apply the new home ticket price at kickoff"
            }
        } finally {
            removeTestArchives()
        }
    }

    fun finale() {
        check((8..9).all { careers.load(it) == CareerArchiveLoad.Empty }) { "Run the finale check with free slots 8 and 9" }
        val setup = (0..17).fold(opening.setup()) { registration, club ->
            registration.enterName("FINALE ${club + 1}").selectClub(club)
        }
        var playoff = setup.continueCareer(9u) as CareerTurn.Hub
        while (!playoff.isPlayoff) {
            playoff = checkNotNull(nextHub(step(playoff))) { "The fixture seed did not reach a managed playoff" }
        }
        val kickoff = if (playoff.canPassToOpponent) checkNotNull(nextHub(step(playoff))) else playoff
        val outcome = step(kickoff) as ManagerFlow.PlayoffNotice
        try {
            careers.save(8, playoff)
            launch()
            tap(320, 290)
            tap(380, 452)
            tap(305, 224)
            tap(406, 204)
            tap(404, 274)
            tap(320, 274)
            dismissArrival()
            if (playoff.canPassToOpponent) startKickoff()
            startKickoff()
            tap(580, 455)
            tap(320, if (outcome.penalties != null) 290 else 274)
            tap(580, 455)
            tap(87, 446)
            check(pixel(77, 128) == Color.BLACK) { "The playoff did not open the final standings" }
            tap(579, 452)
            tap(312, 446)
            dismissArrival()
            saveCareer(9)
            val restarted = (careers.load(9) as CareerArchiveLoad.Loaded).hub
            check(restarted.fixture.matchday == 1 && restarted.participants == kickoff.participants) {
                "Next season did not retain the managers on the opening matchday"
            }
        } finally {
            (8..9).forEach { Files.deleteIfExists(root.resolve("careers").resolve("career-$it.pcc")) }
        }
    }

    private fun step(hub: CareerTurn.Hub): ManagerFlow.Arrival? {
        val career = opening.career
        val play = career.play(hub)
        return when (val result = if (play is CareerPlay.ConfirmDefections) career.confirmDefections(play) else play) {
            is CareerPlay.Report -> flow.continueAfter(result)
            is CareerPlay.Handoff -> flow.continueAfter(result)
            is CareerPlay.PlayoffResult -> flow.showPlayoffResult(result)
            else -> null
        }
    }

    private tailrec fun nextHub(arrival: ManagerFlow.Arrival?): CareerTurn.Hub? = when (arrival) {
        is ManagerFlow.Hub -> arrival.turn
        is ManagerFlow.DefectionsNotice -> arrival.turn
        is ManagerFlow.TelevisionNotice -> nextHub(arrival.acknowledge())
        else -> null
    }

    private fun startKickoff() {
        tap(566, 449)
        tap(403, 296)
        dismissArrival()
    }

    private fun dismissArrival() {
        if (pixel(350, 161) == Color.rgb(0, 73, 117)) tap(425, 333)
        tap(320, 274)
    }

    private fun removeTestArchives() {
        Files.deleteIfExists(root.resolve("tactics").resolve("tactic-0.pct"))
        (0..5).forEach { Files.deleteIfExists(root.resolve("careers").resolve("career-$it.pcc")) }
    }

    private fun launch() {
        activity = test.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        view = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        await { view.hasWindowFocus() && view.width > 0 && view.height > 0 && barsHidden() }
        test.waitForIdleSync()
    }

    private fun enterName(name: String) {
        val automation = test.uiAutomation
        var field: AccessibilityNodeInfo? = null
        await {
            field = automation.rootInActiveWindow?.let { find(it) { node -> node.className == "android.widget.EditText" } }
            field != null
        }
        val arguments = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, name) }
        check(checkNotNull(field).performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments))
        var ok: AccessibilityNodeInfo? = null
        await {
            ok = automation.rootInActiveWindow?.let {
                find(it) { node -> node.isClickable && "Ok".equals(node.text?.toString(), ignoreCase = true) }
            }
            ok != null
        }
        check(checkNotNull(ok).performAction(AccessibilityNodeInfo.ACTION_CLICK))
        await { view.hasWindowFocus() && barsHidden() }
        test.waitForIdleSync()
    }

    private fun find(node: AccessibilityNodeInfo, match: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (match(node)) return node
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            find(child, match)?.let { return it }
        }
        return null
    }

    private fun readTactic() = (tactics.load(0) as TacticArchiveEntry.Saved).tactic.tactic

    private fun saveCareer(slot: Int) {
        tap(233, 448)
        tap(215 + slot % 5 * 30, 194 + slot / 5 * 30)
        tap(406, 204)
        tap(402, 275)
        tap(406, 226)
    }

    private fun containsInk(x: Int, y: Int, width: Int, height: Int, vararg colors: Int): Boolean {
        val (left, top) = screen(x, y)
        val (right, bottom) = screen(x + width, y + height)
        val location = IntArray(2).also(view::getLocationOnScreen)
        return render(
            left.roundToInt() - location[0], top.roundToInt() - location[1],
            (right - left).roundToInt(), (bottom - top).roundToInt()
        ) { image ->
            val pixels = IntArray(image.width * image.height)
            image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
            colors.all { it in pixels }
        }
    }

    private fun assertViewport() {
        val (x0, y0) = screen(0, 0)
        val (x1, y1) = screen(640, 480)
        check(abs((x1 - x0) / (y1 - y0) - 4f / 3f) < 0.001f)
        check(barsHidden()) { "System bars are visible over the Manager viewport" }
        if (x0 >= 4) check(pixelOnView(2, view.height / 2) == Color.BLACK) { "Viewport letterbox was not black" }
    }

    private fun barsHidden(): Boolean {
        if (Build.VERSION.SDK_INT < 30) return true
        val insets = view.rootWindowInsets ?: return false
        return !insets.isVisible(WindowInsets.Type.statusBars()) && !insets.isVisible(WindowInsets.Type.navigationBars()) &&
            !insets.isVisible(WindowInsets.Type.ime())
    }

    private fun pixel(x: Int, y: Int): Int {
        val (sx, sy) = screen(x, y)
        val location = IntArray(2).also(view::getLocationOnScreen)
        return pixelOnView(sx.roundToInt() - location[0], sy.roundToInt() - location[1])
    }

    private fun pixelOnView(x: Int, y: Int) = render(x, y, 1, 1) { it.getPixel(0, 0) }

    private fun <T : Any> render(x: Int, y: Int, width: Int, height: Int, inspect: (Bitmap) -> T): T {
        var result: T? = null
        test.runOnMainSync {
            val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(image)
                canvas.translate(-x.toFloat(), -y.toFloat())
                view.draw(canvas)
                result = inspect(image)
            } finally {
                image.recycle()
            }
        }
        return checkNotNull(result)
    }

    private fun tap(x: Int, y: Int) = gesture(x, y, x, y)

    private fun gesture(x: Int, y: Int, endX: Int, endY: Int) {
        val down = SystemClock.uptimeMillis()
        val start = screen(x, y)
        val end = screen(endX, endY)
        send(down, start, MotionEvent.ACTION_DOWN)
        if (start != end) send(down, end, MotionEvent.ACTION_MOVE)
        send(down, end, MotionEvent.ACTION_UP)
        test.waitForIdleSync()
    }

    private fun send(down: Long, point: Pair<Float, Float>, action: Int) {
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, point.first, point.second, 0)
        try {
            test.sendPointerSync(event)
        } finally {
            event.recycle()
        }
    }

    private fun screen(x: Int, y: Int): Pair<Float, Float> {
        val cutout = view.rootWindowInsets?.displayCutout
        val left = cutout?.safeInsetLeft ?: 0
        val right = cutout?.safeInsetRight ?: 0
        val top = cutout?.safeInsetTop ?: 0
        val bottom = cutout?.safeInsetBottom ?: 0
        val width = view.width - left - right
        val height = view.height - top - bottom
        val scale = minOf(width / 640f, height / 480f)
        val location = IntArray(2).also(view::getLocationOnScreen)
        return (location[0] + left + (width - 640 * scale) / 2 + x * scale) to
            (location[1] + top + (height - 480 * scale) / 2 + y * scale)
    }

    private fun await(ready: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (!ready()) {
            check(SystemClock.uptimeMillis() < deadline) { "Timed out waiting for UI to become ready" }
            SystemClock.sleep(100)
        }
    }
}
