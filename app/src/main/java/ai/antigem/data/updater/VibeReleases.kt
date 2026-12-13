package ai.antigem.data.updater

import ai.antigem.BuildConfig

/** Public downloads for this copy of the app. */
object VibeReleases {
    const val REPOSITORY_URL = "https://github.com/${BuildConfig.RELEASE_REPOSITORY}"
    const val PAGE = "$REPOSITORY_URL/releases"
    private const val DOWNLOADS = "$PAGE/download"
    const val VERSION_URL = "$PAGE/latest/download/version.json"

    fun download(tag: String, asset: String): String = "$DOWNLOADS/$tag/$asset"

    fun appDownload(version: String, suffix: String): String =
        download("vibe-v$version", "Vibe-v$version$suffix.apk")
}
