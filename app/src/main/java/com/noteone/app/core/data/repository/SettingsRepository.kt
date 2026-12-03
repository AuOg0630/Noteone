// SPDX-FileCopyrightText: 2026 AuOg
// SPDX-License-Identifier: GPL-3.0-or-later
//
// This file is part of Noteone, licensed under the GNU General Public
// License v3.0 or later. See the LICENSE file for the full text.

package com.noteone.app.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.noteone.app.core.data.dao.BookDao
import com.noteone.app.core.data.dao.CategoryDao
import com.noteone.app.core.data.model.Direction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 轻量偏好存储（DataStore Preferences）。
 *
 * key 与默认值严格照 `docs/开发规范.md` §7.2。
 */
interface SettingsRepository {

    /**
     * 当前账本 id。
     *
     * **自愈**：存储里的账本已被删除、或从未设置过时，会自动回退到默认账本并写回存储，
     * 所以调用方拿到的一定是一个真实存在的账本 id（除非一个账本都没有，此时为 0）。
     */
    val currentBookId: Flow<Long>

    /** 记账页默认方向，0 = 支出。 */
    val defaultDirection: Flow<Int>

    /** 记账页默认选中的分类，默认「餐饮」。 */
    val lastUsedCategoryId: Flow<Long>

    val budgetEnabled: Flow<Boolean>

    /** 预算金额（分）。 */
    val budgetCents: Flow<Long>

    /** OCR 候选排序是否优先带货币符号的数字，默认开。 */
    val preferCurrencySymbol: Flow<Boolean>

    /** 磁贴首次引导是否已完成。 */
    val tileFirstRunDone: Flow<Boolean>

    /** 记账成功后是否推送「今天第几笔」通知，默认开。 */
    val recordNoticeEnabled: Flow<Boolean>

    /**
     * 汇总页要显示的时间范围预设 key（`ReportPreset.name`）。
     *
     * **空集合 = 全部显示**，与「用户主动隐藏了所有项」区分开——后者会被拒绝写入，
     * 所以页面永远至少有一个 chip 可点。
     */
    val reportPresets: Flow<Set<String>>

    /**
     * 汇总页分类筛选行要显示的分类 id。
     *
     * **空集合 = 全部显示**，同样的口径。分类本身被删掉时不需要清理这份偏好，
     * 页面渲染时按「现有分类 ∩ 偏好集合」取值，多出来的 id 自然不出现。
     */
    val reportCategoryIds: Flow<Set<Long>>

    suspend fun setCurrentBookId(id: Long)

    suspend fun setDefaultDirection(direction: Int)

    suspend fun setLastUsedCategoryId(id: Long)

    suspend fun setBudgetEnabled(enabled: Boolean)

    suspend fun setBudgetCents(cents: Long)

    suspend fun setPreferCurrencySymbol(prefer: Boolean)

    suspend fun setTileFirstRunDone(done: Boolean)

    suspend fun setRecordNoticeEnabled(enabled: Boolean)

    suspend fun setReportPresets(keys: Set<String>)

