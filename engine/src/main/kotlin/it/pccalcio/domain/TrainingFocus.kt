package it.pccalcio.domain

enum class TrainingArea { DEFENCE, MIDFIELD, ATTACK }

data class TrainingFocus(val defence: Int = 25, val midfield: Int = 25, val attack: Int = 25) {
    init {
        require(defence in allowed && midfield in allowed && attack in allowed)
    }

    fun adjust(area: TrainingArea, direction: Int): TrainingFocus {
        require(direction == -1 || direction == 1)
        if (direction > 0 && defence + midfield + attack >= TOTAL_FOCUS) return this
        fun next(value: Int) = (value + direction).coerceIn(allowed)
        return when (area) {
            TrainingArea.DEFENCE -> copy(defence = next(defence))
            TrainingArea.MIDFIELD -> copy(midfield = next(midfield))
            TrainingArea.ATTACK -> copy(attack = next(attack))
        }
    }

    private companion object {
        const val TOTAL_FOCUS = 75
        val allowed = 12..43
    }
}
