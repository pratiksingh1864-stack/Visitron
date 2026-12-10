package com.example.voice

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.sqrt

private const val TAG = "AcousticWakeWordEngine"
private const val TARGET_SAMPLE_RATE = 16000
private const val FRAME_SIZE = 400 // 25ms at 16kHz
private const val HOP_SIZE = 200   // 12.5ms hop

data class TrainedPhraseProfile(
    val id: String,
    val label: String,
    val expectedHinglish: String,
    val rawResId: Int,
    val durationMs: Int,
    val frames: List<FloatArray>
)

object AcousticWakeWordEngine {

    private val filterBandCentersHz = floatArrayOf(
        200f, 320f, 460f, 620f, 820f, 1060f, 1340f, 1680f, 2080f, 2550f, 3100f, 3700f
    )

    @Volatile
    private var cachedWakeProfile: TrainedPhraseProfile? = null

    @Volatile
    private var cachedHinglishProfiles: List<TrainedPhraseProfile> = emptyList()

    fun getWakeWordProfile(): TrainedPhraseProfile? = cachedWakeProfile

    fun getTrainedHinglishProfiles(): List<TrainedPhraseProfile> = cachedHinglishProfiles

    suspend fun initializeFromBundledSamples(context: Context) = withContext(Dispatchers.IO) {
        if (cachedWakeProfile != null && cachedHinglishProfiles.isNotEmpty()) return@withContext

        cachedWakeProfile = buildProfileFromRaw(
            context = context,
            id = "wake_visitron",
            label = "Visitron (Owner Wake Sample)",
            expectedHinglish = "visitron",
            rawResId = R.raw.wake_visitron_ref
        )

        val trained = listOfNotNull(
            buildProfileFromRaw(
                context = context,
                id = "train_kya_kar_rahi_ho",
                label = "Kya kar rahi ho (Owner Voice)",
                expectedHinglish = "kya kar rahi ho",
                rawResId = R.raw.train_kya_kar_rahi_ho
            ),
            buildProfileFromRaw(
                context = context,
                id = "train_tumhara_naam",
                label = "Tumhara naam kya hai (Owner Voice)",
                expectedHinglish = "tumhara naam kya hai",
                rawResId = R.raw.train_tumhara_naam
            )
        )
        cachedHinglishProfiles = trained
        Log.i(
            TAG,
            "Acoustic calibration ready: wakeFrames=${cachedWakeProfile?.frames?.size ?: 0}, " +
                "hinglishModels=${trained.size}"
        )
    }

