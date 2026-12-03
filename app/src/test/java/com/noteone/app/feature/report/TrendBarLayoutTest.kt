// SPDX-FileCopyrightText: 2026 AuOg
// SPDX-License-Identifier: GPL-3.0-or-later
//
// This file is part of Noteone, licensed under the GNU General Public
// License v3.0 or later. See the LICENSE file for the full text.

package com.noteone.app.feature.report

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 趋势图「画在哪」与「点到哪根」的几何计算的单元测试。
 *
 * 这两件事必须是同一套算术，否则会出现「点了 A 柱、亮的是 B 柱」这种极难发现的错位。
 * 所以这里重点验证**点击反解与绘制正解互为逆运算**，而不是只挑几个数对一下。
 */
class TrendBarLayoutTest {

    /** 按绘制逻辑算出第 index 根柱子的中心 x。 */
    private fun TrendBarLayout.centerOf(index: Int): Float = leftOf(index) + barWidth / 2f

    @Test
    fun `柱宽与间距都够时排布居中对齐`() {
        val layout = trendBarLayout(width = 1000f, count = 5, gapPx = 20f, maxBarPx = 60f)

        assertEquals(60f, layout.barWidth, 0.01f)
        assertEquals(20f, layout.spacing, 0.01f)
        // 内容宽 = 5*60 + 4*20 = 380，两侧各留 310
        assertEquals(310f, layout.startX, 0.01f)
    }

    @Test
    fun `柱数很多时柱宽被压到至少 1px 且间距归零`() {
        // 100px 宽塞 200 根：任何间距都会让总宽超过画布
        val layout = trendBarLayout(width = 100f, count = 200, gapPx = 20f, maxBarPx = 60f)

        assertTrue("柱宽应至少 1px，实际 ${layout.barWidth}", layout.barWidth >= 1f)
        assertEquals(0f, layout.spacing, 0.01f)
    }

    @Test
    fun `每根柱子的中心点都能反解回自己`() {
        // 覆盖三种典型规模：一周、一个月、一年（按月）
        listOf(7, 30, 12).forEach { count ->
            val layout = trendBarLayout(width = 1056f, count = count, gapPx = 24f, maxBarPx = 96f)
            repeat(count) { index ->
                val center = layout.centerOf(index)
                assertEquals(
                    "count=$count 第 $index 根柱子的中心应反解回自己",
                    index,
                    layout.indexAt(center),
                )
            }
        }
    }

    @Test
    fun `点在柱子边缘仍算命中该柱`() {
        val layout = trendBarLayout(width = 1000f, count = 5, gapPx = 20f, maxBarPx = 60f)

        repeat(5) { index ->
            val left = layout.leftOf(index)
            val right = left + layout.barWidth
            assertEquals("左边缘", index, layout.indexAt(left))
            assertEquals("右边缘", index, layout.indexAt(right))
        }
    }

    @Test
    fun `点在整排左侧或右侧留白就近归属首尾`() {
        val layout = trendBarLayout(width = 1000f, count = 5, gapPx = 20f, maxBarPx = 60f)

        assertEquals(0, layout.indexAt(0f))
        assertEquals(0, layout.indexAt(layout.startX - 10f))
        assertEquals(4, layout.indexAt(1000f))
        assertEquals(4, layout.indexAt(layout.leftOf(4) + layout.barWidth + 50f))
    }

    @Test
    fun `空图不返回任何下标`() {
        val layout = trendBarLayout(width = 1000f, count = 0, gapPx = 20f, maxBarPx = 60f)

        assertNull(layout.indexAt(500f))
        assertEquals(0f, layout.barWidth, 0.01f)
    }

    @Test
    fun `只有一根柱子时整行都算命中它`() {
        val layout = trendBarLayout(width = 1000f, count = 1, gapPx = 20f, maxBarPx = 60f)

        assertEquals(0, layout.indexAt(0f))
        assertEquals(0, layout.indexAt(500f))
        assertEquals(0, layout.indexAt(1000f))
        assertEquals(60f, layout.barWidth, 0.01f)
    }

    @Test
    fun `柱宽不会超过上限`() {
        // 只有 3 根柱子、画布很宽：不设上限的话每根会胖到 300px
        val layout = trendBarLayout(width = 1000f, count = 3, gapPx = 20f, maxBarPx = 96f)

        assertEquals(96f, layout.barWidth, 0.01f)
        assertTrue("应有居中的左右留白", layout.startX > 0f)
    }
}
