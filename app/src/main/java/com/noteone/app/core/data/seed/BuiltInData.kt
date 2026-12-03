// SPDX-FileCopyrightText: 2026 AuOg
// SPDX-License-Identifier: GPL-3.0-or-later
//
// This file is part of Noteone, licensed under the GNU General Public
// License v3.0 or later. See the LICENSE file for the full text.

package com.noteone.app.core.data.seed

import com.noteone.app.core.data.model.CategoryScope
import com.noteone.app.core.data.model.Direction
import com.noteone.app.core.design.SemanticKeys

/**
 * 内置数据与业务上限。
 *
 * 这里是**唯一**的内置数据来源：首次启动写入用它，设置页「清空所有数据」后重建也用它。
 * 依据 `docs/开发规范.md` §7.3 / §7.4 / §7.5。
 */
object BuiltInData {

    // ------------------------------------------------------------------ 上限

    /** 账本数量上限。 */
    const val MAX_BOOKS = 10

    /** 备注字数上限（输入框硬限，超出不响应）。 */
    const val NOTE_MAX_LENGTH = 100

    /** 分类名 / 账本名字数上限。 */
    const val NAME_MAX_LENGTH = 10

    /** 软删除记录的保留天数，超过后由 `PurgeDeletedUseCase` 物理清除。 */
    const val SOFT_DELETE_RETENTION_DAYS = 7L

    /** 撤销窗口。 */
    const val UNDO_WINDOW_MS = 2500L

    // ------------------------------------------------------------------ 账本

    const val DEFAULT_BOOK_NAME = "我的账本"
    const val DEFAULT_BOOK_COLOR = SemanticKeys.Stone

    // ------------------------------------------------------------------ 分类

    /**
     * 内置分类。[pinned] 表示它同时是快捷区的一个按钮——
     * v1.8 起「快捷按钮」不再是独立概念，一个按钮就是一个分类。
     */
    data class SeedCategory(
        val name: String,
        /** 0 = 仅支出, 1 = 仅收入, 2 = 通用 */
        val direction: Int,
        val colorKey: String,
        val pinned: Boolean = false,
    )

    /** 8 个内置支出分类，前 7 个默认在快捷区。 */
    val expenseCategories: List<SeedCategory> = listOf(
        SeedCategory("餐饮", CategoryScope.ExpenseOnly, SemanticKeys.Red, pinned = true),
        SeedCategory("交通", CategoryScope.ExpenseOnly, SemanticKeys.Blue, pinned = true),
        SeedCategory("购物", CategoryScope.ExpenseOnly, SemanticKeys.Yellow, pinned = true),
        SeedCategory("居住", CategoryScope.ExpenseOnly, SemanticKeys.Green, pinned = true),
        SeedCategory("娱乐", CategoryScope.ExpenseOnly, SemanticKeys.Purple, pinned = true),
        SeedCategory("学习", CategoryScope.ExpenseOnly, SemanticKeys.Clay, pinned = true),
        SeedCategory("医疗", CategoryScope.ExpenseOnly, SemanticKeys.Stone, pinned = true),
        SeedCategory("其他", CategoryScope.ExpenseOnly, SemanticKeys.Ink),
    )

    /** 5 个内置收入分类，「生活费」默认在快捷区。 */
    val incomeCategories: List<SeedCategory> = listOf(
        SeedCategory("生活费", CategoryScope.IncomeOnly, SemanticKeys.Green, pinned = true),
        SeedCategory("兼职", CategoryScope.IncomeOnly, SemanticKeys.Blue),
        SeedCategory("奖学金", CategoryScope.IncomeOnly, SemanticKeys.Yellow),
        SeedCategory("红包", CategoryScope.IncomeOnly, SemanticKeys.Red),
        SeedCategory("其他", CategoryScope.IncomeOnly, SemanticKeys.Ink),
    )

    /** 全部 13 个内置分类。 */
    val categories: List<SeedCategory> get() = expenseCategories + incomeCategories
}
