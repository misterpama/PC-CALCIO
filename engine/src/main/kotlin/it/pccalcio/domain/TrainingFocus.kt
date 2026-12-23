package it.pccalcio.domain

enum class TrainingArea { DEFENCE, MIDFIELD, ATTACK }

data class TrainingFocus(val defence: Int = 25, val midfield: Int = 25, val attack: Int = 25) {
    init {
        require(defence in allowed && midfield in allowed && attack in allowed)
    }

    fun adjust(area: TrainingArea, direction: Int): TrainingFocus {
        require(direction == -1 || direction == 1)
        fun next(value: Int) = (value + direction).coerceIn(allowed)
        return when (area) {
            TrainingArea.DEFENCE -> copy(defence = next(defence))
            TrainingArea.MIDFIELD -> copy(midfield = next(midfield))
            TrainingArea.ATTACK -> copy(attack = next(attack))
        }
    }

    private companion object {
        val allowed = 12..43
    }
}
