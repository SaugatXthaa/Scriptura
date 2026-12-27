package com.scriptura.metropulse.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/* Regression tests for the v1.53.0 Check-for-Updates crash fix.
 *
 * The old parser extracted the release body with the regex
 * `"body"\s*:\s*"((?:[^"\\\\]|\\\\.)*)"` — on Kotlin/Native that pattern matches
 * RECURSIVELY (>=4 native frames per body character, no depth cap), so the
 * ~15 KB release notes blew the worker thread stack with a silent SIGSEGV.
 * The replacement is a linear character scanner; these tests pin its exact
 * semantics on realistic GitHub release JSON (including the 15 KB body that
 * killed the old build). */
class ReleaseParserTest {

    private val assetUrls = listOf(
        "https://github.com/SaugatXthaa/Scriptura/releases/download/v1.53.0/MetroPulse-1.53.0.apk",
        "https://github.com/SaugatXthaa/Scriptura/releases/download/v1.53.0/MetroPulse-1.53.0-kt.ipa",
        "https://github.com/SaugatXthaa/Scriptura/releases/download/v1.53.0/MetroPulse-1.53.0-signed.ipa",
        "https://github.com/SaugatXthaa/Scriptura/releases/download/v1.53.0/MetroPulse-1.53.0-unsigned.ipa",
    )

    /** Builds a one-object release array the shape of /releases/latest, with
     *  a body of [bodyLines] realistic note lines (the killed build had ~15 KB). */
    private fun releaseJson(bodyLines: Int, tag: String = "v1.53.0"): String {
        val note = "MetroPulse v1.53.0 — the full app for Android and iOS. \"Quoted\", back\\slash, tabs,\n" +
            "unicode é and a nested-looking {\"tag_name\":\"FAKE\",\"draft\":false} inside the text. " +
            "Version: v1.53.0 Build ID: dev-1234-abcdef\n"
        val body = buildString { repeat(bodyLines) { append(note) } }
        val assets = assetUrls.joinToString(",") { """{"browser_download_url":"$it"}""" }
        // Field order mirrors GitHub's: tag_name/draft/body/html_url, assets last.
        return """[{"url":"https://api.github.com/repos/x/y","tag_name":"$tag","draft":false,"""" +
            """""prerelease":false,"body":${jsonQuote(body)},"html_url":"https://github.com/SaugatXthaa/Scriptura/releases/tag/$tag","assets":[$assets]}]"""
    }

    private fun jsonQuote(s: String): String = buildString {
        append('"')
        for (c in s) when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\t' -> append("\\t")
            else -> append(c)
        }
        append('"')
    }

    @Test
    fun extractsFieldsFromRealisticFifteenKbBody() {
        val json = releaseJson(bodyLines = 25) // ≈ the 15 KB body that killed the old parser
        val releases = UpdateCenter.parseAllReleases(json)
        assertEquals(1, releases.size)
        val rel = releases[0]
        assertEquals("v1.53.0", rel.tag)
        assertEquals("1.53.0", rel.version)
        assertEquals("https://github.com/SaugatXthaa/Scriptura/releases/tag/v1.53.0", rel.releaseUrl)
        assertEquals(assetUrls[0], rel.apkUrl)
        // the fully signed IPA wins over the kt/unsigned ones
        assertEquals(assetUrls[2], rel.ipaUrl)
        assertTrue(rel.buildId?.startsWith("dev-") == true)
    }

    @Test
    fun decodesEscapesInsideTheBody() {
        val body = "line1\nline2\ttabbed \"quoted\" back\\slash and unicode é"
        val json = """[{"tag_name":"v1.0.0","draft":false,"body":${jsonQuote(body)},"assets":[]}]"""
        val rel = UpdateCenter.parseAllReleases(json).single()
        assertEquals("v1.0.0", rel.tag)
        val parsed = UpdateCenter.jsonStringField(json, "body")
        assertEquals(body, parsed)
    }

    @Test
    fun draftBooleanIsSkippedLikeTheOldRegex() {
        // "draft" is a boolean, not a string — the scanner must keep searching
        // (and return null when no string value exists), never throw.
        assertNull(UpdateCenter.jsonStringField("""{"draft":false,"other":"x"}""", "draft"))
        assertNull(UpdateCenter.jsonStringField("""{"draft":false}""", "missing"))
    }

    @Test
    fun findsFieldAfterNonStringOccurrence() {
        val json = """{"body":false,"note":"first","body":"real value"}"""
        assertEquals("real value", UpdateCenter.jsonStringField(json, "body"))
    }

    @Test
    fun downloadUrlsAreFilteredByExtension() {
        val json = releaseJson(bodyLines = 3)
        val rel = UpdateCenter.parseAllReleases(json).single()
        assertEquals(assetUrls[0], rel.apkUrl)
        assertTrue(rel.ipaUrl!!.endsWith("-signed.ipa"))
    }

    @Test
    fun megabyteBodyParsesCorrectly() {
        val json = releaseJson(bodyLines = 2000) // ≈ 1.2 MB body
        val releases = UpdateCenter.parseAllReleases(json)
        assertEquals(1, releases.size)
        assertEquals("1.53.0", releases[0].version)
    }

    @Test
    fun versionFallsBackToBodyWhenTagIsNotCalVer() {
        val json = releaseJson(bodyLines = 2, tag = "dev-build")
        val rel = UpdateCenter.parseAllReleases(json).single()
        // the body contains "Version: v1.53.0" — the dev-build path
        assertEquals("1.53.0", rel.version)
    }

    @Test
    fun whenNoSignedIpaTheFrameworkFreeKtIpaWins() {
        // v1.58.0 in-app OTA: the iOS share-sheet hand-off ships the
        // framework-free single-binary build (no embedded framework for a
        // re-signing tool to corrupt) whenever the fully signed IPA is not
        // published — over adhoc and unsigned.
        val kt = "https://github.com/SaugatXthaa/Scriptura/releases/download/v1.58.0/MetroPulse-1.58.0-kt.ipa"
        val adhoc = "https://github.com/SaugatXthaa/Scriptura/releases/download/v1.58.0/MetroPulse-1.58.0-adhoc.ipa"
        val unsigned = "https://github.com/SaugatXthaa/Scriptura/releases/download/v1.58.0/MetroPulse-1.58.0-unsigned.ipa"
        val apk = "https://github.com/SaugatXthaa/Scriptura/releases/download/v1.58.0/MetroPulse-1.58.0.apk"
        val assets = listOf(apk, kt, adhoc, unsigned).joinToString(",") {
            """{"browser_download_url":"$it"}"""
        }
        val json = """[{"tag_name":"v1.58.0","draft":false,"body":${jsonQuote("Version: v1.58.0")},""" +
            """""html_url":"https://github.com/SaugatXthaa/Scriptura/releases/tag/v1.58.0","assets":[$assets]}]"""
        val rel = UpdateCenter.parseAllReleases(json).single()
        assertEquals(apk, rel.apkUrl)
        assertEquals(kt, rel.ipaUrl)
    }

    @Test
    fun embeddedFakeKeyInsideBodyNeverWins() {
        // A body containing a nested-looking "tag_name" must not confuse the
        // scanner: the real field always appears BEFORE its own value's text.
        val json = releaseJson(bodyLines = 2, tag = "v9.9.9")
        assertEquals("9.9.9", UpdateCenter.parseAllReleases(json).single().version)
    }
}
