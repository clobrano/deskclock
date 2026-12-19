package com.clobrano.deskclock.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun comparesVersionsNumerically() {
        assertTrue(UpdateChecker.isNewer("0.3.0", "0.2.0"))
        assertTrue(UpdateChecker.isNewer("0.10.0", "0.9.2"))
        assertTrue(UpdateChecker.isNewer("1.0", "0.9.9"))
        assertTrue(UpdateChecker.isNewer("v0.2.1", "0.2.0"))
        assertFalse(UpdateChecker.isNewer("0.2.0", "0.2.0"))
        assertFalse(UpdateChecker.isNewer("0.2", "0.2.0"))
        assertFalse(UpdateChecker.isNewer("0.1.9", "0.2.0"))
        assertFalse(UpdateChecker.isNewer("0.2.0-beta", "0.2.0"))
    }

    @Test
    fun parsesReleaseWithApk() {
        val json = """
            {"tag_name":"v0.3.0","html_url":"https://github.com/clobrano/deskclock/releases/tag/v0.3.0",
             "assets":[{"name":"notes.txt","browser_download_url":"https://x/notes.txt","size":10},
                       {"name":"deskclock-v0.3.0.apk","browser_download_url":"https://x/deskclock-v0.3.0.apk","size":11041351}]}
        """.trimIndent()
        val r = UpdateChecker.parseRelease(json)
        assertEquals("0.3.0", r.version)
        assertEquals("v0.3.0", r.tag)
        assertEquals("https://x/deskclock-v0.3.0.apk", r.apkUrl)
        assertEquals(11041351L, r.apkSize)
    }

    @Test
    fun parsesReleaseWithoutApkYet() {
        val r = UpdateChecker.parseRelease("""{"tag_name":"v0.4.0","html_url":"h","assets":[]}""")
        assertEquals("0.4.0", r.version)
        assertNull(r.apkUrl)
    }
}
