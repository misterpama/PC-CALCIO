package it.pccalcio.manager.ui

import android.app.Instrumentation
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import it.pccalcio.domain.CareerArchive
import it.pccalcio.domain.CareerArchiveEntry
import it.pccalcio.domain.CareerArchiveLoad
import it.pccalcio.domain.CareerOpeningLoader
import it.pccalcio.domain.CareerNews
import it.pccalcio.domain.CareerPlay
import it.pccalcio.domain.CareerSwap
import it.pccalcio.domain.CareerTurn
import it.pccalcio.domain.FormationIssue
import it.pccalcio.domain.InjuryContext
import it.pccalcio.domain.ManagerFlow
import it.pccalcio.domain.MatchGate
import it.pccalcio.domain.MatchGateRules
import it.pccalcio.domain.NewsCategory
import it.pccalcio.domain.MarketNewsAction
import it.pccalcio.domain.AbsenceCause
import it.pccalcio.domain.PriceControl
import it.pccalcio.domain.Adjustment
import it.pccalcio.domain.CareerTransfer
import it.pccalcio.domain.MatchOutcome
import it.pccalcio.domain.Score
import it.pccalcio.domain.Side
import it.pccalcio.domain.TacticArchive
import it.pccalcio.domain.TacticArchiveEntry
import it.pccalcio.domain.TacticalPhase
import it.pccalcio.domain.TacticalPosition
import it.pccalcio.domain.TacticalZone
import it.pccalcio.domain.TrainingArea
import it.pccalcio.domain.VenuePrices
import it.pccalcio.manager.MainActivity
import it.pccalcio.manager.R
import org.json.JSONObject
import java.nio.file.Files
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

class ManagerTouchCheck(private val test: Instrumentation, private val captureScreens: Boolean) {
    private val context = test.targetContext
    private val root = context.filesDir.toPath()
    private val openingData = context.assets.open("seasons/1994-95.json").bufferedReader().use { it.readText() }
    private val opening = CareerOpeningLoader.load(openingData)
    private val careers = CareerArchive(root.resolve("careers"), opening.career)
    private val flow = ManagerFlow(opening, root.resolve("careers"))
    private val tactics = TacticArchive(root.resolve("tactics"))
    private val fonts by lazy { ManagerType(context.assets) }
    private val visualAssets by lazy { ManagerVisualAssets(context.assets) }
    private lateinit var activity: MainActivity
    private lateinit var view: View

