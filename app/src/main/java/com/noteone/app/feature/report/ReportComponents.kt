// SPDX-FileCopyrightText: 2026 AuOg
// SPDX-License-Identifier: GPL-3.0-or-later
//
// This file is part of Noteone, licensed under the GNU General Public
// License v3.0 or later. See the LICENSE file for the full text.

package com.noteone.app.feature.report

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.noteone.app.R
import com.noteone.app.core.data.model.Category
import com.noteone.app.core.design.AppColor
import com.noteone.app.core.design.AppTheme
import com.noteone.app.core.design.AppType
import com.noteone.app.core.design.Motion
import com.noteone.app.core.design.Radius
import com.noteone.app.core.design.SemanticColor
import com.noteone.app.core.design.SemanticKeys
import com.noteone.app.core.design.Space
import com.noteone.app.core.design.component.CategoryChip
import com.noteone.app.core.design.component.ActionChip
import com.noteone.app.core.design.component.MoneySign
import com.noteone.app.core.design.component.MoneyText
import com.noteone.app.core.design.component.SectionHeader
import com.noteone.app.core.design.component.SelectionChip
import com.noteone.app.core.design.component.TextButtonSmall
import com.noteone.app.core.design.icon.AppIcons

/** 三卡与统计卡片的固定尺寸（规范 §5.3：8dp 圆角、12dp 内边距）。 */
private val StatCardRadius = 8.dp

/** 排行条形与趋势柱的尺寸（规范 §5.3）。 */
private val BarHeight = 8.dp
private val TrendChartHeight = 120.dp
private val TrendBarGap = 8.dp
private val TrendMaxBarWidth = 32.dp
private val TrendMinBarHeight = 2.dp

/** 预算进度条高 4dp（规范 §5.4）。 */
private val BudgetBarHeight = 4.dp

/**
 * 13sp 但**带等宽数字**的金额样式。
 *
 * `AppType.Caption` 是正文样式，没有 `tnum`；规范 §3.3 要求「所有金额与数字」都带
 * 等宽数字，所以这里补上。字号与字重仍然走 token，不新增设计语言。
 */
private val CaptionTabular: TextStyle = AppType.Caption.copy(fontFeatureSettings = "tnum")

/**
 * 页头：标题「汇总」24sp Medium + 右上角「导出」13sp Muted。
 *
 * 24sp 是全站唯一的大标题（规范 §5.3 末条），不要在其他页面对齐这个字号。
 */
@Composable
internal fun ReportHeader(onExport: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = stringResource(R.string.report_title), style = AppType.PageTitle, color = AppColor.Ink)
        TextButtonSmall(text = stringResource(R.string.report_export), onClick = onExport)
    }
}

/**
 * 时间范围 chip 行（规范 §5.3）：`本周 / 最近 7 天 / 本月 / 最近 30 天 / 今年 / 自定义`，横滑。
 *
 * **显示哪几项由用户决定**（[presets] 来自 `ReportUiState.visiblePresets`），
 * 行尾固定一个「筛选」入口用来改这份选择。
 *
 * 用 [SelectionChip]（墨底白字）——**不要给时间范围 chip 套语义色**，
 * 语义色是分类的专属语言。
 *
 * 选中「自定义」后 chip 文字变成 `9.01 – 9.29`。
 */
@Composable
internal fun ReportPresetRow(
    preset: ReportPreset,
    customRangeLabel: String,
    presets: List<ReportPreset>,
    onSelect: (ReportPreset) -> Unit,
    onCustomize: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.S),
    ) {
        items(presets, key = { it.name }) { item ->
            SelectionChip(
                label = if (item == ReportPreset.Custom) {
                    customRangeLabel.ifEmpty { stringResource(R.string.report_range_custom) }
                } else {
                    stringResource(presetLabelRes(item))
                },
                selected = preset == item,
                onClick = { onSelect(item) },
            )
        }
        // 动作 chip 放在最后：静态项在上、动作项在下，行首 key 永远稳定（见 LazyListAlignment）
        item(key = "preset_customize") {
            ActionChip(
                label = stringResource(R.string.report_customize_action),
                iconRes = AppIcons.Sliders,
                onClick = onCustomize,
            )
        }
    }
}

