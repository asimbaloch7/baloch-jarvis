package com.balochcoder.assistant.data

import com.balochcoder.assistant.domain.Kind
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.Base64
import javax.crypto.SecretKey

/** Encrypt the three user text fields together; authenticate the stable row identity and kind. */
internal object EntryCipher {
    data class Fields(val title: String, val body: String, val project: String)
    private const val MAX_RECORD = 100_000
    private fun associated(packageName: String, id: Long, kind: Kind) =
        "$packageName:entries:v2:$id:${kind.name}".toByteArray(Charsets.UTF_8)

    fun encrypt(fields: Fields, key: SecretKey, packageName: String, id: Long, kind: Kind): String {
        val bytes = ByteArrayOutputStream().also { out ->
            DataOutputStream(out).use { stream ->
                listOf(fields.title, fields.body, fields.project).forEach { value ->
                    val b = value.toByteArray(Charsets.UTF_8)
                    try { require(b.size <= 48_000); stream.writeInt(b.size); stream.write(b) }
                    finally { b.fill(0) }
                }
            }
        }.toByteArray()
        try {
            return ("v2:" + Base64.getEncoder().encodeToString(ArchiveCipher.encrypt(bytes, key, associated(packageName,id,kind)))).also { require(it.length <= MAX_RECORD) }
        } finally { bytes.fill(0) }
    }

    fun decrypt(record: String, key: SecretKey, packageName: String, id: Long, kind: Kind): Fields {
        require(record.length <= MAX_RECORD && record.startsWith("v2:"))
        val plain = ArchiveCipher.decrypt(Base64.getDecoder().decode(record.substring(3)), key, associated(packageName,id,kind))
        try {
            val stream = DataInputStream(ByteArrayInputStream(plain))
            fun field(): String {
                val size = stream.readInt()
                require(size in 0..48_000 && size <= stream.available())
                val b = ByteArray(size)
                try { stream.readFully(b); return String(b, Charsets.UTF_8) }
                finally { b.fill(0) }
            }
            val result = Fields(field(), field(), field())
            check(stream.available() == 0)
            return result
        } finally { plain.fill(0) }
    }
}
