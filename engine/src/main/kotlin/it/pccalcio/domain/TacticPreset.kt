package it.pccalcio.domain

enum class TacticPreset(val label: String, vararg rows: String) {
    THREE_FOUR_THREE("3-4-3",
        "03230404", "05641747", "00641141", "03631444", "32654474", "409461A1",
        "946596C6", "568367A7", "A255A4C4", "528574B4", "906592C2",
    ),
    THREE_FIVE_TWO("3-5-2",
        "03230404", "05842656", "00842252", "02551444", "31755282", "609471C1",
        "659477C7", "539556A6", "A255B4D4", "428554A4", "9065A3C3",
    ),
    FOUR_THREE_THREE("4-3-3",
        "03230404", "06833767", "00A43171", "02552545", "02552343", "609461C1",
        "8475A7C6", "658467B7", "A255B4D4", "527564A4", "9065A1C2",
    ),
    FOUR_FOUR_TWO("4-4-2",
        "03230404", "06832757", "00A42161", "02652555", "02651343", "50A361B1",
        "539465C5", "659477B7", "A255B5D5", "418663A3", "9165B3D3",
    ),
    FIVE_THREE_TWO("5-3-2",
        "03230404", "06832757", "00A32161", "02651444", "04742656", "01742252",
        "609471B1", "649577B7", "A256B5D5", "527564A4", "9065A2C3",
    ),
    FIVE_FOUR_ONE("5-4-1",
        "03230404", "06832757", "00A32151", "02651444", "04642656", "01641242",
        "659477B7", "609471B1", "9265A4C4", "529565A5", "617563A3",
    );

    // Each starter row stores eight coordinate values, as single hexadecimal digits.
    internal val tactic = Tactic("Tattica $label", TacticMatrix(rows.flatMap { row -> row.map { it.digitToInt(16) } }))
}
