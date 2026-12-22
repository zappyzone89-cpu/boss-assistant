package com.boss.assistant;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;

/** Reads the 16-bit WAV files written by text-to-speech, as mono samples. */
class Wav {
    int rate;
    short[] samples;

    /** Cuts the silence the speech engine adds before and after a line. */
    void trim() {
        int a = 0, b = samples.length, keep = rate / 50;
        while (a < b && Math.abs(samples[a]) < 400) a++;
        while (b > a && Math.abs(samples[b - 1]) < 400) b--;
        if (a == b) return;
        samples = java.util.Arrays.copyOfRange(samples, Math.max(0, a - keep), Math.min(samples.length, b + keep));
    }

    static Wav read(File f) throws IOException {
        byte[] b = Files.readAllBytes(f.toPath());
        if (b.length < 44) throw new IOException("आवाज़ की फ़ाइल खाली है");
        ByteBuffer in = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        Wav w = new Wav();
        int channels = 1, bits = 16, pos = 12;
        while (pos + 8 <= b.length) {
            int id = in.getInt(pos), size = in.getInt(pos + 4), body = pos + 8;
            if (id == 0x20746d66) { // "fmt "
                channels = in.getShort(body + 2);
                w.rate = in.getInt(body + 4);
                bits = in.getShort(body + 14);
            } else if (id == 0x61746164) { // "data"
                if (size <= 0 || size > b.length - body) size = b.length - body;
                if (bits != 16 || channels < 1 || w.rate <= 0) throw new IOException("यह आवाज़ समर्थित नहीं है, दूसरी चुनें");
                w.samples = new short[size / (2 * channels)];
                for (int i = 0; i < w.samples.length; i++) w.samples[i] = in.getShort(body + i * 2 * channels);
                return w;
            }
            if (size < 0) break;
            pos = body + size + (size & 1);
        }
        throw new IOException("आवाज़ की फ़ाइल पढ़ी नहीं गई");
    }
}
