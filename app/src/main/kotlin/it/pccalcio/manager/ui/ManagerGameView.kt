package it.pccalcio.manager.ui

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Canvas
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import android.text.InputFilter
import android.text.InputType
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import it.pccalcio.domain.CareerManager
import it.pccalcio.domain.CareerOpeningLoader
import it.pccalcio.domain.CareerTurn
import it.pccalcio.domain.ManagerFlow
import it.pccalcio.domain.SeasonPlayer
import it.pccalcio.domain.TacticArchive
import org.json.JSONObject
import java.io.IOException
import java.nio.file.Files
import java.time.Instant
import kotlin.random.Random

internal interface ManagerPage {
    fun draw(ui: RetroCanvas, game: ManagerGameView)
    fun back(game: ManagerGameView)
}

internal data class ClubLabel(val name: String, val stadium: String, val coach: String, val capacity: Int)

class ManagerGameView(private val activity: Activity) : View(activity) {
    internal val assets = ManagerVisualAssets(activity.assets)
    private val fonts = ManagerType(activity.assets)
    internal val tacticsArt = LogicalArt(assets, "tattiche.layout")
    internal val hubArt = LogicalArt(assets, "hub.layout")
    private val openingData = activity.assets.open("seasons/1994-95.json").bufferedReader().use { it.readText() }
    internal val opening = CareerOpeningLoader.load(openingData)
    private val careerDirectory = activity.filesDir.toPath().resolve("careers")
    internal val flow = ManagerFlow(opening, careerDirectory)
    internal val tacticsArchive = TacticArchive(activity.filesDir.toPath().resolve("tactics"))
    private val clubsData = JSONObject(openingData).getJSONArray("teams")
    private val clubs = clubsData.let { teams ->
        (0 until teams.length()).associate { index ->
            val team = teams.getJSONObject(index)
            team.getInt("id") to ClubLabel(team.getString("name"), team.optString("stadiumName", ""),
                team.optString("coach", ""), team.optInt("stadiumCapacity"))
        }
    }
    private val surnames = buildMap<Pair<Int?, String?>, String> {
        for (index in 0 until clubsData.length()) {
            val roster = clubsData.getJSONObject(index).getJSONArray("players")
            for (row in 0 until roster.length()) {
                val player = roster.getJSONObject(row)
                val surname = player.optString("surname")
                if (surname.isNotBlank()) put(player.getInt("ownerTeamId") to player.getString("fullName"), surname)
            }
        }
    }
    internal val clubIds get() = clubs.keys.filter { it in 0..17 }.sorted()
    private var page: ManagerPage = LauncherPage
    private val viewport = LogicalViewport()
    private val safeInsets = Rect()
    private val shape = Paint()
    private val ink = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val sprite = Paint()
    private val stipples = mutableMapOf<Int, BitmapShader>()
    private val hubIllustrations = mutableMapOf<String, Bitmap>()
    private val illustrations = mutableMapOf<Int, Drawable>()
    private val targets = mutableListOf<Target>()
    private val point = FloatArray(2)
    private var pressed: Target? = null
    private var activePointer = MotionEvent.INVALID_POINTER_ID
    internal val highlightedPitch: Bitmap by lazy {
        val pitch = assets.image("tattiche.pitch")
        val pixels = IntArray(pitch.width * pitch.height)
        pitch.getPixels(pixels, 0, pitch.width, 0, 0, pitch.width, pitch.height)
        for (i in pixels.indices) pixels[i] = when (pixels[i]) {
            0xFF188614.toInt() -> 0xFFA2D324.toInt()
            0xFF186914.toInt() -> 0xFF86AA1C.toInt()
            else -> pixels[i]
        }
        Bitmap.createBitmap(pixels, pitch.width, pitch.height, Bitmap.Config.ARGB_8888)
    }

    init {
        keepScreenOn = true
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    internal fun club(id: Int) = clubs.getValue(id)
    internal fun careerSavedAt(slot: Int): Instant? = try {
        Files.getLastModifiedTime(careerDirectory.resolve("career-$slot.pcc")).toInstant()
    } catch (_: IOException) {
        null
    }
    internal fun playerName(player: SeasonPlayer) =
        (surnames[player.originClubId to player.name] ?: player.name.orEmpty()).replace('\u00f7', '\u00f6')
    internal fun badge(id: Int) = "club.badge.${id.toString().padStart(2, '0')}"
    internal fun hubIllustration(role: String) = hubIllustrations.getOrPut(role) {
        activity.assets.open("visual/illustrations/hub/$role.png").use {
            checkNotNull(BitmapFactory.decodeStream(it)) { "Invalid Hub illustration: $role" }
        }
    }

    internal fun illustration(id: Int): Drawable = illustrations.getOrPut(id) { checkNotNull(activity.getDrawable(id)) }

    private fun stipple(color: Int): BitmapShader = stipples.getOrPut(color) {
        val tile = Bitmap.createBitmap(intArrayOf(color, 0, 0, color), 2, 2, Bitmap.Config.ARGB_8888)
        BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    internal fun show(next: ManagerPage) {
        page = next
        pressed = null
        targets.clear()
        invalidate()
    }

    internal fun hub(turn: CareerTurn.Hub) = show(HubPage(flow.showHub(turn)))

    internal fun start(setup: ManagerFlow.Setup) {
        when (val turn = setup.continueCareer(Random.nextInt().toUInt())) {
            is CareerTurn.Hub -> hub(turn)
            is CareerTurn.Finished -> arrive(flow.showFinale(turn))
        }
    }

    internal fun arrive(arrival: ManagerFlow.Arrival, managers: List<CareerManager> = emptyList()) {
        show(when (arrival) {
            is ManagerFlow.Hub -> HubPage(arrival)
            is ManagerFlow.TelevisionNotice -> TelevisionPage(arrival)
            is ManagerFlow.DefectionsNotice -> NoticePage(arrival.turn, "Formazione",
                "Alcuni titolari non sono disponibili.") { arrive(arrival.acknowledge()) }
            is ManagerFlow.PlayoffNotice -> PenaltiesPage(arrival, playoffReport(arrival.acknowledge(), managers))
            is ManagerFlow.PlayoffMatchReport -> playoffReport(arrival, managers)
            is ManagerFlow.FinalMenu -> FinalePage(arrival)
        })
    }

    internal fun enterName(complete: (String) -> Unit) {
        val input = EditText(activity).apply {
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_ACTION_DONE
            filters = arrayOf(InputFilter.LengthFilter(20))
        }
        val dialog = AlertDialog.Builder(activity).setTitle("Nome del giocatore").setView(input)
            .setNegativeButton("Annulla", null).setPositiveButton("Ok") { _, _ ->
                input.text.toString().trim().takeIf(String::isNotEmpty)?.let(complete)
            }.create()
        dialog.setOnShowListener {
            input.requestFocus()
            dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
            input.setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_DONE) {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
                    true
                } else false
            }
        }
        dialog.show()
    }

