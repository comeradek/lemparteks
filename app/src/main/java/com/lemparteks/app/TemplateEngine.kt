package com.lemparteks.app

import java.text.Normalizer
import java.util.Locale

/**
 * Parser placeholder dan validasi template Lempar Teks.
 * Murni Kotlin tanpa dependensi Android supaya bisa di-unit-test.
 */
object TemplateEngine {

    val PLACEHOLDERS = listOf(
        "query", "encoded", "slug", "lowercase", "uppercase", "firstword"
    )

    private val BLOCKED_SCHEMES = setOf(
        "intent", "file", "content", "javascript", "data", "blob",
        "view-source", "about", "chrome", "filesystem"
    )

    private val CONFIRM_SCHEMES = setOf(
        "tel", "sms", "smsto", "mailto", "geo", "market"
    )

    private val PLACEHOLDER_REGEX = Regex("\\{([^{}]*)}")
    private val SCHEME_REGEX = Regex("[a-z][a-z0-9+.-]*")
    private val URL_REGEX = Regex("https?://\\S+", RegexOption.IGNORE_CASE)

    /** Skema dari template/URL, huruf kecil, atau null jika tidak ada. */
    fun schemeOf(url: String): String? {
        val colon = url.indexOf(':')
        if (colon <= 0) return null
        val scheme = url.substring(0, colon).lowercase(Locale.ROOT)
        return if (SCHEME_REGEX.matches(scheme)) scheme else null
    }

    fun isBlockedScheme(scheme: String?): Boolean = scheme in BLOCKED_SCHEMES

    /** Skema custom dan skema sensitif perlu konfirmasi user sekali. */
    fun needsConfirmation(scheme: String?): Boolean =
        scheme != null && scheme != "https" && scheme != "http"

    fun isSensitiveScheme(scheme: String?): Boolean = scheme in CONFIRM_SCHEMES

    /**
     * Validasi template sebelum disimpan.
     * Mengembalikan pesan kesalahan, atau null jika valid.
     */
    fun validateTemplate(template: String): String? {
        val t = template.trim()
        if (t.isEmpty()) return "Template tidak boleh kosong."
        if (t.any { it.isISOControl() }) {
            return "Template mengandung karakter kontrol atau baris baru."
        }
        if (t.any { it.isWhitespace() }) {
            return "Template tidak boleh mengandung spasi. Gunakan {encoded} untuk teks pencarian."
        }
        val scheme = schemeOf(t)
            ?: return "Template harus diawali skema, misalnya https:// atau contohapp://"
        if (isBlockedScheme(scheme)) {
            return "Skema \"$scheme\" diblokir demi keamanan."
        }
        val found = PLACEHOLDER_REGEX.findAll(t).map { it.groupValues[1] }.toList()
        val unknown = found.firstOrNull { it !in PLACEHOLDERS }
        if (unknown != null) {
            return "Placeholder {$unknown} tidak dikenal. Yang tersedia: " +
                PLACEHOLDERS.joinToString(", ") { "{$it}" }
        }
        val leftover = PLACEHOLDER_REGEX.replace(t, "")
        if (leftover.contains('{') || leftover.contains('}')) {
            return "Kurung kurawal tidak berpasangan. Format placeholder contoh: {encoded}"
        }
        return null
    }

    /** Fallback hanya boleh https/http. Mengembalikan pesan kesalahan atau null. */
    fun validateFallback(fallback: String): String? {
        val f = fallback.trim()
        if (f.isEmpty()) return null
        val scheme = schemeOf(f)
        if (scheme != "https" && scheme != "http") {
            return "Fallback URL hanya boleh https:// atau http://"
        }
        return validateTemplate(f)
    }

    /** Ganti semua placeholder dengan nilai dari teks input. */
    fun fill(template: String, input: String): String {
        val query = input.trim()
        return PLACEHOLDER_REGEX.replace(template) { match ->
            when (match.groupValues[1]) {
                "query" -> query
                "encoded" -> percentEncode(query)
                "slug" -> slugify(query)
                "lowercase" -> query.lowercase(Locale.ROOT)
                "uppercase" -> query.uppercase(Locale.ROOT)
                "firstword" -> query.split(Regex("\\s+")).firstOrNull().orEmpty()
                else -> match.value
            }
        }
    }

    /** Percent-encoding UTF-8. Spasi menjadi %20, unreserved tidak di-encode. */
    fun percentEncode(text: String): String {
        val sb = StringBuilder()
        for (byte in text.toByteArray(Charsets.UTF_8)) {
            val c = byte.toInt() and 0xFF
            val ch = c.toChar()
            if (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' ||
                ch == '-' || ch == '.' || ch == '_' || ch == '~'
            ) {
                sb.append(ch)
            } else {
                sb.append('%').append(String.format("%02X", c))
            }
        }
        return sb.toString()
    }

    /** Huruf kecil, tanpa aksen, rangkaian non-alfanumerik menjadi satu '-'. */
    fun slugify(text: String): String {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        return normalized.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
    }

    /** Hapus URL dari teks dan rapikan spasi. Untuk teks share marketplace. */
    fun cleanLinks(text: String): String =
        URL_REGEX.replace(text, " ")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex(" *\\n *"), "\n")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
}