    suspend fun setReportCategoryIds(ids: Set<Long>)
}

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val bookDao: BookDao,
    private val categoryDao: CategoryDao,
) : SettingsRepository {

    override val currentBookId: Flow<Long> = dataStore.data
        .map { it[Keys.CurrentBookId] }
        .distinctUntilChanged()
        .map { stored -> resolveCurrentBookId(stored) }
        .distinctUntilChanged()

    override val defaultDirection: Flow<Int> = dataStore.data
        .map { it[Keys.DefaultDirection] ?: Direction.Expense }
        .distinctUntilChanged()

    /**
     * 记账页默认选中的分类。
     *
     * 未设置过、或原分类已被归档时，回退到支出侧第一个分类并写回——
     * 因为内置分类里「餐饮」的 `sortOrder` 是 0，这条回退规则正好实现规范 §7.2
     * 「`last_used_category_id` 默认餐饮」。
     */
    override val lastUsedCategoryId: Flow<Long> = dataStore.data
        .map { it[Keys.LastUsedCategoryId] }
        .distinctUntilChanged()
        .map { stored -> resolveLastUsedCategoryId(stored) }
        .distinctUntilChanged()

    override val budgetEnabled: Flow<Boolean> = dataStore.data
        .map { it[Keys.BudgetEnabled] ?: false }
        .distinctUntilChanged()

    override val budgetCents: Flow<Long> = dataStore.data
        .map { it[Keys.BudgetCents] ?: 0L }
        .distinctUntilChanged()

    override val preferCurrencySymbol: Flow<Boolean> = dataStore.data
        .map { it[Keys.PreferCurrencySymbol] ?: true }
        .distinctUntilChanged()

    override val tileFirstRunDone: Flow<Boolean> = dataStore.data
        .map { it[Keys.TileFirstRunDone] ?: false }
        .distinctUntilChanged()

    // 默认开：这是「记完账立刻知道今天第几笔」的默认体验，
    // 真正的拦截点是系统通知权限，不是这里的偏好值。
    override val recordNoticeEnabled: Flow<Boolean> = dataStore.data
        .map { it[Keys.RecordNoticeEnabled] ?: true }
        .distinctUntilChanged()

    override val reportPresets: Flow<Set<String>> = dataStore.data
        .map { prefs -> prefs[Keys.ReportPresets].orEmpty().toSet() }
        .distinctUntilChanged()

    override val reportCategoryIds: Flow<Set<Long>> = dataStore.data
        .map { prefs -> prefs[Keys.ReportCategoryIds].orEmpty().mapNotNull { it.toLongOrNull() }.toSet() }
        .distinctUntilChanged()

    override suspend fun setCurrentBookId(id: Long) {
        dataStore.edit { it[Keys.CurrentBookId] = id }
    }

    override suspend fun setDefaultDirection(direction: Int) {
        dataStore.edit { it[Keys.DefaultDirection] = direction }
    }

    override suspend fun setLastUsedCategoryId(id: Long) {
        dataStore.edit { it[Keys.LastUsedCategoryId] = id }
    }

    override suspend fun setBudgetEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.BudgetEnabled] = enabled }
    }

    override suspend fun setBudgetCents(cents: Long) {
        dataStore.edit { it[Keys.BudgetCents] = cents }
    }

    override suspend fun setPreferCurrencySymbol(prefer: Boolean) {
        dataStore.edit { it[Keys.PreferCurrencySymbol] = prefer }
    }

    override suspend fun setTileFirstRunDone(done: Boolean) {
        dataStore.edit { it[Keys.TileFirstRunDone] = done }
    }

    override suspend fun setRecordNoticeEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.RecordNoticeEnabled] = enabled }
    }

    /**
     * 空集合按「恢复默认（全部显示）」处理，直接清掉这条偏好。
     *
     * 不用空集合表示「一项都不显示」：那样页面上会给用户一个点不出任何东西的
     * 空 chip 行，没有任何补救入口。
     */
    override suspend fun setReportPresets(keys: Set<String>) {
        dataStore.edit { prefs ->
            if (keys.isEmpty()) prefs.remove(Keys.ReportPresets) else prefs[Keys.ReportPresets] = keys
        }
    }

    override suspend fun setReportCategoryIds(ids: Set<Long>) {
        dataStore.edit { prefs ->
            if (ids.isEmpty()) {
                prefs.remove(Keys.ReportCategoryIds)
            } else {
                prefs[Keys.ReportCategoryIds] = ids.map { it.toString() }.toSet()
            }
        }
    }

    /** 存储值失效时回退到默认账本 / 第一个账本，并把回退结果写回，避免每次都重新计算。 */
    private suspend fun resolveCurrentBookId(stored: Long?): Long {
        if (stored != null && stored > 0L && bookDao.getById(stored) != null) return stored
        val fallback = bookDao.getDefault()?.id ?: bookDao.getFirst()?.id ?: 0L
        if (fallback > 0L && fallback != stored) {
            dataStore.edit { it[Keys.CurrentBookId] = fallback }
        }
        return fallback
    }

    /** 存储的分类已被归档 / 不存在时，回退到支出侧第一个分类。 */
    private suspend fun resolveLastUsedCategoryId(stored: Long?): Long {
        if (stored != null && stored > 0L) {
            val category = categoryDao.getById(stored)
            if (category != null && !category.archived) return stored
        }
        val fallback = categoryDao.firstForDirection(Direction.Expense)?.id ?: 0L
        if (fallback > 0L && fallback != stored) {
            dataStore.edit { it[Keys.LastUsedCategoryId] = fallback }
        }
        return fallback
    }

    private object Keys {
        val CurrentBookId = longPreferencesKey("current_book_id")
        val DefaultDirection = intPreferencesKey("default_direction")
        val LastUsedCategoryId = longPreferencesKey("last_used_category_id")
        val BudgetEnabled = booleanPreferencesKey("budget_enabled")
        val BudgetCents = longPreferencesKey("budget_cents")
        val PreferCurrencySymbol = booleanPreferencesKey("prefer_currency_symbol")
        val TileFirstRunDone = booleanPreferencesKey("tile_first_run_done")
        val RecordNoticeEnabled = booleanPreferencesKey("record_notice_enabled")
        val ReportPresets = stringSetPreferencesKey("report_presets")
        val ReportCategoryIds = stringSetPreferencesKey("report_category_ids")
    }
}