/**
 * 分类筛选行（规范 §5.3）：行首固定「全部」，多选，横滑。
 *
 * - 选中任一分类后「全部」自动取消（即 `selectedIds` 非空）
 * - 点「全部」清空所有选择
 * - **显示哪些分类也由用户决定**（[categories] 由 ViewModel 按偏好过滤好）
 */
@Composable
internal fun ReportCategoryFilterRow(
    categories: List<Category>,
    selectedIds: Set<Long>,
    onSelectAll: () -> Unit,
    onToggle: (Long) -> Unit,
    onCustomize: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.S),
    ) {
        item(key = "all") {
            SelectionChip(
                label = stringResource(R.string.report_filter_all),
                selected = selectedIds.isEmpty(),
                onClick = onSelectAll,
            )
        }
        items(categories, key = { it.id }) { category ->
            CategoryChip(
                name = category.name,
                colorKey = category.colorKey,
                selected = category.id in selectedIds,
                onClick = { onToggle(category.id) },
            )
        }
        item(key = "category_customize") {
            ActionChip(
                label = stringResource(R.string.report_customize_action),
                iconRes = AppIcons.Sliders,
                onClick = onCustomize,
            )
        }
    }
}

/**
 * 三卡：支出 / 收入 / 结余（规范 §5.3）。
 *
 * 结余为负时数字用砖红深色 `#9F2F2D`，为正用 `Ink`。**不做周期对比**（用户已明确否定）。
 */
@Composable
internal fun ReportSummaryCards(summary: ReportSummary, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.M),
    ) {
        StatCard(
            label = stringResource(R.string.common_expense),
            cents = summary.expenseCents,
            modifier = Modifier.weight(1f),
        )
        StatCard(
            label = stringResource(R.string.common_income),
            cents = summary.incomeCents,
            modifier = Modifier.weight(1f),
        )
        StatCard(
            label = stringResource(R.string.report_card_balance),
            cents = summary.balanceCents,
            valueColor = if (summary.balanceCents < 0) {
                SemanticColor.of(SemanticKeys.Red).fg
            } else {
                AppColor.Ink
            },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatCard(
    label: String,
    cents: Long,
    modifier: Modifier = Modifier,
    valueColor: Color = AppColor.Ink,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(StatCardRadius))
            .background(AppColor.Surface)
            .padding(Space.M),
    ) {
        Text(text = label, style = AppType.Label, color = AppColor.Muted)
        Box(modifier = Modifier.height(Space.XS))
        // 卡片宽度只有 1/3 屏，大额必须压成「¥1.23 亿」，否则会截断
        MoneyText(cents = cents, style = AppType.AmountStat, color = valueColor, compact = true)
    }
}

/**
 * 日均支出一行小字：13sp `Muted`。
 *
 * 口径 = 范围内总支出 ÷ 范围内**已过天数（含今天）**，在 `ReportAggregator.summarize` 里算好。
 */
@Composable
internal fun ReportDailyAverageRow(cents: Long, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text = stringResource(R.string.report_daily_average), style = AppType.Caption, color = AppColor.Muted)
        Box(modifier = Modifier.width(Space.XS))
        MoneyText(cents = cents, style = CaptionTabular, color = AppColor.Muted)
    }
}

/**
 * 本月预算进度（规范 §5.4）。
 *
 * 三行：`本月预算 / 已用 68%` → 4dp 进度条 → `剩余 ¥420.00`。
 *
 * 为什么分成三行而不是挤成一行：右侧那串在 13sp 下最长会到
 * 「本月预算　已用 128% · 超出 ¥12,345.67」，328dp 的可用宽度放不下。
 *
 * - 进度条底色 `Line`，进度色 `Ink`；**超支时进度色变砖红深色**，条子画满不溢出
 * - 口径固定**本自然月**，所以标签写死「本月预算」，不跟着上方的时间范围变
 */
