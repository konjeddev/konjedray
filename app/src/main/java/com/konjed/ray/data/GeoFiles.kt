package com.konjed.ray.data

import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.security.MessageDigest

enum class GeoFile(val label: String) {
    SITE("GeoSite"), IP("GeoIP");

    val prefix get() = label.lowercase() + ":"
    private val filename get() = label.lowercase() + ".dat"

    fun read(dir: File): GeoIndex {
        val file = File(dir, filename)
        if (!file.exists()) return GeoIndex()
        return GeoIndex(index(file), file.lastModified())
    }

    private fun <T> fetch(suffix: String, read: (InputStream) -> T): T {
        val url = "https://github.com/Loyalsoldier/v2ray-rules-dat/releases/latest/download/"
        val connection = URL(url + filename + suffix).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.useCaches = false
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            return connection.inputStream.buffered().use(read)
        } finally {
            connection.disconnect()
        }
    }

    fun install(dir: File, selected: List<String>): GeoIndex {
        val expected = fetch(".sha256sum") { input ->
            val bytes = ByteArray(64)
            java.io.DataInputStream(input).readFully(bytes)
            String(bytes, Charsets.US_ASCII)
        }
        val tmp = File.createTempFile(filename, ".part", dir)
        try {
            val hash = MessageDigest.getInstance("SHA-256")
            fetch("") { input ->
                tmp.outputStream().use { out ->
                    val buffer = ByteArray(65536)
                    var size = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        size += count
                        check(size <= MAX_SIZE)
                        hash.update(buffer, 0, count)
                        out.write(buffer, 0, count)
                    }
                    out.fd.sync()
                }
            }
            check(hash.digest().joinToString("") { "%02x".format(it) } == expected) { "SHA-256" }
            val groups = index(tmp)
            val removed = selected.filter { it.startsWith(prefix) && it !in groups }
            check(removed.isEmpty()) { "Missing: ${removed.joinToString()}" }
            Files.move(tmp.toPath(), File(dir, filename).toPath(), ATOMIC_MOVE)
            return GeoIndex(groups, File(dir, filename).lastModified())
        } finally {
            tmp.delete()
        }
    }

    // Both protobuf lists store repeated field 1 entries with a leading field 1 code.
    // Skip the nested domains/CIDRs without allocating the full database.
    private fun index(file: File): List<String> {
        val length = file.length()
        require(length in 1..MAX_SIZE.toLong())
        val codes = sortedSetOf<String>()
        file.inputStream().buffered().use { input ->
            var offset = 0
            fun number(): Int {
                var value = 0
                for (shift in 0..21 step 7) {
                    val b = input.read()
                    require(b >= 0)
                    offset++
                    value = value or ((b and 127) shl shift)
                    if (b < 128) return value
                }
                error("Invalid protobuf length")
            }
            while (offset < length) {
                require(number() == 10)
                val end = number() + offset
                require(end <= length && number() == 10)
                val size = number()
                require(size in 1..256 && offset + size <= end)
                val code = ByteArray(size)
                java.io.DataInputStream(input).readFully(code)
                offset += size
                val name = String(code, Charsets.US_ASCII).lowercase()
                if (name.matches(CODE) && offset < end) codes += prefix + name
                while (offset < end) {
                    val skipped = input.skip((end - offset).toLong()).toInt()
                    require(skipped > 0)
                    offset += skipped
                }
            }
        }
        require(codes.isNotEmpty())
        return codes.toList()
    }

    companion object {
        private const val MAX_SIZE = 64 * 1024 * 1024
        private val CODE = Regex("[a-z0-9._!+-]+")
    }
}

data class GeoIndex(val groups: List<String> = emptyList(), val installed: Long = 0)
