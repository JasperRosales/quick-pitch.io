package io.quickpitch.core.imports

class BadFileException(message: String) : Exception(message)

/**
 * A small DEFLATE decoder (RFC 1951). Slides, Word files and PDFs are all deflate inside, and neither
 * Kotlin/Wasm nor common code has one built in.
 */
internal class Inflate(private val input: ByteArray, private var pos: Int, private val end: Int, private val maxOutput: Int) {
    private var bits = 0
    private var bitCount = 0
    private var out = ByteArray(minOf(maxOutput, maxOf(1024, (end - pos) * 4)))
    private var size = 0

    fun run(): ByteArray {
        do {
            val last = take(1) == 1
            when (take(2)) {
                0 -> stored()
                1 -> compressed(fixedLiterals, fixedDistances)
                2 -> dynamic()
                else -> throw BadFileException("Unknown compression block")
            }
        } while (!last)
        return out.copyOf(size)
    }

    private fun take(count: Int): Int {
        while (bitCount < count) {
            if (pos >= end) throw BadFileException("Compressed data ended early")
            bits = bits or ((input[pos++].toInt() and 0xff) shl bitCount)
            bitCount += 8
        }
        val value = bits and ((1 shl count) - 1)
        bits = bits ushr count
        bitCount -= count
        return value
    }

    private fun emit(byte: Byte) {
        if (size == out.size) {
            if (size >= maxOutput) throw BadFileException("File is too large when unpacked")
            out = out.copyOf(minOf(maxOutput.toLong(), out.size * 2L).toInt())
        }
        out[size++] = byte
    }

    private fun stored() {
        bits = 0
        bitCount = 0
        if (pos + 4 > end) throw BadFileException("Compressed data ended early")
        val length = (input[pos].toInt() and 0xff) or ((input[pos + 1].toInt() and 0xff) shl 8)
        pos += 4
        if (pos + length > end) throw BadFileException("Compressed data ended early")
        repeat(length) { emit(input[pos++]) }
    }

    private fun dynamic() {
        val literalCount = take(5) + 257
        val distanceCount = take(5) + 1
        val codeCount = take(4) + 4
        val codeLengths = IntArray(19)
        repeat(codeCount) { codeLengths[codeOrder[it]] = take(3) }
        val codes = Huffman(codeLengths)
        val lengths = IntArray(literalCount + distanceCount)
        var i = 0
        while (i < lengths.size) {
            val symbol = codes.decode()
            if (symbol < 16) {
                lengths[i++] = symbol
                continue
            }
            val value = if (symbol == 16) lengths.getOrElse(i - 1) { throw BadFileException("Bad code lengths") } else 0
            val repeat = when (symbol) {
                16 -> 3 + take(2)
                17 -> 3 + take(3)
                else -> 11 + take(7)
            }
            if (i + repeat > lengths.size) throw BadFileException("Bad code lengths")
            repeat(repeat) { lengths[i++] = value }
        }
        compressed(Huffman(lengths.copyOf(literalCount)), Huffman(lengths.copyOfRange(literalCount, lengths.size)))
    }

    private fun compressed(literals: Huffman, distances: Huffman) {
        while (true) {
            val symbol = literals.decode()
            when {
                symbol < 256 -> emit(symbol.toByte())
                symbol == 256 -> return
                else -> {
                    val l = symbol - 257
                    if (l >= lengthBase.size) throw BadFileException("Bad length code")
                    val length = lengthBase[l] + take(lengthExtra[l])
                    val d = distances.decode()
                    if (d >= distanceBase.size) throw BadFileException("Bad distance code")
                    val distance = distanceBase[d] + take(distanceExtra[d])
                    if (distance > size) throw BadFileException("Bad distance")
                    repeat(length) { emit(out[size - distance]) }
                }
            }
        }
    }

    private fun Huffman.decode(): Int {
        var code = 0
        var first = 0
        var index = 0
        for (length in 1..15) {
            code = code or take(1)
            val count = counts[length]
            if (code - count < first) return symbols[index + (code - first)]
            index += count
            first = (first + count) shl 1
            code = code shl 1
        }
        throw BadFileException("Bad compressed data")
    }

    private class Huffman(lengths: IntArray) {
        val counts = IntArray(16)
        val symbols = IntArray(lengths.size)

        init {
            lengths.forEach { counts[it]++ }
            counts[0] = 0
            val offsets = IntArray(16)
            for (i in 1..15) offsets[i] = offsets[i - 1] + counts[i - 1]
            lengths.forEachIndexed { symbol, length -> if (length != 0) symbols[offsets[length]++] = symbol }
        }
    }

    private companion object {
        val codeOrder = intArrayOf(16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15)
        val lengthBase = intArrayOf(3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258)
        val lengthExtra = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0)
        val distanceBase = intArrayOf(1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577)
        val distanceExtra = intArrayOf(0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13)
        val fixedLiterals = Huffman(IntArray(288) { if (it < 144) 8 else if (it < 256) 9 else if (it < 280) 7 else 8 })
        val fixedDistances = Huffman(IntArray(30) { 5 })
    }
}

/** Largest single part we will unpack. Real slide text is a few hundred kilobytes. */
internal const val MAX_PART = 64 * 1024 * 1024

internal fun inflate(input: ByteArray, from: Int = 0, to: Int = input.size): ByteArray = Inflate(input, from, to, MAX_PART).run()

/** Inflate with the two-byte zlib header that PDF streams carry. */
internal fun inflateZlib(input: ByteArray): ByteArray = inflate(input, 2, input.size)