@Composable
internal fun BudgetProgressRow(progress: BudgetProgress, modifier: Modifier = Modifier) {
    val over = progress.over
    val accent = if (over) SemanticColor.of(SemanticKeys.Red).fg else AppColor.Ink

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.report_budget_title),
                style = AppType.Caption,
                color = AppColor.Muted,
            )
            Text(
                text = stringResource(R.string.report_budget_percent, progress.percent),
                style = AppType.Caption,
                color = if (over) accent else AppColor.Muted,
            )
        }
        Box(modifier = Modifier.height(Space.S))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(BudgetBarHeight)
                .clip(RoundedCornerShape(Radius.Bar))
                .background(AppColor.Line),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.ratio)
                    .height(BudgetBarHeight)
                    .background(accent),
            )
        }
        Box(modifier = Modifier.height(Space.S))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(
                    if (over) R.string.report_budget_over else R.string.report_budget_remaining,
                ),
                style = AppType.Caption,
                color = AppColor.Muted,
            )
            Box(modifier = Modifier.width(Space.XS))
            MoneyText(
                cents = progress.differenceCents,
                style = CaptionTabular,
                sign = MoneySign.None,
                color = if (over) accent else AppColor.Muted,
            )
        }
    }
}

/**
 * 分类排行（规范 §5.3）。**不套卡片**，直接列表。
 *
 * 条形宽度按**最大值**归一（首条满宽），占比按**总量**算——两个分母不一样，别搞混。
 */
@Composable
internal fun CategoryRankingSection(slices: List<CategorySlice>, modifier: Modifier = Modifier) {
    val progress = remember { Animatable(0f) }
    // 数据变化时重新绘制一遍（400ms，规范 §3.7 的「条形图绘制」）
    LaunchedEffect(slices) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMillis = Motion.Chart, easing = Motion.Ease))
    }

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(text = stringResource(R.string.report_ranking_title))
        slices.forEachIndexed { index, slice ->
            if (index > 0) Box(modifier = Modifier.height(Space.M))
            RankingRow(slice = slice, progress = progress)
        }
    }
}

@Composable
private fun RankingRow(
    slice: CategorySlice,
    progress: Animatable<Float, AnimationVector1D>,
) {
    val label = when {
        slice.categoryId == ReportAggregator.MERGED_CATEGORY_ID -> stringResource(R.string.report_ranking_other)
        slice.name.isEmpty() -> stringResource(R.string.report_uncategorized)
        else -> slice.name
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(text = label, style = AppType.Body, color = AppColor.Ink)
            Spacer(modifier = Modifier.weight(1f))
            MoneyText(cents = slice.amountCents, style = AppType.AmountRow, color = AppColor.Ink)
            Box(modifier = Modifier.width(Space.S))
            Text(
                text = stringResource(R.string.report_share_percent, slice.sharePercent),
                style = AppType.Caption,
                color = AppColor.Muted,
            )
        }
        Box(modifier = Modifier.height(Space.S))
        RankingBar(
            fraction = slice.barFraction,
            // 条形用该分类语义色的**深色字色**（如餐饮 `#9F2F2D`），不用浅底色
            color = SemanticColor.of(slice.colorKey).fg,
            progress = progress,
        )
    }
}

/**
 * 排行条形：高 8dp、4dp 圆角。
 *
 * 宽度用 `drawBehind` 画——只在绘制阶段读动画值，既不触发重组，
 * 也不会像 `Modifier.width` 那样做布局动画（规范红线：禁止动画 width / height）。
 */
@Composable
private fun RankingBar(
    fraction: Float,
    color: Color,
    progress: Animatable<Float, AnimationVector1D>,
    modifier: Modifier = Modifier,
) {
    val radius = with(LocalDensity.current) { Radius.Bar.toPx() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(BarHeight)
            .drawBehind {
                val barWidth = size.width * fraction.coerceIn(0f, 1f) * progress.value
                if (barWidth <= 0f) return@drawBehind
                val corner = minOf(radius, barWidth / 2f, size.height / 2f)
                drawRoundRect(
                    color = color,
                    topLeft = Offset.Zero,
                    size = Size(barWidth, size.height),
                    cornerRadius = CornerRadius(corner, corner),
                )
            },
    )
}

