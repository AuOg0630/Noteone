// SPDX-FileCopyrightText: 2026 AuOg
// SPDX-License-Identifier: GPL-3.0-or-later
//
// This file is part of Noteone, licensed under the GNU General Public
// License v3.0 or later. See the LICENSE file for the full text.

package com.noteone.app.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.noteone.app.core.data.dao.BookDao
import com.noteone.app.core.data.dao.CategoryDao
import com.noteone.app.core.data.dao.TransactionDao
import com.noteone.app.core.data.entity.BookEntity
import com.noteone.app.core.data.entity.CategoryEntity
import com.noteone.app.core.data.entity.TransactionEntity

/**
 * 本地数据库。
 *
 * 两条硬性约束（规范 §7.1 与 §13）：
 * 1. `exportSchema = true`，schema 落在 `app/schemas/`，**必须纳入版本控制**。
 * 2. **禁止 `fallbackToDestructiveMigration()`**。改表必须在 [Migrations] 里追加 `Migration`。
 *
 * DAO 全部 `internal`：跨模块只能通过 `core/data/repository` 下的 Repository 访问。
 */
@Database(
    entities = [
        BookEntity::class,
        TransactionEntity::class,
        CategoryEntity::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun bookDao(): BookDao

    abstract fun transactionDao(): TransactionDao

    abstract fun categoryDao(): CategoryDao

    companion object {
        const val NAME = "noteone.db"

        const val VERSION = 2

        /**
         * v1.8：快捷按钮与分类合并。
         *
         * 原来「快捷按钮」是独立的 `quick_actions` 表，每条记录用 `categoryId` 指向
         * 一个分类——于是用户要建一个按钮，就得先想「它属于哪个分类」，而默认数据里
         * 按钮名又和分类名一字不差，同一件事被拆成了两个概念。
         *
         * 现在 **一个快捷按钮就是一个分类**：分类上多一个 `pinned` 标记表示
         * 「它也在快捷区露脸」。迁移做三件事：
         *
         * 1. 给 `categories` 加 `pinned` 列，默认 0；
         * 2. 把 `quick_actions` 里**未归档**且指向的分类**未归档**的那些，标记成常用
         *    —— 这正是升级前记账页快捷区看到的那几个按钮，用户不会觉得少东西；
         * 3. 删掉 `quick_actions` 表。
         *
         * 用户自定义过的按钮名（比如「早餐」指向「餐饮」）在合并后无法保留名字——
         * 那个名字属于按钮，不属于分类。迁移取的是**分类名**，所以这类用户会看到
         * 「餐饮」而不是「早餐」，但功能与归类完全一致，且不再有重复概念的困惑。
         */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE categories ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    UPDATE categories SET pinned = 1 WHERE archived = 0 AND id IN (
                        SELECT q.categoryId FROM quick_actions q
                        JOIN categories c ON c.id = q.categoryId
                        WHERE q.archived = 0 AND c.archived = 0
                    )
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE IF EXISTS quick_actions")
            }
        }

        /**
         * 迁移列表。
         *
         * 改表示例（**不要**用销毁式迁移）：
         * ```
         * private val MIGRATION_2_3 = object : Migration(2, 3) {
         *     override fun migrate(db: SupportSQLiteDatabase) {
         *         db.execSQL("ALTER TABLE transactions ADD COLUMN tag TEXT")
         *     }
         * }
         * // 然后 version = 3，Migrations += MIGRATION_2_3
         * ```
         */
        val Migrations: Array<Migration> = arrayOf(MIGRATION_1_2)
    }
}
