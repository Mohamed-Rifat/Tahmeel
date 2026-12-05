package com.tahmeel.app

import java.io.IOException
import java.net.UnknownHostException

/** يحوّل أخطاء yt-dlp لرسالة مفهومة بالعربي. */
fun friendlyError(e: Throwable): String {
    val raw = (e.message ?: e.toString())
    val msg = raw.lowercase()
    val lastError = raw.lines().lastOrNull { it.contains("ERROR", ignoreCase = true) }
        ?.substringAfter("ERROR:")?.trim()?.take(250)

    return when {
        e is UnknownHostException || "unable to resolve host" in msg ||
            "temporary failure in name resolution" in msg || "network is unreachable" in msg ->
            "مفيش اتصال بالإنترنت. اتأكد من النت وجرّب تاني."
        "unsupported url" in msg -> "اللينك ده مش مدعوم أو مش لينك فيديو."
        "sign in to confirm" in msg || "not a bot" in msg ->
            "الموقع طالب تأكيد إنك مش روبوت. جرّب «تحديث محرك التحميل» من القائمة، أو استنى شوية وجرّب تاني."
        "private video" in msg || "this video is private" in msg -> "الفيديو ده خاص ومش متاح للتحميل."
        "video unavailable" in msg || "not available" in msg -> "الفيديو ده مش متاح (ممكن يكون اتمسح أو محجوب في بلدك)."
        "age" in msg && "restricted" in msg -> "الفيديو ده محتاج تسجيل دخول (مقيّد بالسن)."
        "login" in msg || "log in" in msg || "cookies" in msg -> "الفيديو ده محتاج تسجيل دخول على الموقع."
        "no space left" in msg -> "مفيش مساحة كفاية على الموبايل."
        "requested format is not available" in msg -> "الجودة دي مش متاحة، جرّب جودة تانية."
        e is IOException -> "حصلت مشكلة في الحفظ: ${e.message}"
        lastError != null -> "حصلت مشكلة: $lastError"
        else -> "حصلت مشكلة: ${raw.take(250)}"
    }
}
