// SPDX-FileCopyrightText: 2026 AuOg
// SPDX-License-Identifier: GPL-3.0-or-later
//
// This file is part of Noteone, licensed under the GNU General Public
// License v3.0 or later. See the LICENSE file for the full text.

package com.noteone.app.core.data.db

import androidx.room.withTransaction
import com.noteone.app.core.data.entity.BookEntity
import com.noteone.app.core.data.entity.CategoryEntity
import com.noteone.app.core.data.seed.BuiltInData
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 首次启动初始化 / 清空数据后的重建。
 *
 * 写入两样东西：默认账本「我的账本」、13 个内置分类（其中 8 个同时是快捷区按钮，
 * 由 `BuiltInData.SeedCategory.pinned` 决定）。整个过程在一个事务里，
 * 任一步失败都不会留下半套数据。
 *
 * 幂等：已有数据时直接跳过，所以可以在每次启动时安全调用。
 */
@Singleton
class DatabaseInitializer @Inject constructor(
    private val database: AppDatabase,
) {

    /** 首次启动调用。已有数据时什么也不做。 */
    suspend fun initializeIfNeeded() {
        database.withTransaction {
            val bookDao = database.bookDao()
            if (bookDao.countAll() == 0) {
                insertDefaultBook()
            }
            insertBuiltInCategoriesIfNeeded()
        }
    }

    /**
     * 清空数据后重建（设置页「清空所有数据」用，规范 §6.3）。
     * 调用前请确保三张表已清空。
     */
    suspend fun rebuildDefaults() {
        database.withTransaction {
            insertDefaultBook()
            insertBuiltInCategoriesIfNeeded()
        }
    }

    private suspend fun insertDefaultBook() {
        database.bookDao().insert(
            BookEntity(
                name = BuiltInData.DEFAULT_BOOK_NAME,
                colorKey = BuiltInData.DEFAULT_BOOK_COLOR,
                sortOrder = 0,
                isDefault = true,
                archived = false,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    private suspend fun insertBuiltInCategoriesIfNeeded() {
        val categoryDao = database.categoryDao()
        if (categoryDao.count() > 0) return

        var expenseOrder = 0
        var incomeOrder = 0
        val rows = BuiltInData.categories.map { seed ->
            val order = if (seed.direction == com.noteone.app.core.data.model.Direction.Income) {
                incomeOrder++
            } else {
                expenseOrder++
            }
            CategoryEntity(
                name = seed.name,
                direction = seed.direction,
                colorKey = seed.colorKey,
                sortOrder = order,
                isBuiltin = true,
                archived = false,
                pinned = seed.pinned,
            )
        }
        categoryDao.insertAll(rows)
    }
}
