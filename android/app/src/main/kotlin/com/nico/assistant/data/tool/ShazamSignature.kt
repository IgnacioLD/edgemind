// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.tool

import android.util.Base64
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max

// A Shazam audio signature, computed on the phone: spectral peaks of 16 kHz mono audio, not the
// audio itself. Ported from SongRec (GPL-3.0, github.com/marin-m/SongRec,
// songrec-python/src/songrec/fingerprinting/algorithm.py and signature_format.py); the numbers are
// Shazam's and must stay exactly as they are for the servers to match.
internal class ShazamSignature(samples: ShortArray) {
    // Peaks per frequency band (0: 250-520 Hz, 1: 520-1450, 2: 1450-3500, 3: 3500-5500).
    private val bands = sortedMapOf<Int, MutableList<Peak>>()
    val sampleCount: Int

    private class Peak(val pass: Int, val magnitude: Int, val bin: Int)

    private val samplesRing = DoubleArray(2048)
    private var samplesPos = 0
    private val ffts = Array(256) { DoubleArray(1025) }
    private var fftsPos = 0
    private val spread = Array(256) { DoubleArray(1025) }
    private var spreadPos = 0
    private var spreadWritten = 0

    init {
        val usable = samples.size / 128 * 128
        for (chunk in 0 until usable step 128) {
            fft(samples, chunk)
            spreadPeaks()
            if (spreadWritten >= 46) recognizePeaks()
        }
        sampleCount = usable
    }

    private fun fft(samples: ShortArray, from: Int) {
        for (i in 0 until 128) samplesRing[(samplesPos + i) % 2048] = samples[from + i].toDouble()
        samplesPos = (samplesPos + 128) % 2048
        val re = DoubleArray(2048) { i -> HANNING[i] * samplesRing[(samplesPos + i) % 2048] }
        val im = DoubleArray(2048)
        fftInPlace(re, im)
        val out = ffts[fftsPos]
        for (i in 0 until 1025) out[i] = max((re[i] * re[i] + im[i] * im[i]) / (1 shl 17), 1e-10)
        fftsPos = (fftsPos + 1) % 256
    }

    private fun spreadPeaks() {
        val last = ffts[(fftsPos + 255) % 256]
        val out = spread[spreadPos]
        last.copyInto(out)
        for (p in 0 until 1025) {
            if (p < 1023) out[p] = maxOf(out[p], out[p + 1], out[p + 2])
            var value = out[p]
            for (back in intArrayOf(-1, -3, -6)) {
                val former = spread[((spreadPos + back) % 256 + 256) % 256]
                value = max(former[p], value)
                former[p] = value
            }
        }
        spreadPos = (spreadPos + 1) % 256
        spreadWritten++
    }

    private fun recognizePeaks() {
        val fft46 = ffts[((fftsPos - 46) % 256 + 256) % 256]
        val spread49 = spread[((spreadPos - 49) % 256 + 256) % 256]
        for (bin in 10 until 1015) {
            val v = fft46[bin]
            if (v < 1.0 / 64 || v < spread49[bin - 1]) continue
            var neighbor = 0.0
            for (o in FREQ_NEIGHBORS) neighbor = max(spread49[bin + o], neighbor)
            if (v <= neighbor) continue
            for (o in TIME_NEIGHBORS) neighbor = max(spread[((spreadPos + o) % 256 + 256) % 256][bin - 1], neighbor)
            if (v <= neighbor) continue

            val magnitude = ln(max(1.0 / 64, v)) * 1477.3 + 6144
            val before = ln(max(1.0 / 64, fft46[bin - 1])) * 1477.3 + 6144
            val after = ln(max(1.0 / 64, fft46[bin + 1])) * 1477.3 + 6144
            val variation1 = magnitude * 2 - before - after
            val variation2 = (after - before) * 32 / variation1
            val corrected = bin * 64 + variation2
            val hz = corrected * (16000.0 / 2 / 1024 / 64)
            val band = when {
                hz < 250 -> continue
                hz < 520 -> 0
                hz < 1450 -> 1
                hz < 3500 -> 2
                hz <= 5500 -> 3
                else -> continue
            }
            bands.getOrPut(band) { mutableListOf() } += Peak(spreadWritten - 46, magnitude.toInt(), corrected.toInt())
        }
    }

    val peakCount: Int get() = bands.values.sumOf { it.size }

    fun encode(): ByteArray {
        val contents = ByteArrayOutputStream()
        for ((band, peaks) in bands) {
            val body = ByteArrayOutputStream()
            var pass = 0
            for (peak in peaks) {
                if (peak.pass - pass >= 255) {
                    body.write(0xff)
                    body.write(le32(peak.pass))
                    pass = peak.pass
                }
                body.write(peak.pass - pass)
                body.write(le16(peak.magnitude))
                body.write(le16(peak.bin))
                pass = peak.pass
            }
            contents.write(le32(0x60030040 + band))
            contents.write(le32(body.size()))
            contents.write(body.toByteArray())
            repeat((4 - body.size() % 4) % 4) { contents.write(0) }
        }
        val size = contents.size() + 8
        val out = ByteBuffer.allocate(48 + size).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(0xcafe2580.toInt()).putInt(0).putInt(size).putInt(0x94119c00.toInt())
        out.putInt(0).putInt(0).putInt(0)
        out.putInt(3 shl 27) // 16 kHz
        out.putInt(0).putInt(0)
        out.putInt((sampleCount + 16000 * 0.24).toInt())
        out.putInt((15 shl 19) + 0x40000)
        out.putInt(0x40000000).putInt(size)
        out.put(contents.toByteArray())
        val bytes = out.array()
        val crc = CRC32().apply { update(bytes, 8, bytes.size - 8) }.value
        ByteBuffer.wrap(bytes, 4, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(crc.toInt())
        return bytes
    }

    fun uri(): String = "data:audio/vnd.shazam.sig;base64," + Base64.encodeToString(encode(), Base64.NO_WRAP)

    private companion object {
        // numpy.hanning(2050)[1:-1]: a Hann window without its zero ends.
        val HANNING = DoubleArray(2048) { 0.5 - 0.5 * cos(2 * PI * (it + 1) / 2049) }
        val FREQ_NEIGHBORS = intArrayOf(-10, -7, -4, -3, 1, 2, 5, 8)
        val TIME_NEIGHBORS = intArrayOf(-53, -45, 165, 172, 179, 186, 193, 200, 214, 221, 228, 235, 242, 249)

        fun le32(v: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()
        fun le16(v: Int) = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array()

        // Iterative radix-2 Cooley-Tukey; n is 2048.
        fun fftInPlace(re: DoubleArray, im: DoubleArray) {
            val n = re.size
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
                j = j xor bit
                if (i < j) {
                    re[i] = re[j].also { re[j] = re[i] }
                    im[i] = im[j].also { im[j] = im[i] }
                }
            }
            var len = 2
            while (len <= n) {
                val angle = -2 * PI / len
                for (start in 0 until n step len) {
                    for (k in 0 until len / 2) {
                        val wr = cos(angle * k)
                        val wi = kotlin.math.sin(angle * k)
                        val a = start + k
                        val b = a + len / 2
                        val tr = re[b] * wr - im[b] * wi
                        val ti = re[b] * wi + im[b] * wr
                        re[b] = re[a] - tr; im[b] = im[a] - ti
                        re[a] += tr; im[a] += ti
                    }
                }
                len = len shl 1
            }
        }
    }
}