    fun run() {
        check(careers.entries().all { it == CareerArchiveEntry.Empty } &&
            tactics.entries().all { it == TacticArchiveEntry.Empty }) { "Run gameplay checks with empty test archives" }
        var completed = false
        try {
            launch()
            capture("launcher") { frame ->
                // Insets report hidden before Android finishes animating its gesture pill out.
                (465..477).all { y ->
                    val (sx, sy) = screen(320, y)
                    frame.getPixel(sx.roundToInt(), sy.roundToInt()) == Color.BLACK
                }
            }
            check(pixel(290, 160) == 0xFF008A48.toInt() && pixel(320, 160) == WHITE &&
                pixel(350, 160) == 0xFFCE2529.toInt() && pixel(320, 450) == SHADOW) {
                "Launcher did not put the tricolor below the title and leave the footer clear"
            }
            assertRenderedText("Campionato Manager 1994/95", Box(199, 275, 242, 34), 12, Face.LABEL, BLACK,
                Align.CENTER, crop = Box(206, 283, 228, 18), background = PAPER)
            assertFootball(15, 432, 34)
            assertFootball(592, 432, 34)
            tap(320, 290)
            capture("setup-empty")
            assertFootball(490, 390, 34)
            check(redInitials(Box(376, 442, 23, 15), Box(480, 442, 25, 15), Box(568, 442, 22, 15))) {
                "Setup footer initials are missing"
            }
            assertCrests((0..17).map { id ->
                Crest(id, 358 + id % 4 * 64, 49 + id / 4 * 77, 48, if (id == 3) 65 else 64)
            })
            val setup = pixel(35, 64)
            gesture(380, 453, 494, 453)
            check(pixel(35, 64) == setup) { "Releasing a touch over Ritorna fired an unrelated control" }
            tap(145, 427)
            enterName("PROVA")
            capture("setup-name")
            tap(445, 77)
            capture("setup-club")
            tap(581, 451)
            assertViewport()
            capture("hub-opening")
            for ((x, y) in listOf(107 to 5, 271 to 79, 21 to 261, 344 to 261)) assertFootball(x, y, 15)
            check(redInitials(Box(66, 441, 14, 15), Box(208, 441, 15, 15), Box(382, 441, 17, 15),
                Box(552, 441, 18, 15))) { "Hub footer initials are missing" }

            tap(444, 156)
            capture("tactics-default")
            check(pixel(315, 63) == Color.BLACK) { "Tattiche did not open from the live Hub" }
            for (x in listOf(36, 131, 221)) assertFootball(x, 415, 19)
            assertFootball(274, 374, 15)
            assertFootball(20, 369, 14)
            check(containsInk(9, 355, 17, 24, 0xFF3071AD.toInt(), 0xFF34495A.toInt()) &&
                containsInk(33, 361, 8, 14, 0xFFF96322.toInt(), 0xFFFFF3DD.toInt())) {
                "The dribbling scene is missing its boot or striped training cone"
            }
            check(redInitials(Box(508, 356, 17, 19), Box(573, 356, 18, 19), Box(363, 396, 14, 19), Box(523, 396, 16, 19),
                Box(565, 443, 15, 18))) { "Tactics button initials are missing" }
            tap(597, 365)
            tap(341, 103)
            capture("tactics-preset")
            tap(113, 184)
            capture("tactics-defence")
            tap(453, 364)
            capture("tactics-attack")
            tap(592, 180)
            tap(531, 363)
            tap(391, 404)
            capture("tactics-saved")
            tap(320, 270)
            val original = readTactic()
            check(original.matrix.position(2, TacticalPhase.ATTACK) == TacticalPosition(4, 7)) { "Annulla did not restore the attack marker" }
            tap(612, 180)
            gesture(317, 166, 352, 160)
            tap(598, 364)
            tap(70, 434)
            tap(167, 406)
            tap(391, 404)
            capture("tactics-overwrite")
            assertRenderedText("esiste gi\u00e0.", Box(238, 214, 181, 16), 11, Face.POSITION, background = PAPER)
            assertRenderedText("Seleziona:", Box(238, 242, 181, 16), 11, Face.POSITION, background = PAPER)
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
            capture("tactics-archive")
            check(containsInk(155, 95, 45, 18, BLACK, SKY) && pixel(178, 133) == BLUE &&
                pixel(367, 133) == BLUE && pixel(476, 210) == PAPER) {
                "The tactics archive did not render the original title, headings and scroll-track palette"
            }
            val modal = pixel(140, 90)
            tap(578, 452)
            check(pixel(140, 90) == modal) { "The archive let a touch through to the return button" }
            tap(210, 156)
            check(redInitials(Box(424, 343, 16, 15), Box(422, 367, 16, 15))) {
                "The tactics archive actions lost their red initials"
            }
            tap(446, 348)
            tap(578, 452)
            tap(444, 156)
            tap(578, 452)

            checkSaleListing()
            tap(534, 340)
            capture("finance-away")
            assertCrests(listOf(Crest(1, 54, 90, 52, 68)))
            tap(226, 233)
            tap(226, 299)
            tap(253, 316)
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
            check(saved.financeDecisions.venue == null) { "Decisioni accepted a price change for the visiting club" }

            val listing = saved.purchaseListings.firstOrNull()
                ?: error("The opening market was unexpectedly empty")
            val expectedPurchase = opening.career.purchase(saved, listing, listing.askingPrice) as CareerTransfer.Accepted
            tap(85, 340)
            capture("purchase-empty")
            if (saved.purchaseListings.size < 20) {
                val emptyBlue = 0xFF304186.toInt()
                check(pixel(42, 419) == emptyBlue && pixel(42, 430) == emptyBlue &&
                    containsInk(40, 415, 6, 5, BLACK, emptyBlue) &&
                    containsInk(135, 419, 12, 8, BLACK, emptyBlue)) {
                    "Empty purchase listings did not keep the original grid palette"
                }
            }
            tap(140, 121)
            capture("purchase-selected")
            check(redInitials(Box(478, 300, 19, 15))) { "Compra is missing its red initial" }
            tap(502, 307)
            tap(320, 274)
            capture("purchase-accepted")
            tap(579, 452)
            saveCareer(0)
            val bought = (careers.load(0) as CareerArchiveLoad.Loaded).hub
            check(bought.squads.roster(1) == expectedPurchase.hub.squads.roster(1) &&
                bought.finance == expectedPurchase.hub.finance) { "Comprare did not buy the selected player at the displayed price" }

            tap(338, 158)
            check(pixel(501, 411) == Color.BLACK) { "Formazione populated details before selection" }
            capture("formation")
            val formationPitch = Box(321, 127, 302, 182)
            val defenceInk = 0xFFFFA620.toInt()
            tap(75, 254) // A: starter 11.
            check(pixel(501, 411) == Color.rgb(255, 227, 32)) { "Selecting a starter did not populate the rating bars" }
            val forwardCell = bought.tactic.matrix.position(11, TacticalPhase.DEFENCE)
            check(containsInk(322 + 20 * forwardCell.x, 128 + 20 * forwardCell.y, 20, 20, defenceInk)) {
                "Selecting a starter did not show his tactical position on the formation pitch"
            }
            capture("formation-starter-position")
            tap(75, 320) // B: reserve 14.
            check(!containsInk(formationPitch.x, formationPitch.y, formationPitch.w, formationPitch.h, defenceInk)) {
                "A player moved to the reserves still has a pitch marker"
            }
            capture("formation-selected")
            tap(75, 110) // C: starts a new pair, without swapping with A or B.
            check(pixel(151, 104) == SKY &&
                containsInk(342, 268, 20, 20, defenceInk) && containsInk(602, 148, 20, 20, YELLOW)) {
                "The first touch after a swap did not select the next player and show his current tactics"
            }
            capture("formation-new-pair")
            tap(75, 288) // D: reserve 12, completes the second pair.
            tap(579, 452)
            saveCareer(0)
            val afterPairs = (careers.load(0) as CareerArchiveLoad.Loaded).hub
            val rosterBefore = bought.squads.roster(1).associate { it.position to it.id }
            val rosterAfter = afterPairs.squads.roster(1).associate { it.position to it.id }
            check(rosterAfter == rosterBefore + mapOf(11 to rosterBefore.getValue(14), 14 to rosterBefore.getValue(11),
                2 to rosterBefore.getValue(12), 12 to rosterBefore.getValue(2))) {
                "Formazione did not save exactly two independent swaps"
            }
            tap(338, 158)
            tap(75, 254)
            tap(75, 320)
            tap(75, 110)
            tap(75, 288)
            tap(579, 452)
            tap(548, 158)
            capture("opponents")
            if (captureScreens) {
                tap(75, 318)
                capture("opponents-selected")
            }
            tap(579, 452)
            tap(184, 190)
            check(!publishedScores()) { "Risultati displayed scores before the first matchday" }
            capture("results-unpublished")
            tap(579, 436)
            tap(410, 340)
            capture("cash-opening")
            tap(579, 452)
            tap(391, 450)
            tap(270, 377)
            tap(446, 381)
            tap(560, 451)
            capture("lineups")
            tap(580, 455)
            check(pixel(3, 13) == Color.BLACK) { "Tapping the last player row advanced past the lineups" }
            continueFromLineups()
            check(containsInk(108, 79, 186, 13, Color.BLACK, Color.WHITE) &&
                containsInk(108, 101, 146, 13, Color.BLACK, Color.WHITE) &&
                containsInk(484, 101, 130, 13, Color.BLACK, Color.WHITE)) {
                "The match report omitted public, paid, or advertising figures"
            }
            capture("match-report")
            assertCrests(listOf(Crest(saved.fixture.homeId, 2, 141, 48, 65), Crest(1, 588, 141, 48, 65)))
            tap(580, 455)
            dismissArrival()
            saveCareer(1)
            val progressed = (careers.load(1) as CareerArchiveLoad.Loaded).hub
            check(progressed.fixture.matchday == 2) { "Continuing from the report did not advance to matchday two" }
            tap(65, 191)
            check(pixel(74, 144) == Color.BLACK) { "Classifica did not open after a published matchday" }
            capture("standings")
            tap(579, 442)
            capture("hub-published")
            tap(184, 190)
            check(!publishedScores()) { "The new matchday already displays a published score" }
            tap(520, 170)
            check(!publishedScores()) { "The retired results control still accepts touches" }
            tap(418, 170)
            check(publishedScores()) { "The left arrow did not display the published matchday" }
            capture("results-published")
            tap(482, 170)
            check(!publishedScores()) { "The right arrow did not restore the unpublished matchday" }
            tap(579, 436)
            if (captureScreens) {
                tap(410, 340)
                capture("cash-published")
                tap(579, 452)
                tap(391, 450)
                check(redInitials(Box(424, 371, 16, 17))) { "Notizie's Ritorna initial is missing" }
                check(newsLamp(152)) { "Notizie did not select Mercato on entry" }
                tap(270, 377)
                check(newsLamp(228) && !newsLamp(152)) { "The Squalifiche filter did not take over the active lamp" }
                tap(340, 377)
                check(newsLamp(304) && !newsLamp(228)) { "The Infortuni filter did not take over the active lamp" }
            }
            completed = true
        } finally {
            if (!completed) removeTestArchives()
        }
    }

    private fun checkSaleListing() {
        saveCareer(0)
        val before = (careers.load(0) as CareerArchiveLoad.Loaded).hub
        val players = before.squads.roster(1).associateBy { it.position }
        val first = players.getValue(1)
        val second = players.getValue(2)
        tap(213, 340)
        capture("sale-empty")
        val emptySale = screenshot("disabled Vendere controls")
        try {
            tap(444, 264)
            tap(596, 264)
            tap(455, 394)
            tap(566, 394)
            val after = screenshot("disabled Vendere touches")
            try {
                check(after.sameAs(emptySale)) { "A disabled asking-price or bid control changed Vendere" }
            } finally {
                after.recycle()
            }
        } finally {
            emptySale.recycle()
        }
        tap(140, 121)
        capture("sale-selected")
        tap(499, 277)
        tap(140, 121)
        tap(579, 452)
        saveCareer(0)
        check((careers.load(0) as CareerArchiveLoad.Loaded).hub.saleListing == null) {
            "Tapping the same row twice did not clear the draft and return without an acknowledgement"
        }

        tap(213, 340)
        tap(140, 121)
        tap(579, 452)
        capture("sale-listed")
        val acknowledgement = pixel(210, 214)
        tap(140, 137)
        check(pixel(210, 214) == acknowledgement) { "The acknowledgement let another roster touch through" }
        tap(320, 277)
        saveCareer(0)
        val listed = (careers.load(0) as CareerArchiveLoad.Loaded).hub
        check(listed.saleListing?.playerId == first.id && listed.saleListing?.askingPrice == first.transferValue &&
            listed.squads.roster(1) == before.squads.roster(1) && listed.finance == before.finance) {
            "Listing a player must not transfer the player or change the balance"
        }

        tap(213, 340)
        tap(140, 137)
        tap(596, 264)
        tap(579, 452)
        tap(320, 287)
        saveCareer(0)
        val replacement = (careers.load(0) as CareerArchiveLoad.Loaded).hub.saleListing
        check(replacement?.playerId == second.id && replacement.askingPrice == checkNotNull(second.transferValue) + 54_000_000) {
            "Vendere did not replace the listing or retain its edited asking price"
        }

        tap(213, 340)
        tap(140, 137)
        tap(579, 452)
        tap(320, 277)
        saveCareer(0)
        check((careers.load(0) as CareerArchiveLoad.Loaded).hub.saleListing == null) {
            "Reopening Vendere and tapping the listed player did not remove the listing"
        }

        tap(213, 340)
        tap(140, 121)
        tap(579, 452)
        tap(320, 277)
    }

