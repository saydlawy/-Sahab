package com.saydlawy.sahab.feature.instantwatch.security

import android.content.Context
import java.io.File
import java.util.Locale

class AdBlockHostEngine {

    @Volatile
    private var blockedDomains: Set<String> = emptySet()

    val ruleCount: Int
        get() = blockedDomains.size

    fun loadFromContext(context: Context) {
        val merged = HashSet<String>(2048)
        runCatching {
            context.assets.open(ASSET_FILE_NAME).bufferedReader().useLines { lines ->
                lines.forEach { parseHostLine(it)?.let(merged::add) }
            }
        }
        val cachedFile = File(context.filesDir, CACHED_FILE_NAME)
        if (cachedFile.isFile) {
            runCatching {
                cachedFile.bufferedReader().useLines { lines ->
                    lines.forEach { parseHostLine(it)?.let(merged::add) }
                }
            }
        }
        if (merged.isNotEmpty()) {
            blockedDomains = merged
        }
    }

    fun isBlocked(rawHost: String?): Boolean {
        val host = rawHost?.lowercase(Locale.US)?.trim()?.trimEnd('.') ?: return false
        if (host.isEmpty()) return false
        val domains = blockedDomains
        if (domains.isEmpty()) return false

        var candidate = host
        while (true) {
            if (domains.contains(candidate)) return true
            val dot = candidate.indexOf('.')
            if (dot < 0 || dot == candidate.lastIndex) break
            candidate = candidate.substring(dot + 1)
        }
        return false
    }

    companion object {
        const val ASSET_FILE_NAME = "adblock_hosts.txt"
        const val CACHED_FILE_NAME = "adblock_hosts_custom.txt"

        internal fun parseHostLine(raw: String): String? {
            var line = raw.trim().lowercase(Locale.US)
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("!") || line.startsWith("@@")) {
                return null
            }
            val hashIdx = line.indexOf('#')
            if (hashIdx >= 0) line = line.substring(0, hashIdx).trim()

            // AdGuard / EasyList format: ||example.com^
            if (line.startsWith("||")) {
                line = line.removePrefix("||").substringBefore('^').substringBefore('/').substringBefore('$')
            } else {
                // Hosts format: 0.0.0.0 example.com or 127.0.0.1 example.com
                val parts = line.split(Regex("\\s+"))
                line = if (parts.size >= 2 && (parts[0] == "0.0.0.0" || parts[0] == "127.0.0.1")) {
                    parts[1]
                } else {
                    parts[0]
                }
            }

            line = line.trim().trimEnd('.')
            if (line.isEmpty() || !line.contains('.') || line.contains('/') || line == "localhost") {
                return null
            }
            return line
        }
    }
}
