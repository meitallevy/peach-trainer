package com.peachtrainer.app.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A version such as 1.2.3, with or without a leading "v". */
data class Version(val major: Int, val minor: Int, val patch: Int) : Comparable<Version> {
    override fun compareTo(other: Version): Int =
        compareValuesBy(this, other, Version::major, Version::minor, Version::patch)

    override fun toString() = "$major.$minor.$patch"

    companion object {
        private val pattern = Regex("""v?(\d+)\.(\d+)\.(\d+)""")

        fun parse(text: String): Version? = pattern.matchEntire(text.trim())
            ?.destructured
            ?.let { (major, minor, patch) -> Version(major.toInt(), minor.toInt(), patch.toInt()) }
    }
}

data class Release(val version: Version, val notes: String, val apkUrl: String, val sha256: String, val size: Long)

@Serializable
private data class ReleaseJson(
    @SerialName("tag_name") val tag: String,
    val body: String? = null,
    val assets: List<AssetJson> = emptyList(),
)

@Serializable
private data class AssetJson(
    val name: String,
    val size: Long,
    val digest: String? = null,
    @SerialName("browser_download_url") val url: String,
)

private val json = Json { ignoreUnknownKeys = true }

/** Reads GitHub's answer. Null when the release has no APK that can be verified. */
fun parseRelease(text: String): Release? {
    val release = json.decodeFromString<ReleaseJson>(text)
    val apk = release.assets.find { it.name.endsWith(".apk") } ?: return null
    val digest = apk.digest ?: return null
    if (!digest.startsWith(SHA256_PREFIX)) return null
    return Release(
        version = Version.parse(release.tag) ?: return null,
        notes = release.body.orEmpty().trim(),
        apkUrl = apk.url,
        sha256 = digest.removePrefix(SHA256_PREFIX).lowercase(),
        size = apk.size,
    )
}

private const val SHA256_PREFIX = "sha256:"
