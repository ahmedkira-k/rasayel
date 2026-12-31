package io.github.ahmedkirak.rasayel

/**
 * Verse text that will be drawn with a font we don't choose: the notification, and whatever app
 * a verse is shared to as text. (The app, the pop-up and the share pictures use Amiri Quran.)
 *
 * Some phone fonts (seen on Samsung) draw lam-lam-heh as one ready-made «لله» shape and then put
 * the shadda and fatha of the second lam on the heh. A zero width joiner before the heh keeps the
 * font from using that shape; it has no width and the letters still join.
 *
 * Only for text on its way out. Never store the result, compare it or look a verse up by it.
 */
object SystemFont {
    const val ZWJ = '\u200D'
    private const val MARKS = "[\u064B-\u0652\u0670]*"
    private val LAM_LAM_BEFORE_HEH = Regex("\u0644$MARKS\u0644\u0651\u064E(?=\u0647)")

    fun verse(text: String): String = LAM_LAM_BEFORE_HEH.replace(text) { it.value + ZWJ }
}
