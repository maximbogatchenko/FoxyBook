package com.foxybook.app.core.updater

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

@Serializable
data class GitHubReleaseResponse(
    @SerialName("tag_name") val tagName: String,
    val name: String = "",
    val assets: List<GitHubAsset> = emptyList(),
    val body: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    @SerialName("html_url") val htmlUrl: String = ""
)

@Serializable
data class GitHubAsset(
    val name: String,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
    val size: Long
)

data class UpdateInfo(
    val version: String,
    val downloadUrl: String,
    val size: Long,
    val releaseNotes: String = ""
)

data class ReleaseNotes(
    val version: String,
    val title: String,
    val body: String,
    val publishedAt: String,
    val htmlUrl: String
)

enum class ReleaseNoteKind {
    NEW_FEATURES,
    FIXES,
    IMPROVEMENTS,
    DESIGN,
    GENERAL
}

data class ReleaseNoteSection(
    val title: String?,
    val kind: ReleaseNoteKind,
    val items: List<String>
)

class UpdateChecker(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "FoxyBook-Android")
                .build()
            chain.proceed(request)
        }
        .build()

    // Отдельный клиент для APK: большие таймауты на чтение и общий таймаут вызова,
    // чтобы зависшая загрузка не могла висеть бесконечно.
    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.MINUTES)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "FoxyBook-Android")
                .build()
            chain.proceed(request)
        }
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    @Suppress("DEPRECATION")
    fun getCurrentVersion(): String {
        val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        return pkgInfo.versionName?.substringBefore("-") ?: "1.0"
    }

    suspend fun checkForUpdate(currentVersion: String): UpdateInfo? {
        val request = Request.Builder()
            .url(GITHUB_API)
            .get()
            .build()

        val response = withContext(Dispatchers.IO) {
            client.newCall(request).execute()
        }

        response.use {
            if (!it.isSuccessful) {
                throw Exception("Ошибка сервера (${it.code})")
            }

            val body = it.body?.string() ?: throw Exception("Пустой ответ сервера")
            val release = json.decodeFromString<GitHubReleaseResponse>(body)

            val remoteVersion = release.tagName.removePrefix("v").removePrefix("V")
            val cleanCurrent = currentVersion.substringBefore("-") // remove debug suffix

            if (!isNewer(remoteVersion, cleanCurrent)) return null

            val apkAsset = release.assets.firstOrNull { it.name.endsWith(".apk") }
                ?: throw Exception("APK не найден в релизе")

            requireAllowedDownloadHost(apkAsset.browserDownloadUrl)

            return UpdateInfo(
                version = release.tagName,
                downloadUrl = apkAsset.browserDownloadUrl,
                size = apkAsset.size,
                releaseNotes = release.body
            )
        }
    }

    /**
     * Загружает описание релиза из GitHub Releases: сначала по тегу текущей версии
     * (`vX.Y`), при отсутствии — fallback на `releases/latest`.
     */
    suspend fun fetchReleaseNotes(version: String): ReleaseNotes = withContext(Dispatchers.IO) {
        val clean = version.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        val candidates = listOf(
            "https://api.github.com/repos/$GITHUB_REPO/releases/tags/v$clean",
            "https://api.github.com/repos/$GITHUB_REPO/releases/tags/$clean",
            GITHUB_API
        )
        var lastError: Exception? = null
        for (url in candidates) {
            try {
                val request = Request.Builder().url(url).get().build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastError = Exception("Ошибка сервера (${response.code})")
                        return@use
                    }
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) {
                        lastError = Exception("Пустой ответ сервера")
                        return@use
                    }
                    val release = json.decodeFromString<GitHubReleaseResponse>(body)
                    return@withContext ReleaseNotes(
                        version = release.tagName.ifBlank { "v$clean" },
                        title = release.name.ifBlank { "FoxyBook ${release.tagName}" },
                        body = release.body.trim(),
                        publishedAt = release.publishedAt,
                        htmlUrl = release.htmlUrl.ifBlank { "https://github.com/$GITHUB_REPO/releases" }
                    )
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: Exception("Не удалось загрузить описание обновления")
    }

    suspend fun downloadApk(
        url: String,
        onProgress: (Float) -> Unit
    ): Uri {
        requireAllowedDownloadHost(url)

        val file = File(context.cacheDir, "update.apk")
        if (file.exists()) file.delete()

        val request = Request.Builder().url(url).get().build()

        withContext(Dispatchers.IO) {
            val response = downloadClient.newCall(request).execute()
            response.use {
                if (!it.isSuccessful) throw Exception("Ошибка скачивания (${it.code})")

                val body = it.body ?: throw Exception("Нет тела ответа")
                val contentLength = body.contentLength()
                var downloaded = 0L

                body.byteStream().use { input ->
                    FileOutputStream(file).use { output ->
                        val buffer = ByteArray(8192)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (contentLength > 0) {
                                onProgress(downloaded.toFloat() / contentLength)
                            }
                        }
                        output.flush()
                    }
                }
                onProgress(1f)
            }
        }

        // Установка разрешена только если APK подписан тем же ключом, что и
        // установленное приложение: иначе файл не является нашим релизом.
        verifySameSigner(file)
        if (expectedSize > 0 && file.length() != expectedSize) {
            file.delete()
            throw Exception("Файл повреждён: размер не совпадает")
        }

        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    /** Ожидаемый размер APK; задаётся перед [downloadApk] через [withExpectedSize]. */
    private var expectedSize: Long = 0L

    fun withExpectedSize(size: Long): UpdateChecker {
        expectedSize = size
        return this
    }

    private fun requireAllowedDownloadHost(url: String) {
        val host = url.toHttpUrlOrNull()?.host?.lowercase()
            ?: throw IllegalArgumentException("Некорректный URL обновления")
        val allowed = ALLOWED_DOWNLOAD_HOSTS.any { host == it || host.endsWith(".$it") }
        if (!allowed) {
            throw IllegalArgumentException("Загрузка обновления с непроверенного хоста: $host")
        }
    }

    private fun verifySameSigner(apkFile: File) {
        val pm = context.packageManager
        val archive = pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
            ?: throw SecurityException("Не удалось прочитать подпись скачанного APK")
        val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)

        val archiveSigners = archive.signingInfo?.apkContentsSigners
        val installedSigners = installed.signingInfo?.apkContentsSigners
        if (archiveSigners.isNullOrEmpty() || installedSigners.isNullOrEmpty()) {
            throw SecurityException("Не удалось получить сертификаты подписи")
        }
        val archiveSet = archiveSigners.map { it.toHex() }.toSet()
        val installedSet = installedSigners.map { it.toHex() }.toSet()
        if (archiveSet != installedSet) {
            apkFile.delete()
            throw SecurityException("Подпись обновления не совпадает с подписью приложения")
        }
    }

    private fun Signature.toHex(): String =
        toByteArray().joinToString("") { b -> "%02x".format(b) }


    companion object {
        private const val GITHUB_REPO = "maximbogatchenko/FoxyBook"
        private const val GITHUB_API =
            "https://api.github.com/repos/$GITHUB_REPO/releases/latest"

        /** APK разрешено качать только с официальных хостов GitHub. */
        private val ALLOWED_DOWNLOAD_HOSTS = listOf("github.com", "githubusercontent.com")
    }
}

