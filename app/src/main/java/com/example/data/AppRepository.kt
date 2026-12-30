package com.example.data

import com.example.domain.AccountSessionState
import com.example.domain.LogLevel
import com.example.domain.SiteTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class AppRepository(
    private val db: AppDatabase,
    val preferences: PreferencesRepository
) {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val scripts: Flow<List<ScriptEntity>> = db.scriptDao().observeAll()
    val logs: Flow<List<ExecutionLogEntity>> = db.executionLogDao().observeRecent()
    val blockedDomains: Flow<List<BlockedDomainEntity>> = db.blockedDomainDao().observeAll()

    val sessionState: Flow<AccountSessionState> = db.sessionDao().observeAll().map { rows ->
        val pr = rows.firstOrNull { it.siteKey == SiteTarget.PR_SOCIAL.name }
        val ig = rows.firstOrNull { it.siteKey == SiteTarget.INSTAGRAM.name }
        AccountSessionState(
            prSocialConnected = pr?.connected == true,
            instagramConnected = ig?.connected == true,
            instagramUsername = ig?.username,
            prSocialVerifiedAt = pr?.updatedAt,
            instagramVerifiedAt = ig?.updatedAt
        )
    }

    fun log(level: LogLevel, source: String, message: String, detail: String? = null) {
        ioScope.launch {
            db.executionLogDao().insert(
                ExecutionLogEntity(
                    level = level.name,
                    source = source,
                    message = message,
                    detail = detail
                )
            )
            db.executionLogDao().trimOldLogs()
        }
    }

    fun recordBlockedDomain(domain: String, reason: String) {
        if (domain.isBlank()) return
        ioScope.launch {
            val existing = db.blockedDomainDao().findByDomain(domain)
            val now = System.currentTimeMillis()
            if (existing == null) {
                db.blockedDomainDao().upsert(
                    BlockedDomainEntity(domain = domain, reason = reason, hitCount = 1, lastBlockedAt = now)
                )
            } else {
                db.blockedDomainDao().upsert(
                    existing.copy(reason = reason, hitCount = existing.hitCount + 1, lastBlockedAt = now)
                )
            }
        }
    }

    suspend fun saveSession(target: SiteTarget, connected: Boolean, username: String? = null) {
        db.sessionDao().upsert(
            SessionRecordEntity(
                siteKey = target.name,
                connected = connected,
                username = username,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getScriptByName(name: String): ScriptEntity? = db.scriptDao().getByName(name)

    suspend fun saveScript(script: ScriptEntity) {
        db.scriptDao().upsert(script.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun toggleScript(name: String, enabled: Boolean) {
        db.scriptDao().setEnabled(name, enabled)
    }

    suspend fun deleteCustomScript(name: String) {
        db.scriptDao().deleteCustom(name)
    }

    suspend fun seedScriptsIfNeeded(defaults: List<ScriptEntity>) {
        db.scriptDao().insertAllIfAbsent(defaults)
    }

    suspend fun clearLogs() {
        db.executionLogDao().clearAll()
    }

    suspend fun clearBlockedDomains() {
        db.blockedDomainDao().clearAll()
    }
}
