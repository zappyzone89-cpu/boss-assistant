package com.boss.assistant;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** Encodes scenes and speech into an MP4 (H.264 + AAC) on the phone itself. */
class VideoMaker {
    private static final int FPS = 20;
    private final int W, H;

    VideoMaker(boolean hd) {
        W = hd ? 720 : 480;
        H = hd ? 1280 : 848;
    }

    private static class Sample {
        final byte[] data;
        final long time;
        final int flags;
        Sample(byte[] d, long t, int f) { data = d; time = t; flags = f; }
    }

    private MediaMuxer muxer;
    private int videoTrack = -1;
    private boolean started;
    private final List<Sample> audio = new ArrayList<>();
    private MediaFormat audioFormat;

    /** lines.get(i) is spoken by voices.get(i). theme -1 changes the background each scene. */
    void make(List<String> lines, List<Wav> voices, int theme, File out, IntConsumer progress) throws IOException {
        int rate = voices.get(0).rate;
        int[] frames = new int[lines.size()];
        int total = 0;
        for (int i = 0; i < frames.length; i++) {
            if (voices.get(i).rate != rate) throw new IOException("आवाज़ें मेल नहीं खा रहीं, दोबारा कोशिश करें");
            frames[i] = (int) Math.ceil((voices.get(i).samples.length / (double) rate + 0.08) * FPS);
            total += frames[i];
        }
        // one continuous track, each voice starting with its scene
        short[] pcm = new short[(int) ((long) total * rate / FPS)];
        int first = 0;
        for (int i = 0; i < frames.length; i++) {
            int at = (int) ((long) first * rate / FPS);
            short[] s = voices.get(i).samples;
            System.arraycopy(s, 0, pcm, at, Math.min(s.length, pcm.length - at));
            first += frames[i];
        }
        encodeAudio(pcm, rate);

        MediaCodec codec = null;
        boolean done = false;
        try {
            muxer = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            MediaFormat f = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, W, H);
            f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
            f.setInteger(MediaFormat.KEY_BIT_RATE, W > 480 ? 2_500_000 : 1_200_000);
            f.setInteger(MediaFormat.KEY_FRAME_RATE, FPS);
            f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
            codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();

            Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bmp);
            canvas.scale(W / (float) Scene.W, H / (float) Scene.H);
            Scene scene = new Scene();
            int[] argb = new int[W * H];
            int n = 0;
            long lastActivity = System.currentTimeMillis();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            for (int i = 0; i < frames.length; i++) {
                short[] s = voices.get(i).samples;
                for (int k = 0; k < frames[i]; k++) {
                    scene.draw(canvas, theme, i, k / (float) FPS, frames[i] / (float) FPS, loudness(s, k, rate), lines.get(i));
                    bmp.getPixels(argb, 0, W, 0, 0, W, H);
                    int in;
                    while ((in = codec.dequeueInputBuffer(10000)) < 0) {
                        drainVideo(codec, info);
                        if (System.currentTimeMillis() - lastActivity > 20000) throw new IOException("वीडियो एनकोडर अटक गया");
                    }
                    lastActivity = System.currentTimeMillis();
                    fill(codec.getInputImage(in), argb);
                    codec.queueInputBuffer(in, 0, W * H * 3 / 2, n * 1_000_000L / FPS, 0);
                    n++;
                    drainVideo(codec, info);
                    if (n % 10 == 0) progress.accept(n * 100 / total);
                }
            }
            int in;
            long deadline = System.currentTimeMillis() + 20000;
            while ((in = codec.dequeueInputBuffer(10000)) < 0) {
                drainVideo(codec, info);
                if (System.currentTimeMillis() > deadline) throw new IOException("वीडियो एनकोडर अटक गया");
            }
            codec.queueInputBuffer(in, 0, 0, n * 1_000_000L / FPS, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
            while (!drainVideo(codec, info)) {
                if (System.currentTimeMillis() > deadline) throw new IOException("वीडियो पूरा नहीं हो पाया");
                try { Thread.sleep(5); } catch (InterruptedException e) { throw new IOException("रोक दिया गया"); }
            }
            if (!started) throw new IOException("वीडियो नहीं बन पाया");
            muxer.stop();
            done = true;
        } finally {
            if (codec != null) codec.release();
            if (muxer != null) muxer.release();
            if (!done) out.delete();
        }
    }

    private static float loudness(short[] s, int frame, int rate) {
        int a = (int) ((long) frame * rate / FPS), b = Math.min(s.length, a + rate / FPS);
        if (a >= b) return 0;
        long sum = 0;
        for (int i = a; i < b; i++) sum += Math.abs(s[i]);
        return Math.min(1f, sum / (float) (b - a) / 4000f);
    }

    /** Returns true at end of stream. */
    private boolean drainVideo(MediaCodec codec, MediaCodec.BufferInfo info) {
        while (true) {
            int out = codec.dequeueOutputBuffer(info, 0);
            if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                videoTrack = muxer.addTrack(codec.getOutputFormat());
                int audioTrack = muxer.addTrack(audioFormat);
                muxer.start();
                started = true;
                MediaCodec.BufferInfo a = new MediaCodec.BufferInfo();
                for (Sample s : audio) {
                    a.set(0, s.data.length, s.time, s.flags);
                    muxer.writeSampleData(audioTrack, ByteBuffer.wrap(s.data), a);
                }
            } else if (out >= 0) {
                if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && started) {
                    muxer.writeSampleData(videoTrack, codec.getOutputBuffer(out), info);
                }
                boolean end = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                codec.releaseOutputBuffer(out, false);
                if (end) return true;
            } else {
                return false;
            }
        }
    }

    private void encodeAudio(short[] pcm, int rate) throws IOException {
        MediaFormat f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 1);
        f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        f.setInteger(MediaFormat.KEY_BIT_RATE, 64000);
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
        MediaCodec codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
        try {
            codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            int pos = 0;
            boolean sentEnd = false;
            long deadline = System.currentTimeMillis() + 30000; // no-progress limit
            while (true) {
                if (System.currentTimeMillis() > deadline) throw new IOException("ऑडियो एनकोडर अटक गया");
                if (!sentEnd) {
                    int in = codec.dequeueInputBuffer(5000);
                    if (in >= 0) {
                        ByteBuffer b = codec.getInputBuffer(in);
                        b.clear();
                        int count = Math.min(pcm.length - pos, Math.min(b.capacity() / 2, 2048));
                        b.order(ByteOrder.nativeOrder()).asShortBuffer().put(pcm, pos, count);
                        long time = pos * 1_000_000L / rate;
                        pos += count;
                        sentEnd = count == 0;
                        codec.queueInputBuffer(in, 0, count * 2, time, sentEnd ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                    }
                }
                int out = codec.dequeueOutputBuffer(info, 5000);
                if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    audioFormat = codec.getOutputFormat();
                } else if (out >= 0) {
                    deadline = System.currentTimeMillis() + 30000;
                    if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        byte[] data = new byte[info.size];
                        ByteBuffer b = codec.getOutputBuffer(out);
                        b.position(info.offset);
                        b.get(data);
                        audio.add(new Sample(data, info.presentationTimeUs, info.flags & ~MediaCodec.BUFFER_FLAG_END_OF_STREAM));
                    }
                    boolean end = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    codec.releaseOutputBuffer(out, false);
                    if (end) break;
                }
            }
            if (audioFormat == null) throw new IOException("ऑडियो नहीं बन पाया");
        } finally {
            codec.release();
        }
    }

    /** ARGB to the encoder's YUV420 layout, respecting row and pixel strides. */
    private void fill(Image image, int[] argb) {
        Image.Plane[] planes = image.getPlanes();
        ByteBuffer y = planes[0].getBuffer(), u = planes[1].getBuffer(), v = planes[2].getBuffer();
        int yRow = planes[0].getRowStride(), yPix = planes[0].getPixelStride();
        int uRow = planes[1].getRowStride(), uPix = planes[1].getPixelStride();
        int vRow = planes[2].getRowStride(), vPix = planes[2].getPixelStride();
        byte[] line = new byte[(W - 1) * yPix + 1];
        for (int j = 0; j < H; j++) {
            for (int i = 0; i < W; i++) {
                int c = argb[j * W + i], r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
                line[i * yPix] = (byte) (((66 * r + 129 * g + 25 * b + 128) >> 8) + 16);
                if ((i & 1) == 0 && (j & 1) == 0) {
                    u.put(j / 2 * uRow + i / 2 * uPix, (byte) (((-38 * r - 74 * g + 112 * b + 128) >> 8) + 128));
                    v.put(j / 2 * vRow + i / 2 * vPix, (byte) (((112 * r - 94 * g - 18 * b + 128) >> 8) + 128));
                }
            }
            y.position(j * yRow);
            y.put(line);
        }
    }
}
