// SPDX-FileCopyrightText: 2026 AuOg
// SPDX-License-Identifier: GPL-3.0-or-later
//
// This file is part of Noteone, licensed under the GNU General Public
// License v3.0 or later. See the LICENSE file for the full text.

// `AppBottomSheet` 的签名里有 M3 的 `SheetState`（实验 API），所以调用方也要 opt-in。
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.noteone.app.feature.report

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.noteone.app.R
import com.noteone.app.core.common.DateFormats
import com.noteone.app.core.data.model.Category
import com.noteone.app.core.design.AppColor
import com.noteone.app.core.design.AppTheme
import com.noteone.app.core.design.AppType
import com.noteone.app.core.design.Dimension
import com.noteone.app.core.design.Radius
import com.noteone.app.core.design.Space
import com.noteone.app.core.design.component.AppBottomSheet
import com.noteone.app.core.design.component.CategoryChip
import com.noteone.app.core.design.component.MoneyText
import com.noteone.app.core.design.component.PrimaryButton
import com.noteone.app.core.design.component.SecondaryButton
import com.noteone.app.core.design.component.SelectionChip
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** 允许指定的最早日期。 */
private const val FIRST_YEAR = 2000

/** 选择器三列的高度与单格高度。 */
private val PickerHeight = 200.dp
private val PickerItemHeight = 40.dp

/** 显示项弹层每行放几个 chip。 */
private const val CHIP_COLUMNS = 3

/** 正在编辑范围的哪一端。 */
private enum class RangeEnd { Start, End }

/**
 * 自定义时间范围弹层（规范 §5.3、任务书 §2.2）。
 *
 * 结构：`起始日` / `结束日` 两个可点的输入格 + 一个年 / 月 / 日三列选择器 + 确定 / 取消。
 *
 * 两个刻意的决定：
 *
 * 1. **自绘日期选择器，不用 Material3 `DatePicker`**。M3 的选择器自带一整套 Material 视觉语言
 *    （圆形选中态、大标题、模式切换），要覆盖到符合本项目规范需要重写几十个颜色槽；
 *    规范 §2.1 又明确要求「不使用 M3 默认配色 / 默认圆角 / 默认高程」。自绘版还顺手把未来日期排除了。
 *    （B 在账单页编辑面板里同样是自绘；那份在 `feature.ledger` 包里，不跨包引用。）
 * 2. **只有一个弹层**：切换「编辑起始日 / 编辑结束日」用格子的选中态，
 *    而不是在弹层上再叠一层日期选择器——两层 `ModalBottomSheet` 叠加的观感没有验证过，
 *    没必要冒这个风险。
 *
 * 日期上限是**今天**：未来还没有记录，允许选只会得到一个空范围。
 */