/**
 * Разбирает Markdown-описание релиза GitHub на структурированные секции
 * для красивого отображения на экране «Что нового».
 */
fun parseReleaseNotesSections(markdown: String): List<ReleaseNoteSection> {
    if (markdown.isBlank()) return emptyList()

    val sections = mutableListOf<ReleaseNoteSection>()
    var currentTitle: String? = null
    val currentItems = mutableListOf<String>()

    fun flush() {
        if (currentItems.isNotEmpty() || !currentTitle.isNullOrBlank()) {
            sections.add(
                ReleaseNoteSection(
                    title = currentTitle,
                    kind = classifyReleaseSection(currentTitle.orEmpty()),
                    items = currentItems.toList()
                )
            )
            currentItems.clear()
        }
    }

    val lines = markdown.replace("\r\n", "\n").lines()
    for (raw in lines) {
        val line = raw.trim()
        if (line.isEmpty() || line.startsWith("---") || line.startsWith("***") || line.startsWith("<!--")) {
            continue
        }
        when {
            line.startsWith("#") -> {
                flush()
                currentTitle = cleanInlineMarkdown(line.trimStart('#').trim())
            }
            line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ") -> {
                val item = cleanInlineMarkdown(line.drop(2).trim())
                if (item.isNotEmpty()) currentItems.add(item)
            }
            Regex("^\\d+[.)]\\s+").containsMatchIn(line) -> {
                val item = cleanInlineMarkdown(line.replaceFirst(Regex("^\\d+[.)]\\s+"), "").trim())
                if (item.isNotEmpty()) currentItems.add(item)
            }
            else -> {
                val cleaned = cleanInlineMarkdown(line)
                if (cleaned.isNotEmpty()) {
                    currentItems.add(cleaned)
                }
            }
        }
    }
    flush()
    return sections.filter { it.items.isNotEmpty() }
}

private fun classifyReleaseSection(title: String): ReleaseNoteKind {
    val t = title.lowercase()
    return when {
        listOf("исправ", "fix", "bug", "ошибк", "почин").any { it in t } -> ReleaseNoteKind.FIXES
        listOf("нов", "new", "feat", "добав", "функц").any { it in t } -> ReleaseNoteKind.NEW_FEATURES
        listOf("улучш", "improv", "perf", "оптим", "скорост", "ускор").any { it in t } -> ReleaseNoteKind.IMPROVEMENTS
        listOf("дизайн", "ui", "ux", "интерфейс", "тем", "иконк", "оформл").any { it in t } -> ReleaseNoteKind.DESIGN
        else -> ReleaseNoteKind.GENERAL
    }
}

private fun cleanInlineMarkdown(text: String): String {
    return text
        .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
        .replace("**", "")
        .replace("__", "")
        .replace("`", "")
        .trim()
}

/**
 * Сравнение версий покомпонентно. Строковое сравнение здесь не годится:
 * "1.10" должно быть новее "1.9", а "1.8" — не новее "1.8".
 */
internal fun isNewer(remote: String, current: String): Boolean {
    val rParts = remote.trim().removePrefix("v").removePrefix("V").split(".").map { it.toIntOrNull() ?: 0 }
    val cParts = current.trim().removePrefix("v").removePrefix("V").split(".").map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(rParts.size, cParts.size)) {
        val r = rParts.getOrElse(i) { 0 }
        val c = cParts.getOrElse(i) { 0 }
        if (r != c) return r > c
    }
    return false
}
