package it.pccalcio.domain

enum class TacticalPhase(internal val wordOffset: Int) { DEFENCE(4), ATTACK(6) }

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

    fun move(starter: Int, phase: TacticalPhase, position: TacticalPosition): TacticMatrix {
        val offset = offset(starter, phase)
        val updated = values.toMutableList()
        updated[offset] = position.x
        updated[offset + 1] = position.y
        return TacticMatrix(updated)
    }

    override fun equals(other: Any?): Boolean = other is TacticMatrix && values == other.values
    override fun hashCode(): Int = values.hashCode()

    private fun offset(starter: Int, phase: TacticalPhase): Int {
        require(starter in 1..STARTERS)
        return (starter - 1) * WORDS_PER_PLAYER + phase.wordOffset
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
    val current: Tactic,
    val selectedStarter: Int?,
    val phase: TacticalPhase,
    val training: TrainingFocus,
) {
    constructor(tactic: Tactic, training: TrainingFocus = TrainingFocus()) :
        this(tactic, tactic, null, TacticalPhase.DEFENCE, training)

    fun selectStarter(starter: Int): TacticEditor {
        require(starter in 1..11)
        return copy(selectedStarter = starter)
    }

    fun selectPhase(phase: TacticalPhase): TacticEditor = copy(phase = phase)

    fun moveSelectedTo(position: TacticalPosition): TacticEditor {
        val starter = checkNotNull(selectedStarter) { "Select a starter before moving its marker" }
        return copy(current = current.copy(matrix = current.matrix.move(starter, phase, position)))
    }

    fun finishSelection(): TacticEditor = copy(selectedStarter = null)

    fun choosePreset(preset: TacticPreset): TacticEditor = copy(current = preset.tactic, selectedStarter = null)

    fun adjustTraining(area: TrainingArea, direction: Int): TacticEditor = copy(training = training.adjust(area, direction))

    fun confirmCancelChanges(): TacticEditor = copy(current = entry, selectedStarter = null)

    fun archive(managerName: String): ArchivedTactic = ArchivedTactic(current, managerName)

    fun load(archive: ArchivedTactic): TacticEditor = copy(current = archive.tactic, selectedStarter = null)
}

class CareerTactics internal constructor(internal val hub: CareerTurn.Hub, val editor: TacticEditor) {
    fun edit(change: TacticEditor.() -> TacticEditor): CareerTactics = CareerTactics(hub, editor.change())

    fun draftForArchive(): ArchivedTactic = editor.archive(hub.manager.name)
}