    private fun buildProfileFromRaw(
        context: Context,
        id: String,
        label: String,
        expectedHinglish: String,
        rawResId: Int
    ): TrainedPhraseProfile? {
        return try {
            val pcm = decodeRawTo16kMono(context, rawResId)
            if (pcm.isEmpty()) return null
            val active = trimSilence(pcm)
            val frames = extractSpectralFrames(active)
            val durationMs = ((active.size * 1000L) / TARGET_SAMPLE_RATE).toInt()
            TrainedPhraseProfile(
                id = id,
                label = label,
                expectedHinglish = expectedHinglish,
                rawResId = rawResId,
                durationMs = durationMs,
                frames = frames
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed decoding training sample $id", e)
            null
        }
    }

    /**
     * Compares live 16kHz mono PCM speech against the bundled Visitron wake-word recording.
     * Returns similarity in 0.0..1.0. Requires sustained multi-frame speech to avoid noise spikes.
     */
    fun computeWakeWordSimilarity(livePcm16k: ShortArray): Float {
        val profile = cachedWakeProfile ?: return 0f
        if (profile.frames.size < 10) return 0f
        val trimmedLive = trimSilence(livePcm16k)
        if (trimmedLive.size < TARGET_SAMPLE_RATE / 4) return 0f
        val liveFrames = extractSpectralFrames(trimmedLive)
        if (liveFrames.size < 10) return 0f
        // Guard against wildly different utterance lengths
        val ratio = liveFrames.size.toFloat() / profile.frames.size.toFloat()
        if (ratio < 0.48f || ratio > 1.85f) return 0f
        return dtwCosineSimilarity(liveFrames, profile.frames)
    }

    /**
     * Pure-Kotlin spectral band energy extraction (Goertzel filterbank + CMVN)
     * suitable for fast on-device voice comparison and JVM unit tests.
     */
    internal fun extractSpectralFrames(pcm16k: ShortArray): List<FloatArray> {
        if (pcm16k.size < FRAME_SIZE) return emptyList()
        val rawFrames = ArrayList<FloatArray>()

        val window = FloatArray(FRAME_SIZE) { i ->
            (0.54 - 0.46 * cos(2.0 * PI * i / (FRAME_SIZE - 1))).toFloat()
        }

        var pos = 0
        while (pos + FRAME_SIZE <= pcm16k.size) {
            val bandVec = FloatArray(filterBandCentersHz.size)
            for ((bIdx, freq) in filterBandCentersHz.withIndex()) {
                val omega = 2.0 * PI * freq / TARGET_SAMPLE_RATE
                val coeff = 2.0 * cos(omega)
                var q1 = 0.0
                var q2 = 0.0
                for (n in 0 until FRAME_SIZE) {
                    val sample = (pcm16k[pos + n] / 32768.0) * window[n]
                    val q0 = coeff * q1 - q2 + sample
                    q2 = q1
                    q1 = q0
                }
                val magSq = q1 * q1 + q2 * q2 - q1 * q2 * coeff
                bandVec[bIdx] = ln(1.0 + magSq.coerceAtLeast(0.0)).toFloat()
            }
            rawFrames.add(bandVec)
            pos += HOP_SIZE
        }

        if (rawFrames.isEmpty()) return emptyList()

        // Per-frame spectral mean subtraction (volume invariance) + damped temporal CMVN
        // (mic/channel invariance without collapsing steady vowels or tones to zero)
        val bands = filterBandCentersHz.size
        val frameCentered = rawFrames.map { frame ->
            val fMean = frame.sum() / bands
            FloatArray(bands) { b -> frame[b] - fMean }
        }
        val temporalMean = FloatArray(bands)
        for (frame in frameCentered) {
            for (b in 0 until bands) temporalMean[b] += frame[b]
        }
        for (b in 0 until bands) temporalMean[b] /= frameCentered.size

        return frameCentered.map { frame ->
            val centered = FloatArray(bands) { b -> frame[b] - 0.55f * temporalMean[b] }
            var normSq = 0f
            for (v in centered) normSq += v * v
            if (normSq < 1e-10f) {
                FloatArray(bands) { b -> if (b == 0) 1f else 0f }
            } else {
                val norm = sqrt(normSq)
                FloatArray(bands) { b -> centered[b] / norm }
            }
        }
    }

    internal fun trimSilence(pcm: ShortArray): ShortArray {
        if (pcm.isEmpty()) return pcm
        val window = 240
        var start = 0
        while (start + window < pcm.size) {
            if (windowRms(pcm, start, window) > 320f) break
            start += window / 2
        }
        var end = pcm.size
        while (end - window > start) {
            if (windowRms(pcm, end - window, window) > 320f) break
            end -= window / 2
        }
        val safeStart = (start - 300).coerceAtLeast(0)
        val safeEnd = (end + 300).coerceAtMost(pcm.size)
        return if (safeEnd > safeStart) pcm.copyOfRange(safeStart, safeEnd) else ShortArray(0)
    }

    private fun windowRms(pcm: ShortArray, offset: Int, len: Int): Float {
        var sum = 0.0
        for (i in offset until (offset + len).coerceAtMost(pcm.size)) {
            val s = pcm[i].toDouble()
            sum += s * s
        }
        return sqrt(sum / len.coerceAtLeast(1)).toFloat()
    }

    internal fun dtwCosineSimilarity(seqA: List<FloatArray>, seqB: List<FloatArray>): Float {
        val n = seqA.size
        val m = seqB.size
        if (n == 0 || m == 0) return 0f

        val bandLimit = maxOf(n, m) / 2 + 4
        val dp = Array(n + 1) { FloatArray(m + 1) { Float.POSITIVE_INFINITY } }
        val steps = Array(n + 1) { IntArray(m + 1) { 1 } }
        dp[0][0] = 0f
        steps[0][0] = 0

        for (i in 1..n) {
            val jStart = maxOf(1, (i * m / n) - bandLimit)
            val jEnd = minOf(m, (i * m / n) + bandLimit)
            for (j in jStart..jEnd) {
                val dist = 1f - cosineDot(seqA[i - 1], seqB[j - 1])
                var bestPrev = dp[i - 1][j - 1]
                var bestSteps = steps[i - 1][j - 1]
                if (dp[i - 1][j] < bestPrev) {
                    bestPrev = dp[i - 1][j]
                    bestSteps = steps[i - 1][j]
                }
                if (dp[i][j - 1] < bestPrev) {
                    bestPrev = dp[i][j - 1]
                    bestSteps = steps[i][j - 1]
                }
                if (!bestPrev.isInfinite()) {
                    dp[i][j] = dist + bestPrev
                    steps[i][j] = bestSteps + 1
                }
            }
        }

        val totalCost = dp[n][m]
        if (totalCost.isInfinite()) return 0f
        val avgDist = totalCost / steps[n][m].coerceAtLeast(1)
        return (1f - avgDist).coerceIn(0f, 1f)
    }

    private fun cosineDot(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        val len = min(a.size, b.size)
        for (i in 0 until len) dot += a[i] * b[i]
        return dot.coerceIn(-1f, 1f)
    }

    private fun decodeRawTo16kMono(context: Context, rawResId: Int): ShortArray {
        val afd = context.resources.openRawResourceFd(rawResId)
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || trackFormat == null) return ShortArray(0)

            extractor.selectTrack(audioTrackIndex)
            val mime = trackFormat.getString(MediaFormat.KEY_MIME)!!
            var sampleRate = trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channelCount = trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(trackFormat, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val collected = ArrayList<Short>(32000)
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 5000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val chunk = ShortArray(shortBuf.remaining())
                            shortBuf.get(chunk)
                            if (channelCount <= 1) {
                                for (s in chunk) collected.add(s)
                            } else {
                                var i = 0
                                while (i + channelCount - 1 < chunk.size) {
                                    var sum = 0
                                    for (c in 0 until channelCount) sum += chunk[i + c]
                                    collected.add((sum / channelCount).toShort())
                                    i += channelCount
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            val rawMono = collected.toShortArray()
            return resampleLinear(rawMono, sampleRate, TARGET_SAMPLE_RATE)
        } finally {
            try {
                codec?.stop()
                codec?.release()
            } catch (_: Exception) {
            }
            try {
                extractor.release()
            } catch (_: Exception) {
            }
            try {
                afd.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun resampleLinear(input: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
        if (input.isEmpty() || srcRate == dstRate || srcRate <= 0) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = (input.size / ratio).toInt().coerceAtLeast(1)
        return ShortArray(outLen) { i ->
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, input.lastIndex)
            val idx1 = (idx0 + 1).coerceIn(0, input.lastIndex)
            val frac = srcPos - idx0
            (input[idx0] * (1.0 - frac) + input[idx1] * frac).toInt().toShort()
        }
    }
}
