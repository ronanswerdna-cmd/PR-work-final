package com.example.service

import android.content.Context
import com.example.data.AppRepository
import com.example.data.ScriptEntity
import com.example.domain.SiteTarget
import org.json.JSONObject
import org.json.JSONTokener

class ScriptAssetLoader(
    private val context: Context,
    private val repository: AppRepository
) {
    suspend fun seedCatalog() {
        val entities = REQUIRED_SCRIPTS.map { meta ->
            val raw = readAssetOrEmpty(meta.name)
            ScriptEntity(
                name = meta.name,
                title = meta.title,
                targetSite = meta.target.name,
                phase = meta.phase,
                code = raw.ifBlank { fallbackStub(meta.name) },
                isEnabled = true,
                isCustom = false
            )
        }
        repository.seedScriptsIfNeeded(entities)
    }

    suspend fun loadScriptCode(name: String): String? {
        val dbEntry = repository.getScriptByName(name)
        if (dbEntry != null && !dbEntry.isEnabled) return null
        // Seuls les scripts personnalisés priment : la copie en base peut dater d'une ancienne version
        if (dbEntry != null && dbEntry.isCustom && dbEntry.code.isNotBlank()) return dbEntry.code
        return readAssetOrEmpty(name).takeIf { it.isNotBlank() }
    }

    private fun readAssetOrEmpty(filename: String): String {
        return runCatching {
            context.assets.open(filename).bufferedReader().use { it.readText() }
        }.getOrDefault("")
    }

    fun decodeJsonResult(rawEval: String): JSONObject {
        val trimmed = rawEval.trim()
        if (trimmed.isEmpty() || trimmed == "null" || trimmed == "undefined") {
            return JSONObject()
        }
        return runCatching {
            val firstPass = JSONTokener(trimmed).nextValue()
            when (firstPass) {
                is JSONObject -> firstPass
                is String -> {
                    val inner = firstPass.trim()
                    if (inner.startsWith("{")) JSONObject(inner) else JSONObject().put("value", inner)
                }
                else -> JSONObject().put("value", firstPass.toString())
            }
        }.getOrDefault(JSONObject())
    }

    private fun fallbackStub(name: String): String {
        return "(() => JSON.stringify({ missingAsset: true, script: '$name' }))();"
    }

    data class ScriptMeta(
        val name: String,
        val title: String,
        val target: SiteTarget,
        val phase: String
    )

    companion object {
        val REQUIRED_SCRIPTS = listOf(
            ScriptMeta("ig_whoami.js", "Détection compte Instagram", SiteTarget.INSTAGRAM, "1. Détection & Stats"),
            ScriptMeta("auto_stats.js", "Statistiques PR.SOCIAL", SiteTarget.PR_SOCIAL, "1. Détection & Stats"),
            ScriptMeta("auto_select.js", "Sélection de tâche", SiteTarget.PR_SOCIAL, "2. Sélection"),
            ScriptMeta("auto_panel.js", "Ouverture fiche tâche", SiteTarget.PR_SOCIAL, "3. Ouverture & Lien"),
            ScriptMeta("auto_start.js", "Clic Commencer", SiteTarget.PR_SOCIAL, "3. Ouverture & Lien"),
            ScriptMeta("auto_link.js", "Extraction URL Instagram", SiteTarget.PR_SOCIAL, "3. Ouverture & Lien"),
            ScriptMeta("stealth.js", "Patch furtif WebView", SiteTarget.INSTAGRAM, "4. Action Instagram"),
            ScriptMeta("auto_ig_follow.js", "Abonnement Instagram", SiteTarget.INSTAGRAM, "4. Action Instagram"),
            ScriptMeta("auto_ig_state.js", "État abonnement IG", SiteTarget.INSTAGRAM, "4. Action Instagram"),
            ScriptMeta("ig_like.js", "J'aime Instagram", SiteTarget.INSTAGRAM, "4. Action Instagram"),
            ScriptMeta("ig_like_state.js", "État J'aime IG", SiteTarget.INSTAGRAM, "4. Action Instagram"),
            ScriptMeta("auto_verify.js", "Vérification PR.SOCIAL", SiteTarget.PR_SOCIAL, "5. Vérification"),
            ScriptMeta("auto_ig_warmup.js", "Échauffement anti-ban", SiteTarget.INSTAGRAM, "6. Anti-Ban"),
            ScriptMeta("diagnose.js", "Diagnostic DOM", SiteTarget.PR_SOCIAL, "7. Diagnostic"),
            ScriptMeta("scan.js", "Scan file de tâches", SiteTarget.PR_SOCIAL, "7. Diagnostic")
        )
    }
}