    fun goBack() = page.back(this)
    internal fun close() = activity.finish()

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val cutout = insets.getInsets(WindowInsets.Type.displayCutout())
            safeInsets.set(cutout.left, cutout.top, cutout.right, cutout.bottom)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val cutout = insets.displayCutout
            safeInsets.set(cutout?.safeInsetLeft ?: 0, cutout?.safeInsetTop ?: 0,
                cutout?.safeInsetRight ?: 0, cutout?.safeInsetBottom ?: 0)
        }
        if (width > 0 && height > 0) viewport.layout(width, height, safeInsets)
        invalidate()
        return insets
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w > 0 && h > 0) viewport.layout(w, h, safeInsets)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(BLACK)
        if (viewport.scale() <= 0) return
        val saved = canvas.save()
        canvas.concat(viewport.toScreen())
        canvas.clipRect(0f, 0f, 640f, 480f)
        targets.clear()
        val ui = RetroCanvas(canvas, assets, fonts, shape, ink, sprite, ::stipple, targets, pressed?.box?.takeIf {
            it.contains(point[0], point[1])
        })
        ui.fill(Box(0, 0, 640, 480), WORKSPACE)
        page.draw(ui, this)
        canvas.restoreToCount(saved)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointer = event.getPointerId(0)
                map(event, 0)
                pressed = targets.lastOrNull { it.box.contains(point[0], point[1]) }
                invalidate()
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> {
                activePointer = MotionEvent.INVALID_POINTER_ID
                pressed = null
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val index = event.findPointerIndex(activePointer)
                if (pressed != null && index >= 0) {
                    map(event, index)
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP -> {
                val down = pressed
                val index = event.findPointerIndex(activePointer)
                activePointer = MotionEvent.INVALID_POINTER_ID
                pressed = null
                if (down != null && index >= 0) {
                    map(event, index)
                    if (down.drag != null && Box(0, 0, 640, 480).contains(point[0], point[1])) {
                        down.drag.invoke(point[0], point[1])
                    } else if (down.box.contains(point[0], point[1])) {
                        down.activate?.invoke()
                        performClick()
                    }
                }
                invalidate()
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun map(event: MotionEvent, pointer: Int) {
        point[0] = event.getX(pointer)
        point[1] = event.getY(pointer)
        viewport.toLogical().mapPoints(point)
    }
}

internal fun RetroCanvas.banner(game: ManagerGameView, turn: CareerTurn.Hub? = null) {
    frame(Box(0, 10, 640, 33), GREEN)
    shade(Box(1, 11, 638, 31), 0xFF739316.toInt())
    polygon(0xFFCCE747.toInt(), 15 to 2, 50 to 6, 44 to 51, 9 to 44)
    polygon(WHITE, 18 to 10, 42 to 13, 38 to 42, 15 to 39)
    polygon(GREEN, 19 to 11, 41 to 14, 37 to 41, 16 to 38)
    text("Campionato", Box(49, 12, 105, 13), 13, bold = true, shadow = BLACK)
    text("Manager", Box(49, 24, 105, 13), 13, bold = true, shadow = BLACK)
    turn?.let {
        listOf(it.fixture.homeId, it.fixture.awayId).forEachIndexed { index, id ->
            val tile = Box(168 + 148 * index, 17, 137, 19)
            frame(tile, 0xFF557D44.toInt(), YELLOW)
            text(game.club(id).name, tile, 11, align = Align.CENTER, bold = true, shadow = BLACK)
        }
        val day = Box(463, 17, 119, 19)
        fill(day, 0xFF204A06.toInt())
        text(if (it.isPlayoff) "SPAREGGIO" else "GIORNATA", day, 17, align = Align.CENTER, bold = true)
        if (!it.isPlayoff) {
            val score = Box(590, 17, 38, 19)
            fill(score, BLUE)
            text(it.fixture.matchday.toString(), score, 17, YELLOW, Align.CENTER, face = Face.MATCHDAY)
        }
    }
}

internal fun RetroCanvas.acknowledgement(title: String, copy: String, action: () -> Unit) {
    modal(Box(176, 184, 288, 111), title)
    text(copy, Box(190, 220, 260, 24), 12, RED, Align.CENTER)
    button(Box(299, 265, 42, 20), "Ok", click = action)
}
