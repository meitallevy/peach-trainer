package com.peachtrainer.app

import com.peachtrainer.app.update.Version
import com.peachtrainer.app.update.parseRelease
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseTest {
    @Test
    fun `versions compare by number, not by text`() {
        assertTrue(Version.parse("v0.10.0")!! > Version.parse("0.9.9")!!)
        assertTrue(Version.parse("1.0.0")!! > Version.parse("0.99.99")!!)
        assertEquals(Version(1, 2, 3), Version.parse("v1.2.3"))
        assertNull(Version.parse("latest"))
        assertNull(Version.parse("1.2"))
    }

    private fun answer(assets: String, tag: String = "v0.2.0") =
        """{"tag_name":"$tag","body":"Intervals\n","draft":false,"assets":[$assets]}"""

    private fun asset(name: String, digest: String) =
        """{"name":"$name","size":42,"digest":$digest,"browser_download_url":"https://github.com/x/$name","state":"uploaded"}"""

    @Test
    fun `reads the APK out of GitHub's answer`() {
        val release = parseRelease(answer(asset("notes.txt", "null") + "," + asset("peach-trainer-0.2.0.apk", "\"sha256:ABcd\"")))!!
        assertEquals(Version(0, 2, 0), release.version)
        assertEquals("Intervals", release.notes)
        assertEquals("https://github.com/x/peach-trainer-0.2.0.apk", release.apkUrl)
        assertEquals("abcd", release.sha256)
        assertEquals(42L, release.size)
    }

    @Test
    fun `ignores releases it can't verify`() {
        assertNull(parseRelease(answer("")))
        assertNull(parseRelease(answer(asset("a.apk", "null"))))
        assertNull(parseRelease(answer(asset("a.apk", "\"md5:abcd\""))))
        assertNull(parseRelease(answer(asset("a.apk", "\"sha256:abcd\""), tag = "nightly")))
    }
}