@Composable
internal fun CustomRangeSheet(
    initialStart: LocalDate,
    initialEnd: LocalDate,
    onConfirm: (LocalDate, LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val today = LocalDate.now()
    var start by remember { mutableStateOf(normalize(initialStart, today)) }
    var end by remember { mutableStateOf(normalize(initialEnd, today)) }
    var active by remember { mutableStateOf(RangeEnd.Start) }

    AppBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = stringResource(R.string.report_custom_title),
            style = AppType.SectionTitle,
            color = AppColor.Ink,
        )
        Box(modifier = Modifier.height(Space.M))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.S),
        ) {
            RangeField(
                label = stringResource(R.string.report_custom_start),
                date = start,
                selected = active == RangeEnd.Start,
                onClick = { active = RangeEnd.Start },
                modifier = Modifier.weight(1f),
            )
            RangeField(
                label = stringResource(R.string.report_custom_end),
                date = end,
                selected = active == RangeEnd.End,
                onClick = { active = RangeEnd.End },
                modifier = Modifier.weight(1f),
            )
        }
        Box(modifier = Modifier.height(Space.L))
        DateColumns(
            date = if (active == RangeEnd.Start) start else end,
            onChange = { picked ->
                if (active == RangeEnd.Start) start = picked else end = picked
            },
        )
        Box(modifier = Modifier.height(Space.L))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.M)) {
            SecondaryButton(
                text = stringResource(R.string.report_custom_cancel),
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            PrimaryButton(
                text = stringResource(R.string.report_custom_confirm),
                // 两端顺序这里换一次（chip 文案立刻正确），TimeRanges.resolve() 里还会再归一化一次
                onClick = { onConfirm(minOf(start, end), maxOf(start, end)) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 起始日 / 结束日输入格。选中态用 1dp 墨色边框，未选中用 1dp 分割线色。 */
@Composable
private fun RangeField(
    label: String,
    date: LocalDate,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(Radius.Input)
    Column(
        modifier = modifier
            .clip(shape)
            .background(AppColor.Canvas)
            .border(Dimension.Divider, if (selected) AppColor.Ink else AppColor.Line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = Space.M, vertical = Space.S),
    ) {
        Text(text = label, style = AppType.Label, color = AppColor.Muted)
        Box(modifier = Modifier.height(Space.XS))
        Text(text = DateFormats.isoDate(date), style = AppType.Body, color = AppColor.Ink)
    }
}

/**
 * 年 / 月 / 日三列。列里**不出现未来日期**（月列只到当月，日列只到当天），
 * 所以点任何一格都落在合法范围内，不需要额外的校验提示。
 */
@Composable
private fun DateColumns(date: LocalDate, onChange: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    val shown = normalize(date, today)
    val monthUpper = if (shown.year == today.year) today.monthValue else 12
    val dayUpper = if (shown.year == today.year && shown.monthValue == today.monthValue) {
        today.dayOfMonth
    } else {
        shown.lengthOfMonth()
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.S),
    ) {
        PickerColumn(
            header = stringResource(R.string.report_date_year),
            values = (FIRST_YEAR..today.year).toList(),
            selected = shown.year,
            onSelect = { year ->
                onChange(normalize(safeDate(year, shown.monthValue, shown.dayOfMonth), today))
            },
            modifier = Modifier.weight(1.4f),
        )
        PickerColumn(
            header = stringResource(R.string.report_date_month),
            values = (1..monthUpper).toList(),
            selected = shown.monthValue,
            onSelect = { month ->
                onChange(normalize(safeDate(shown.year, month, shown.dayOfMonth), today))
            },
            modifier = Modifier.weight(1f),
        )
        PickerColumn(
            header = stringResource(R.string.report_date_day),
            values = (1..dayUpper).toList(),
            selected = shown.dayOfMonth,
            onSelect = { day ->
                onChange(normalize(LocalDate.of(shown.year, shown.monthValue, day), today))
            },
            modifier = Modifier.weight(1f),
        )
    }
}

/** 一列可滚的数字（年 / 月 / 日）。点一下就选中。 */
@Composable
private fun PickerColumn(
    header: String,
    values: List<Int>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = values.indexOf(selected).coerceAtLeast(0),
    )
    Column(modifier = modifier) {
        Text(
            text = header,
            style = AppType.Label,
            color = AppColor.Muted,
            modifier = Modifier.fillMaxWidth(),
        )
        Box(modifier = Modifier.height(Space.S))
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .height(PickerHeight),
            state = listState,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(items = values, key = { it }) { value ->
                val current = value == selected
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(PickerItemHeight)
                        .clickable { onSelect(value) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = value.toString(),
                        style = AppType.Body.copy(
                            fontWeight = if (current) FontWeight.Medium else FontWeight.Normal,
                        ),
                        color = if (current) AppColor.Ink else AppColor.Muted,
                    )
                }
            }
        }
    }
}

/** 构造一个日期，日期超出该月天数时夹到月末（避免 `LocalDate.of` 抛异常，例如 2 月 29 日）。 */
private fun safeDate(year: Int, month: Int, day: Int): LocalDate {
    val length = YearMonth.of(year, month).lengthOfMonth()
    return LocalDate.of(year, month, day.coerceIn(1, length))
}

