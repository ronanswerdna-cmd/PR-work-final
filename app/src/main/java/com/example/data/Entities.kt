package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "scripts")
data class ScriptEntity(
    @PrimaryKey val name: String,
    val title: String,
    val targetSite: String,
    val phase: String,
    val code: String,
    val isEnabled: Boolean = true,
    val isCustom: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "execution_logs",
    indices = [Index(value = ["timestamp"]), Index(value = ["level"])]
)
data class ExecutionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val level: String,
    val source: String,
    val message: String,
    val detail: String? = null
)

@Entity(
    tableName = "blocked_domains",
    indices = [Index(value = ["domain"], unique = true)]
)
data class BlockedDomainEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val domain: String,
    val reason: String,
    val hitCount: Int = 1,
    val lastBlockedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "session_records")
data class SessionRecordEntity(
    @PrimaryKey val siteKey: String,
    val connected: Boolean,
    val username: String?,
    val updatedAt: Long
)
