package io.github.nanunic9379.rideplan.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull

/** #129: the release manifest read by the GitHub updater, including the "no install without a checksum" rule. */
class UpdateManifestTest {
    private val hash = "a".repeat(64)

    private fun manifest(tag: String = "v0.1.200", assets: String) = """{"tag_name":"$tag","assets":[$assets]}"""

    private fun asset(name: String, digest: String? = "\"sha256:$hash\"", size: String = "1234"): String {
        val digestField = if (digest == null) "" else ",\"digest\":$digest"
        return "{\"name\":\"$name\",\"browser_download_url\":\"https://github.com/NanuNic9379/RidePlan/releases/download/v0.1.200/$name\",\"size\":$size$digestField}"
    }

    @Test
    fun `a newer release gives the apk for the first matching abi`() {
        val text = manifest(assets = asset("RidePlan-0.1.200-x86_64.apk") + "," + asset("RidePlan-0.1.200-arm64-v8a.apk"))
        val r = UpdateManifest.parse(text, 150, listOf("arm64-v8a", "x86_64"))!!
        assertEquals("RidePlan-0.1.200-arm64-v8a.apk", r.apkName)
        assertEquals("v0.1.200", r.tag)
        assertEquals(hash, r.sha256)
        assertEquals(1234L, r.size)
        assertEquals("https://github.com/NanuNic9379/RidePlan/releases/download/v0.1.200/RidePlan-0.1.200-arm64-v8a.apk", r.apkUrl)
    }

    @Test
    fun `the same or an older release offers nothing`() {
        val text = manifest(assets = asset("RidePlan-0.1.200-arm64-v8a.apk"))
        assertNull(UpdateManifest.parse(text, 200, listOf("arm64-v8a")))
        assertNull(UpdateManifest.parse(text, 300, listOf("arm64-v8a")))
    }

    @Test
    fun `a tag in the wrong format offers nothing`() {
        assertNull(UpdateManifest.parse(manifest(tag = "nightly", assets = asset("RidePlan-x-arm64-v8a.apk")), 1, listOf("arm64-v8a")))
    }

    @Test
    fun `no apk for this phone offers nothing`() {
        val text = manifest(assets = asset("RidePlan-0.1.200-x86_64.apk"))
        assertNull(UpdateManifest.parse(text, 1, listOf("arm64-v8a")))
    }

    @Test
    fun `an asset without digest offers nothing`() {
        assertNull(UpdateManifest.parse(manifest(assets = asset("RidePlan-0.1.200-arm64-v8a.apk", digest = null)), 1, listOf("arm64-v8a")))
    }

    @Test
    fun `a null and empty and malformed digest offers nothing`() {
        for (digest in listOf("null", "\"\"", "\"sha256:abc\"", "\"md5:$hash\"")) {
            val text = manifest(assets = asset("RidePlan-0.1.200-arm64-v8a.apk", digest = digest))
            assertNull(UpdateManifest.parse(text, 1, listOf("arm64-v8a")), digest)
        }
    }

    @Test
    fun `a missing size is minus one`() {
        val text = """{"tag_name":"v0.1.200","assets":[{"name":"RidePlan-0.1.200-arm64-v8a.apk","browser_download_url":"https://github.com/NanuNic9379/RidePlan/releases/download/v0.1.200/RidePlan-0.1.200-arm64-v8a.apk","digest":"sha256:$hash"}]}"""
        assertEquals(-1L, UpdateManifest.parse(text, 1, listOf("arm64-v8a"))!!.size)
    }

    @Test
    fun `an uppercase digest is lowercased`() {
        val text = manifest(assets = asset("RidePlan-0.1.200-arm64-v8a.apk", digest = "\"sha256:${hash.uppercase()}\""))
        assertEquals(hash, UpdateManifest.parse(text, 1, listOf("arm64-v8a"))!!.sha256)
    }

    @Test
    fun `broken manifests fail instead of offering something`() {
        assertFails { UpdateManifest.parse("not json", 1, listOf("arm64-v8a")) }
        assertFails { UpdateManifest.parse("{}", 1, listOf("arm64-v8a")) }
        assertFails { UpdateManifest.parse("""{"tag_name":"v0.1.200"}""", 1, listOf("arm64-v8a")) }
    }

    private fun withNotes(notes: String) =
        """{"tag_name":"v0.1.200","notes":$notes,"assets":[${asset("RidePlan-0.1.200-arm64-v8a.apk")}]}"""

    @Test
    fun `notes are read from the manifest and trimmed`() {
        val r = UpdateManifest.parse(withNotes("\"  Calmer music bubble  \""), 1, listOf("arm64-v8a"))!!
        assertEquals("Calmer music bubble", r.notes)
    }

    @Test
    fun `missing null or blank notes are null`() {
        assertNull(UpdateManifest.parse(manifest(assets = asset("RidePlan-0.1.200-arm64-v8a.apk")), 1, listOf("arm64-v8a"))!!.notes)
        for (n in listOf("null", "\"\"", "\"   \"")) {
            assertNull(UpdateManifest.parse(withNotes(n), 1, listOf("arm64-v8a"))!!.notes, n)
        }
    }

    @Test
    fun `long notes are cut to the banner limit`() {
        val r = UpdateManifest.parse(withNotes("\"" + "x".repeat(500) + "\""), 1, listOf("arm64-v8a"))!!
        assertEquals(UpdateManifest.MAX_NOTES, r.notes!!.length)
    }

    private fun assetAt(name: String, url: String) =
        """{"name":"$name","browser_download_url":"$url","size":1,"digest":"sha256:$hash"}"""

    @Test
    fun `a download address outside this projects releases offers nothing`() {
        val name = "RidePlan-0.1.200-arm64-v8a.apk"
        for (url in listOf(
            "https://example.org/$name",
            "http://github.com/NanuNic9379/RidePlan/releases/download/v0.1.200/$name",
            "https://github.com/Other/RidePlan/releases/download/v0.1.200/$name",
            "https://github.com/NanuNic9379/RidePlan/releases/download/../../../evil/$name",
            "https://github.com.evil.org/NanuNic9379/RidePlan/releases/download/v0.1.200/$name",
        )) {
            assertNull(UpdateManifest.parse(manifest(assets = assetAt(name, url)), 1, listOf("arm64-v8a")), url)
        }
    }

    @Test
    fun `a file name with a path or odd characters is never picked`() {
        val base = "https://github.com/NanuNic9379/RidePlan/releases/download/v0.1.200/"
        for (name in listOf("../RidePlan-0.1.200-arm64-v8a.apk", "a/b-arm64-v8a.apk", "..-arm64-v8a.apk", "a b-arm64-v8a.apk")) {
            assertNull(UpdateManifest.parse(manifest(assets = assetAt(name, base + name)), 1, listOf("arm64-v8a")), name)
        }
    }
}
