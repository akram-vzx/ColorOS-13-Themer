package com.akram.coloros13themer

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** An in-memory lockstyle zip. Entry names are stored relative to [root] (the folder that holds manifest.xml). */
class LockStyle(
    /** full entry name -> bytes (null for directories) */
    val entries: LinkedHashMap<String, ByteArray?>,
    /** e.g. "advance/" or "" */
    val root: String
) {
    fun bytes(rel: String): ByteArray? = entries[root + rel]
    fun has(rel: String): Boolean = entries.containsKey(root + rel)

    companion object {
        fun load(data: ByteArray): LockStyle {
            val map = LinkedHashMap<String, ByteArray?>()
            ZipInputStream(ByteArrayInputStream(data)).use { zin ->
                while (true) {
                    val e = zin.nextEntry ?: break
                    val name = e.name.replace('\\', '/')
                    if (e.isDirectory) {
                        map[name] = null
                    } else {
                        val bo = ByteArrayOutputStream()
                        zin.copyTo(bo)
                        map[name] = bo.toByteArray()
                    }
                }
            }
            val mf = map.keys.firstOrNull { it == "manifest.xml" || it.endsWith("/manifest.xml") }
                ?: throw IllegalArgumentException("manifest.xml not found in the zip")
            val root = mf.removeSuffix("manifest.xml")
            return LockStyle(map, root)
        }
    }
}

/** Writes entries like the original lockstyle: png/jpg/ttf STORED, text DEFLATED. */
class LockStyleWriter(out: OutputStream) {
    private val zos = ZipOutputStream(out)
    private val written = HashSet<String>()

    fun dir(name: String) {
        if (!written.add(name)) return
        zos.putNextEntry(ZipEntry(name))
        zos.closeEntry()
    }

    fun file(name: String, data: ByteArray) {
        if (!written.add(name)) return
        val lower = name.lowercase()
        val stored = lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
            lower.endsWith(".ttf") || lower.endsWith(".webp")
        val e = ZipEntry(name)
        if (stored) {
            e.method = ZipEntry.STORED
            e.size = data.size.toLong()
            e.compressedSize = data.size.toLong()
            val crc = CRC32()
            crc.update(data)
            e.crc = crc.value
        } else {
            e.method = ZipEntry.DEFLATED
        }
        zos.putNextEntry(e)
        zos.write(data)
        zos.closeEntry()
    }

    fun close() {
        zos.finish()
        zos.close()
    }
}
