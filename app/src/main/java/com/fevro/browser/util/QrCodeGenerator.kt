package com.fevro.browser.util

import java.nio.charset.StandardCharsets

/**
 * Pure-Kotlin ISO/IEC 18004 QR Code encoder (Byte mode, Error Correction Level L, Versions 1..12).
 * Zero third-party dependencies — generates crisp, standards-compliant scannable QR matrices for URLs up to 367 UTF-8 bytes.
 */
object QrCodeGenerator {

    data class QrMatrix(
        val size: Int,
        val version: Int,
        val modules: BooleanArray
    ) {
        fun get(x: Int, y: Int): Boolean = modules[y * size + x]

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is QrMatrix) return false
            return size == other.size && version == other.version && modules.contentEquals(other.modules)
        }

        override fun hashCode(): Int {
            var result = size
            result = 31 * result + version
            result = 31 * result + modules.contentHashCode()
            return result
        }
    }

    private data class VersionSpec(
        val version: Int,
        val totalCodewords: Int,
        val ecCodewordsPerBlock: Int,
        val numBlocksG1: Int,
        val dataCodewordsG1: Int,
        val numBlocksG2: Int = 0,
        val dataCodewordsG2: Int = 0,
        val alignmentCenters: IntArray = intArrayOf()
    ) {
        val totalDataCodewords: Int
            get() = numBlocksG1 * dataCodewordsG1 + numBlocksG2 * dataCodewordsG2
    }

    // Standard ISO/IEC 18004 Level-L specs for Versions 1..12
    private val VERSION_SPECS = listOf(
        VersionSpec(1, 26, 7, 1, 19, alignmentCenters = intArrayOf()),
        VersionSpec(2, 44, 10, 1, 34, alignmentCenters = intArrayOf(6, 18)),
        VersionSpec(3, 70, 15, 1, 55, alignmentCenters = intArrayOf(6, 22)),
        VersionSpec(4, 100, 20, 1, 80, alignmentCenters = intArrayOf(6, 26)),
        VersionSpec(5, 134, 26, 1, 108, alignmentCenters = intArrayOf(6, 30)),
        VersionSpec(6, 172, 18, 2, 68, alignmentCenters = intArrayOf(6, 34)),
        VersionSpec(7, 196, 20, 2, 78, alignmentCenters = intArrayOf(6, 22, 38)),
        VersionSpec(8, 242, 24, 2, 97, alignmentCenters = intArrayOf(6, 24, 42)),
        VersionSpec(9, 292, 30, 2, 116, alignmentCenters = intArrayOf(6, 26, 46)),
        VersionSpec(10, 346, 18, 2, 68, 2, 69, alignmentCenters = intArrayOf(6, 28, 50)),
        VersionSpec(11, 404, 20, 4, 81, alignmentCenters = intArrayOf(6, 30, 54)),
        VersionSpec(12, 466, 24, 2, 92, 2, 93, alignmentCenters = intArrayOf(6, 32, 58))
    )

    // Precomputed 15-bit BCH format info strings for Level L (01) and masks 0..7 (already XOR'd with 0x5412)
    private val FORMAT_INFO_L = intArrayOf(
        0x77C4, 0x72F3, 0x7DAA, 0x789D, 0x662F, 0x6318, 0x6C41, 0x6976
    )

    // Precomputed 18-bit Golay version info strings for Versions 7..12
    private val VERSION_INFO = mapOf(
        7 to 0x07C94,
        8 to 0x085BC,
        9 to 0x09A99,
        10 to 0x0A4D3,
        11 to 0x0BBF6,
        12 to 0x0C762
    )

    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            GF_EXP[i] = GF_EXP[i - 255]
        }
    }

    /**
     * Encodes [content] as a QR code matrix (Level L, Byte mode).
     * Returns null if [content] is empty or exceeds Version 12 capacity (~367 bytes).
     */
    fun encode(content: String): QrMatrix? {
        if (content.isEmpty()) return null
        val bytes = content.toByteArray(StandardCharsets.UTF_8)
        val spec = VERSION_SPECS.firstOrNull { candidate ->
            val countBits = if (candidate.version <= 9) 8 else 16
            val totalBits = 4 + countBits + bytes.size * 8
            totalBits <= candidate.totalDataCodewords * 8
        } ?: return null

        val dataCodewords = buildDataCodewords(bytes, spec)
        val interleaved = interleaveWithEcc(dataCodewords, spec)
        val size = spec.version * 4 + 17

        val baseModules = BooleanArray(size * size)
        val isFunction = BooleanArray(size * size)
        placeFunctionPatterns(spec, size, baseModules, isFunction)
        placeDataBits(interleaved, size, baseModules, isFunction)

        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        var bestGrid = baseModules

        for (mask in 0..7) {
            val candidate = baseModules.copyOf()
            applyMask(mask, size, candidate, isFunction)
            placeFormatInfo(mask, size, candidate)
            if (spec.version >= 7) {
                placeVersionInfo(spec.version, size, candidate)
            }
            val penalty = computePenalty(size, candidate)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
                bestGrid = candidate
            }
        }
        // Ensure format info is written on final grid
        placeFormatInfo(bestMask, size, bestGrid)
        return QrMatrix(size = size, version = spec.version, modules = bestGrid)
    }

    private fun buildDataCodewords(bytes: ByteArray, spec: VersionSpec): IntArray {
        val bits = ArrayList<Boolean>(spec.totalDataCodewords * 8)
        fun appendBits(value: Int, length: Int) {
            for (i in length - 1 downTo 0) {
                bits.add(((value ushr i) and 1) != 0)
            }
        }
        // Mode indicator: Byte = 0100
        appendBits(0b0100, 4)
        // Character count indicator
        appendBits(bytes.size, if (spec.version <= 9) 8 else 16)
        // Payload bytes
        for (b in bytes) {
            appendBits(b.toInt() and 0xFF, 8)
        }
        // Terminator (up to 4 zero bits)
        val maxBits = spec.totalDataCodewords * 8
        val terminator = minOf(4, maxBits - bits.size)
        repeat(terminator) { bits.add(false) }
        // Pad to byte boundary
        while (bits.size % 8 != 0) bits.add(false)

        val codewords = IntArray(spec.totalDataCodewords)
        val byteCount = bits.size / 8
        for (i in 0 until byteCount) {
            var v = 0
            for (b in 0 until 8) {
                v = (v shl 1) or if (bits[i * 8 + b]) 1 else 0
            }
            codewords[i] = v
        }
        // Pad codewords alternating 0xEC, 0x11
        var padIdx = 0
        for (i in byteCount until spec.totalDataCodewords) {
            codewords[i] = if (padIdx % 2 == 0) 0xEC else 0x11
            padIdx++
        }
        return codewords
    }

    private fun interleaveWithEcc(data: IntArray, spec: VersionSpec): IntArray {
        val totalBlocks = spec.numBlocksG1 + spec.numBlocksG2
        val dataBlocks = ArrayList<IntArray>(totalBlocks)
        val eccBlocks = ArrayList<IntArray>(totalBlocks)
        val genPoly = rsGeneratorPoly(spec.ecCodewordsPerBlock)

        var offset = 0
        repeat(spec.numBlocksG1) {
            val block = data.copyOfRange(offset, offset + spec.dataCodewordsG1)
            offset += spec.dataCodewordsG1
            dataBlocks.add(block)
            eccBlocks.add(rsComputeRemainder(block, genPoly))
        }
        repeat(spec.numBlocksG2) {
            val block = data.copyOfRange(offset, offset + spec.dataCodewordsG2)
            offset += spec.dataCodewordsG2
            dataBlocks.add(block)
            eccBlocks.add(rsComputeRemainder(block, genPoly))
        }

        val out = IntArray(spec.totalCodewords)
        var outIdx = 0
        val maxDataLen = maxOf(spec.dataCodewordsG1, spec.dataCodewordsG2)
        for (i in 0 until maxDataLen) {
            for (b in dataBlocks) {
                if (i < b.size) out[outIdx++] = b[i]
            }
        }
        for (i in 0 until spec.ecCodewordsPerBlock) {
            for (e in eccBlocks) {
                out[outIdx++] = e[i]
            }
        }
        return out
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return GF_EXP[GF_LOG[a] + GF_LOG[b]]
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val root = GF_EXP[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], root)
            }
            poly = next
        }
        return poly
    }

    private fun rsComputeRemainder(data: IntArray, genPoly: IntArray): IntArray {
        val ecLen = genPoly.size - 1
        val rem = IntArray(ecLen)
        for (byte in data) {
            val factor = byte xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecLen - 1)
            rem[ecLen - 1] = 0
            if (factor != 0) {
                for (j in 0 until ecLen) {
                    rem[j] = rem[j] xor gfMul(genPoly[j + 1], factor)
                }
            }
        }
        return rem
    }

    private fun placeFunctionPatterns(
        spec: VersionSpec,
        size: Int,
        modules: BooleanArray,
        isFunction: BooleanArray
    ) {
        fun setFn(x: Int, y: Int, dark: Boolean) {
            if (x in 0 until size && y in 0 until size) {
                modules[y * size + x] = dark
                isFunction[y * size + x] = true
            }
        }

        // Finder patterns + 1-module white separator
        fun drawFinder(cx: Int, cy: Int) {
            for (dy in -4..4) {
                for (dx in -4..4) {
                    val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                    val dark = dist != 2 && dist != 4
                    setFn(cx + dx, cy + dy, dark)
                }
            }
        }
        drawFinder(3, 3)
        drawFinder(size - 4, 3)
        drawFinder(3, size - 4)

        // Timing patterns
        for (i in 8 until size - 8) {
            val dark = (i % 2 == 0)
            if (!isFunction[6 * size + i]) setFn(i, 6, dark)
            if (!isFunction[i * size + 6]) setFn(6, i, dark)
        }

        // Alignment patterns
        val centers = spec.alignmentCenters
        for (cy in centers) {
            for (cx in centers) {
                val overlapsTopLeft = cx <= 8 && cy <= 8
                val overlapsTopRight = cx >= size - 9 && cy <= 8
                val overlapsBottomLeft = cx <= 8 && cy >= size - 9
                if (overlapsTopLeft || overlapsTopRight || overlapsBottomLeft) continue
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                        setFn(cx + dx, cy + dy, dist != 1)
                    }
                }
            }
        }

        // Reserve format info strips & dark module
        for (i in 0..8) {
            if (i != 6) {
                isFunction[8 * size + i] = true
                isFunction[i * size + 8] = true
            }
        }
        for (i in 0..7) {
            isFunction[8 * size + (size - 1 - i)] = true
            isFunction[(size - 1 - i) * size + 8] = true
        }
        setFn(8, size - 8, true) // Dark module

        // Reserve version info areas for v7+
        if (spec.version >= 7) {
            for (i in 0 until 6) {
                for (j in 0 until 3) {
                    isFunction[(size - 11 + j) * size + i] = true
                    isFunction[i * size + (size - 11 + j)] = true
                }
            }
        }
    }

    private fun placeDataBits(
        codewords: IntArray,
        size: Int,
        modules: BooleanArray,
        isFunction: BooleanArray
    ) {
        var bitIndex = 0
        val totalBits = codewords.size * 8
        var upward = true
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right = 5 // Skip vertical timing column
            for (vert in 0 until size) {
                val y = if (upward) size - 1 - vert else vert
                for (j in 0..1) {
                    val x = right - j
                    val idx = y * size + x
                    if (!isFunction[idx]) {
                        val dark = if (bitIndex < totalBits) {
                            ((codewords[bitIndex ushr 3] ushr (7 - (bitIndex and 7))) and 1) != 0
                        } else {
                            false
                        }
                        modules[idx] = dark
                        bitIndex++
                    }
                }
            }
            upward = !upward
            right -= 2
        }
    }

    private fun applyMask(mask: Int, size: Int, modules: BooleanArray, isFunction: BooleanArray) {
        for (y in 0 until size) {
            for (x in 0 until size) {
                val idx = y * size + x
                if (isFunction[idx]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> ((y / 2) + (x / 3)) % 2 == 0
                    5 -> ((x * y) % 2) + ((x * y) % 3) == 0
                    6 -> ((((x * y) % 2) + ((x * y) % 3)) % 2) == 0
                    else -> ((((x + y) % 2) + ((x * y) % 3)) % 2) == 0
                }
                if (invert) modules[idx] = !modules[idx]
            }
        }
    }

    private fun placeFormatInfo(mask: Int, size: Int, modules: BooleanArray) {
        val bits = FORMAT_INFO_L[mask]
        fun bit(i: Int): Boolean = ((bits ushr i) and 1) != 0

        for (i in 0..5) modules[i * size + 8] = bit(i)
        modules[7 * size + 8] = bit(6)
        modules[8 * size + 8] = bit(7)
        modules[8 * size + 7] = bit(8)
        for (i in 9..14) modules[8 * size + (14 - i)] = bit(i)

        for (i in 0..7) modules[8 * size + (size - 1 - i)] = bit(i)
        for (i in 8..14) modules[(size - 15 + i) * size + 8] = bit(i)
        modules[(size - 8) * size + 8] = true
    }

    private fun placeVersionInfo(version: Int, size: Int, modules: BooleanArray) {
        val bits = VERSION_INFO[version] ?: return
        for (i in 0 until 18) {
            val dark = ((bits ushr i) and 1) != 0
            val a = size - 11 + (i % 3)
            val b = i / 3
            modules[a * size + b] = dark
            modules[b * size + a] = dark
        }
    }

    private fun computePenalty(size: Int, modules: BooleanArray): Int {
        var penalty = 0
        // Rule 1: runs of 5+ identical modules in rows and columns
        for (y in 0 until size) {
            var runColor = modules[y * size]
            var runLen = 1
            for (x in 1 until size) {
                val c = modules[y * size + x]
                if (c == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = c
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        for (x in 0 until size) {
            var runColor = modules[x]
            var runLen = 1
            for (y in 1 until size) {
                val c = modules[y * size + x]
                if (c == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = c
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        // Rule 2: 2x2 blocks
        for (y in 0 until size - 1) {
            for (x in 0 until size - 1) {
                val c = modules[y * size + x]
                if (c == modules[y * size + x + 1] &&
                    c == modules[(y + 1) * size + x] &&
                    c == modules[(y + 1) * size + x + 1]
                ) {
                    penalty += 3
                }
            }
        }
        // Rule 4: dark ratio balance
        var darkCount = 0
        for (m in modules) if (m) darkCount++
        val percent = (darkCount * 100) / (size * size)
        penalty += (kotlin.math.abs(percent - 50) / 5) * 10
        return penalty
    }
}
