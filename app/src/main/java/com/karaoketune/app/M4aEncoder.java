package com.karaoketune.app;

import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

/** Convierte el WAV estéreo de 16 bits en un M4A (AAC), mucho más ligero para enviar. */
public final class M4aEncoder {

    public static void encode(File wav, File out, AutoTune.Progress progress) throws IOException {
        int sr = AudioProcessor.SAMPLE_RATE;
        long total = Math.max(1, wav.length() - 44);
        MediaFormat fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sr, 2);
        fmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        fmt.setInteger(MediaFormat.KEY_BIT_RATE, 192000);
        fmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);

        MediaCodec codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
        codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        codec.start();
        MediaMuxer muxer = new MediaMuxer(out.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);

        int track = -1;
        boolean muxing = false, inputDone = false, outputDone = false;
        long bytesIn = 0;
        byte[] tmp = new byte[16384];
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

        try (InputStream in = new BufferedInputStream(new FileInputStream(wav), 1 << 16)) {
            long skipped = 0;
            while (skipped < 44) {
                long s = in.skip(44 - skipped);
                if (s <= 0) break;
                skipped += s;
            }
            while (!outputDone) {
                if (!inputDone) {
                    int idx = codec.dequeueInputBuffer(10000);
                    if (idx >= 0) {
                        ByteBuffer buf = codec.getInputBuffer(idx);
                        buf.clear();
                        int want = Math.min(buf.remaining(), tmp.length) & ~3;
                        int got = 0;
                        while (got < want) {
                            int r = in.read(tmp, got, want - got);
                            if (r < 0) break;
                            got += r;
                        }
                        got &= ~3;
                        long pts = (bytesIn / 4) * 1000000L / sr;
                        if (got <= 0) {
                            codec.queueInputBuffer(idx, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            buf.put(tmp, 0, got);
                            codec.queueInputBuffer(idx, 0, got, pts, 0);
                            bytesIn += got;
                            if (progress != null) progress.update((float) bytesIn / total);
                        }
                    }
                }
                int o = codec.dequeueOutputBuffer(info, 10000);
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(codec.getOutputFormat());
                    muxer.start();
                    muxing = true;
                } else if (o >= 0) {
                    ByteBuffer ob = codec.getOutputBuffer(o);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0;
                    if (info.size > 0 && muxing && ob != null) {
                        ob.position(info.offset);
                        ob.limit(info.offset + info.size);
                        muxer.writeSampleData(track, ob, info);
                    }
                    codec.releaseOutputBuffer(o, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true;
                }
            }
        } finally {
            try { codec.stop(); } catch (Exception ignored) { }
            codec.release();
            try { if (muxing) muxer.stop(); } catch (Exception ignored) { }
            muxer.release();
        }
    }
}
