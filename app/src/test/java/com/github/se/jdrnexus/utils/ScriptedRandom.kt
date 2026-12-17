// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import kotlin.random.Random

/**
 * [Random] that gives the [faces] it is built with, in order, from `nextInt(from, until)`, and
 * records the ranges it was asked for, so a dice test knows exactly what each die rolled.
 */
class ScriptedRandom(vararg faces: Int) : Random() {
  private val faces = ArrayDeque(faces.toList())

  /** Every range asked for, in order. */
  val requestedRanges = mutableListOf<IntRange>()

  override fun nextBits(bitCount: Int): Int = error("Only nextInt(from, until) is scripted")

  override fun nextInt(from: Int, until: Int): Int {
    requestedRanges += from until until
    return faces.removeFirst()
  }
}
