package com.clobrano.deskclock.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints

/**
 * One row of the agenda. [counts] is false for headers and dividers, which "+N more" skips.
 * [droppable] rows (ended events) are hidden first, from the top, when space runs out.
 */
class FitRow(
    val counts: Boolean = true,
    val droppable: Boolean = false,
    val content: @Composable () -> Unit,
)

/**
 * A column that shows as many rows as fit in its height (no scrolling). When they don't all
 * fit, it first hides droppable rows from the top, replaced by "N earlier", then cuts rows at
 * the bottom, summarised as "+N more". A header left dangling at the bottom is dropped.
 */
@Composable
fun FittingColumn(
    rows: List<FitRow>,
    modifier: Modifier = Modifier,
    earlier: @Composable (Int) -> Unit = {},
    more: @Composable (Int) -> Unit,
) {
    SubcomposeLayout(modifier) { constraints ->
        val child = constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity)
        val measured: List<List<Placeable>> = rows.mapIndexed { i, row ->
            subcompose("row$i", row.content).map { it.measure(child) }
        }
        val heights = measured.map { list -> list.sumOf { it.height } }
        val maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight else Int.MAX_VALUE

        // 1. Hide droppable rows from the top until the rest fits.
        val kept = rows.indices.toMutableList()
        val dropped = mutableListOf<Int>()
        val earlierHeight = if (rows.any { it.droppable }) {
            subcompose("earlierProbe") { earlier(rows.size) }.map { it.measure(child) }.sumOf { it.height }
        } else 0
        fun keptHeight() = kept.sumOf { heights[it] } + if (dropped.isEmpty()) 0 else earlierHeight
        while (keptHeight() > maxHeight) {
            val next = kept.firstOrNull { rows[it].droppable } ?: break
            kept.remove(next)
            dropped += next
        }
        val earlierLabel = if (dropped.isEmpty()) emptyList()
        else subcompose("earlier") { earlier(dropped.size) }.map { it.measure(child) }
        // The label goes where the first hidden row was.
        val labelBefore = dropped.firstOrNull()?.let { first -> kept.firstOrNull { it > first } ?: -1 }

        // 2. If it still doesn't fit, cut rows at the bottom.
        var shown = kept.size
        var footer: List<Placeable> = emptyList()
        if (keptHeight() > maxHeight) {
            val probeHeight = subcompose("probe") { more(rows.size) }
                .map { it.measure(child) }.sumOf { it.height }
            var used = earlierLabel.sumOf { it.height }
            shown = 0
            while (shown < kept.size && used + heights[kept[shown]] + probeHeight <= maxHeight) {
                used += heights[kept[shown]]
                shown++
            }
            while (shown > 0 && !rows[kept[shown - 1]].counts) shown--
            val hidden = kept.drop(shown).count { rows[it].counts }
            if (hidden > 0) footer = subcompose("more") { more(hidden) }.map { it.measure(child) }
        }
        val visible = kept.take(shown)

        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else
            (measured.flatten() + footer + earlierLabel).maxOfOrNull { it.width } ?: 0
        val height = if (constraints.hasBoundedHeight) constraints.maxHeight else
            visible.sumOf { heights[it] } + footer.sumOf { it.height } + earlierLabel.sumOf { it.height }

        layout(width, height) {
            var y = 0
            var labelPlaced = earlierLabel.isEmpty()
            for (i in visible) {
                if (!labelPlaced && i == labelBefore) {
                    earlierLabel.forEach { it.placeRelative(0, y); y += it.height }
                    labelPlaced = true
                }
                measured[i].forEach { it.placeRelative(0, y); y += it.height }
            }
            if (!labelPlaced) earlierLabel.forEach { it.placeRelative(0, y); y += it.height }
            footer.forEach { it.placeRelative(0, y); y += it.height }
        }
    }
}