/**
 * 趋势柱状图（规范 §5.3）。**自绘 Compose `Canvas`，不引任何图表库。**
 *
 * - 范围 ≤ 31 天按日一根柱，> 31 天按月一根柱（粒度由 `ReportAggregator.granularityFor` 决定）
 * - 柱色 `Ink`、4dp 圆角、间距 8dp（柱太多时自动收窄，保证柱宽 ≥ 1dp）
 * - **无坐标轴、无网格线**，只在底部两端标注起止日期
 * - 周期未结束不补零到周期末尾：逐桶铺满 `range` 自然就只画到今天
 *
 * ## 点选某根柱子
 *
 * 点一下柱子 → 其余柱子褪成 `Line`、被点的那根保持 `Ink`，同时页面弹出一个底部弹层
 * 显示「这是哪一天 / 当天支出 / 查看这一天的账单」。压暗由弹层自带的遮罩负责。
 *
 * 命中检测与绘制共用 [trendBarLayout]，不会出现「点的和亮的不是同一根」。
 * 点空图（全为 0）时不响应——那种情况下弹层里也没有什么可说的。
 *
 * @param selectedStartMs 当前选中柱子的桶起点；`null` = 没有选中
 * @param onSelect 点中某根柱子。传进来的就是那根柱子的 `TrendPoint`
 */
@Composable
internal fun TrendSection(
    points: List<TrendPoint>,
    startLabel: String,
    endLabel: String,
    modifier: Modifier = Modifier,
    selectedStartMs: Long? = null,
    onSelect: (TrendPoint) -> Unit = {},
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(points) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMillis = Motion.Chart, easing = Motion.Ease))
    }
    val density = LocalDensity.current
    val radius = with(density) { Radius.Bar.toPx() }
    val gapPx = with(density) { TrendBarGap.toPx() }
    val maxBarPx = with(density) { TrendMaxBarWidth.toPx() }
    val minBarPx = with(density) { TrendMinBarHeight.toPx() }

    // 画布宽度要留给点击换算用，所以记在状态里。首帧是 0，此时不响应点击。
    var canvasWidth by remember { mutableFloatStateOf(0f) }

    // 有柱子被选中时，其余柱子褪色，选中的那根保持墨色——这就是「凸显」
    val dimmedColor = AppColor.Line
    val hasSelection = selectedStartMs != null

    // Canvas 是自绘的，默认对读屏软件是一片空白。这里补一条整体描述，
    // 说明这张图是什么、能做什么——Chart 的语义没法逐柱暴露给读屏，给个概括即可。
    val a11yLabel = stringResource(R.string.report_trend_a11y, points.size)

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(text = stringResource(R.string.report_trend_title))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(TrendChartHeight)
                .semantics { contentDescription = a11yLabel }
                .onSizeChanged { canvasWidth = it.width.toFloat() }
                .pointerInput(points, canvasWidth) {
                    if (points.isEmpty() || canvasWidth <= 0f) return@pointerInput
                    detectTapGestures { offset ->
                        val layout = trendBarLayout(canvasWidth, points.size, gapPx, maxBarPx)
                        layout.indexAt(offset.x)?.let { index ->
                            points.getOrNull(index)?.let(onSelect)
                        }
                    }
                },
        ) {
            if (points.isEmpty()) return@Canvas
            val maxCents = points.maxOf { it.amountCents }
            if (maxCents <= 0L) return@Canvas

            val layout = trendBarLayout(size.width, points.size, gapPx, maxBarPx)
            val scale = progress.value

            points.forEachIndexed { index, point ->
                if (point.amountCents <= 0L) return@forEachIndexed
                val ratio = point.amountCents.toFloat() / maxCents.toFloat()
                val barHeight = maxOf(size.height * ratio * scale, minBarPx * scale)
                    .coerceAtMost(size.height)
                if (barHeight <= 0f) return@forEachIndexed
                val corner = minOf(radius, layout.barWidth / 2f, barHeight / 2f)
                drawRoundRect(
                    color = if (hasSelection && point.startMs != selectedStartMs) {
                        dimmedColor
                    } else {
                        AppColor.Ink
                    },
                    topLeft = Offset(layout.leftOf(index), size.height - barHeight),
                    size = Size(layout.barWidth, barHeight),
                    cornerRadius = CornerRadius(corner, corner),
                )
            }
        }
        Box(modifier = Modifier.height(Space.S))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = startLabel, style = AppType.Caption, color = AppColor.Muted)
            Text(text = endLabel, style = AppType.Caption, color = AppColor.Muted)
        }
    }
}

@StringRes
internal fun presetLabelRes(preset: ReportPreset): Int = when (preset) {
    ReportPreset.ThisWeek -> R.string.report_range_week
    ReportPreset.Last7Days -> R.string.report_range_last7
    ReportPreset.ThisMonth -> R.string.report_range_month
    ReportPreset.Last30Days -> R.string.report_range_last30
    ReportPreset.ThisYear -> R.string.report_range_year
    ReportPreset.Custom -> R.string.report_range_custom
}