/** 把日期夹进 `[2000-01-01, today]`，并保证月 / 日仍然合法。 */
private fun normalize(date: LocalDate, today: LocalDate): LocalDate {
    val year = date.year.coerceIn(FIRST_YEAR, today.year)
    val month = date.monthValue.coerceIn(1, if (year == today.year) today.monthValue else 12)
    val upperDay = if (year == today.year && month == today.monthValue) {
        today.dayOfMonth
    } else {
        YearMonth.of(year, month).lengthOfMonth()
    }
    return LocalDate.of(year, month, date.dayOfMonth.coerceIn(1, upperDay))
}

@Preview(name = "汇总 / 自定义时间范围", showBackground = true, backgroundColor = 0xFFFFFFFF)
@Composable
private fun CustomRangeSheetPreview() {
    AppTheme {
        AppBottomSheet(onDismissRequest = {}) {
            Text(
                text = "自定义时间范围",
                style = AppType.SectionTitle,
                color = AppColor.Ink,
            )
            Box(modifier = Modifier.height(Space.M))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Space.S),
            ) {
                RangeField("起始日", LocalDate.of(2026, 9, 1), true, {}, Modifier.weight(1f))
                RangeField("结束日", LocalDate.of(2026, 9, 29), false, {}, Modifier.weight(1f))
            }
        }
    }
}

/**
 * 汇总页「显示哪些 chip」的设置弹层。
 *
 * 两行 chip 的显示项都归这里管：上半是时间范围，下半是分类筛选。勾选即生效
 * （不做「确定 / 取消」——这是个纯展示偏好，即时反馈比多一次点击值当），
 * 点「恢复默认」把两项都清回全选。
 *
 * **不允许清空**：一个都不选时 chip 行会变成空的，用户在那里找不到任何入口
 * 再点回来。所以至少留一项，最后一项的点击被忽略。
 */
