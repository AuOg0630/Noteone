// SPDX-FileCopyrightText: 2026 AuOg
// SPDX-License-Identifier: GPL-3.0-or-later
//
// This file is part of Noteone, licensed under the GNU General Public
// License v3.0 or later. See the LICENSE file for the full text.

package com.noteone.app.feature.report

import kotlin.math.roundToInt

/**
 * 趋势图里一根柱子占的水平位置。
 *
 * ## 为什么单独抽出来
 *
 * 「画在哪」和「点到了哪根」必须是**同一套算术**。以前绘制公式写死在 `Canvas` 的
 * `DrawScope` 里，点击要再写一遍就会有两份实现，稍改一个数就错位——看起来点了 A 柱、
 * 高亮的却是 B 柱，这种 bug 极难发现。抽成纯函数后两边共用，还能直接单测。
 *
 * @param barWidth 柱宽（像素）
 * @param spacing 柱间距（像素）。柱太多时为 0，柱宽也会被压到 1px 以上
 * @param startX 整排柱子起点（像素）。柱子按总宽居中，所以左边可能有一段留白
 */
internal data class TrendBarLayout(
    val barWidth: Float,
    val spacing: Float,
    val startX: Float,
    val count: Int,
) {
    /** 相邻两根柱子中心的距离。 */
    private val pitch: Float get() = barWidth + spacing

    /** 第 [index] 根柱子的左边缘。 */
    fun leftOf(index: Int): Float = startX + index * pitch

    /**
     * 点击横坐标 → 柱子下标；空图返回 `null`。
     *
     * ### 为什么按「最近的柱子」而不是「柱子本身」
     *
     * 30 根柱子时每根只有约 12dp 宽，而柱子本身可能只有 2dp 高（那天几乎没花钱）。
     * 让用户去戳一条 12dp × 2dp 的细线是不可能点中的，所以**横向按整列算、纵向全高**：
     * 只要点在这一列的范围内就算命中。这也是绝大多数图表库的做法。
     *
     * 点在整排柱子左侧/右侧的留白里时，就近归到第一根/最后一根——比什么都不发生更好，
     * 用户至少能得到反馈。
     */
    fun indexAt(x: Float): Int? {
        if (count <= 0) return null
        if (count == 1) return 0
        // 柱子中心是 startX + i * pitch + barWidth / 2，反解出 i 再四舍五入
        val raw = (x - startX - barWidth / 2f) / pitch
        return raw.roundToInt().coerceIn(0, count - 1)
    }
}

/**
 * 按可用宽度算出柱宽、间距与起点，与 `Canvas` 里的绘制逻辑逐字对应。
 *
 * @param width 画布宽（像素）
 * @param count 桶数（按日 = 天数，按月 = 月数）
 * @param gapPx 期望间距（8dp 换算成像素）
 * @param maxBarPx 柱宽上限（32dp 换算成像素），柱少时不让柱子变得又粗又钝
 */
internal fun trendBarLayout(
    width: Float,
    count: Int,
    gapPx: Float,
    maxBarPx: Float,
): TrendBarLayout {
    if (count <= 0) return TrendBarLayout(0f, 0f, 0f, 0)
    // 间距要先给柱宽让位：柱数一多，(width - count) / (count - 1) 会把间距压到很小甚至 0
    val spacing = if (count > 1) {
        minOf(gapPx, (width - count) / (count - 1)).coerceAtLeast(0f)
    } else {
        0f
    }
    val barWidth = minOf(
        ((width - spacing * (count - 1)) / count).coerceAtLeast(1f),
        maxBarPx,
    )
    val contentWidth = barWidth * count + spacing * (count - 1)
    val startX = (width - contentWidth) / 2f
    return TrendBarLayout(barWidth, spacing, startX, count)
}