    fun saleBid() {
        val fixtureSlot = 6
        val resultSlot = 7
        check(listOf(fixtureSlot, resultSlot).all { careers.load(it) == CareerArchiveLoad.Empty })
        val career = opening.career
        val firstTurn = opening.setup().enterName("REF").selectClub(1).continueCareer(2u) as CareerTurn.Hub
        val peruzzi = firstTurn.squads.roster(1).single { it.position == 1 }
        val listed = career.toggleSaleListing(firstTurn, peruzzi.id)
        val offered = checkNotNull(nextHub(step(listed)))
        val listing = checkNotNull(offered.saleListing)
        val bid = checkNotNull(listing.bestOffer)
        check(listing.playerId == peruzzi.id && bid.buyer == 17 && bid.price == 2_488_000_000L)
        try {
            careers.save(fixtureSlot, listed)
            launchArchive(fixtureSlot)
            dismissArrival()
            startKickoff()
            continueFromLineups()
            tap(580, 455)
            dismissArrival(leaveMarketNotice = true)
            check(newsLamp(152)) { "A newly published offer did not open the Mercato tab" }
            val article = checkNotNull(offered.incomingOfferArticle())
            article.articleLines("Padova", "Juventus").forEachIndexed { line, copy ->
                assertRenderedText(copy, Box(161, 156 + line * 13, 291, 13), 10, Face.POSITION, DARK_GREEN,
                    background = WHITE, stippleColor = PAPER)
            }
            capture("sale-bid-news")
            tap(442, 379)
            val badge = Box(184, 376, 66, 14)
            capture("sale-bid-hub")
            assertRenderedText("OFFERTA", badge, 12, Face.LABEL, YELLOW, Align.CENTER, background = DEEP_BLUE)
            saveCareer(fixtureSlot)
            check((careers.load(fixtureSlot) as CareerArchiveLoad.Loaded).hub.saleListing == listing)
            for (accept in listOf(false, true)) {
                test.runOnMainSync { activity.finish() }
                launchArchive(fixtureSlot)
                dismissArrival()
                tap(213, 340)
                check(containsInk(415, 388, 17, 11, YELLOW) && containsInk(521, 388, 17, 11, RED)) {
                    "Enabled offer controls are missing their opposing colored arrows"
                }
                assertRenderedText("La squadra Padova ha offerto", Box(391, 323, 238, 14), 12, Face.POSITION,
                    WHITE, Align.CENTER, background = SHADOW)
                assertRenderedText("L. 2.488.000.000 per", Box(391, 337, 238, 14), 12, Face.POSITION,
                    WHITE, Align.CENTER, background = SHADOW)
                if (!accept) capture("sale-live-bid")
                tap(if (accept) 455 else 566, 394)
                capture(if (accept) "sale-bid-accepted" else "sale-bid-refused")
                val decision = if (accept) "Offerta accettata" else "Offerta rifiutata"
                assertRenderedText(decision, Box(391, 329, 238, 35), 19, Face.LABEL, WHITE, Align.CENTER,
                    background = SHADOW, shadow = BLACK)
                tap(455, 394)
                tap(566, 394)
                assertRenderedText(decision, Box(391, 329, 238, 35), 19, Face.LABEL, WHITE, Align.CENTER,
                    background = SHADOW, shadow = BLACK)
                tap(579, 452)
                check(!containsInk(badge.x, badge.y, badge.w, badge.h, YELLOW)) { "Resolved bid left the Hub offer badge" }
                saveCareer(resultSlot)
                val saved = (careers.load(resultSlot) as CareerArchiveLoad.Loaded).hub
                if (accept) {
                    check(saved.saleListing == null &&
                        saved.squads.roster(1).size == offered.squads.roster(1).size - 1 &&
                        saved.squads.roster(1).none { it.name == peruzzi.name } &&
                        saved.squads.roster(bid.buyer).size == offered.squads.roster(bid.buyer).size + 1 &&
                        saved.squads.roster(bid.buyer).any { it.name == peruzzi.name } &&
                        saved.finance?.cash == checkNotNull(offered.finance).cash + bid.price) {
                        "Accetta did not clear the listing, transfer Peruzzi and credit the bid"
                    }
                } else {
                    check(saved.saleListing == listing.copy(bestOffer = null) && saved.finance == offered.finance &&
                        listOf(1, bid.buyer).all { saved.squads.roster(it) == offered.squads.roster(it) }) {
                        "Rifiuta did not clear only the bid"
                    }
                }
            }
        } finally {
            listOf(fixtureSlot, resultSlot).forEach(::deleteCareerSlot)
        }
    }

    fun regularReport() {
        val slot = 6
        check(careers.load(slot) == CareerArchiveLoad.Empty)
        val openingTurn = opening.setup().enterName("REF").selectClub(1).continueCareer(176u) as CareerTurn.Hub
        check(openingTurn.fixture.homeId == 16 && openingTurn.fixture.awayId == 1 && openingTurn.fixture.matchday == 1)
        try {
            careers.save(slot, openingTurn)
            launchArchive(slot)
            dismissArrival()
            startKickoff()
            capture("brescia-juventus-lineups")
            continueFromLineups()
            assertReportEconomics("Mario Rigamonti", 23_270, MatchGate(23_270, 100, 581_750_000, 100, 30_000_000))
            for (x in listOf(272, 327)) {
                assertRenderedText("3", Box(x, 144, 41, 31), 20, Face.SCORE, WHITE, Align.CENTER,
                    crop = Box(x + 8, 149, 25, 23), background = BLACK, stippleColor = 0xFFEF0000.toInt(),
                    shadow = BLACK, inkChannel = Color::green)
            }
            capture("brescia-juventus-report")
            assertFootball(176, 222, 24)
            assertFootball(331, 222, 24)
            tap(580, 455)
            dismissArrival()
            saveCareer(slot)
            val resumed = (careers.load(slot) as CareerArchiveLoad.Loaded).hub
            check(resumed.fixture.matchday == 2)
            tap(391, 450)
            assertNewsArticles(resumed, NewsCategory.MARKET)
            capture("news-market")
            tap(270, 377)
            assertNewsArticles(resumed, NewsCategory.SUSPENSIONS)
            capture("news-suspensions")
            tap(340, 377)
            assertNewsArticles(resumed, NewsCategory.INJURIES)
            capture("news-injuries")
            assertFootball(336, 87, 29)
            test.runOnMainSync { activity.finish() }
            launchArchive(slot)
            dismissArrival()
            tap(391, 450)
            tap(340, 377)
            assertNewsArticles(resumed, NewsCategory.INJURIES)
            tap(446, 381)
            tap(338, 158)
            val roster = resumed.squads.roster(1)
            val suspended = roster.single { it.position in 2..11 && it.absence?.cause == AbsenceCause.RED_CARD }
            val replacement = roster.first { it.position in 12..16 && it.absence == null && !it.goalkeeper && !it.foreign }
            val starterY = 94 + (suspended.position - 1) * 16
            val reserveY = 288 + (replacement.position - 12) * 16
            tap(75, starterY)
            tap(75, reserveY)
            capture("formation-suspended-starter-replaced")
            tap(75, reserveY)
            tap(75, starterY)
            assertRenderedText("Il giocatore selezionato non e disponibile.",
                Box(190, 220, 260, 24), 12, Face.COPY, RED, Align.CENTER, background = PAPER, inkChannel = Color::green)
            capture("formation-suspended-player-blocked")
            tap(320, 274)
            tap(579, 452)
            saveCareer(slot)
            val updated = (careers.load(slot) as CareerArchiveLoad.Loaded).hub
            val changed = updated.squads.roster(1)
            check(changed.single { it.position == suspended.position }.id == replacement.id &&
                changed.single { it.position == replacement.position } == suspended.copy(position = replacement.position)) {
                "Formazione did not retain the replacement and the suspended player's absence"
            }
            val injured = changed.first { it.position in 2..11 && it.absence?.cause == AbsenceCause.INJURY }
            val fitReserve = changed.first { it.position in 12..16 && it.absence == null && !it.goalkeeper && !it.foreign }
            val injury = checkNotNull(injured.absence)
            val remaining = injury.remainingMatchdays(updated.progress.completedMatchdays)
            val injuryRow = 86 + (injured.position - 1) * 16
            val benchRow = 280 + (fitReserve.position - 12) * 16
            tap(338, 158)
            assertInjuryBadge(injuryRow, remaining)
            capture("formation-injury-countdown")
            tap(75, injuryRow + 8)
            tap(75, benchRow + 8)
            assertInjuryBadge(benchRow, remaining)
            capture("formation-injured-starter-replaced")
            tap(579, 452)
            saveCareer(slot)
            val finalRoster = (careers.load(slot) as CareerArchiveLoad.Loaded).hub.squads.roster(1)
            check(finalRoster.single { it.position == injured.position }.id == fitReserve.id &&
                finalRoster.single { it.position == fitReserve.position } == injured.copy(position = fitReserve.position))
        } finally {
            deleteCareerSlot(slot)
        }
    }

