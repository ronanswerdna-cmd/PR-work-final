package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScriptDao {
    @Query("SELECT * FROM scripts ORDER BY phase ASC, name ASC")
    fun observeAll(): Flow<List<ScriptEntity>>

    @Query("SELECT * FROM scripts WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): ScriptEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(script: ScriptEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIfAbsent(scripts: List<ScriptEntity>)

    @Query("UPDATE scripts SET isEnabled = :enabled, updatedAt = :now WHERE name = :name")
    suspend fun setEnabled(name: String, enabled: Boolean, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM scripts WHERE name = :name AND isCustom = 1")
    suspend fun deleteCustom(name: String)
}

@Dao
interface ExecutionLogDao {
    @Query("SELECT * FROM execution_logs ORDER BY timestamp DESC LIMIT 400")
    fun observeRecent(): Flow<List<ExecutionLogEntity>>

    @Insert
    suspend fun insert(log: ExecutionLogEntity)

    @Query("DELETE FROM execution_logs")
    suspend fun clearAll()

    @Query("DELETE FROM execution_logs WHERE id NOT IN (SELECT id FROM execution_logs ORDER BY timestamp DESC LIMIT 600)")
    suspend fun trimOldLogs()
}

@Dao
interface BlockedDomainDao {
    @Query("SELECT * FROM blocked_domains ORDER BY lastBlockedAt DESC LIMIT 200")
    fun observeAll(): Flow<List<BlockedDomainEntity>>

    @Query("SELECT * FROM blocked_domains WHERE domain = :domain LIMIT 1")
    suspend fun findByDomain(domain: String): BlockedDomainEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: BlockedDomainEntity)

    @Query("DELETE FROM blocked_domains")
    suspend fun clearAll()
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM session_records")
    fun observeAll(): Flow<List<SessionRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: SessionRecordEntity)
}
