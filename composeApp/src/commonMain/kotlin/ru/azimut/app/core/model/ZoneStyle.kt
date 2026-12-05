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

    /** Exactly 0 at the minimum, up to [MAX_FILL] (a light tint) at 100%. */
    fun fillAlpha(value: Float): Float = norm(value) * MAX_FILL

    /** Always visible: 0.5 at the minimum, 0.85 at 100% — enough for a border, no solid look. */
    fun lineAlpha(value: Float): Float = 0.5f + 0.35f * norm(value)

    /** 0.11 ≈ 20% of the 0.55 that used to be the maximum: a hint of tint, never a cover. */
    private const val MAX_FILL = 0.11f
}
