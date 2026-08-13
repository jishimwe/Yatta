package com.jpishimwe.yatta.ui.designsystem

/** Unicode FIRST STRONG ISOLATE — opens a run whose direction is read from its own content. */
private const val FSI = '⁨'

/** Unicode POP DIRECTIONAL ISOLATE — closes the innermost isolate. */
private const val PDI = '⁩'

/**
 * Wraps a value so it keeps its own direction when dropped into a sentence.
 *
 * Without this, a size like `508 MB` interpolated into an RTL paragraph comes apart: the Unicode
 * bidi algorithm treats the digits as a neutral run, reorders them relative to the surrounding text,
 * and renders `MB · rebuilds as you read ٥٠٨` — a unit with no number beside it and a stray numeral
 * at the far margin (#46). An isolate makes the whole value one indivisible neutral-weight atom, so
 * it moves as a unit and its insides stay in their own order.
 *
 * **First-strong**, not a forced LTR isolate: the direction is taken from the value's own first
 * strong character, so a Latin `508 MB` reads left-to-right while a value that is genuinely RTL
 * still reads right-to-left. Forcing a direction would only move the bug.
 *
 * Two things want isolating, for the same reason:
 * - a **value interpolated into prose** — a size, a path, a relative time — so it cannot be torn off
 *   the words it qualifies;
 * - a whole **short self-contained label** that mixes text, punctuation and a number, such as
 *   `Resume · p. 5`. Its trailing digit is a neutral, so an RTL container is free to fling it to the
 *   far margin and render `٥ .Resume · p`. Isolating the label makes it one first-strong run that
 *   lays itself out in its own direction inside the mirrored container.
 *
 * Apply at the point of **use**, never inside the formatter itself — these are invisible control
 * characters, and a formatter's output is also compared, tested and logged, where they have no
 * business being.
 */
fun bidiIsolate(value: String): String = "$FSI$value$PDI"
