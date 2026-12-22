package com.boss.assistant;

import android.content.Context;
import android.media.AudioAttributes;
import android.speech.tts.TextToSpeech;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Hindi text-to-speech. Text said before the engine is ready is queued. */
class Speaker {
    private TextToSpeech tts;
    private boolean ready;
    private final List<String> waiting = new ArrayList<>();

    Speaker(Context c, boolean alarm) {
        tts = new TextToSpeech(c.getApplicationContext(), status -> {
            if (status != TextToSpeech.SUCCESS) return;
            tts.setLanguage(new Locale("hi", "IN"));
            tts.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(alarm ? AudioAttributes.USAGE_ALARM : AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            ready = true;
            for (String s : waiting) say(s);
            waiting.clear();
        });
    }

    void say(String s) {
        if (ready) tts.speak(s, TextToSpeech.QUEUE_ADD, null, String.valueOf(System.nanoTime()));
        else waiting.add(s);
    }

    void close() {
        tts.stop();
        tts.shutdown();
    }
}
