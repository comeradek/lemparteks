package com.lemparteks.app

import java.text.Normalizer
import java.util.Locale

/**
 * Parser placeholder dan validasi template Lempar Teks.
 *
 * Sengaja TANPA regex sama sekali. Versi sebelumnya memakai Regex yang
 * dikompilasi saat class pertama kali dimuat; di HP user kompilasi pola
 * itu gagal sehingga class ini tidak bisa dimuat (NoClassDefFoundError)
 * dan setiap tombol yang menyentuhnya (GO, gear, Bersihkan link) crash.
 * Semua parsing di sini manual dengan operasi string biasa.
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

    /** Skema dari template/URL, huruf kecil, atau null jika tidak ada. */
    fun schemeOf(url: String): String? {
        val colon = url.indexOf(':')
        if (colon <= 0) return null
        val scheme = url.substring(0, colon).lowercase(Locale.ROOT)
        if (scheme[0] !in 'a'..'z') return null
        for (c in scheme) {
            if (c !in 'a'..'z' && c !in '0'..'9' && c != '+' && c != '.' && c != '-') {
                return null
            }
        }
        return scheme
    }

    fun isBlockedScheme(scheme: String?): Boolean = scheme in BLOCKED_SCHEMES

    /** Skema custom dan skema sensitif perlu konfirmasi user sekali. */
    fun needsConfirmation(scheme: String?): Boolean =
        scheme != null && scheme != "https" && scheme != "http"

    fun isSensitiveScheme(scheme: String?): Boolean = scheme in CONFIRM_SCHEMES

    /** Nama-nama placeholder {...} yang ditemukan, urut sesuai kemunculan. */
    private fun placeholderNames(template: String): List<String> {
        val names = mutableListOf<String>()
        var i = 0
        while (i < template.length) {
            if (template[i] == '{') {
                val close = template.indexOf('}', i + 1)
                if (close < 0) break
                names.add(template.substring(i + 1, close))
                i = close + 1
            } else {
                i++
            }
        }
        return names
    }

    /** True jika ada kurung kurawal yang tidak berpasangan. */
    private fun hasUnpairedBraces(template: String): Boolean {
        var i = 0
        while (i < template.length) {
            when (template[i]) {
                '{' -> {
                    val close = template.indexOf('}', i + 1)
                    if (close < 0) return true
                    // Kurung buka lain di dalam pasangan = tidak berpasangan rapi.
                    if (template.substring(i + 1, close).contains('{')) return true
                    i = close + 1
                }
                '}' -> return true
                else -> i++
            }
        }
        return false
    }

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
        val unknown = placeholderNames(t).firstOrNull { it !in PLACEHOLDERS }
        if (unknown != null) {
            return "Placeholder {$unknown} tidak dikenal. Yang tersedia: " +
                PLACEHOLDERS.joinToString(", ") { "{$it}" }
        }
        if (hasUnpairedBraces(t)) {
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

    /**
     * Halaman utama tujuan untuk input kosong: skema + host saja.
     * Null jika template tidak punya halaman utama (tel:, mailto:, dsb).
     */
    fun homeUrl(template: String): String? {
        val t = template.trim()
        val sep = t.indexOf("://")
        if (sep <= 0) return null
        val scheme = t.substring(0, sep)
        val rest = t.substring(sep + 3)
        var end = rest.length
        for (i in rest.indices) {
            val c = rest[i]
            if (c == '/' || c == '?' || c == '#' || c == '{') { end = i; break }
        }
        val host = rest.substring(0, end)
        // http/https: halaman utama adalah domainnya.
        // Skema aplikasi: segmen pertama adalah jalur, bukan host,
        // jadi halaman utamanya cukup skemanya saja.
        return if (scheme == "http" || scheme == "https") {
            if (host.isEmpty()) null else "$scheme://$host/"
        } else {
            "$scheme://"
        }
    }

    /** Ganti semua placeholder dengan nilai dari teks input. */
    fun fill(template: String, input: String): String {
        val query = input.trim()
        val sb = StringBuilder()
        var i = 0
        while (i < template.length) {
            val c = template[i]
            if (c == '{') {
                val close = template.indexOf('}', i + 1)
                if (close > i) {
                    val name = template.substring(i + 1, close)
                    val value = when (name) {
                        "query" -> query
                        "encoded" -> percentEncode(query)
                        "slug" -> slugify(query)
                        "lowercase" -> query.lowercase(Locale.ROOT)
                        "uppercase" -> query.uppercase(Locale.ROOT)
                        "firstword" -> firstWord(query)
                        else -> null
                    }
                    if (value != null) {
                        sb.append(value)
                        i = close + 1
                        continue
                    }
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun firstWord(text: String): String {
        val trimmed = text.trim()
        val end = trimmed.indexOfFirst { it.isWhitespace() }
        return if (end < 0) trimmed else trimmed.substring(0, end)
    }

    /** Percent-encoding UTF-8. Spasi menjadi %20, unreserved tidak di-encode. */
    fun percentEncode(text: String): String {
        val hex = "0123456789ABCDEF"
        val sb = StringBuilder()
        for (byte in text.toByteArray(Charsets.UTF_8)) {
            val c = byte.toInt() and 0xFF
            val ch = c.toChar()
            if (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' ||
                ch == '-' || ch == '.' || ch == '_' || ch == '~'
            ) {
                sb.append(ch)
            } else {
                sb.append('%').append(hex[c shr 4]).append(hex[c and 0x0F])
            }
        }
        return sb.toString()
    }

    /** Huruf kecil, tanpa aksen, rangkaian non-alfanumerik menjadi satu '-'. */
    fun slugify(text: String): String {
        val normalized = try {
            Normalizer.normalize(text, Normalizer.Form.NFD)
        } catch (t: Throwable) {
            text
        }
        val sb = StringBuilder()
        var pendingSeparator = false
        for (raw in normalized) {
            val type = Character.getType(raw)
            if (type == Character.NON_SPACING_MARK.toInt() ||
                type == Character.COMBINING_SPACING_MARK.toInt() ||
                type == Character.ENCLOSING_MARK.toInt()
            ) {
                continue
            }
            val c = raw.lowercaseChar()
            if (c in 'a'..'z' || c in '0'..'9') {
                if (pendingSeparator && sb.isNotEmpty()) sb.append('-')
                pendingSeparator = false
                sb.append(c)
            } else {
                pendingSeparator = true
            }
        }
        return sb.toString()
    }

    /** Hapus URL dari teks dan rapikan spasi. Untuk teks share marketplace. */
    fun cleanLinks(text: String): String {
        val withoutUrls = StringBuilder()
        var i = 0
        while (i < text.length) {
            val urlLength = urlPrefixLength(text, i)
            if (urlLength > 0) {
                var j = i + urlLength
                while (j < text.length && !text[j].isWhitespace()) j++
                withoutUrls.append(' ')
                i = j
            } else {
                withoutUrls.append(text[i])
                i++
            }
        }
        // Rapikan spasi per baris, lalu batasi baris kosong beruntun.
        val lines = withoutUrls.toString().split('\n').map { line ->
            val sb = StringBuilder()
            var lastWasSpace = true
            for (c in line) {
                if (c == ' ' || c == '\t' || c == '\r') {
                    if (!lastWasSpace) sb.append(' ')
                    lastWasSpace = true
                } else {
                    sb.append(c)
                    lastWasSpace = false
                }
            }
            sb.toString().trim()
        }
        val result = StringBuilder()
        var blankRun = 0
        for (line in lines) {
            if (line.isEmpty()) {
                blankRun++
                if (blankRun <= 1 && result.isNotEmpty()) result.append('\n')
            } else {
                if (result.isNotEmpty() && !result.endsWith('\n')) result.append('\n')
                result.append(line)
                blankRun = 0
            }
        }
        return result.toString().trim()
    }

    /**
     * Isi awal input dari share biasa, berdasarkan isinya:
     * hanya link -> kosong; teks tanpa link -> teksnya;
     * caption plus link -> caption dibersihkan dari link.
     */
    fun shareInitialText(text: String): String {
        if (extractFirstUrl(text) == null) return text.trim()
        return cleanLinks(text)
    }

    /** URL pertama di dalam teks, atau null jika tidak ada. */
    fun extractFirstUrl(text: String): String? {
        var i = 0
        while (i < text.length) {
            val prefix = urlPrefixLength(text, i)
            if (prefix > 0) {
                var j = i + prefix
                while (j < text.length && !text[j].isWhitespace()) j++
                return text.substring(i, j)
            }
            i++
        }
        return null
    }

    /** Panjang awalan "http://" / "https://" di posisi i, atau 0 jika bukan URL. */
    private fun urlPrefixLength(text: String, i: Int): Int {
        val rest = text.substring(i, minOf(text.length, i + 8)).lowercase(Locale.ROOT)
        return when {
            rest.startsWith("https://") -> 8
            rest.startsWith("http://") -> 7
            else -> 0
        }
    }
}
