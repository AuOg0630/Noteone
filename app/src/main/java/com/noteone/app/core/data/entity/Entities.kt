// SPDX-FileCopyrightText: 2026 AuOg
// SPDX-License-Identifier: GPL-3.0-or-later
//
// This file is part of Noteone, licensed under the GNU General Public
// License v3.0 or later. See the LICENSE file for the full text.

package com.noteone.app.core.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 表结构定义。依据 `docs/开发规范.md` §7.1。
 *
 * 三条铁律（任何改动都不得违反）：
 * 1. 金额一律以**分**存 `Long`，禁止 `Double` / `Float`。
 * 2. 删除一律**软删除**（`deletedAt`），7 天后由 `PurgeDeletedUseCase` 物理清除。
 * 3. `exportSchema = true`，禁止 `fallbackToDestructiveMigration`；改表必须写 `Migration`。
 */
@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** 语义色 key，用于账本标识色点。取值见 SemanticKeys。 */
    val colorKey: String,
    val sortOrder: Int,
    val isDefault: Boolean,
    val archived: Boolean = false,
    val createdAt: Long,
)

@Entity(
    tableName = "transactions",
    indices = [
        Index("bookId", "occurredAt"),
        Index("categoryId"),
        Index("deletedAt"),
    ],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    /** 恒为正数，方向由 [direction] 决定 */
    val amountCents: Long,
    /** 0 = 支出, 1 = 收入 */
    val direction: Int,
    /** null = 未分类。故意不做外键：分类被「归档」而不是删除，历史记录要能继续显示原分类。 */
    val categoryId: Long?,
    val note: String = "",
    /** 业务时间（epoch millis），可被用户改为过去任意日期（补录） */
    val occurredAt: Long,
    /** 不可变的创建时间 */
    val createdAt: Long,
    val updatedAt: Long,
    /** 0 = 手动, 1 = 磁贴 OCR, 2 = 快捷按钮, 3 = 编辑 */
    val source: Int,
    val currency: String = "CNY",
    /** 软删除标记；撤销 = 置回 null */
    val deletedAt: Long? = null,
    /** OCR 原始文本行，**只存文本不存图像** */
    val recognizedText: String? = null,
)

/**
 * 分类。v1.8 起**分类本身就是快捷按钮**：`quick_actions` 表已删除，
 * 「常用」只是分类上的一个标记位 [pinned]，不再有「按钮 → 所属分类」这层间接关系。
 */
@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** 0 = 仅支出, 1 = 仅收入, 2 = 通用 */
    val direction: Int,
    val colorKey: String,
    val sortOrder: Int,
    val isBuiltin: Boolean,
    val archived: Boolean = false,
    /**
     * 是否出现在快捷区（记账页悬浮面板的快捷按钮行、汇总页的分类筛选行等）。
     *
     * 已有独立 `sortOrder`，所以快捷区**不需要第二套顺序**：`pinned` 项按
     * `sortOrder` 升序排出来就是快捷区顺序。反过来「排序只在分类管理页做」，
     * 不会出现两处顺序互相打架。
     *
     * `defaultValue` 必须写上：`ALTER TABLE ... ADD COLUMN ... DEFAULT 0` 的迁移
     * 会让实际表带上这个默认值，而 Room 打开数据库时会逐列比对期望结构，
     * 少了这一句就会报「迁移不正确」。
     */
    @ColumnInfo(defaultValue = "0")
    val pinned: Boolean = false,
)