    private fun assertNewsArticles(turn: CareerTurn.Hub, category: NewsCategory) {
        val teams = JSONObject(openingData).getJSONArray("teams")
        fun club(id: Int?): String? = id?.let { teams.getJSONObject(it).getString("name") }
        val news = turn.news(category).filter { it.isVisible(turn.progress.completedMatchdays) }
        check(news.isNotEmpty()) { "The pinned report fixture produced no $category news" }
        val visible = if (category == NewsCategory.INJURIES) news.take(5) else news.take(1)
        if (category == NewsCategory.INJURIES) {
            check(visible.map { it.injuryContext }.toSet() == InjuryContext.entries.toSet()) {
                "The pinned report fixture did not publish both injury contexts: $visible"
            }
        }
        visible.forEachIndexed { row, article ->
            article.articleLines(checkNotNull(club(article.clubId)), club(article.relatedClubId)).forEachIndexed { line, copy ->
                assertRenderedText(copy, Box(161, 156 + row * 39 + line * 13, 291, 13), 10, Face.POSITION, SHADOW,
                    background = WHITE, stippleColor = PAPER.takeIf { row % 2 == 0 })
            }
        }
    }

    fun newsCopy() {
        val listing = CareerNews(NewsCategory.MARKET, 1, 4, "Dino BAGGIO", amount = 14_117_000_000,
            marketAction = MarketNewsAction.LISTED)
        check(listing.articleLines("Parma", null) == listOf(
            "Nella giornata 1, la squadra Parma", "ha messo in vendita Dino BAGGIO", "per 14.117 milioni"))
        val suspension = CareerNews(NewsCategory.SUSPENSIONS, 1, 1, "Ferrara", absence = AbsenceCause.RED_CARD,
            duration = 1)
        check(suspension.articleLines("Juventus", null) == listOf(
            "Nella giornata 1, Ferrara della squadra Juventus", "\u00e8 stato squalificato per una partita", "per espulsione"))
        check(!suspension.isVisible(0) && suspension.isVisible(1) && !listing.copy(matchday = 2).isVisible(1))
        val injury = CareerNews(NewsCategory.INJURIES, 1, 3, "Chamot", absence = AbsenceCause.INJURY, duration = 2)
        for ((context, copy) in listOf(
            InjuryContext.MATCH to "si \u00e8 infortunato durante la partita",
            InjuryContext.TRAINING to "si \u00e8 infortunato durante l'allenamento",
            null to "si \u00e8 infortunato",
        )) {
            check(injury.copy(injuryContext = context).articleLines("Lazio", null) ==
                listOf("Nella giornata 1, Chamot della squadra Lazio", copy))
        }
    }

