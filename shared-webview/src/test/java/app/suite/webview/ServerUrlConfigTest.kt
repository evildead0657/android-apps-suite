package app.suite.webview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerUrlConfigTest {
    @Test
    fun normalizeUrlAcceptsHttpHttpsAndRejectsUnsafeSchemes() {
        assertEquals("http://127.0.0.1:7979", ServerUrlConfig.normalizeUrl("http://127.0.0.1:7979/"))
        assertEquals("https://post.example.com", ServerUrlConfig.normalizeUrl("post.example.com/"))
        assertNull(ServerUrlConfig.normalizeUrl("javascript:alert(1)"))
        assertNull(ServerUrlConfig.normalizeUrl("file:///etc/passwd"))
        assertNull(ServerUrlConfig.normalizeUrl("   "))
    }

    @Test
    fun resolvesLocalVsCloudModeWithSafeFallback() {
        val local = ServerUrlConfig.resolveActiveUrl(
            mode = ServerMode.LOCAL,
            localUrl = "http://127.0.0.1:7979",
            cloudUrl = "https://post.example.com",
            fallbackLocalUrl = "http://127.0.0.1:7979",
        )
        assertEquals("http://127.0.0.1:7979", local)

        val cloud = ServerUrlConfig.resolveActiveUrl(
            mode = ServerMode.CLOUD,
            localUrl = "http://127.0.0.1:7979",
            cloudUrl = "https://post.example.com/",
            fallbackLocalUrl = "http://127.0.0.1:7979",
        )
        assertEquals("https://post.example.com", cloud)

        val emptyCloudFallback = ServerUrlConfig.resolveActiveUrl(
            mode = ServerMode.CLOUD,
            localUrl = "",
            cloudUrl = "",
            fallbackLocalUrl = "http://127.0.0.1:7777",
        )
        assertEquals("http://127.0.0.1:7777", emptyCloudFallback)
    }

    @Test
    fun checksLocalAndActiveHosts() {
        assertTrue(ServerUrlConfig.isSameOrLocalHost("127.0.0.1", "https://post.example.com"))
        assertTrue(ServerUrlConfig.isSameOrLocalHost("localhost", "https://post.example.com"))
        assertTrue(ServerUrlConfig.isSameOrLocalHost("post.example.com", "https://post.example.com"))
        assertFalse(ServerUrlConfig.isSameOrLocalHost("wa.me", "https://post.example.com"))
    }
}
