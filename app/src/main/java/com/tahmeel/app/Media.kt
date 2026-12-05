package com.tahmeel.app

import com.yausername.youtubedl_android.mapper.VideoFormat
import com.yausername.youtubedl_android.mapper.VideoInfo
import java.util.Locale

/** معلومات الفيديو اللي بنعرضها للمستخدم بعد ما نحلل اللينك. */
data class MediaInfo(
    val url: String,
    val title: String,
    val uploader: String?,
    val durationSec: Int,
    val thumbnail: String?,
    val videoOptions: List<DownloadOption>,
    val audioOptions: List<DownloadOption>,
)

enum class Kind { VIDEO, AUDIO }

/**
 * اختيار تحميل واحد (جودة معينة فيديو أو صوت).
 * quality: للفيديو = الدقة (720، 1080...) و 0 = أفضل جودة متاحة.
 *          للصوت = الـ kbps (لـ MP3)، و 0 = الجودة الأصلية.
 */
data class DownloadOption(
    val kind: Kind,
    val quality: Int,
    val audioFormat: String = "",
    val label: String,
    val badge: String = "",
    val sizeBytes: Long = 0,
)

private fun VideoFormat.isAudioOnly() =
    vcodec == "none" && acodec != null && acodec != "none"

private fun VideoFormat.hasAudio() = acodec != null && acodec != "none"

/** الدقة بنفس طريقة yt-dlp (أصغر بُعد) عشان الفيديوهات الطولية زي الريلز تتحسب صح. */
private fun VideoFormat.res(): Int =
    if (width > 0 && height > 0) minOf(width, height) else height

private fun VideoFormat.size(durationSec: Int): Long = when {
    fileSize > 0 -> fileSize
    fileSizeApproximate > 0 -> fileSizeApproximate
    tbr > 0 && durationSec > 0 -> tbr.toLong() * 1000 / 8 * durationSec
    else -> 0
}

private fun badgeFor(res: Int) = when {
    res >= 2160 -> "4K"
    res >= 1440 -> "2K"
    res >= 1080 -> "Full HD"
    res >= 720 -> "HD"
    else -> ""
}

fun VideoInfo.toMediaInfo(sourceUrl: String): MediaInfo {
    val all = formats.orEmpty()
    val dur = duration

    val audioOnly = all.filter { it.isAudioOnly() }
    val bestAudio = audioOnly.maxByOrNull { if (it.abr > 0) it.abr else it.tbr }
    val bestAudioSize = bestAudio?.size(dur) ?: 0L

    val videoFormats = all.filter { it.vcodec != "none" && it.res() > 0 }
    val videoOptions = videoFormats
        .groupBy { it.res() }
        .toSortedMap(reverseOrder())
        .map { (res, list) ->
            val best = list.maxByOrNull { it.size(dur) }!!
            val size = best.size(dur) + if (best.hasAudio()) 0L else bestAudioSize
            DownloadOption(
                kind = Kind.VIDEO,
                quality = res,
                label = "${res}p",
                badge = badgeFor(res),
                sizeBytes = size,
            )
        }
        .ifEmpty {
            // مواقع مش بتدّي تفاصيل الجودات: نحمّل أفضل حاجة متاحة
            val onlyAudio = all.isNotEmpty() && all.all { it.isAudioOnly() }
            if (onlyAudio) emptyList()
            else listOf(DownloadOption(Kind.VIDEO, 0, label = "أفضل جودة متاحة", sizeBytes = fileSize))
        }

    fun mp3(kbps: Int, badge: String = "") = DownloadOption(
        kind = Kind.AUDIO,
        quality = kbps,
        audioFormat = "mp3",
        label = "MP3 • $kbps kbps",
        badge = badge,
        sizeBytes = if (dur > 0) kbps.toLong() * 1000 / 8 * dur else 0,
    )

    val audioOptions = listOf(
        mp3(320, "عالية"),
        mp3(192),
        mp3(128, "حجم صغير"),
        DownloadOption(
            kind = Kind.AUDIO,
            quality = 0,
            audioFormat = "m4a",
            label = "M4A • الجودة الأصلية",
            badge = "بدون تحويل",
            sizeBytes = bestAudioSize,
        ),
    )

    return MediaInfo(
        url = webpageUrl ?: sourceUrl,
        title = title ?: fulltitle ?: "بدون عنوان",
        uploader = uploader,
        durationSec = dur,
        thumbnail = thumbnail,
        videoOptions = videoOptions,
        audioOptions = audioOptions,
    )
}

fun formatSize(bytes: Long): String {
    if (bytes <= 0) return ""
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024) String.format(Locale.US, "%.2f GB", mb / 1024)
    else String.format(Locale.US, "%.1f MB", mb)
}

fun formatDuration(sec: Int): String {
    if (sec <= 0) return ""
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}

/** يطلع أول لينك من أي نص (لما المستخدم يعمل مشاركة من تطبيق تاني بيبعت نص فيه لينك). */
fun extractUrl(text: String?): String? {
    if (text.isNullOrBlank()) return null
    return Regex("""https?://\S+""").find(text)?.value?.trimEnd('.', ',', ')', ']', '"', '\'')
}
