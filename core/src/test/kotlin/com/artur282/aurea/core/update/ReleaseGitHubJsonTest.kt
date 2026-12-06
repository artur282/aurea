package com.artur282.aurea.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseGitHubJsonTest {

    @Test
    fun parseaTagAssetsYDigest() {
        val json = """
            {
              "tag_name": "v1.5.0",
              "name": "Áurea 1.5.0",
              "body": "Voces y navegación",
              "assets": [
                {"name": "notas.txt", "browser_download_url": "https://example.com/notas.txt", "size": 12},
                {"name": "aurea-v1.5.0-debug-arm64-v8a.apk", "browser_download_url": "https://github.com/artur282/aurea/releases/download/v1.5.0/aurea.apk", "size": 64009687, "digest": "sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"}
              ]
            }
        """.trimIndent()

        val release = ReleaseGitHubJson.parse(json)!!

        assertEquals("v1.5.0", release.tag)
        assertEquals("Áurea 1.5.0", release.nombre)
        assertEquals("Voces y navegación", release.notas)
        assertEquals("aurea-v1.5.0-debug-arm64-v8a.apk", release.apk!!.nombre)
        assertEquals(64009687L, release.apk!!.bytes)
        assertEquals("a".repeat(64), release.apk!!.sha256)
    }

    @Test
    fun prefiereElApkArm64YDescartaUrlsNoHttps() {
        val json = """
            {
              "tag_name": "v1.5.0",
              "assets": [
                {"name": "aurea-x86_64.apk", "browser_download_url": "https://example.com/x86.apk", "size": 1},
                {"name": "aurea-arm64-v8a.apk", "browser_download_url": "https://example.com/arm64.apk", "size": 2},
                {"name": "aurea-http.apk", "browser_download_url": "http://example.com/no.apk", "size": 3}
              ]
            }
        """.trimIndent()

        val release = ReleaseGitHubJson.parse(json)!!

        assertEquals("aurea-arm64-v8a.apk", release.apk!!.nombre)
        assertTrue(release.notas.isEmpty())
    }

    @Test
    fun sinApkDevuelveReleaseSinAsset() {
        val json = """{"tag_name":"v1.5.0","assets":[]}"""
        assertNull(ReleaseGitHubJson.parse(json)!!.apk)
    }

    @Test
    fun jsonInvalidoOSinTagDevuelveNull() {
        assertNull(ReleaseGitHubJson.parse("no es json"))
        assertNull(ReleaseGitHubJson.parse("""{"assets":[]}"""))
    }
}