@Composable
internal fun ReportChipsSheet(
    presets: List<ReportPreset>,
    visiblePresets: Set<ReportPreset>,
    categories: List<Category>,
    visibleCategoryIds: Set<Long>,
    onTogglePreset: (ReportPreset) -> Unit,
    onToggleCategory: (Long) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = stringResource(R.string.report_customize_title),
            style = AppType.SectionTitle,
            color = AppColor.Ink,
        )
        Box(modifier = Modifier.height(Space.S))
        Text(
            text = stringResource(R.string.report_customize_body),
            style = AppType.Caption,
            color = AppColor.Muted,
        )

        ChipGroupLabel(text = stringResource(R.string.report_customize_presets))
        ChipToggleWrap(
            labels = presets.map { stringResource(presetLabelRes(it)) },
            selectedIndices = presets.indices.filter { presets[it] in visiblePresets }.toSet(),
            onToggle = { index -> onTogglePreset(presets[index]) },
            colors = presets.map { null },
        )

        ChipGroupLabel(text = stringResource(R.string.report_customize_categories))
        if (categories.isEmpty()) {
            Text(
                text = stringResource(R.string.report_empty),
                style = AppType.Caption,
                color = AppColor.Faint,
            )
        } else {
            ChipToggleWrap(
                labels = categories.map { it.name },
                selectedIndices = categories.indices
                    .filter { categories[it].id in visibleCategoryIds }
                    .toSet(),
                onToggle = { index -> onToggleCategory(categories[index].id) },
                colors = categories.map { it.colorKey },
            )
        }

        Box(modifier = Modifier.height(Space.XL))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.M)) {
            SecondaryButton(
                text = stringResource(R.string.report_customize_reset),
                onClick = onReset,
                modifier = Modifier.weight(1f),
            )
            PrimaryButton(
                text = stringResource(R.string.report_customize_done),
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 弹层内的分组小标题。 */
@Composable
private fun ChipGroupLabel(text: String) {
    Text(
        text = text,
        style = AppType.Caption,
        color = AppColor.Muted,
        modifier = Modifier.padding(top = Space.L, bottom = Space.S),
    )
}

/**
 * 点开趋势柱后的详情弹层。
 *
 * 回答三件事：**这是哪天 / 那天花了多少 / 去看那天的明细**。
 *
 * 时间范围 > 31 天时图表按月聚合，此时标题是「2026 年 11 月」，按钮是「查看这个月的账单」；
 * 按日聚合时说「11 月 4 日 周二」，按钮是「查看这一天的账单」。
 *
 * 金额为 0 的桶（那天没花钱）照样能点开——写一句「这天没有支出」比点了没反应更好，
 * 而且「跳过去看看那天到底记了什么（比如只有收入）」本身也是合理需求。
 */
@Composable
internal fun TrendBarSheet(
    point: TrendPoint,
    granularity: Granularity,
    onJump: () -> Unit,
    onDismiss: () -> Unit,
) {
    val date = DateFormats.toLocalDate(point.startMs)
    val isDaily = granularity == Granularity.DAILY

    AppBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = if (isDaily) {
                stringResource(R.string.report_bar_day_title, DateFormats.monthDay(point.startMs), weekdayName(date))
            } else {
                DateFormats.yearMonth(date)
            },
            style = AppType.SectionTitle,
            color = AppColor.Ink,
        )
        Box(modifier = Modifier.height(Space.L))

        Text(
            text = stringResource(R.string.report_bar_amount_label),
            style = AppType.Caption,
            color = AppColor.Muted,
        )
        Box(modifier = Modifier.height(Space.XS))
        MoneyText(cents = point.amountCents, style = AppType.AmountStat, color = AppColor.Ink)
        if (point.amountCents <= 0L) {
            Box(modifier = Modifier.height(Space.XS))
            Text(
                text = stringResource(
                    if (isDaily) R.string.report_bar_empty_day else R.string.report_bar_empty_month,
                ),
                style = AppType.Caption,
                color = AppColor.Faint,
            )
        }

        Box(modifier = Modifier.height(Space.XL))
        PrimaryButton(
            text = stringResource(
                if (isDaily) R.string.report_bar_jump_day else R.string.report_bar_jump_month,
            ),
            onClick = onJump,
        )
        Box(modifier = Modifier.height(Space.S))
        SecondaryButton(text = stringResource(R.string.report_bar_close), onClick = onDismiss)
    }
}

/** `周二` 这类星期名。用 `DayOfWeek` 序号取，避免再引一套 Locale 相关的格式化。 */
private fun weekdayName(date: LocalDate): String =
    "周" + when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> "一"
        DayOfWeek.TUESDAY -> "二"
        DayOfWeek.WEDNESDAY -> "三"
        DayOfWeek.THURSDAY -> "四"
        DayOfWeek.FRIDAY -> "五"
        DayOfWeek.SATURDAY -> "六"
        DayOfWeek.SUNDAY -> "日"
    }

/**
 * 可多选的 chip 网格。每行放 3 个，`weight(1f)` 均分。
 *
 * `colors` 与 `labels` 一一对应：分类用语义色（与筛选行一致），时间范围传 `null` 走墨色。
 */
@Composable
private fun ChipToggleWrap(
    labels: List<String>,
    selectedIndices: Set<Int>,
    onToggle: (Int) -> Unit,
    colors: List<String?>,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        labels.indices.chunked(CHIP_COLUMNS).forEach { rowIndices ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Space.S),
                horizontalArrangement = Arrangement.spacedBy(Space.S),
            ) {
                rowIndices.forEach { index ->
                    val selected = index in selectedIndices
                    val colorKey = colors[index]
                    val modifier = Modifier.weight(1f)
                    if (colorKey != null) {
                        CategoryChip(
                            name = labels[index],
                            colorKey = colorKey,
                            selected = selected,
                            onClick = { onToggle(index) },
                            modifier = modifier,
                        )
                    } else {
                        SelectionChip(
                            label = labels[index],
                            selected = selected,
                            onClick = { onToggle(index) },
                            modifier = modifier,
                        )
                    }
                }
                repeat(CHIP_COLUMNS - rowIndices.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
