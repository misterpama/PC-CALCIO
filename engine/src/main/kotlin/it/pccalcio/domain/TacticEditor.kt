package it.pccalcio.domain

enum class TacticalPhase(internal val wordOffset: Int) { DEFENCE(4), ATTACK(6) }

enum class TacticalCorner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

data class TacticalZone(val x: Int, val y: Int, val width: Int, val height: Int) {
    internal val right: Int get() = x + width - 1
    internal val bottom: Int get() = y + height - 1

    internal fun enclosing(first: TacticalPosition, second: TacticalPosition): TacticalZone = between(
        minOf(x, first.x, second.x), minOf(y, first.y, second.y),
        maxOf(right, first.x, second.x), maxOf(bottom, first.y, second.y),
    )

    internal companion object {
        fun between(left: Int, top: Int, right: Int, bottom: Int) =
            TacticalZone(left, top, right - left + 1, bottom - top + 1)
    }
}

data class TacticalPosition(val x: Int, val y: Int) {
    init {
        require(x in 0..15 && y in 0..15)
    }
}

class TacticMatrix(words: List<Int>) {
    private val values = words.toList()

    init {
        require(values.size == WORD_COUNT && values.all { it in 0..15 })
    }

    fun words(): List<Int> = values.toList()

    fun position(starter: Int, phase: TacticalPhase): TacticalPosition {
        val offset = offset(starter, phase)
        return TacticalPosition(values[offset], values[offset + 1])
    }

    fun zone(starter: Int): TacticalZone {
        val offset = offset(starter)
        return TacticalZone(values[offset], values[offset + 1], values[offset + 2], values[offset + 3])
    }

    fun move(starter: Int, phase: TacticalPhase, position: TacticalPosition): TacticMatrix =
        move(starter, phase, position.x, position.y)

    internal fun move(starter: Int, phase: TacticalPhase, x: Int, y: Int): TacticMatrix {
        val defence = if (phase == TacticalPhase.DEFENCE) pitchPosition(x, y)
            else position(starter, TacticalPhase.DEFENCE).onPitch()
        val attack = if (phase == TacticalPhase.ATTACK) pitchPosition(x, y)
            else position(starter, TacticalPhase.ATTACK).onPitch()
        return withSlot(starter, zone(starter).enclosing(defence, attack), defence, attack)
    }

    internal fun resize(starter: Int, corner: TacticalCorner, x: Int, y: Int): TacticMatrix {
        val point = pitchPosition(x, y)
        val leftEdge = corner == TacticalCorner.TOP_LEFT || corner == TacticalCorner.BOTTOM_LEFT
        val topEdge = corner == TacticalCorner.TOP_LEFT || corner == TacticalCorner.TOP_RIGHT
        val defence = position(starter, TacticalPhase.DEFENCE).onPitch()
        val attack = position(starter, TacticalPhase.ATTACK).onPitch()
        val current = zone(starter).enclosing(defence, attack)
        val changed = TacticalZone.between(
            if (leftEdge) minOf(point.x, defence.x, attack.x) else current.x,
            if (topEdge) minOf(point.y, defence.y, attack.y) else current.y,
            if (leftEdge) current.right else maxOf(point.x, defence.x, attack.x),
            if (topEdge) current.bottom else maxOf(point.y, defence.y, attack.y),
        )
        return withSlot(starter, changed, defence, attack)
    }

    private fun withSlot(starter: Int, zone: TacticalZone, defence: TacticalPosition, attack: TacticalPosition): TacticMatrix {
        val slot = offset(starter)
        val updated = values.toMutableList()
        listOf(zone.x, zone.y, zone.width, zone.height, defence.x, defence.y, attack.x, attack.y)
            .forEachIndexed { index, value -> updated[slot + index] = value }
        return TacticMatrix(updated)
    }

    private fun TacticalPosition.onPitch() = pitchPosition(x, y)

    private fun pitchPosition(x: Int, y: Int) = TacticalPosition(x.coerceIn(0, 14), y.coerceIn(0, 8))

    override fun equals(other: Any?): Boolean = other is TacticMatrix && values == other.values
    override fun hashCode(): Int = values.hashCode()

    private fun offset(starter: Int, phase: TacticalPhase): Int = offset(starter) + phase.wordOffset

    private fun offset(starter: Int): Int {
        require(starter in 1..STARTERS)
        return (starter - 1) * WORDS_PER_PLAYER
    }

    companion object {
        private const val STARTERS = 11
        private const val WORDS_PER_PLAYER = 8
        internal const val WORD_COUNT = STARTERS * WORDS_PER_PLAYER
    }
}

data class Tactic(val name: String, val matrix: TacticMatrix)

data class ArchivedTactic(val tactic: Tactic, val managerName: String)

@ConsistentCopyVisibility
data class TacticEditor private constructor(
    private val entry: Tactic,
    private val positioningEntry: TacticMatrix?,
    val current: Tactic,
    val selectedStarter: Int?,
    val phase: TacticalPhase,
    val training: TrainingFocus,
) {
    constructor(tactic: Tactic, training: TrainingFocus = TrainingFocus()) :
        this(tactic, null, tactic, null, TacticalPhase.DEFENCE, training)

    fun selectStarter(starter: Int): TacticEditor {
        require(starter in 1..11)
        if (starter == selectedStarter) return this
        return copy(selectedStarter = starter, positioningEntry = current.matrix)
    }

    fun selectPhase(phase: TacticalPhase): TacticEditor = copy(phase = phase)

    fun moveSelectedTo(position: TacticalPosition): TacticEditor = moveSelectedTo(position.x, position.y)

    fun moveSelectedTo(x: Int, y: Int): TacticEditor {
        val starter = checkNotNull(selectedStarter) { "Select a starter before moving its marker" }
        return copy(current = current.copy(matrix = current.matrix.move(starter, phase, x, y)))
    }

    fun resizeSelectedZone(corner: TacticalCorner, x: Int, y: Int): TacticEditor {
        val starter = checkNotNull(selectedStarter) { "Select a starter before resizing its zone" }
        return copy(current = current.copy(matrix = current.matrix.resize(starter, corner, x, y)))
    }

    fun cancelPositioningChanges(): TacticEditor =
        copy(current = current.copy(matrix = checkNotNull(positioningEntry) { "No active positioning edit" }))

    fun finishSelection(): TacticEditor = copy(selectedStarter = null, positioningEntry = null)

    fun choosePreset(preset: TacticPreset): TacticEditor = finishSelection().copy(current = preset.tactic)

    fun adjustTraining(area: TrainingArea, direction: Int): TacticEditor = copy(training = training.adjust(area, direction))

    fun confirmCancelChanges(): TacticEditor = finishSelection().copy(current = entry)

    fun archive(managerName: String): ArchivedTactic = ArchivedTactic(current, managerName)

    fun load(archive: ArchivedTactic): TacticEditor = finishSelection().copy(current = archive.tactic)
}

class CareerTactics internal constructor(internal val hub: CareerTurn.Hub, val editor: TacticEditor) {
    fun edit(change: TacticEditor.() -> TacticEditor): CareerTactics = CareerTactics(hub, editor.change())

    fun draftForArchive(): ArchivedTactic = editor.archive(hub.manager.name)
}