    fun regularFinale() {
        val slot = 8
        check(careers.load(slot) == CareerArchiveLoad.Empty)
        var turn = opening.setup().enterName("REF").selectClub(1).continueCareer(2512u) as CareerTurn.Hub
        while (turn.fixture.matchday < 34) turn = checkNotNull(nextHub(step(fitKeeper(turn))))
        val expected = (step(turn) as ManagerFlow.FinalMenu).champion.finalStandings().take(3).map { it.league.clubId }
        check(expected == listOf(1, 3, 0)) { "The pinned season did not finish with Juventus, Lazio and Milan" }
        try {
            careers.save(slot, turn)
            launchArchive(slot)
            dismissArrival()
            startKickoff()
            continueFromLineups()
            tap(580, 455)
            capture("regular-finale-juventus")
            assertCrests(expected.drop(1).mapIndexed { index, id -> Crest(id, 18 + index * 322, 348, 44, 57) })
            check(containsInk(151, 26, 27, 15, WHITE, BLACK) &&
                containsInk(475, 115, 61, 90, 0xFFF7DB18.toInt(), 0xFFDF9E00.toInt(), 0xFF2C6D00.toInt(), WHITE) &&
                pixel(581, 145) == 0xFFF70000.toInt()) { "Juventus ribbon or the independent shield did not render" }
            tap(87, 446)
            check(pixel(74, 144) == BLACK) { "The outright title did not open final standings" }
            capture("regular-final-standings")
            tap(579, 452)
            tap(312, 446)
            dismissArrival()
            capture("rollover")
            saveCareer(slot)
            val rollover = (careers.load(slot) as CareerArchiveLoad.Loaded).hub
            check(rollover.fixture.matchday == 1 && rollover.participants == turn.participants)
            startKickoff()
            check(pixel(3, 13) == BLACK) { "Gioca did not open the lineups after single-manager rollover" }
        } finally {
            deleteCareerSlot(slot)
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
            capture("archive-load")
            assertLoadArchivePalette()
            tap(335, 194)
            check(containsInk(199, 273, 151, 13, Color.WHITE)) {
                "Selecting a populated slot did not display its registration timestamp"
            }
            tap(406, 204)
            capture("archive-load-confirm")
            check(containsInk(215, 264, 14, 12, PAPER, WORKSPACE) &&
                containsInk(375, 264, 14, 12, PAPER, WHITE)) { "Archive confirmation button treatments are missing" }
            tap(404, 274)
            capture("archive-load-ack")
            check(containsInk(200, 232, 240, 11, BLACK, RED)) { "The load acknowledgement lost the red Ok cue" }
            tap(320, 274)
            dismissArrival()
            saveCareer(2)
            val reloaded = (careers.load(2) as CareerArchiveLoad.Loaded).hub
            check(reloaded.fixture == progressed.fixture && reloaded.manager == progressed.manager &&
                reloaded.tactic == progressed.tactic && reloaded.training == progressed.training) {
                "Explicit archive load did not restore the saved career"
            }
            tap(99, 448)
            capture("exit-confirm")
            tap(200, 305)
            tap(99, 448)
            tap(440, 305)
            tap(320, 290)
            tap(145, 427)
            enterName("LAZIO TEST")
            tap(575, 80)
            tap(145, 427)
            enterName("BARI TEST")
            tap(575, 310)
            capture("setup-two-managers")
            tap(581, 451)
            capture("handoff-away")
            saveCareer(3)
            val before = careers.entries()[3] as CareerArchiveEntry.Saved
            check(before.manager.clubId == 3) { "The away manager did not open the shared fixture" }
            tap(566, 449)
            dismissArrival()
            capture("handoff-home")
            saveCareer(4)
            val after = careers.entries()[4] as CareerArchiveEntry.Saved
            check(after.manager.clubId == 15 && before.matchday == after.matchday) {
                "Avversario did not hand the same fixture to the home manager"
            }
            val home = (careers.load(4) as CareerArchiveLoad.Loaded).hub
            val originalPrice = checkNotNull(home.finance).venue.ticketPrice
            tap(535, 340)
            capture("finance-home")
            tap(226, 233)
            capture("finance-edited")
            tap(579, 452)
            tap(560, 451)
            continueFromLineups()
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

    fun finale(tied: Boolean) {
        check((8..9).all { careers.load(it) == CareerArchiveLoad.Empty }) { "Run the finale check with free slots 8 and 9" }
        val playoff = preparedPlayoff(if (tied) 39u else 896u, listOf(1, 0, 3, 15))
        val kickoff = if (playoff.canPassToOpponent) checkNotNull(nextHub(step(playoff))) else playoff
        val outcome = step(kickoff) as ManagerFlow.PlayoffNotice
        val report = outcome.acknowledge().report
        check(report.outcome.hasDecidingGoal() == tied && kickoff.fixture.homeId == kickoff.manager.clubId)
        try {
            careers.save(8, playoff)
            launchArchive(8)
            dismissArrival()
            if (tied) {
                capture("playoff-hub")
                for (x in listOf(85, 213, 410, 534)) {
                    check(pixel(x, 340) == DEEP_BLUE) { "A playoff finance or market tile is visible" }
                    tap(x, 340)
                    check(pixel(30, 300) == Color.rgb(16, 105, 142)) { "A disabled playoff tile left the Hub" }
                }
            }
            if (playoff.canPassToOpponent) startKickoff()
            if (tied) startKickoff() else {
                tap(566, 449)
                check(preflightShowing()) { "The prepared outfield preflight did not open" }
                capture("playoff-preflight")
                val warning = Box(188, 199, 280, 16)
                assertRenderedText("Attenzione !! Ci sono delle defezioni nell'undici iniziale.", warning, 12,
                    Face.COPY, crop = Box(255, 199, 213, 16), background = PAPER)
                check(containsInk(188, 201, 66, 13, RED) && !containsInk(255, 201, 213, 13, RED)) {
                    "Only the opening words of the lineup warning should be red"
                }
                tap(208, 297)
                check(!preflightShowing()) { "Cancelling preflight did not return to the Hub" }
                tap(566, 449)
                tap(432, 297)
                val absent = kickoff.squads.roster(kickoff.manager.clubId).first { it.position in 2..11 && it.absence != null }
                val column = if (kickoff.fixture.homeId == kickoff.manager.clubId) 92 else 344
                check(pixel(3, 13) == Color.BLACK && !containsInk(column, 183 + (absent.position - 1) * 26, 203, 18, Color.WHITE)) {
                    "The unavailable outfield starter was shown after preflight confirmation"
                }
            }
            if (tied) {
                capture("playoff-lineups")
                listOf(kickoff.fixture.homeId to 74, kickoff.fixture.awayId to 390).forEach { (club, x) ->
                    assertRenderedText(managerClubVisual(club).coach, Box(x, 125, 176, 30), 17, Face.LABEL, PAPER, Align.CENTER,
                        background = 0xFF211603.toInt(), stippleColor = 0xFF4B3009.toInt())
                }
                assertRenderedText("Campo Neutral", Box(190, 153, 260, 27), 17, Face.LABEL, WHITE, Align.CENTER)
            }
            continueFromLineups()
            capture(if (tied) "playoff-direct-tiebreak" else "playoff-winner")
            tap(320, 274)
            check(pixel(3, 13) == Color.rgb(134, 170, 28)) { "Confirming the playoff notice did not show the report" }
            assertReportScore(report.outcome.score)
            val venue = checkNotNull(kickoff.finance).venue
            check(venue.advertisingPrice == 1_500_000) { "The playoff fixture did not retain the edited home price" }
            val rank = kickoff.progress.standings().first { it.clubId == kickoff.fixture.homeId }.rank - 1
            val gate = MatchGateRules.calculate(kickoff.fixture, rank, venue)
            assertReportEconomics("Campo neutro", venue.capacity, gate)
            if (!tied) return
            listOf(Triple(Side.HOME, kickoff.fixture.homeId, 175), Triple(Side.AWAY, kickoff.fixture.awayId, 330))
                .forEach { (side, club, x) ->
                    val scorer = report.outcome.goals.first { it.side == side }.playerId
                    val player = report.squads.roster(club).single { it.id == scorer }
                    assertRenderedText((view as ManagerGameView).playerName(player), Box(x, 250, 87, 11), 10,
                        Face.POSITION, background = PAPER)
                }
            listOf(240, 349).forEach { y ->
                check(containsInk(153, y - 4, 9, 8, BLACK)) { "The report scroll arrow at $y is missing" }
                tap(157, y)
            }
            capture("playoff-report")
            assertCrests(listOf(Crest(kickoff.fixture.homeId, 2, 141, 48, 65), Crest(kickoff.fixture.awayId, 588, 141, 48, 65)))
            tap(580, 455)
            capture("final-menu")
            val ribbon = managerClubVisual(outcome.championClub)
            check(containsInk(80, 26, 155, 48, BLACK or ribbon.ribbonBaseRgb) &&
                containsInk(80, 26, 155, 48, BLACK or ribbon.ribbonStripeRgb)) {
                "The independently drawn ribbon did not display both club colors"
            }
            val podium = outcome.acknowledge().continueToFinalMenu().champion.finalStandings().drop(1).take(2)
            assertCrests(podium.mapIndexed { index, row -> Crest(row.league.clubId, 18 + index * 322, 348, 44, 57) })
            tap(87, 446)
            check(pixel(74, 144) == Color.BLACK) { "The playoff did not open the final standings" }
            capture("final-standings")
            tap(579, 452)
            tap(312, 446)
            dismissArrival()
            capture("rollover-shared")
            saveCareer(9)
            val restarted = (careers.load(9) as CareerArchiveLoad.Loaded).hub
            check(restarted.fixture.matchday == 1 && restarted.participants == kickoff.participants) {
                "Next season did not retain the managers on the opening matchday"
            }
            check(restarted.manager.clubId == restarted.fixture.awayId && restarted.canPassToOpponent)
            startKickoff()
            capture("rollover-shared-home")
            saveCareer(9)
            val saved = careers.entries()[9] as CareerArchiveEntry.Saved
            val home = (careers.load(9) as CareerArchiveLoad.Loaded).hub
            check(home.fixture == restarted.fixture && saved.manager.clubId == restarted.fixture.homeId &&
                home.progress.playedScores == restarted.progress.playedScores) {
                "Avversario did not hand the unplayed opening fixture to the home manager after rollover"
            }
            startKickoff()
            check(pixel(3, 13) == BLACK) { "Gioca did not open the lineups after the rollover handoff" }
        } finally {
            (8..9).forEach { Files.deleteIfExists(root.resolve("careers").resolve("career-$it.pcc")) }
        }
    }

    fun awayPlayoff() {
        val slot = 6
        check(careers.load(slot) == CareerArchiveLoad.Empty) { "Run the away playoff check with free slot $slot" }
        val playoff = preparedPlayoff(418u, listOf(1, 0))
        val fixture = playoff.fixture
        check(fixture.homeId == 3 && fixture.awayId == 1 && playoff.manager.clubId == 1 && !playoff.canPassToOpponent)
        val notice = step(playoff) as ManagerFlow.PlayoffNotice
        val teams = JSONObject(openingData).getJSONArray("teams")
        val home = (0 until teams.length()).asSequence().map(teams::getJSONObject)
            .first { it.getInt("id") == fixture.homeId }
        val homeVenue = VenuePrices(home.getInt("stadiumCapacity"), home.getInt("ticketPrice"), home.getInt("seasonTicketPrice"))
        val visitingVenue = checkNotNull(playoff.finance).venue
        check(visitingVenue.advertisingPrice > homeVenue.advertisingPrice)
        val rank = playoff.progress.standings().first { it.clubId == fixture.homeId }.rank - 1
        val homeGate = MatchGateRules.calculate(fixture, rank, homeVenue)
        check(homeGate != MatchGateRules.calculate(fixture, rank, visitingVenue)) {
            "The away-only fixture cannot distinguish the host and visitor figures"
        }
        try {
            careers.save(slot, playoff)
            launchArchive(slot)
            dismissArrival()
            capture("away-playoff-hub")
            startKickoff()
            check(pixel(3, 13) == Color.BLACK) { "A single kickoff tap did not reach lineups for the away manager" }
            capture("away-playoff-lineups")
            continueFromLineups()
            tap(320, 274)
            capture("away-playoff-report")
            assertReportScore(notice.acknowledge().report.outcome.score)
            assertReportEconomics("Campo neutro", homeVenue.capacity, homeGate)
            assertCrests(listOf(Crest(fixture.homeId, 2, 141, 48, 65), Crest(fixture.awayId, 588, 141, 48, 65)))
            android.util.Log.i("ManagerTouchCheck", "Away-only playoff $fixture: capacity=${homeVenue.capacity}, $homeGate")
            tap(580, 455)
            capture("away-playoff-final-menu")
        } finally {
            Files.deleteIfExists(root.resolve("careers").resolve("career-$slot.pcc"))
        }
    }

    private fun preparedPlayoff(seed: UInt, clubs: List<Int>): CareerTurn.Hub {
        val setup = clubs.fold(opening.setup()) { registration, club ->
            registration.enterName("A1 $club").selectClub(club)
        }
        var turn = setup.continueCareer(seed) as CareerTurn.Hub
        val edited = mutableSetOf<Int>()
        while (!turn.isPlayoff) {
            val manager = turn.manager.clubId
            if (turn.fixture.homeId == manager && edited.add(manager)) {
                turn = opening.career.adjustVenuePrice(turn, PriceControl.ADVERTISING, Adjustment.INCREASE)
            }
            turn = checkNotNull(nextHub(step(fitKeeper(turn)))) { "Seed $seed did not reach a managed playoff" }
        }
        return turn
    }

    fun notices() {
        check(careers.load(7) == CareerArchiveLoad.Empty) { "Run the notice check with a free slot 7" }
        val setup = opening.setup().enterName("PROVA").selectClub(1)
        val prepared = (1u..128u).asSequence().map { setup.continueCareer(it) as CareerTurn.Hub }.firstOrNull { turn ->
            val next = step(turn) as? ManagerFlow.TelevisionNotice
            next?.acknowledge() is ManagerFlow.DefectionsNotice
        } ?: error("No one-match fixture with both arrival notices")
        try {
            careers.save(7, prepared)
            launchArchive(7)
            dismissArrival()
            startKickoff()
            continueFromLineups()
            tap(580, 455)
            check(televisionShowing()) { "The next Hub did not show its television notice" }
            capture("television")
            tap(425, 333)
            check(lineupNoticeShowing()) { "The lineup notice did not follow the television notice" }
            capture("lineup-warning")
            tap(320, 274)
            check(!lineupNoticeShowing()) { "Acknowledging the lineup notice did not return to the Hub" }
        } finally {
            Files.deleteIfExists(root.resolve("careers").resolve("career-7.pcc"))
        }
    }

    fun newCareer(seed: Int, shared: Boolean) {
        check((6..7).all { careers.load(it) == CareerArchiveLoad.Empty })
        val registration = if (shared) listOf("A1 HOME" to 1, "A1 AWAY" to 0) else listOf("REF" to 1)
        launch()
        test.runOnMainSync { (view as ManagerGameView).nextCareerSeed = { seed.toUInt() } }
        tap(320, 290)
        var setup = opening.setup()
        registration.forEachIndexed { index, (name, club) ->
            tap(95, 68 + index * 17)
            enterName(name)
            tap(382 + club % 4 * 64, 73 + club / 4 * 77)
            setup = setup.enterName(name).selectClub(club)
        }
        tap(581, 451)
        val first = setup.continueCareer(seed.toUInt()) as CareerTurn.Hub
        if (shared) try {
            val menu = playCareer(first, stopAt = 36) as ManagerFlow.FinalMenu
            finishCareer(menu, first.participants.size, expectPlayoff = true)
        } finally {
            deleteCareerSlot(6)
            deleteCareerSlot(7)
        } else {
            val checkpoint = (playCareer(first, stopAt = 18) as ManagerFlow.Hub).turn
            check(checkpoint.progress.completedMatchdays == 17)
            saveCareer(6)
            assertSavedCareer(checkpoint, 6)
            capture("a1-matchday-18-before-restart")
        }
    }

    fun resumeCareer() {
        val saved = (careers.load(6) as CareerArchiveLoad.Loaded).hub
        check(saved.manager.name == "REF" && saved.fixture.matchday == 18 && saved.progress.completedMatchdays == 17)
        try {
            launchArchive(6)
            dismissArrival()
            capture("a1-matchday-18-after-restart")
            val menu = playCareer(saved, stopAt = 36) as ManagerFlow.FinalMenu
            finishCareer(menu, saved.participants.size, expectPlayoff = false)
        } finally {
            deleteCareerSlot(6)
            deleteCareerSlot(7)
        }
    }

    private fun playCareer(start: CareerTurn.Hub, stopAt: Int): ManagerFlow.Arrival {
        var turn = start
        var verifiedHandoff = false
        while (turn.fixture.matchday < stopAt) {
            dismissArrival()
            val fixture = turn.fixture
            turn = fitKeeper(turn, touch = true)
            val kickoff = opening.career.play(turn)
            val play = if (kickoff is CareerPlay.ConfirmDefections) opening.career.confirmDefections(kickoff) else kickoff
            startKickoff()
            when (play) {
                is CareerPlay.Handoff -> {
                    check(pixel(3, 13) != BLACK) { "Avversario kicked off $fixture instead of handing it over" }
                    if (!verifiedHandoff) {
                        capture("a1-first-live-handoff")
                        saveCareer(7)
                        assertSavedCareer(play.hub, 7)
                        verifiedHandoff = true
                    }
                    turn = play.hub
                }
                is CareerPlay.Report, is CareerPlay.PlayoffResult -> {
                    check(pixel(3, 13) == BLACK) { "Gioca did not open the lineups for $fixture" }
                    continueFromLineups()
                    val arrival = when (play) {
                        is CareerPlay.Report -> {
                            assertReportScore(play.outcome.score)
                            flow.continueAfter(play)
                        }
                        is CareerPlay.PlayoffResult -> {
                            check(turn.progress.completedMatchdays == 34 && turn.progress.playedScores.size == 306)
                            check(play.report.outcome.hasDecidingGoal()) {
                                "The live playoff did not exercise the stock direct-result tiebreak"
                            }
                            capture("a1-live-playoff-winner")
                            tap(320, 274)
                            assertReportScore(play.report.outcome.score)
                            capture("a1-live-playoff-report")
                            flow.showPlayoffResult(play).acknowledge().continueToFinalMenu()
                        }
                        else -> error("Expected a match result")
                    }
                    android.util.Log.i("ManagerTouchCheck", "A1 live report: $fixture")
                    tap(580, 455)
                    if (arrival is ManagerFlow.FinalMenu) {
                        check(turn.participants.size == 1 || verifiedHandoff) { "The shared career did not exercise a handoff" }
                        return arrival
                    }
                    turn = checkNotNull(nextHub(arrival)) { "No Hub followed $fixture" }
                }
                else -> error("Unexpected kickoff result for $fixture: $play")
            }
        }
        dismissArrival()
        return flow.showHub(turn)
    }

    private fun fitKeeper(turn: CareerTurn.Hub, touch: Boolean = false): CareerTurn.Hub {
        val roster = turn.squads.roster(turn.manager.clubId)
        val starter = roster.single { it.position == 1 }
        if (starter.absence == null) return turn
        val replacement = checkNotNull(roster.filter { it.position > 11 && it.goalkeeper && it.absence == null }
            .minByOrNull { it.position }) { "Both keepers unavailable on ${turn.fixture}" }
        check((opening.career.play(turn) as? CareerPlay.Invalid)?.issue == FormationIssue.GOALKEEPER_UNAVAILABLE)
        if (touch) {
            tap(566, 449)
            check(lineupNoticeShowing()) { "An unavailable goalkeeper did not block kickoff on ${turn.fixture}" }
            assertRenderedText("Non puoi giocare senza lui. Controlla la tua formazione.",
                Box(183, 236, 282, 14), 12, Face.COPY, LIME, background = PAPER, inkChannel = Color::blue)
            tap(339, 144)
            check(lineupNoticeShowing()) { "A touch outside the keeper notice reached the Hub" }
            capture("a1-keeper-block")
            tap(320, 277)
            tap(339, 144)
            tap(100, 94)
            val slot = replacement.position
            val scroll = (slot - 21).coerceAtLeast(0)
            repeat(scroll) { tap(309, 449) }
            tap(100, if (slot <= 16) 288 + (slot - 12) * 16 else 387 + (slot - 17 - scroll) * 16)
            tap(579, 452)
            android.util.Log.i("ManagerTouchCheck", "A1 keeper replaced before ${turn.fixture}")
        }
        return (opening.career.swapPositions(turn, starter.id, replacement.id) as CareerSwap.Accepted).hub
    }

    private fun finishCareer(menu: ManagerFlow.FinalMenu, managers: Int, expectPlayoff: Boolean) {
        val champion = menu.champion
        check(champion.regularSeason.completedMatchdays == 34 && champion.regularSeason.playedScores.size == 306)
        check((champion.playoff != null) == expectPlayoff) { "The pinned career took a different route to the finale" }
        capture("a1-finale-${if (expectPlayoff) "playoff" else "regular"}")
        tap(87, 446)
        check(pixel(74, 144) == BLACK) { "The completed career did not open final standings" }
        capture("a1-final-standings-${if (expectPlayoff) "playoff" else "regular"}")
        tap(579, 452)
        tap(312, 446)
        val expected = checkNotNull(nextHub(menu.startNextSeason()))
        dismissArrival()
        capture("a1-rollover-${if (expectPlayoff) "playoff" else "regular"}")
        saveCareer(7)
        assertSavedCareer(expected, 7)
        check(expected.fixture.matchday == 1 && expected.participants.size == managers)
        if (expected.canPassToOpponent) startKickoff()
        startKickoff()
        check(pixel(3, 13) == BLACK) { "Gioca did not open the new season's lineups" }
        android.util.Log.i("ManagerTouchCheck",
            "A1 new season after 34 matchdays and 306 results; champion=${champion.clubId}, playoff=${champion.playoff?.outcome?.score}")
    }

    private fun assertSavedCareer(expected: CareerTurn.Hub, slot: Int) {
        val entry = careers.entries()[slot] as CareerArchiveEntry.Saved
        val saved = (careers.load(slot) as CareerArchiveLoad.Loaded).hub
        check(entry.manager == expected.manager && entry.matchday == expected.fixture.matchday &&
            saved.fixture == expected.fixture && saved.progress.playedScores == expected.progress.playedScores &&
            saved.participants == expected.participants &&
            saved.squads.roster(expected.manager.clubId) == expected.squads.roster(expected.manager.clubId)) {
            "The live archive does not match the expected career at ${expected.fixture}"
        }
    }

    private fun assertReportScore(score: Score) {
        check(pixel(3, 13) == FIELD_GREEN) { "The match report did not open" }
        listOf(score.home to 272, score.away to 327).forEach { (goals, x) ->
            assertRenderedText(goals.toString(), Box(x, 144, 41, 31), 20, Face.SCORE, WHITE, Align.CENTER,
                crop = Box(x + 2, 147, 37, 26), background = BLACK, stippleColor = 0xFFEF0000.toInt(),
                shadow = BLACK, inkChannel = Color::green)
        }
    }

    private fun MatchOutcome.hasDecidingGoal(): Boolean =
        score.home == score.away + 1 && goals.count { it.side == Side.HOME } == score.away &&
            goals.count { it.side == Side.AWAY } == score.away

    private fun launchArchive(slot: Int) {
        launch()
        tap(320, 290)
        tap(380, 452)
        tap(215 + slot % 5 * 30, 194 + slot / 5 * 30)
        tap(406, 204)
        tap(404, 274)
        tap(320, 274)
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
        if (preflightShowing()) tap(432, 297)
        dismissArrival()
    }

    private fun continueFromLineups() = tap(320, 455)

    private fun dismissArrival(leaveMarketNotice: Boolean = false) {
        if (televisionShowing()) tap(425, 333)
        if (lineupNoticeShowing()) tap(320, 274)
        if (!leaveMarketNotice && pixel(151, 80) == WHITE && newsLamp(152)) tap(442, 379)
    }

    private fun televisionShowing() = pixel(350, 161) == Color.rgb(0, 73, 117)
    private fun lineupNoticeShowing() = pixel(165, 188) == Color.rgb(207, 207, 207) &&
        pixel(165, 225) == Color.rgb(207, 207, 207)
    private fun preflightShowing() = pixel(165, 169) == Color.rgb(207, 207, 207) &&
        pixel(165, 198) == Color.rgb(207, 207, 207)

    private fun removeTestArchives() {
        Files.deleteIfExists(root.resolve("tactics").resolve("tactic-0.pct"))
        (0..5).forEach(::deleteCareerSlot)
    }

    private fun deleteCareerSlot(slot: Int) {
        Files.deleteIfExists(root.resolve("careers").resolve("career-$slot.pcc"))
    }

    private fun launch() {
        activity = test.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        view = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        await { view.hasWindowFocus() && view.width > 0 && view.height > 0 && barsHidden() }
        test.waitForIdleSync()
    }

    private fun enterName(name: String) {
        val automation = test.uiAutomation
        val service = automation.serviceInfo
        service.flags = service.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        automation.serviceInfo = service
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
        await {
            view.hasWindowFocus() && barsHidden() &&
                automation.windows.none { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
        }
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
        if (slot == 1) capture("archive-save")
        tap(406, 204)
        if (slot == 1) capture("archive-save-confirm")
        tap(402, 275)
        tap(406, 226)
    }

    private fun capture(name: String, settled: (Bitmap) -> Boolean = { true }) {
        if (!captureScreens) return
        val directory = root.resolve("visual-review")
        Files.createDirectories(directory)
        var ready: Bitmap? = null
        await {
            val frame = screenshot(name)
            if (settled(frame)) ready = frame else frame.recycle()
            ready != null
        }
        val image = checkNotNull(ready)
        try {
            val (left, top) = screen(0, 0)
            val (right, bottom) = screen(640, 480)
            check(left >= 0 && top >= 0 && right <= image.width && bottom <= image.height) {
                "Viewport for $name is outside the ${image.width}x${image.height} frame"
            }
            Files.write(directory.resolve("$name.bounds"), "$left $top $right $bottom".toByteArray())
            Files.newOutputStream(directory.resolve("$name.png")).use {
                check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Could not write $name" }
            }
        } finally {
            image.recycle()
        }
    }

    private fun screenshot(name: String): Bitmap {
        if (Build.VERSION.SDK_INT < 29 || !view.isHardwareAccelerated) {
            error("Device capture requires a hardware frame callback")
        }
        val committed = CountDownLatch(1)
        test.runOnMainSync {
            view.viewTreeObserver.registerFrameCommitCallback { committed.countDown() }
            view.invalidate()
        }
        check(committed.await(10, TimeUnit.SECONDS)) { "No rendered frame for $name" }
        return checkNotNull(test.uiAutomation.takeScreenshot()) { "Could not capture $name" }
    }

    private fun assertLoadArchivePalette() {
        val image = screenshot("load archive palette")
        try {
            fun ratio(box: Box, color: Int): Double {
                val (x0, y0) = screen(box.x, box.y)
                val (x1, y1) = screen(box.right, box.bottom)
                val width = x1.roundToInt() - x0.roundToInt()
                val height = y1.roundToInt() - y0.roundToInt()
                val pixels = IntArray(width * height)
                image.getPixels(pixels, 0, width, x0.roundToInt(), y0.roundToInt(), width, height)
                return pixels.count { it == color }.toDouble() / pixels.size
            }
            val occupied = Box(204, 199, 4, 5)
            val unavailable = Box(324, 199, 4, 5)
            val action = Box(376, 200, 4, 4)
            val blue = ratio(occupied, Color.BLUE)
            val dark = ratio(unavailable, BLACK)
            val teal = ratio(unavailable, Color.rgb(109, 166, 170))
            val green = ratio(action, FIELD_GREEN)
            val pale = ratio(action, PALE)
            check(listOf(blue, dark, teal, green, pale).all { it in 0.30..0.70 }) {
                "Unexpected load palette at device scale: blue=$blue, dark=$dark, teal=$teal, green=$green, pale=$pale"
            }
        } finally {
            image.recycle()
        }
    }

    private data class Crest(val clubId: Int, val x: Int, val y: Int, val width: Int, val height: Int)

    private fun assertCrests(placements: List<Crest>) {
        val frame = screenshot("crest verification")
        try {
            for ((clubId, x, y, width, height) in placements) {
                val suffix = clubId.toString().padStart(2, '0')
                val crest = context.assets.open("crests/team-$suffix.png").use { checkNotNull(BitmapFactory.decodeStream(it)) }
                val (left, top) = screen(x, y)
                val (right, bottom) = screen(x + width, y + height)
                val cropLeft = kotlin.math.ceil(left).toInt()
                val cropTop = kotlin.math.ceil(top).toInt()
                val w = right.toInt() - cropLeft
                val h = bottom.toInt() - cropTop
                val reference = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                try {
                    val canvas = Canvas(reference)
                    canvas.translate(-cropLeft.toFloat(), -cropTop.toFloat())
                    val span = minOf((right - left) / crest.width, (bottom - top) / crest.height)
                    val midX = (left + right) / 2
                    val midY = (top + bottom) / 2
                    val dx = crest.width * span / 2
                    val dy = crest.height * span / 2
                    val bytes = w * h
                    val actual = IntArray(bytes).also { frame.getPixels(it, 0, w, cropLeft, cropTop, w, h) }
                    val expected = IntArray(bytes)
                    fun colorError(destination: RectF): Double {
                        canvas.drawColor(Color.WHITE)
                        canvas.drawBitmap(crest, null, destination, Paint(Paint.FILTER_BITMAP_FLAG))
                        reference.getPixels(expected, 0, w, 0, 0, w, h)
                        return actual.indices.sumOf { i ->
                            abs(Color.red(actual[i]) - Color.red(expected[i])) +
                                abs(Color.green(actual[i]) - Color.green(expected[i])) +
                                abs(Color.blue(actual[i]) - Color.blue(expected[i]))
                        } / (bytes * 3.0)
                    }
                    val fit = colorError(RectF(midX - dx, midY - dy, midX + dx, midY + dy))
                    val stretched = colorError(RectF(left, top, right, bottom))
                    check(fit < 3.0 && fit <= stretched + 0.15) {
                        "Crest $clubId bounds or appearance differ at ($x,$y): aspect-fit error=$fit, stretch error=$stretched"
                    }
                } finally {
                    crest.recycle()
                    reference.recycle()
                }
            }
        } finally {
            frame.recycle()
        }
    }

    private fun assertReportEconomics(venue: String, capacity: Int, gate: MatchGate) {
        val numbers = NumberFormat.getIntegerInstance(Locale.ITALY)
        assertRenderedText(venue, Box(104, 54, 192, 17), 11, Face.POSITION, crop = Box(104, 55, 192, 16))
        assertRenderedText("${numbers.format(capacity)} spettatori", Box(104, 76, 192, 17), 11, crop = Box(104, 77, 192, 16))
        assertRenderedText("${numbers.format(gate.spectators)} spettatori", Box(104, 98, 154, 17), 11,
            crop = Box(104, 99, 154, 16))
        assertRenderedText("${gate.ticketPercentage}.0%", Box(261, 100, 37, 15), 10, align = Align.CENTER, background = PAPER)
        assertRenderedText("L. ${numbers.format(gate.ticketRevenue)}", Box(482, 54, 134, 17), 11, crop = Box(482, 55, 134, 16))
        assertRenderedText("${gate.advertisingPercentage}.0%", Box(482, 76, 134, 17), 11, crop = Box(482, 77, 134, 16))
        assertRenderedText("L. ${numbers.format(gate.advertisingRevenue)}", Box(482, 98, 134, 17), 11, crop = Box(482, 99, 134, 16))
    }

    private fun assertRenderedText(
        expected: String, box: Box, size: Int, face: Face = Face.FIGURE, color: Int = BLACK,
        align: Align = Align.LEFT, crop: Box = box,
        background: Int = if (color == BLACK) WHITE else BLACK, stippleColor: Int? = null,
        shadow: Int? = null, inkChannel: (Int) -> Int = Color::red,
    ) {
        val inset = crop.inset(2)
        fun roundedPoint(x: Int, y: Int) = screen(x, y).let { it.first.roundToInt() to it.second.roundToInt() }
        val (left, top) = roundedPoint(inset.x, inset.y)
        val (right, bottom) = roundedPoint(inset.right, inset.bottom)
        val (originX, originY) = screen(0, 0)
        val scale = (screen(640, 0).first - originX) / 640
        val location = IntArray(2).also(view::getLocationOnScreen)
        val w = right - left
        val h = bottom - top
        val dark = inkChannel(color) < 128
        fun inkMask(image: Bitmap): BooleanArray {
            val pixels = IntArray(w * h)
            image.getPixels(pixels, 0, w, 0, 0, w, h)
            return BooleanArray(pixels.size) { (inkChannel(pixels[it]) < 128) == dark }
        }
        val actual = render(left - location[0], top - location[1], w, h, ::inkMask)
        val reference = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val tile = stippleColor?.let { Bitmap.createBitmap(intArrayOf(it, 0, 0, it), 2, 2, Bitmap.Config.ARGB_8888) }
        try {
            val canvas = Canvas(reference)
            canvas.drawColor(background)
            canvas.translate(originX - left, originY - top)
            canvas.scale(scale, scale)
            val ball = checkNotNull(context.getDrawable(R.drawable.manager_football))
            val ui = RetroCanvas(canvas, visualAssets, fonts, ball, Paint(),
                TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG), Paint(),
                { BitmapShader(checkNotNull(tile), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) }, mutableListOf(), null)
            stippleColor?.let { ui.shade(box, it) }
            ui.text(expected, box, size, color, align, face = face, shadow = shadow)
            val target = inkMask(reference)
            val mismatch = actual.indices.count { actual[it] != target[it] }
            check(target.any { it } && mismatch == 0) { "Expected '$expected' at $box, $mismatch differing ink pixels" }
        } finally {
            tile?.recycle()
            reference.recycle()
        }
    }

    private fun publishedScores() = containsInk(251, 186, 26, 18, Color.rgb(207, 207, 207)) ||
        containsInk(251, 186, 26, 18, Color.WHITE)

    private fun newsLamp(x: Int) = containsInk(x + 2, 374, 10, 9, Color.rgb(239, 32, 0))

    private fun redInitials(vararg regions: Box) =
        regions.all { containsInk(it.x, it.y, it.w, it.h, RED) }

    private fun assertFootball(x: Int, y: Int, diameter: Int) {
        val panel = pixel(x + diameter * 39 / 100, y + diameter * 57 / 100)
        val leather = pixel(x + diameter * 58 / 100, y + diameter * 35 / 100)
        check(Color.blue(panel) < 105 && Color.red(leather) > 205 && Color.green(leather) > 205) {
            "Expected contrasting leather panels on the football at ($x, $y)"
        }
    }

    private fun assertInjuryBadge(rowY: Int, remaining: Int) {
        check(pixel(275, rowY + 8) == 0xFFF30000.toInt() && pixel(270, rowY + 2) == WHITE) {
            "Formazione did not show a red medical cross on white"
        }
        assertRenderedText(remaining.toString(), Box(283, rowY + 1, 14, 14), 12, Face.TILE, WHITE,
            Align.CENTER, background = BLUE, inkChannel = Color::red)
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
