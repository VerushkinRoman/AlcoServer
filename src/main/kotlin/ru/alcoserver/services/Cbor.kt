package ru.alcoserver.services

/**
 * Минимальный CBOR-декодер (RFC 8949) в объёме WebAuthn.
 *
 * Разбираются только структуры, которые встречаются в `attestationObject` и COSE-ключе:
 * unsigned/negative integer, byte/text string, array и map с определённой длиной. Тегов,
 * indefinite-length и simple values в этих документах быть не должно, поэтому на них декодер
 * отвечает ошибкой, а не угадывает значение.
 */
internal sealed class CborValue {
    class Unsigned(val value: Long) : CborValue()
    class Negative(val value: Long) : CborValue()
    class Bytes(val value: ByteArray) : CborValue()
    class Text(val value: String) : CborValue()
    class ArrayValue(val items: List<CborValue>) : CborValue()
    class MapValue(val entries: List<Pair<CborValue, CborValue>>) : CborValue()
}

internal class CborException(message: String) : Exception(message)

internal class CborDecoder(private val data: ByteArray) {
    private var offset = 0

    fun decode(): CborValue {
        val value = readValue(depth = 0)
        if (offset != data.size) throw CborException("trailing bytes")
        return value
    }

    private fun readValue(depth: Int): CborValue {
        if (depth > MAX_DEPTH) throw CborException("nesting too deep")
        val initial = readByte().toInt() and 0xFF
        val major = initial shr 5
        val additional = initial and 0x1F
        return when (major) {
            MAJOR_UNSIGNED -> CborValue.Unsigned(readLength(additional))
            MAJOR_NEGATIVE -> CborValue.Negative(-1L - readLength(additional))
            MAJOR_BYTES -> CborValue.Bytes(readBytes(readLengthAsInt(additional, MAX_STRING_LENGTH)))
            MAJOR_TEXT -> CborValue.Text(
                String(readBytes(readLengthAsInt(additional, MAX_STRING_LENGTH)), Charsets.UTF_8)
            )
            MAJOR_ARRAY -> {
                val count = readLengthAsInt(additional, MAX_CONTAINER_LENGTH)
                CborValue.ArrayValue(List(count) { readValue(depth + 1) })
            }
            MAJOR_MAP -> {
                val count = readLengthAsInt(additional, MAX_CONTAINER_LENGTH)
                CborValue.MapValue(
                    List(count) { readValue(depth + 1) to readValue(depth + 1) }
                )
            }
            else -> throw CborException("unsupported major type $major")
        }
    }

    private fun readLength(additional: Int): Long = when {
        additional < LENGTH_ONE_BYTE -> additional.toLong()
        additional == LENGTH_ONE_BYTE -> readBytes(1)[0].toLong() and 0xFF
        additional == LENGTH_TWO_BYTES -> readUnsigned(2)
        additional == LENGTH_FOUR_BYTES -> readUnsigned(4)
        additional == LENGTH_EIGHT_BYTES -> readUnsigned(8)
        else -> throw CborException("indefinite or reserved length")
    }

    private fun readLengthAsInt(additional: Int, max: Int): Int {
        val length = readLength(additional)
        if (length < 0 || length > max) throw CborException("length out of range")
        return length.toInt()
    }

    private fun readUnsigned(byteCount: Int): Long {
        var result = 0L
        repeat(byteCount) {
            result = (result shl 8) or (readByte().toLong() and 0xFF)
        }
        return result
    }

    private fun readBytes(count: Int): ByteArray {
        if (count < 0 || offset + count > data.size) throw CborException("unexpected end of data")
        val slice = data.copyOfRange(offset, offset + count)
        offset += count
        return slice
    }

    private fun readByte(): Byte {
        if (offset >= data.size) throw CborException("unexpected end of data")
        return data[offset++]
    }

    private companion object {
        const val MAJOR_UNSIGNED = 0
        const val MAJOR_NEGATIVE = 1
        const val MAJOR_BYTES = 2
        const val MAJOR_TEXT = 3
        const val MAJOR_ARRAY = 4
        const val MAJOR_MAP = 5
        const val LENGTH_ONE_BYTE = 24
        const val LENGTH_TWO_BYTES = 25
        const val LENGTH_FOUR_BYTES = 26
        const val LENGTH_EIGHT_BYTES = 27
        const val MAX_DEPTH = 8
        const val MAX_CONTAINER_LENGTH = 64
        const val MAX_STRING_LENGTH = 64 * 1024
    }
}

/** Значение по текстовому ключу map'а CBOR. */
internal fun CborValue.MapValue.textEntry(key: String): CborValue? =
    entries.firstOrNull { (entryKey, _) -> (entryKey as? CborValue.Text)?.value == key }
        ?.second

/** Значение по целочисленному ключу map'а CBOR (ключи COSE_Key). */
internal fun CborValue.MapValue.intEntry(key: Int): CborValue? =
    entries.firstOrNull { (entryKey, _) ->
        when (entryKey) {
            is CborValue.Unsigned -> entryKey.value == key.toLong()
            is CborValue.Negative -> entryKey.value == key.toLong()
            else -> false
        }
    }?.second
