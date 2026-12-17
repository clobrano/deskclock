package com.clobrano.deskclock.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints

/** One row of the agenda. [counts] is false for headers and dividers, which "+N more" skips. */
class FitRow(val counts: Boolean = true, val content: @Composable () -> Unit)

/**
 * A column that shows as many rows as fit in its height, then "+N more" (no scrolling).
 * A header left dangling at the bottom is dropped.
 */
@Composable
fun FittingColumn(
    rows: List<FitRow>,
    modifier: Modifier = Modifier,
    more: @Composable (Int) -> Unit,
) {
    SubcomposeLayout(modifier) { constraints ->
        val child = constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity)
        val measured: List<List<Placeable>> = rows.mapIndexed { i, row ->
            subcompose("row$i", row.content).map { it.measure(child) }
        }
        val heights = measured.map { list -> list.sumOf { it.height } }
        val maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight else Int.MAX_VALUE

        var shown = rows.size
        var footer: List<Placeable> = emptyList()
        if (heights.sum() > maxHeight) {
            val probeHeight = subcompose("probe") { more(rows.size) }
                .map { it.measure(child) }.sumOf { it.height }
            var used = 0
            shown = 0
            while (shown < rows.size && used + heights[shown] + probeHeight <= maxHeight) {
                used += heights[shown]
                shown++
            }
            while (shown > 0 && !rows[shown - 1].counts) shown--
            val hidden = rows.drop(shown).count { it.counts }
            if (hidden > 0) footer = subcompose("more") { more(hidden) }.map { it.measure(child) }
        }

        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else
            (measured.flatten() + footer).maxOfOrNull { it.width } ?: 0
        val height = if (constraints.hasBoundedHeight) constraints.maxHeight else
            heights.take(shown).sum() + footer.sumOf { it.height }

        layout(width, height) {
            var y = 0
            for (i in 0 until shown) measured[i].forEach { it.placeRelative(0, y); y += it.height }
            footer.forEach { it.placeRelative(0, y); y += it.height }
        }
    }
}
