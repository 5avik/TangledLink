package com.v2ray.ang.handler

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.Locale

internal object GeoCategories {
    fun read(file: File): Set<String> = try {
        RandomAccessFile(file, "r").use { input ->
            val end = input.length()
            require(end in 1..128L * 1024 * 1024)
            buildSet {
                while (input.filePointer < end) {
                    val tag = input.varint(end)
                    if (tag != 10L) {
                        input.skipField(tag, end)
                        continue
                    }
                    val entryEnd = input.fieldEnd(end)
                    if (input.filePointer < entryEnd && input.varint(entryEnd) == 10L) {
                        val nameEnd = input.fieldEnd(entryEnd)
                        val length = (nameEnd - input.filePointer).toInt()
                        if (length in 1..128) {
                            val name = ByteArray(length).also(input::readFully).decodeToString().lowercase(Locale.ROOT)
                            if (name.matches(Regex("[a-z0-9._-]+"))) add(name)
                        }
                    }
                    input.seek(entryEnd)
                }
            }
        }
    } catch (_: IOException) {
        emptySet()
    } catch (_: IllegalArgumentException) {
        emptySet()
    }

    fun suggestions(value: String, prefix: String, available: Set<String>): List<String> {
        val tail = value.substringAfterLast(',').trim().lowercase(Locale.ROOT)
        if (!tail.startsWith(prefix) || '@' in tail) return emptyList()
        val query = tail.removePrefix(prefix)
        return available.asSequence().filter { it.startsWith(query) && it != query }.sorted().take(6)
            .map { prefix + it }.toList()
    }

    fun valid(value: String, prefix: String, available: Set<String>): Boolean =
        value.split(',').all { part ->
            val entry = part.trim().lowercase(Locale.ROOT)
            if (!entry.startsWith(prefix)) return@all true
            val category = entry.removePrefix(prefix).removePrefix("!").substringBefore('@')
            category.isNotEmpty() && (available.isEmpty() || category in available)
        }

    private fun RandomAccessFile.varint(limit: Long): Long {
        var result = 0L
        repeat(9) { index ->
            require(filePointer < limit)
            val byte = readUnsignedByte()
            result = result or ((byte and 127).toLong() shl (7 * index))
            if (byte < 128) return result
        }
        throw IOException("Invalid geo asset field")
    }

    private fun RandomAccessFile.fieldEnd(limit: Long): Long {
        val length = varint(limit)
        require(length in 0..(limit - filePointer))
        return filePointer + length
    }

    private fun RandomAccessFile.skipField(tag: Long, limit: Long) {
        val destination = when ((tag and 7).toInt()) {
            0 -> { varint(limit); filePointer }
            1 -> filePointer + 8
            2 -> fieldEnd(limit)
            5 -> filePointer + 4
            else -> throw IOException("Invalid geo asset type")
        }
        require(destination <= limit)
        seek(destination)
    }
}
