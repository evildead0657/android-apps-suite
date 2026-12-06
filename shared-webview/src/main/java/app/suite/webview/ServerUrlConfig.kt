package app.suite.webview

import java.net.URI

enum class ServerMode {
    LOCAL,
    CLOUD,
}

object ServerUrlConfig {
    fun normalizeUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
        return try {
            val uri = URI(withScheme)
            val scheme = uri.scheme?.lowercase() ?: return null
            if (scheme != "http" && scheme != "https") return null
            val host = uri.host ?: return null
            if (host.isBlank()) return null
            withScheme.trimEnd('/')
        } catch (_: Exception) {
            null
        }
    }

    fun extractHost(url: String): String? {
        return try {
            URI(url).host?.lowercase()
        } catch (_: Exception) {
            null
        }
    }

    fun isSameOrLocalHost(candidateHost: String?, activeUrl: String): Boolean {
        if (candidateHost.isNullOrBlank()) return false
        val normalized = candidateHost.lowercase()
        if (normalized == "127.0.0.1" || normalized == "localhost" || normalized == "::1") {
            return true
        }
        val activeHost = extractHost(activeUrl) ?: return false
        return normalized == activeHost
    }

    fun resolveActiveUrl(
        mode: ServerMode,
        localUrl: String,
        cloudUrl: String,
        fallbackLocalUrl: String,
    ): String {
        val safeLocal = normalizeUrl(localUrl) ?: normalizeUrl(fallbackLocalUrl) ?: "http://127.0.0.1:8080"
        if (mode == ServerMode.LOCAL) return safeLocal
        return normalizeUrl(cloudUrl) ?: safeLocal
    }
}
