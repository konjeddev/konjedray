package com.konjed.ray.data

import java.io.File
import android.content.Context
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE


enum class GeoFile(val label: String) {
    SITE("GeoSite"), IP("GeoIP");

    val prefix get() = label.lowercase() + ":"
    private val filename get() = label.lowercase() + ".dat"

    fun groups(dir: File): List<String> = index(File(dir, filename))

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
        /** Xray opens ordinary files. Replace previous downloads once per asset revision. */
        @Synchronized
        fun prepare(context: Context) {
            val dir = context.filesDir
            val marker = File(dir, "geo-manifest.txt")
            val manifest = context.assets.open("xray/manifest.txt").bufferedReader().use { it.readText() }
            if (marker.isFile && marker.readText() == manifest &&
                entries.all { File(dir, it.filename).length() > 0 }) return
            for (file in entries) {
                val tmp = File.createTempFile(file.filename, ".part", dir)
                try {
                    context.assets.open("xray/" + file.filename).use { input ->
                        tmp.outputStream().use { output -> input.copyTo(output) }
                    }
                    Files.move(tmp.toPath(), File(dir, file.filename).toPath(), ATOMIC_MOVE)
                } finally {
                    tmp.delete()
                }
            }
            marker.writeText(manifest)
        }

        private const val MAX_SIZE = 64 * 1024 * 1024
        private val CODE = Regex("[a-z0-9._!+-]+")
    }
}
