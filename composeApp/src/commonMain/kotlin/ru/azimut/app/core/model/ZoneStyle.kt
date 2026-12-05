package ru.azimut.app.core.model

/**
 * Protected-area styling from the single "zone visibility" slider.
 *
 * At the minimum slider position the layer must still be usable as a border: the fill goes to
 * zero and only the outline is drawn. Moving the slider up fades the fill in and strengthens
 * the outline.
 */
object ZoneStyle {
    const val MIN_SLIDER = 0.1f

    private fun norm(value: Float): Float {
        val raw = (value.coerceIn(MIN_SLIDER, 1f) - MIN_SLIDER) / (1f - MIN_SLIDER)
        return raw.coerceIn(0f, 1f)
    }

    /** 0 at the minimum, up to [MAX_FILL] at 100%. */
    fun fillAlpha(value: Float): Float = norm(value) * MAX_FILL

    /** Always visible: 0.6 at the minimum, 1.0 at 100%. */
    fun lineAlpha(value: Float): Float = 0.6f + 0.4f * norm(value)

    private const val MAX_FILL = 0.55f
}
