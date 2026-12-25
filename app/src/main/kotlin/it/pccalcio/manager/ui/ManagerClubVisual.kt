package it.pccalcio.manager.ui

internal data class ManagerClubVisual(
    val coach: String,
    val firstCaption: String,
    val secondCaption: String,
    val ribbonStripeRgb: Int,
    val ribbonBaseRgb: Int = 0xFFFFFF,
    val ribbonRepeatedStripes: Boolean = false,
)

// Club IDs follow the opening season. The two ribbon colors come from the finale's upper and tail palettes.
private val clubVisuals = listOf(
    ManagerClubVisual("Fabio Capello", "A.C.", "MILAN", 0xFF0000, 0x000000, ribbonRepeatedStripes = true),
    ManagerClubVisual("Marcello Lippi", "JUVENTUS", "TORINO", 0x000000, ribbonRepeatedStripes = true),
    ManagerClubVisual("Sven G\u00f6ran Eriksson", "SAMPDORIA", "U.C.", 0x0000FF),
    ManagerClubVisual("Zdenek Zeman", "S.S.", "LAZIO", 0x2CAEFF),
    ManagerClubVisual("Nevio Scala", "PARMA", "A.C.", 0xFFFFFF),
    ManagerClubVisual("Vujadin Boskov", "S.S.C.", "NAPOLI", 0x73BFE3),
    ManagerClubVisual("Carlo Mazzone", "A.S.", "ROMA", 0xCB0000, 0xCB0000),
    ManagerClubVisual("Nedo Sonetti", "TORINO", "CALCIO", 0xC74773),
    ManagerClubVisual("Enrico Catuzzi", "FOGGIA", "CALCIO", 0xFF0000, 0x000000, ribbonRepeatedStripes = true),
    ManagerClubVisual("Luigi Simoni", "CREMONESE", "U.S.", 0xFF0000, 0xCFCFCF, ribbonRepeatedStripes = true),
    ManagerClubVisual("Giuseppe Marchioro", "GENOA", "1893", 0xFF0000, 0x0000FF),
    ManagerClubVisual("Oscar W. Tab\u00e1rez", "CAGLIARI", "CALCIO", 0xFF0000, 0x0000FF),
    ManagerClubVisual("Ottavio Bianchi", "INTER MILANO", "F.C.", 0x0000FF, 0x000000, ribbonRepeatedStripes = true),
    ManagerClubVisual("Enzo Ferrari", "REGGIANA", "A.C.", 0xC74773, 0xC74773),
    ManagerClubVisual("Claudio Ranieri", "A.C.", "FIORENTINA", 0xBF57BB, 0xBF57BB),
    ManagerClubVisual("Giuseppe Materazzi", "A.S.", "BARI", 0xFF0000, 0xFF0000),
    ManagerClubVisual("Mircea Lucescu", "BRESCIA", "CALCIO", 0x0000FF),
    ManagerClubVisual("Mauro Sandreani", "PADOVA", "CALCIO", 0xFFFFFF),
)

internal fun managerClubVisual(club: Int): ManagerClubVisual = clubVisuals[club]
