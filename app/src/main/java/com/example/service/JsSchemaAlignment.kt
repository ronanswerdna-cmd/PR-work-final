package com.example.service

data class ScriptSchemaContract(
    val filename: String,
    val expectedKeys: List<String>,
    val detectedKeys: List<String>,
    val missingKeys: List<String>,
    val extraKeys: List<String>,
    val imported: Boolean
)

object JsSchemaAlignment {
    val contracts: Map<String, ScriptSchemaContract> = mapOf(
        "ig_whoami.js" to ScriptSchemaContract(
            filename = "ig_whoami.js",
            expectedKeys = listOf("r", "u", "login"),
            detectedKeys = listOf("login", "r", "u"),
            missingKeys = listOf(),
            extraKeys = listOf(),
            imported = true
        ),
        "auto_stats.js" to ScriptSchemaContract(
            filename = "auto_stats.js",
            expectedKeys = listOf("r", "source", "balance", "gain", "count", "verifying", "rejected", "validated", "paid_total"),
            detectedKeys = listOf("balance", "count", "err", "gain", "paid_total", "r", "rejected", "validated", "verifying"),
            missingKeys = listOf("source"),
            extraKeys = listOf("err"),
            imported = true
        ),
        "auto_select.js" to ScriptSchemaContract(
            filename = "auto_select.js",
            expectedKeys = listOf("r", "k", "key", "t", "isNew", "pauseSeconds", "scope"),
            detectedKeys = listOf("allowFollow", "allowLike", "from", "hint", "isNew", "k", "key", "msg", "pauseSeconds", "r", "rows", "scope", "scrolled", "t", "text"),
            missingKeys = listOf(),
            extraKeys = listOf("allowFollow", "allowLike", "from", "hint", "msg", "rows", "scrolled", "text"),
            imported = true
        ),
        "auto_panel.js" to ScriptSchemaContract(
            filename = "auto_panel.js",
            expectedKeys = listOf("r", "k", "start", "check", "text"),
            detectedKeys = listOf("check", "expired", "k", "msg", "r", "start", "text"),
            missingKeys = listOf(),
            extraKeys = listOf("expired", "msg"),
            imported = true
        ),
        "auto_start.js" to ScriptSchemaContract(
            filename = "auto_start.js",
            expectedKeys = listOf("r"),
            detectedKeys = listOf("msg", "r"),
            missingKeys = listOf(),
            extraKeys = listOf("msg"),
            imported = true
        ),
        "auto_link.js" to ScriptSchemaContract(
            filename = "auto_link.js",
            expectedKeys = listOf("r", "u"),
            detectedKeys = listOf("l", "msg", "r", "u"),
            missingKeys = listOf(),
            extraKeys = listOf("l", "msg"),
            imported = true
        ),
        "stealth.js" to ScriptSchemaContract(
            filename = "stealth.js",
            expectedKeys = listOf(),
            detectedKeys = listOf(),
            missingKeys = listOf(),
            extraKeys = listOf(),
            imported = true
        ),
        "auto_ig_follow.js" to ScriptSchemaContract(
            filename = "auto_ig_follow.js",
            expectedKeys = listOf("r", "rate"),
            detectedKeys = listOf("msg", "r", "rate"),
            missingKeys = listOf(),
            extraKeys = listOf("msg"),
            imported = true
        ),
        "auto_ig_state.js" to ScriptSchemaContract(
            filename = "auto_ig_state.js",
            expectedKeys = listOf("r", "rate"),
            detectedKeys = listOf("r", "rate"),
            missingKeys = listOf(),
            extraKeys = listOf(),
            imported = true
        ),
        "ig_like.js" to ScriptSchemaContract(
            filename = "ig_like.js",
            expectedKeys = listOf("r", "rate", "cx", "cy", "vw", "vh"),
            detectedKeys = listOf("cx", "cy", "msg", "r", "rate", "vh", "vw"),
            missingKeys = listOf(),
            extraKeys = listOf("msg"),
            imported = true
        ),
        "ig_like_state.js" to ScriptSchemaContract(
            filename = "ig_like_state.js",
            expectedKeys = listOf("r", "rate"),
            detectedKeys = listOf("r", "rate"),
            missingKeys = listOf(),
            extraKeys = listOf(),
            imported = true
        ),
        "auto_verify.js" to ScriptSchemaContract(
            filename = "auto_verify.js",
            expectedKeys = listOf("r", "obstacle", "waitSeconds", "hasNextTask", "hasContinue", "hint"),
            detectedKeys = listOf("hasCheck", "hasClose", "hasContinue", "hasCountdown", "hasNextTask", "hasPopup", "hint", "k", "msg", "obstacle", "r", "verifyingInFlight", "waitSeconds"),
            missingKeys = listOf(),
            extraKeys = listOf("hasCheck", "hasClose", "hasCountdown", "hasPopup", "k", "msg", "verifyingInFlight"),
            imported = true
        ),
        "auto_ig_warmup.js" to ScriptSchemaContract(
            filename = "auto_ig_warmup.js",
            expectedKeys = listOf("r", "scrollY", "delta"),
            detectedKeys = listOf("delta", "msg", "r", "rate", "scrollY"),
            missingKeys = listOf(),
            extraKeys = listOf("msg", "rate"),
            imported = true
        ),
        "diagnose.js" to ScriptSchemaContract(
            filename = "diagnose.js",
            expectedKeys = listOf("title", "url", "instagram", "buttons"),
            detectedKeys = listOf("blocks", "buttonCount", "buttons", "error", "hasPassword", "headings", "inputs", "instagram", "linkCount", "links", "text", "title", "url"),
            missingKeys = listOf(),
            extraKeys = listOf("blocks", "buttonCount", "error", "hasPassword", "headings", "inputs", "linkCount", "links", "text"),
            imported = true
        ),
        "scan.js" to ScriptSchemaContract(
            filename = "scan.js",
            expectedKeys = listOf("title", "url", "items"),
            detectedKeys = listOf("hasPassword", "items", "text", "title", "url"),
            missingKeys = listOf(),
            extraKeys = listOf("hasPassword", "text"),
            imported = true
        )
    )

    fun extractFirstString(
        raw: Map<String, Any?>,
        primary: String,
        vararg aliases: String
    ): String? {
        val candidates = listOf(primary) + aliases
        for (key in candidates) {
            val value = raw[key]?.toString()?.trim()
            if (!value.isNullOrEmpty() && value != "null") return value
        }
        return null
    }
}
