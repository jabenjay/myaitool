package com.jaben.tools.tools.format

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

internal object VideoContainerMuxer {

    fun remuxMp4To3gp(mp4File: File, outFile: File) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(mp4File.absolutePath)
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_3GPP)
            val trackMap = HashMap<Int, Int>()
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    trackMap[i] = muxer.addTrack(fmt)
                }
            }
            muxer.start()
            val buf = ByteBuffer.allocate(1024 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val trackIdx = extractor.sampleTrackIndex
                if (trackIdx < 0) break
                val size = extractor.readSampleData(buf, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = extractor.sampleTime
                info.flags = extractor.sampleFlags
                val dstTrack = trackMap[trackIdx]
                if (dstTrack != null) {
                    muxer.writeSampleData(dstTrack, buf, info)
                }
                extractor.advance()
            }
            muxer.stop()
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    fun remuxMp4ToFlv(mp4File: File, outFile: File, onProgress: (Float) -> Unit) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(mp4File.absolutePath)
            var vTrack = -1
            var aTrack = -1
            var vFmt: MediaFormat? = null
            var aFmt: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/") && vTrack < 0) {
                    vTrack = i; vFmt = fmt
                } else if (mime.startsWith("audio/") && aTrack < 0) {
                    aTrack = i; aFmt = fmt
                }
            }
            if (vTrack < 0 || vFmt == null) throw IllegalStateException("未找到视频轨道")

            val durationUs = max(1L, vFmt.getLongOrDefault(MediaFormat.KEY_DURATION, 1_000_000L))
            val avcConfig = buildAvcDecoderConfig(vFmt)
            val aacConfig = aFmt?.let { getCsdBytes(it, "csd-0") }

            extractor.selectTrack(vTrack)
            if (aTrack >= 0) extractor.selectTrack(aTrack)

            BufferedOutputStream(FileOutputStream(outFile), 65536).use { out ->
                val hasAudio = aTrack >= 0 && aacConfig != null
                val flags = if (hasAudio) 0x05 else 0x01
                out.write(byteArrayOf(0x46, 0x4C, 0x56, 0x01, flags.toByte(), 0x00, 0x00, 0x00, 0x09))
                writeBe32(out, 0) // PreviousTagSize0

                // Video sequence header (AVC)
                val vSeq = ByteArray(5 + avcConfig.size)
                vSeq[0] = 0x17 // keyframe + AVC
                vSeq[1] = 0x00 // AVC sequence header
                System.arraycopy(avcConfig, 0, vSeq, 5, avcConfig.size)
                writeFlvTag(out, 9, 0, vSeq)

                if (hasAudio && aacConfig != null) {
                    val aSeq = ByteArray(2 + aacConfig.size)
                    aSeq[0] = 0xAF.toByte() // AAC, 44kHz, 16-bit, stereo
                    aSeq[1] = 0x00 // AAC sequence header
                    System.arraycopy(aacConfig, 0, aSeq, 2, aacConfig.size)
                    writeFlvTag(out, 8, 0, aSeq)
                }

                val buf = ByteBuffer.allocate(1024 * 1024)
                while (true) {
                    val idx = extractor.sampleTrackIndex
                    if (idx < 0) break
                    val size = extractor.readSampleData(buf, 0)
                    if (size < 0) break
                    val ptsUs = max(0L, extractor.sampleTime)
                    val tsMs = (ptsUs / 1000L).toInt()
                    val raw = ByteArray(size)
                    buf.position(0)
                    buf.get(raw, 0, size)

                    if (idx == vTrack) {
                        val isKey = (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                        val avcc = annexBToAvcc(raw)
                        val tagData = ByteArray(5 + avcc.size)
                        tagData[0] = (if (isKey) 0x17 else 0x27).toByte()
                        tagData[1] = 0x01 // AVC NALU
                        System.arraycopy(avcc, 0, tagData, 5, avcc.size)
                        writeFlvTag(out, 9, tsMs, tagData)
                        onProgress((ptsUs.toFloat() / durationUs).coerceIn(0f, 1f))
                    } else if (idx == aTrack && hasAudio) {
                        val tagData = ByteArray(2 + raw.size)
                        tagData[0] = 0xAF.toByte()
                        tagData[1] = 0x01 // AAC raw
                        System.arraycopy(raw, 0, tagData, 2, raw.size)
                        writeFlvTag(out, 8, tsMs, tagData)
                    }
                    extractor.advance()
                }
            }
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun writeFlvTag(out: OutputStream, tagType: Int, tsMs: Int, data: ByteArray) {
        val len = data.size
        val hdr = ByteArray(11)
        hdr[0] = (tagType and 0x1F).toByte()
        hdr[1] = ((len ushr 16) and 0xFF).toByte()
        hdr[2] = ((len ushr 8) and 0xFF).toByte()
        hdr[3] = (len and 0xFF).toByte()
        hdr[4] = ((tsMs ushr 16) and 0xFF).toByte()
        hdr[5] = ((tsMs ushr 8) and 0xFF).toByte()
        hdr[6] = (tsMs and 0xFF).toByte()
        hdr[7] = ((tsMs ushr 24) and 0xFF).toByte()
        out.write(hdr)
        out.write(data)
        writeBe32(out, 11 + len)
    }

    fun remuxMp4ToMkv(mp4File: File, outFile: File, onProgress: (Float) -> Unit) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(mp4File.absolutePath)
            var vTrack = -1
            var aTrack = -1
            var vFmt: MediaFormat? = null
            var aFmt: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/") && vTrack < 0) {
                    vTrack = i; vFmt = fmt
                } else if (mime.startsWith("audio/") && aTrack < 0) {
                    aTrack = i; aFmt = fmt
                }
            }
            if (vTrack < 0 || vFmt == null) throw IllegalStateException("未找到视频轨道")

            val width = vFmt.getIntOrDefault(MediaFormat.KEY_WIDTH, 1280)
            val height = vFmt.getIntOrDefault(MediaFormat.KEY_HEIGHT, 720)
            val durationUs = max(1L, vFmt.getLongOrDefault(MediaFormat.KEY_DURATION, 1_000_000L))
            val avcConfig = buildAvcDecoderConfig(vFmt)
            val aacConfig = aFmt?.let { getCsdBytes(it, "csd-0") }
            val sampleRate = aFmt?.getIntOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44100) ?: 44100
            val channels = aFmt?.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2) ?: 2

            extractor.selectTrack(vTrack)
            if (aTrack >= 0 && aacConfig != null) extractor.selectTrack(aTrack)

            BufferedOutputStream(FileOutputStream(outFile), 65536).use { out ->
                // EBML Header
                val ebmlBody = ByteArrayOutputStream().apply {
                    writeEbmlUIntElement(this, 0x4286, 1) // EBMLVersion
                    writeEbmlUIntElement(this, 0x42F7, 1) // EBMLReadVersion
                    writeEbmlUIntElement(this, 0x42F2, 4) // EBMLMaxIDLength
                    writeEbmlUIntElement(this, 0x42F3, 8) // EBMLMaxSizeLength
                    writeEbmlStringElement(this, 0x4282, "matroska")
                    writeEbmlUIntElement(this, 0x4287, 2) // DocTypeVersion
                    writeEbmlUIntElement(this, 0x4285, 2) // DocTypeReadVersion
                }.toByteArray()
                writeEbmlElement(out, 0x1A45DFA3, ebmlBody)

                // Segment (unknown size)
                out.write(byteArrayOf(0x18, 0x53, 0x80.toByte(), 0x67, 0x01, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()))

                // Info
                val infoBody = ByteArrayOutputStream().apply {
                    writeEbmlUIntElement(this, 0x2AD7B1, 1_000_000L) // TimecodeScale = 1ms
                    writeEbmlFloat64Element(this, 0x4489, durationUs / 1000.0)
                    writeEbmlStringElement(this, 0x4D80, "JoolsMuxer")
                    writeEbmlStringElement(this, 0x5741, "JoolsMuxer")
                }.toByteArray()
                writeEbmlElement(out, 0x1549A966, infoBody)

                // Tracks
                val tracksBody = ByteArrayOutputStream().apply {
                    val vVideo = ByteArrayOutputStream().apply {
                        writeEbmlUIntElement(this, 0xB0, width.toLong())
                        writeEbmlUIntElement(this, 0xBA, height.toLong())
                    }.toByteArray()
                    val vEntry = ByteArrayOutputStream().apply {
                        writeEbmlUIntElement(this, 0xD7, 1) // TrackNumber
                        writeEbmlUIntElement(this, 0x73C5, 1) // TrackUID
                        writeEbmlUIntElement(this, 0x83, 1) // TrackType = video
                        writeEbmlStringElement(this, 0x86, "V_MPEG4/ISO/AVC")
                        writeEbmlElement(this, 0x63A2, avcConfig) // CodecPrivate
                        writeEbmlElement(this, 0xE0, vVideo)
                    }.toByteArray()
                    writeEbmlElement(this, 0xAE, vEntry)

                    if (aTrack >= 0 && aacConfig != null) {
                        val aAudio = ByteArrayOutputStream().apply {
                            writeEbmlFloat64Element(this, 0xB5, sampleRate.toDouble())
                            writeEbmlUIntElement(this, 0x9F, channels.toLong())
                        }.toByteArray()
                        val aEntry = ByteArrayOutputStream().apply {
                            writeEbmlUIntElement(this, 0xD7, 2)
                            writeEbmlUIntElement(this, 0x73C5, 2)
                            writeEbmlUIntElement(this, 0x83, 2) // TrackType = audio
                            writeEbmlStringElement(this, 0x86, "A_AAC")
                            writeEbmlElement(this, 0x63A2, aacConfig)
                            writeEbmlElement(this, 0xE1, aAudio)
                        }.toByteArray()
                        writeEbmlElement(this, 0xAE, aEntry)
                    }
                }.toByteArray()
                writeEbmlElement(out, 0x1654AE6B, tracksBody)

                val buf = ByteBuffer.allocate(1024 * 1024)
                var clusterStartMs = -1L
                var clusterBuf = ByteArrayOutputStream()

                fun flushCluster() {
                    if (clusterBuf.size() > 0 && clusterStartMs >= 0) {
                        val body = ByteArrayOutputStream().apply {
                            writeEbmlUIntElement(this, 0xE7, clusterStartMs)
                            write(clusterBuf.toByteArray())
                        }.toByteArray()
                        writeEbmlElement(out, 0x1F43B675, body)
                        clusterBuf = ByteArrayOutputStream()
                    }
                }

                while (true) {
                    val idx = extractor.sampleTrackIndex
                    if (idx < 0) break
                    val size = extractor.readSampleData(buf, 0)
                    if (size < 0) break
                    val ptsUs = max(0L, extractor.sampleTime)
                    val tsMs = ptsUs / 1000L
                    val isKey = (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                    val raw = ByteArray(size)
                    buf.position(0)
                    buf.get(raw, 0, size)

                    if (clusterStartMs < 0 || (idx == vTrack && isKey && tsMs - clusterStartMs >= 2000L) || tsMs - clusterStartMs >= 5000L) {
                        flushCluster()
                        clusterStartMs = tsMs
                    }

                    val relTs = (tsMs - clusterStartMs).coerceIn(-32768L, 32767L).toInt()
                    val trackNum = if (idx == vTrack) 1 else 2
                    val payload = if (idx == vTrack) annexBToAvcc(raw) else raw
                    val block = ByteArrayOutputStream().apply {
                        write(0x80 or trackNum) // Track number VINT (1-byte)
                        write((relTs shr 8) and 0xFF)
                        write(relTs and 0xFF)
                        write(if (idx == vTrack && isKey) 0x80 else 0x00)
                        write(payload)
                    }.toByteArray()
                    writeEbmlElement(clusterBuf, 0xA3, block)

                    if (idx == vTrack) {
                        onProgress((ptsUs.toFloat() / durationUs).coerceIn(0f, 1f))
                    }
                    extractor.advance()
                }
                flushCluster()
            }
        } finally {
            runCatching { extractor.release() }
        }
    }

    fun remuxMp4ToTs(mp4File: File, outFile: File, onProgress: (Float) -> Unit) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(mp4File.absolutePath)
            var vTrack = -1
            var aTrack = -1
            var vFmt: MediaFormat? = null
            var aFmt: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/") && vTrack < 0) {
                    vTrack = i; vFmt = fmt
                } else if (mime.startsWith("audio/") && aTrack < 0) {
                    aTrack = i; aFmt = fmt
                }
            }
            if (vTrack < 0 || vFmt == null) throw IllegalStateException("未找到视频轨道")

            val durationUs = max(1L, vFmt.getLongOrDefault(MediaFormat.KEY_DURATION, 1_000_000L))
            val sps = getCsdBytes(vFmt, "csd-0") ?: ByteArray(0)
            val pps = getCsdBytes(vFmt, "csd-1") ?: ByteArray(0)
            val aacConfig = aFmt?.let { getCsdBytes(it, "csd-0") }
            val sampleRate = aFmt?.getIntOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44100) ?: 44100
            val channels = aFmt?.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2) ?: 2

            extractor.selectTrack(vTrack)
            if (aTrack >= 0 && aacConfig != null) extractor.selectTrack(aTrack)

            BufferedOutputStream(FileOutputStream(outFile), 65536).use { out ->
                var patCc = 0
                var pmtCc = 0
                var vCc = 0
                var aCc = 0

                fun writePsi() {
                    writeTsPat(out, patCc++)
                    writeTsPmt(out, pmtCc++, hasAudio = aTrack >= 0 && aacConfig != null)
                }
                writePsi()

                val buf = ByteBuffer.allocate(1024 * 1024)
                var lastPsiMs = 0L
                while (true) {
                    val idx = extractor.sampleTrackIndex
                    if (idx < 0) break
                    val size = extractor.readSampleData(buf, 0)
                    if (size < 0) break
                    val ptsUs = max(0L, extractor.sampleTime)
                    val ptsMs = ptsUs / 1000L
                    val pts90k = ptsUs * 90L / 1000L
                    val raw = ByteArray(size)
                    buf.position(0)
                    buf.get(raw, 0, size)

                    if (idx == vTrack) {
                        val isKey = (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                        if (isKey && ptsMs - lastPsiMs >= 1000L) {
                            writePsi()
                            lastPsiMs = ptsMs
                        }
                        val annexB = avccToAnnexB(raw)
                        val fullFrame = if (isKey && sps.isNotEmpty()) {
                            ensureAnnexB(sps) + ensureAnnexB(pps) + annexB
                        } else annexB
                        val pes = buildPesPacket(0xE0, pts90k, fullFrame)
                        vCc = writeTsPesPackets(out, 0x0100, pes, vCc, pcr90k = if (isKey) pts90k else -1L)
                        onProgress((ptsUs.toFloat() / durationUs).coerceIn(0f, 1f))
                    } else if (idx == aTrack && aacConfig != null) {
                        val adts = addAdtsHeader(raw, sampleRate, channels)
                        val pes = buildPesPacket(0xC0, pts90k, adts)
                        aCc = writeTsPesPackets(out, 0x0101, pes, aCc, pcr90k = -1L)
                    }
                    extractor.advance()
                }
            }
        } finally {
            runCatching { extractor.release() }
        }
    }

    fun remuxMp4ToAvi(mp4File: File, outFile: File, onProgress: (Float) -> Unit) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(mp4File.absolutePath)
            var vTrack = -1
            var aTrack = -1
            var vFmt: MediaFormat? = null
            var aFmt: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/") && vTrack < 0) {
                    vTrack = i; vFmt = fmt
                } else if (mime.startsWith("audio/") && aTrack < 0) {
                    aTrack = i; aFmt = fmt
                }
            }
            if (vTrack < 0 || vFmt == null) throw IllegalStateException("未找到视频轨道")

            val width = vFmt.getIntOrDefault(MediaFormat.KEY_WIDTH, 1280)
            val height = vFmt.getIntOrDefault(MediaFormat.KEY_HEIGHT, 720)
            val fps = vFmt.getIntOrDefault(MediaFormat.KEY_FRAME_RATE, 30).coerceIn(1, 120)
            val durationUs = max(1L, vFmt.getLongOrDefault(MediaFormat.KEY_DURATION, 1_000_000L))
            val sps = getCsdBytes(vFmt, "csd-0") ?: ByteArray(0)
            val pps = getCsdBytes(vFmt, "csd-1") ?: ByteArray(0)

            // Decode audio to 16-bit PCM first if present
            val pcmChunks = if (aTrack >= 0 && aFmt != null) decodeAudioToPcm(mp4File, aTrack, aFmt) else null
            val sampleRate = pcmChunks?.sampleRate ?: 44100
            val channels = pcmChunks?.channels ?: 2
            val hasAudio = pcmChunks != null && pcmChunks.chunks.isNotEmpty()

            extractor.selectTrack(vTrack)

            data class AviIdxEntry(val fourCc: String, val flags: Int, val offset: Int, val size: Int)
            val idxEntries = ArrayList<AviIdxEntry>()

            BufferedOutputStream(FileOutputStream(outFile), 65536).use { out ->
                // Reserve RIFF + hdrl header (will patch exact sizes at end)
                val hdrl = buildAviHdrl(width, height, fps, 0, hasAudio, sampleRate, channels)
                out.write("RIFF".toByteArray(Charsets.US_ASCII))
                writeLe32(out, 0) // patch later
                out.write("AVI ".toByteArray(Charsets.US_ASCII))
                out.write(hdrl)

                // LIST movi
                out.write("LIST".toByteArray(Charsets.US_ASCII))
                writeLe32(out, 0) // patch movi size later
                out.write("movi".toByteArray(Charsets.US_ASCII))
                var moviDataOffset = 4 // relative to 'movi'

                val buf = ByteBuffer.allocate(1024 * 1024)
                var videoFrameCount = 0
                var audioIdx = 0
                val audioChunks = pcmChunks?.chunks ?: emptyList()

                while (true) {
                    val idx = extractor.sampleTrackIndex
                    if (idx < 0) break
                    val size = extractor.readSampleData(buf, 0)
                    if (size < 0) break
                    val ptsUs = max(0L, extractor.sampleTime)
                    val isKey = (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                    val raw = ByteArray(size)
                    buf.position(0)
                    buf.get(raw, 0, size)

                    // Interleave audio chunks up to ptsUs
                    while (audioIdx < audioChunks.size && audioChunks[audioIdx].ptsUs <= ptsUs) {
                        val pcm = audioChunks[audioIdx].data
                        idxEntries.add(AviIdxEntry("01wb", 0x10, moviDataOffset, pcm.size))
                        out.write("01wb".toByteArray(Charsets.US_ASCII))
                        writeLe32(out, pcm.size)
                        out.write(pcm)
                        if ((pcm.size and 1) != 0) out.write(0)
                        moviDataOffset += 8 + pcm.size + (pcm.size and 1)
                        audioIdx++
                    }

                    val annexB = avccToAnnexB(raw)
                    val frameBytes = if (isKey && sps.isNotEmpty()) {
                        ensureAnnexB(sps) + ensureAnnexB(pps) + annexB
                    } else annexB
                    idxEntries.add(AviIdxEntry("00dc", if (isKey) 0x10 else 0x00, moviDataOffset, frameBytes.size))
                    out.write("00dc".toByteArray(Charsets.US_ASCII))
                    writeLe32(out, frameBytes.size)
                    out.write(frameBytes)
                    if ((frameBytes.size and 1) != 0) out.write(0)
                    moviDataOffset += 8 + frameBytes.size + (frameBytes.size and 1)

                    videoFrameCount++
                    onProgress((ptsUs.toFloat() / durationUs).coerceIn(0f, 0.95f))
                    extractor.advance()
                }

                // Remaining audio
                while (audioIdx < audioChunks.size) {
                    val pcm = audioChunks[audioIdx].data
                    idxEntries.add(AviIdxEntry("01wb", 0x10, moviDataOffset, pcm.size))
                    out.write("01wb".toByteArray(Charsets.US_ASCII))
                    writeLe32(out, pcm.size)
                    out.write(pcm)
                    if ((pcm.size and 1) != 0) out.write(0)
                    moviDataOffset += 8 + pcm.size + (pcm.size and 1)
                    audioIdx++
                }

                // idx1
                out.write("idx1".toByteArray(Charsets.US_ASCII))
                writeLe32(out, idxEntries.size * 16)
                for (e in idxEntries) {
                    out.write(e.fourCc.toByteArray(Charsets.US_ASCII))
                    writeLe32(out, e.flags)
                    writeLe32(out, e.offset)
                    writeLe32(out, e.size)
                }

                out.flush()

                // Patch RIFF size, hdrl totalFrames, and movi size
                val totalFileSize = outFile.length()
                val moviListSize = moviDataOffset
                RandomAccessFile(outFile, "rw").use { raf ->
                    raf.seek(4)
                    raf.write(le32Bytes((totalFileSize - 8).toInt()))
                    // Patch avih dwTotalFrames (at 12 + 12 + 16 = 40)
                    raf.seek(40)
                    raf.write(le32Bytes(videoFrameCount))
                    // Patch video strh dwLength (at 12 + 8 + 64 + 12 + 32 = 128)
                    raf.seek(128)
                    raf.write(le32Bytes(videoFrameCount))
                    // Patch movi size (at 12 + hdrl.size + 4)
                    raf.seek(12L + hdrl.size + 4L)
                    raf.write(le32Bytes(moviListSize))
                }
            }
            onProgress(1f)
        } finally {
            runCatching { extractor.release() }
        }
    }

    private data class PcmChunk(val ptsUs: Long, val data: ByteArray)
    private data class DecodedPcm(val sampleRate: Int, val channels: Int, val chunks: List<PcmChunk>)

    private fun decodeAudioToPcm(mp4File: File, trackIdx: Int, format: MediaFormat): DecodedPcm? {
        val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
        val sampleRate = format.getIntOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44100)
        val channels = format.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2)
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(mp4File.absolutePath)
            extractor.selectTrack(trackIdx)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val chunks = ArrayList<PcmChunk>()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sz = extractor.readSampleData(inBuf, 0)
                        if (sz < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sz, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 5000)
                if (outIdx >= 0) {
                    if (info.size > 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)!!
                        outBuf.position(info.offset)
                        val bytes = ByteArray(info.size)
                        outBuf.get(bytes)
                        chunks.add(PcmChunk(info.presentationTimeUs, bytes))
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                }
            }
            DecodedPcm(sampleRate, channels, chunks)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { codec?.stop(); codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun buildAviHdrl(
        width: Int,
        height: Int,
        fps: Int,
        totalFrames: Int,
        hasAudio: Boolean,
        sampleRate: Int,
        channels: Int
    ): ByteArray {
        val avih = ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(1_000_000 / fps) // dwMicroSecPerFrame
            putInt(0)               // dwMaxBytesPerSec
            putInt(0)               // dwPaddingGranularity
            putInt(0x10)            // AVIF_HASINDEX
            putInt(totalFrames)     // dwTotalFrames
            putInt(0)               // dwInitialFrames
            putInt(if (hasAudio) 2 else 1) // dwStreams
            putInt(0)               // dwSuggestedBufferSize
            putInt(width)
            putInt(height)
            putInt(0); putInt(0); putInt(0); putInt(0)
        }.array()

        val vStrh = ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("vids".toByteArray(Charsets.US_ASCII))
            put("H264".toByteArray(Charsets.US_ASCII))
            putInt(0) // dwFlags
            putShort(0); putShort(0) // priority, language
            putInt(0) // dwInitialFrames
            putInt(1) // dwScale
            putInt(fps) // dwRate
            putInt(0) // dwStart
            putInt(totalFrames) // dwLength
            putInt(0) // dwSuggestedBufferSize
            putInt(-1) // dwQuality
            putInt(0) // dwSampleSize
            putShort(0); putShort(0); putShort(width.toShort()); putShort(height.toShort())
        }.array()

        val vStrf = ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(40)
            putInt(width)
            putInt(height)
            putShort(1) // planes
            putShort(24) // bitCount
            put("H264".toByteArray(Charsets.US_ASCII))
            putInt(width * height * 3)
            putInt(0); putInt(0); putInt(0); putInt(0)
        }.array()

        val vStrlBody = ByteArrayOutputStream().apply {
            write("strl".toByteArray(Charsets.US_ASCII))
            write("strh".toByteArray(Charsets.US_ASCII)); writeLe32(this, vStrh.size); write(vStrh)
            write("strf".toByteArray(Charsets.US_ASCII)); writeLe32(this, vStrf.size); write(vStrf)
        }.toByteArray()

        val aStrlBody = if (hasAudio) {
            val blockAlign = channels * 2
            val avgBytes = sampleRate * blockAlign
            val aStrh = ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("auds".toByteArray(Charsets.US_ASCII))
                putInt(0)
                putInt(0); putShort(0); putShort(0); putInt(0)
                putInt(blockAlign) // dwScale
                putInt(avgBytes)   // dwRate
                putInt(0); putInt(0); putInt(0); putInt(-1)
                putInt(blockAlign) // dwSampleSize
                putShort(0); putShort(0); putShort(0); putShort(0)
            }.array()
            val aStrf = ByteBuffer.allocate(18).order(ByteOrder.LITTLE_ENDIAN).apply {
                putShort(1) // PCM
                putShort(channels.toShort())
                putInt(sampleRate)
                putInt(avgBytes)
                putShort(blockAlign.toShort())
                putShort(16) // bitsPerSample
                putShort(0)
            }.array()
            ByteArrayOutputStream().apply {
                write("strl".toByteArray(Charsets.US_ASCII))
                write("strh".toByteArray(Charsets.US_ASCII)); writeLe32(this, aStrh.size); write(aStrh)
                write("strf".toByteArray(Charsets.US_ASCII)); writeLe32(this, aStrf.size); write(aStrf)
            }.toByteArray()
        } else null

        val hdrlBody = ByteArrayOutputStream().apply {
            write("hdrl".toByteArray(Charsets.US_ASCII))
            write("avih".toByteArray(Charsets.US_ASCII)); writeLe32(this, avih.size); write(avih)
            write("LIST".toByteArray(Charsets.US_ASCII)); writeLe32(this, vStrlBody.size); write(vStrlBody)
            if (aStrlBody != null) {
                write("LIST".toByteArray(Charsets.US_ASCII)); writeLe32(this, aStrlBody.size); write(aStrlBody)
            }
        }.toByteArray()

        return ByteArrayOutputStream().apply {
            write("LIST".toByteArray(Charsets.US_ASCII))
            writeLe32(this, hdrlBody.size)
            write(hdrlBody)
        }.toByteArray()
    }

    // ==================== HELPERS ====================

    private fun getCsdBytes(fmt: MediaFormat, key: String): ByteArray? {
        if (!fmt.containsKey(key)) return null
        val bb = fmt.getByteBuffer(key) ?: return null
        val dup = bb.duplicate()
        dup.position(0)
        val out = ByteArray(dup.remaining())
        dup.get(out)
        return out
    }

    private fun buildAvcDecoderConfig(fmt: MediaFormat): ByteArray {
        val rawSps = stripStartCode(getCsdBytes(fmt, "csd-0") ?: ByteArray(0))
        val rawPps = stripStartCode(getCsdBytes(fmt, "csd-1") ?: ByteArray(0))
        if (rawSps.size < 4) return ByteArray(0)
        return ByteArrayOutputStream().apply {
            write(1) // configurationVersion
            write(rawSps[1].toInt() and 0xFF) // profile
            write(rawSps[2].toInt() and 0xFF) // compat
            write(rawSps[3].toInt() and 0xFF) // level
            write(0xFF) // 4-byte NALU length
            write(0xE1) // 1 SPS
            write((rawSps.size shr 8) and 0xFF); write(rawSps.size and 0xFF)
            write(rawSps)
            write(1) // 1 PPS
            write((rawPps.size shr 8) and 0xFF); write(rawPps.size and 0xFF)
            write(rawPps)
        }.toByteArray()
    }

    private fun stripStartCode(b: ByteArray): ByteArray {
        return when {
            b.size >= 4 && b[0] == 0.toByte() && b[1] == 0.toByte() && b[2] == 0.toByte() && b[3] == 1.toByte() ->
                b.copyOfRange(4, b.size)
            b.size >= 3 && b[0] == 0.toByte() && b[1] == 0.toByte() && b[2] == 1.toByte() ->
                b.copyOfRange(3, b.size)
            else -> b
        }
    }

    private fun ensureAnnexB(nalu: ByteArray): ByteArray {
        if (nalu.size >= 3 && nalu[0] == 0.toByte() && nalu[1] == 0.toByte() && (nalu[2] == 1.toByte() || (nalu.size >= 4 && nalu[2] == 0.toByte() && nalu[3] == 1.toByte()))) {
            return nalu
        }
        return byteArrayOf(0, 0, 0, 1) + nalu
    }

    private fun annexBToAvcc(data: ByteArray): ByteArray {
        // If already AVCC or single NALU without start code, check start code first
        val nalus = splitAnnexBNalus(data)
        if (nalus.isEmpty()) {
            return if (data.size >= 4) data else byteArrayOf(0, 0, 0, data.size.toByte()) + data
        }
        val out = ByteArrayOutputStream(data.size + 16)
        for (n in nalus) {
            writeBe32(out, n.size)
            out.write(n)
        }
        return out.toByteArray()
    }

    private fun avccToAnnexB(data: ByteArray): ByteArray {
        if (data.size >= 4 && data[0] == 0.toByte() && data[1] == 0.toByte() && (data[2] == 1.toByte() || (data[2] == 0.toByte() && data[3] == 1.toByte()))) {
            return data
        }
        val out = ByteArrayOutputStream(data.size + 16)
        var off = 0
        while (off + 4 <= data.size) {
            val len = ((data[off].toInt() and 0xFF) shl 24) or
                ((data[off + 1].toInt() and 0xFF) shl 16) or
                ((data[off + 2].toInt() and 0xFF) shl 8) or
                (data[off + 3].toInt() and 0xFF)
            off += 4
            if (len <= 0 || off + len > data.size) break
            out.write(0); out.write(0); out.write(0); out.write(1)
            out.write(data, off, len)
            off += len
        }
        return if (out.size() > 0) out.toByteArray() else byteArrayOf(0, 0, 0, 1) + data
    }

    private fun splitAnnexBNalus(data: ByteArray): List<ByteArray> {
        val starts = ArrayList<Int>()
        val lens = ArrayList<Int>()
        var i = 0
        while (i + 3 <= data.size) {
            if (data[i] == 0.toByte() && data[i + 1] == 0.toByte()) {
                if (i + 4 <= data.size && data[i + 2] == 0.toByte() && data[i + 3] == 1.toByte()) {
                    starts.add(i); lens.add(4); i += 4; continue
                } else if (data[i + 2] == 1.toByte()) {
                    starts.add(i); lens.add(3); i += 3; continue
                }
            }
            i++
        }
        if (starts.isEmpty()) return emptyList()
        val res = ArrayList<ByteArray>(starts.size)
        for (idx in starts.indices) {
            val s = starts[idx] + lens[idx]
            val e = if (idx + 1 < starts.size) starts[idx + 1] else data.size
            if (e > s) res.add(data.copyOfRange(s, e))
        }
        return res
    }

    private fun writeEbmlElement(out: OutputStream, id: Int, data: ByteArray) {
        writeEbmlId(out, id)
        writeEbmlSize(out, data.size.toLong())
        out.write(data)
    }

    private fun writeEbmlUIntElement(out: OutputStream, id: Int, value: Long) {
        val bytes = ArrayList<Byte>()
        var v = value
        do {
            bytes.add(0, (v and 0xFF).toByte())
            v = v ushr 8
        } while (v > 0)
        writeEbmlElement(out, id, bytes.toByteArray())
    }

    private fun writeEbmlStringElement(out: OutputStream, id: Int, str: String) {
        writeEbmlElement(out, id, str.toByteArray(Charsets.US_ASCII))
    }

    private fun writeEbmlFloat64Element(out: OutputStream, id: Int, value: Double) {
        val bb = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putDouble(value).array()
        writeEbmlElement(out, id, bb)
    }

    private fun writeEbmlId(out: OutputStream, id: Int) {
        when {
            id <= 0xFF -> out.write(id)
            id <= 0xFFFF -> { out.write((id ushr 8) and 0xFF); out.write(id and 0xFF) }
            id <= 0xFFFFFF -> { out.write((id ushr 16) and 0xFF); out.write((id ushr 8) and 0xFF); out.write(id and 0xFF) }
            else -> writeBe32(out, id)
        }
    }

    private fun writeEbmlSize(out: OutputStream, size: Long) {
        when {
            size < 0x7FL -> out.write((0x80L or size).toInt())
            size < 0x3FFFL -> {
                out.write((0x40L or (size ushr 8)).toInt())
                out.write((size and 0xFF).toInt())
            }
            size < 0x1FFFFFL -> {
                out.write((0x20L or (size ushr 16)).toInt())
                out.write(((size ushr 8) and 0xFF).toInt())
                out.write((size and 0xFF).toInt())
            }
            else -> {
                out.write((0x10L or (size ushr 24)).toInt())
                out.write(((size ushr 16) and 0xFF).toInt())
                out.write(((size ushr 8) and 0xFF).toInt())
                out.write((size and 0xFF).toInt())
            }
        }
    }

    // MPEG-TS helpers
    private fun writeTsPat(out: OutputStream, cc: Int) {
        val sec = byteArrayOf(
            0x00, 0x00, 0xB0.toByte(), 0x0D,
            0x00, 0x01, 0xC1.toByte(), 0x00, 0x00,
            0x00, 0x01, 0xF0.toByte(), 0x00
        )
        val crc = crc32Mpeg2(sec, 1, sec.size - 1)
        val pkt = ByteArray(188) { 0xFF.toByte() }
        pkt[0] = 0x47; pkt[1] = 0x40; pkt[2] = 0x00; pkt[3] = (0x10 or (cc and 0x0F)).toByte()
        System.arraycopy(sec, 0, pkt, 4, sec.size)
        val cOff = 4 + sec.size
        pkt[cOff] = ((crc ushr 24) and 0xFF).toByte()
        pkt[cOff + 1] = ((crc ushr 16) and 0xFF).toByte()
        pkt[cOff + 2] = ((crc ushr 8) and 0xFF).toByte()
        pkt[cOff + 3] = (crc and 0xFF).toByte()
        out.write(pkt)
    }

    private fun writeTsPmt(out: OutputStream, cc: Int, hasAudio: Boolean) {
        val body = ByteArrayOutputStream().apply {
            write(0x00) // pointer
            write(0x02) // table_id
            val secLen = if (hasAudio) 23 else 18
            write(0xB0 or ((secLen ushr 8) and 0x0F))
            write(secLen and 0xFF)
            write(0x00); write(0x01); write(0xC1); write(0x00); write(0x00)
            write(0xE1); write(0x00) // PCR PID = 0x0100
            write(0xF0); write(0x00)
            // Video H.264 PID 0x0100
            write(0x1B); write(0xE1); write(0x00); write(0xF0); write(0x00)
            if (hasAudio) {
                // Audio AAC PID 0x0101
                write(0x0F); write(0xE1); write(0x01); write(0xF0); write(0x00)
            }
        }.toByteArray()
        val crc = crc32Mpeg2(body, 1, body.size - 1)
        val pkt = ByteArray(188) { 0xFF.toByte() }
        pkt[0] = 0x47; pkt[1] = 0x50; pkt[2] = 0x00; pkt[3] = (0x10 or (cc and 0x0F)).toByte()
        System.arraycopy(body, 0, pkt, 4, body.size)
        val cOff = 4 + body.size
        pkt[cOff] = ((crc ushr 24) and 0xFF).toByte()
        pkt[cOff + 1] = ((crc ushr 16) and 0xFF).toByte()
        pkt[cOff + 2] = ((crc ushr 8) and 0xFF).toByte()
        pkt[cOff + 3] = (crc and 0xFF).toByte()
        out.write(pkt)
    }

    private fun buildPesPacket(streamId: Int, pts90k: Long, payload: ByteArray): ByteArray {
        val ptsBytes = byteArrayOf(
            (0x21 or (((pts90k ushr 30) and 0x07) shl 1).toInt()).toByte(),
            ((pts90k ushr 22) and 0xFF).toByte(),
            (0x01 or (((pts90k ushr 15) and 0x7F) shl 1).toInt()).toByte(),
            ((pts90k ushr 7) and 0xFF).toByte(),
            (0x01 or ((pts90k and 0x7F) shl 1).toInt()).toByte()
        )
        val pesPayloadLen = 3 + 5 + payload.size
        val lenField = if (pesPayloadLen <= 0xFFFF && streamId != 0xE0) pesPayloadLen else 0
        return ByteArrayOutputStream(14 + payload.size).apply {
            write(0x00); write(0x00); write(0x01); write(streamId)
            write((lenField ushr 8) and 0xFF); write(lenField and 0xFF)
            write(0x80); write(0x80); write(5)
            write(ptsBytes)
            write(payload)
        }.toByteArray()
    }

    private fun writeTsPesPackets(out: OutputStream, pid: Int, pes: ByteArray, startCc: Int, pcr90k: Long): Int {
        var cc = startCc
        var off = 0
        var first = true
        while (off < pes.size) {
            val pkt = ByteArray(188) { 0xFF.toByte() }
            pkt[0] = 0x47
            pkt[1] = ((if (first) 0x40 else 0x00) or ((pid ushr 8) and 0x1F)).toByte()
            pkt[2] = (pid and 0xFF).toByte()

            val needPcr = first && pcr90k >= 0
            val remaining = pes.size - off
            val maxPayloadWithPcr = 188 - 4 - 8
            val maxPayloadPlain = 188 - 4

            if (needPcr) {
                val payloadLen = min(remaining, maxPayloadWithPcr)
                val adaptLen = 184 - payloadLen
                pkt[3] = (0x30 or (cc and 0x0F)).toByte()
                pkt[4] = (adaptLen - 1).toByte()
                pkt[5] = 0x10 // PCR flag
                pkt[6] = ((pcr90k ushr 25) and 0xFF).toByte()
                pkt[7] = ((pcr90k ushr 17) and 0xFF).toByte()
                pkt[8] = ((pcr90k ushr 9) and 0xFF).toByte()
                pkt[9] = ((pcr90k ushr 1) and 0xFF).toByte()
                pkt[10] = (((pcr90k and 1) shl 7) or 0x7E).toByte()
                pkt[11] = 0x00
                System.arraycopy(pes, off, pkt, 188 - payloadLen, payloadLen)
                off += payloadLen
            } else if (remaining < maxPayloadPlain) {
                val adaptLen = maxPayloadPlain - remaining
                pkt[3] = (0x30 or (cc and 0x0F)).toByte()
                pkt[4] = (adaptLen - 1).toByte()
                if (adaptLen >= 2) pkt[5] = 0x00
                System.arraycopy(pes, off, pkt, 4 + adaptLen, remaining)
                off += remaining
            } else {
                pkt[3] = (0x10 or (cc and 0x0F)).toByte()
                System.arraycopy(pes, off, pkt, 4, maxPayloadPlain)
                off += maxPayloadPlain
            }
            out.write(pkt)
            cc = (cc + 1) and 0x0F
            first = false
        }
        return cc
    }

    private fun addAdtsHeader(aac: ByteArray, sampleRate: Int, channels: Int): ByteArray {
        val freqIdx = when (sampleRate) {
            96000 -> 0; 88200 -> 1; 64000 -> 2; 48000 -> 3; 44100 -> 4; 32000 -> 5
            24000 -> 6; 22050 -> 7; 16000 -> 8; 12000 -> 9; 11025 -> 10; 8000 -> 11
            else -> 4
        }
        val frameLen = aac.size + 7
        val adts = ByteArray(7)
        adts[0] = 0xFF.toByte()
        adts[1] = 0xF1.toByte()
        adts[2] = ((1 shl 6) or (freqIdx shl 2) or (channels shr 2)).toByte()
        adts[3] = (((channels and 3) shl 6) or (frameLen shr 11)).toByte()
        adts[4] = ((frameLen shr 3) and 0xFF).toByte()
        adts[5] = (((frameLen and 7) shl 5) or 0x1F).toByte()
        adts[6] = 0xFC.toByte()
        return adts + aac
    }

    private fun crc32Mpeg2(data: ByteArray, offset: Int, len: Int): Int {
        var crc = -1
        for (i in offset until offset + len) {
            crc = crc xor ((data[i].toInt() and 0xFF) shl 24)
            for (b in 0 until 8) {
                crc = if ((crc and 0x80000000.toInt()) != 0) (crc shl 1) xor 0x04C11DB7 else (crc shl 1)
            }
        }
        return crc
    }

    private fun writeBe32(out: OutputStream, v: Int) {
        out.write((v ushr 24) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write(v and 0xFF)
    }

    private fun writeLe32(out: OutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 24) and 0xFF)
    }

    private fun le32Bytes(v: Int): ByteArray = byteArrayOf(
        (v and 0xFF).toByte(),
        ((v ushr 8) and 0xFF).toByte(),
        ((v ushr 16) and 0xFF).toByte(),
        ((v ushr 24) and 0xFF).toByte()
    )

    private fun MediaFormat.getIntOrDefault(key: String, default: Int): Int =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrDefault(default) else default

    private fun MediaFormat.getLongOrDefault(key: String, default: Long): Long =
        if (containsKey(key)) runCatching { getLong(key) }.getOrDefault(default) else default
}