// ---------------------------------------------------------------------- Preview

private fun previewCategories(): List<Category> = listOf(
    Category(1L, "餐饮", 0, SemanticKeys.Red, 0, true, false),
    Category(2L, "交通", 0, SemanticKeys.Blue, 1, true, false),
    Category(3L, "购物", 0, SemanticKeys.Yellow, 2, true, false),
)

private fun previewSlices(): List<CategorySlice> = listOf(
    CategorySlice(1L, "餐饮", SemanticKeys.Red, 10000, 67, 1f),
    CategorySlice(2L, "交通", SemanticKeys.Blue, 2500, 17, 0.25f),
    CategorySlice(3L, "购物", SemanticKeys.Yellow, 1500, 10, 0.15f),
    CategorySlice(ReportAggregator.MERGED_CATEGORY_ID, "", SemanticKeys.Ink, 1000, 7, 0.1f),
)

@Preview(name = "汇总 / 筛选行与三卡", showBackground = true, backgroundColor = 0xFFFFFFFF)
@Composable
private fun ReportFilterPreview() {
    AppTheme {
        Column(modifier = Modifier.padding(Space.L)) {
            ReportHeader(onExport = {})
            Box(modifier = Modifier.height(Space.L))
            ReportPresetRow(
                preset = ReportPreset.ThisMonth,
                customRangeLabel = "",
                presets = ReportPreset.entries.toList(),
                onSelect = {},
                onCustomize = {},
            )
            Box(modifier = Modifier.height(Space.M))
            ReportCategoryFilterRow(
                categories = previewCategories(),
                selectedIds = setOf(1L, 3L),
                onSelectAll = {},
                onToggle = {},
                onCustomize = {},
            )
            Box(modifier = Modifier.height(Space.L))
            ReportSummaryCards(
                summary = ReportSummary(expenseCents = 15000, incomeCents = 150000, dailyAverageCents = 7500),
            )
            Box(modifier = Modifier.height(Space.M))
            ReportDailyAverageRow(cents = 7500)
        }
    }
}

@Preview(name = "汇总 / 排行与趋势", showBackground = true, backgroundColor = 0xFFFFFFFF)
@Composable
private fun ReportChartPreview() {
    AppTheme {
        Column(modifier = Modifier.padding(Space.L)) {
            ReportSummaryCards(summary = ReportSummary(expenseCents = 15000, incomeCents = 0, dailyAverageCents = 7500))
            Box(modifier = Modifier.height(Space.XXL))
            CategoryRankingSection(slices = previewSlices())
            Box(modifier = Modifier.height(Space.XXL))
            TrendSection(
                points = listOf(
                    TrendPoint(0L, 0L),
                    TrendPoint(1L, 1200L),
                    TrendPoint(2L, 8000L),
                    TrendPoint(3L, 3400L),
                    TrendPoint(4L, 0L),
                    TrendPoint(5L, 5600L),
                    TrendPoint(6L, 2100L),
                    TrendPoint(7L, 9800L),
                ),
                startLabel = "9.01",
                endLabel = "9.29",
            )
        }
    }
}

@Preview(name = "汇总 / 排行空值", showBackground = true, backgroundColor = 0xFFFFFFFF)
@Composable
private fun ReportRankingEmptyPreview() {
    AppTheme {
        Box(modifier = Modifier.padding(Space.L)) {
            CategoryRankingSection(slices = emptyList())
        }
    }
}

/** 选中某根柱子时的状态：其余柱褪成 `Line`，被点的保持墨色。 */
@Preview(name = "汇总 / 趋势选中一根柱", showBackground = true, backgroundColor = 0xFFFFFFFF)
@Composable
private fun ReportTrendSelectedPreview() {
    val points = listOf(
        TrendPoint(0L, 1200L),
        TrendPoint(1L, 3400L),
        TrendPoint(2L, 8000L),
        TrendPoint(3L, 0L),
        TrendPoint(4L, 5600L),
        TrendPoint(5L, 2100L),
    )
    AppTheme {
        Box(modifier = Modifier.padding(Space.L)) {
            TrendSection(
                points = points,
                startLabel = "11.04",
                endLabel = "11.09",
                selectedStartMs = 2L,
            )
        }
    }
}
