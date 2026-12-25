package it.pccalcio.manager.ui

import android.content.res.AssetManager
import android.graphics.Typeface

internal enum class Face(val path: String, val axes: String? = null) {
    LABEL("rajdhani/Rajdhani-Bold.ttf"),
    COPY("rajdhani/Rajdhani-Medium.ttf"),
    HEADING("goldman/Goldman-Regular.ttf"),
    TILE("exo2/Exo2[wght].ttf", "'wght' 500"),
    POSITION("rubik/Rubik[wght].ttf", "'wght' 400"),
    ROLE("rubik/Rubik[wght].ttf", "'wght' 600"),
    MATCHDAY("orbitron/Orbitron[wght].ttf", "'wght' 900"),
    TURN("barlowcondensed/BarlowCondensed-Black.ttf"),
    WORDMARK("barlowcondensed/BarlowCondensed-BlackItalic.ttf"),
    SCORE("chakrapetch/ChakraPetch-Bold.ttf"),
    FIGURE("chakrapetch/ChakraPetch-Regular.ttf"),
}

internal class ManagerType(private val assets: AssetManager) {
    private val faces = mutableMapOf<Face, Typeface>()

    operator fun get(face: Face): Typeface = faces.getOrPut(face) {
        val builder = Typeface.Builder(assets, "visual/fonts/${face.path}")
        face.axes?.let(builder::setFontVariationSettings)
        checkNotNull(builder.build()) { "Unable to load ${face.path}" }
    }
}
