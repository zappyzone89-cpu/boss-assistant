package com.boss.assistant;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Text in, talking 2D video out. One line of text is one scene. */
public class VideoActivity extends Activity {
    private TextToSpeech tts;
    private boolean ready, busy;
    private final List<Voice> voices = new ArrayList<>();
    private EditText script;
    private Spinner voiceBox, toneBox, themeBox, qualityBox;
    private Button make, share;
    private TextView status;
    private Uri result;
    private volatile CountDownLatch waiting;
    private volatile boolean failed;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 96, 48, 48);
        label(box, "🎬 वीडियो मेकर (हर लाइन = एक सीन)");
        script = new EditText(this);
        script.setMinLines(5);
        script.setText("नमस्ते दोस्तों!\nआज हम कुछ नया सीखेंगे।\nवीडियो पसंद आए तो शेयर करें।");
        box.addView(script);
        label(box, "आवाज़");
        voiceBox = spinner(box, "फ़ोन की आवाज़");
        label(box, "अंदाज़");
        toneBox = spinner(box, "सामान्य", "भारी आवाज़", "कार्टून आवाज़", "धीरे", "तेज़");
        label(box, "बैकग्राउंड");
        themeBox = spinner(box, "कहानी के हिसाब से", "दिन", "रात", "बारिश", "जश्न");
        label(box, "क्वालिटी");
        qualityBox = spinner(box, "720p HD (साफ़)", "480p (तेज़ बनेगा)");
        button(box, "🔊 आवाज़ सुनें", () -> {
            if (ready && !busy) {
                applyVoice();
                tts.speak("नमस्ते बॉस, मेरी आवाज़ ऐसी है।", TextToSpeech.QUEUE_FLUSH, null, "preview");
            }
        });
        make = button(box, "वीडियो बनाओ", this::start);
        status = label(box, "");
        share = button(box, "▶ देखें / शेयर करें", this::shareVideo);
        share.setEnabled(false);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        setContentView(scroll);

        make.setEnabled(false);
        tts = new TextToSpeech(getApplicationContext(), code -> {
            if (code != TextToSpeech.SUCCESS) {
                status.setText("इस फ़ोन में text-to-speech नहीं चल रहा।");
                return;
            }
            tts.setLanguage(new Locale("hi", "IN"));
            loadVoices();
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) { finishLine(id, false); }
                @Override public void onError(String id) { finishLine(id, true); }
            });
            ready = true;
            make.setEnabled(true);
        });
    }

    private void finishLine(String id, boolean error) {
        CountDownLatch l = waiting;
        if (id.startsWith("line") && l != null) {
            failed = error;
            l.countDown();
        }
    }

    private void loadVoices() {
        List<String> names = new ArrayList<>();
        try {
            List<Voice> all = new ArrayList<>(tts.getVoices());
            // best quality first; network voices usually sound more natural
            all.sort((a, b) -> a.getQuality() != b.getQuality() ? b.getQuality() - a.getQuality()
                    : Boolean.compare(b.isNetworkConnectionRequired(), a.isNetworkConnectionRequired()));
            for (Voice v : all) {
                if (v.getLocale().getLanguage().equals("hi")
                        && !v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) {
                    voices.add(v);
                    names.add("आवाज़ " + voices.size() + (v.isNetworkConnectionRequired() ? " (ऑनलाइन)" : " (ऑफ़लाइन)"));
                }
            }
        } catch (RuntimeException ignored) { } // some engines cannot list voices
        if (!names.isEmpty()) voiceBox.setAdapter(adapter(names.toArray(new String[0])));
    }

    private void applyVoice() {
        int i = voiceBox.getSelectedItemPosition();
        if (i >= 0 && i < voices.size()) tts.setVoice(voices.get(i));
        int tone = toneBox.getSelectedItemPosition();
        tts.setPitch(tone == 1 ? 0.7f : tone == 2 ? 1.6f : 1f);
        tts.setSpeechRate(tone == 3 ? 0.8f : tone == 4 ? 1.3f : 1.1f);
    }

    private void start() {
        if (!ready || busy) return;
        if (Build.VERSION.SDK_INT < 29 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 3);
            status.setText("अनुमति देकर दोबारा 'वीडियो बनाओ' दबाएँ।");
            return;
        }
        List<String> lines = new ArrayList<>();
        for (String s : script.getText().toString().split("\n")) {
            if (!s.trim().isEmpty()) lines.add(s.trim());
        }
        if (lines.isEmpty() || lines.size() > 150) {
            status.setText("1 से 150 लाइन लिखें।");
            return;
        }
        for (String s : lines) {
            if (s.length() > 150) {
                status.setText("हर लाइन 150 अक्षर से छोटी रखें।");
                return;
            }
        }
        busy = true;
        make.setEnabled(false);
        share.setEnabled(false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        applyVoice();
        status.setText("आवाज़ बन रही है…");
        int theme = themeBox.getSelectedItemPosition() - 1;
        boolean hd = qualityBox.getSelectedItemPosition() == 0;
        new Thread(() -> work(lines, theme, hd)).start();
    }

    private void work(List<String> lines, int theme, boolean hd) {
        try {
            List<Wav> wavs = new ArrayList<>();
            double seconds = 0;
            for (int i = 0; i < lines.size(); i++) {
                File f = new File(getCacheDir(), "line" + i + ".wav");
                f.delete();
                waiting = new CountDownLatch(1);
                failed = false;
                if (tts.synthesizeToFile(lines.get(i), null, f, "line" + i) != TextToSpeech.SUCCESS
                        || !waiting.await(40, TimeUnit.SECONDS) || failed) {
                    throw new IOException("आवाज़ नहीं बन पाई। इंटरनेट देखें या दूसरी आवाज़ चुनें।");
                }
                Wav w = Wav.read(f);
                f.delete();
                w.trim();
                wavs.add(w);
                seconds += w.samples.length / (double) w.rate + 0.13;
                if (seconds > 600) throw new IOException("वीडियो 10 मिनट से लंबा हो रहा है, कुछ लाइनें हटाएँ।");
                show("आवाज़ बन रही है… " + (i + 1) + "/" + lines.size());
            }
            String name = "PersonalAssistant_" + System.currentTimeMillis() + ".mp4";
            File temp = new File(getCacheDir(), name);
            try {
                new VideoMaker(hd).make(lines, wavs, theme, temp, p -> show("वीडियो बन रहा है… " + p + "%"));
            } catch (IOException | RuntimeException e) {
                if (!hd) throw e;
                show("HD नहीं बन पाया, 480p में बना रहा हूँ…");
                new VideoMaker(false).make(lines, wavs, theme, temp, p -> show("वीडियो बन रहा है… " + p + "%"));
            }
            save(temp, name);
        } catch (Exception e) {
            done(null, "गलती: " + e.getMessage());
        } catch (OutOfMemoryError e) {
            done(null, "फ़ोन की मेमरी कम पड़ गई। लाइनें कम करें।");
        }
    }

    /** Copies the finished file to the Movies folder so the gallery can see it. */
    private void save(File temp, String name) throws IOException {
        if (Build.VERSION.SDK_INT >= 29) {
            android.content.ContentValues v = new android.content.ContentValues();
            v.put(android.provider.MediaStore.Video.Media.DISPLAY_NAME, name);
            v.put(android.provider.MediaStore.Video.Media.MIME_TYPE, "video/mp4");
            v.put(android.provider.MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_DCIM + "/PersonalAssistant");
            Uri uri = getContentResolver().insert(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new IOException("वीडियो सेव नहीं हुआ");
            try (java.io.OutputStream o = getContentResolver().openOutputStream(uri)) {
                java.nio.file.Files.copy(temp.toPath(), o);
            }
            temp.delete();
            done(uri, "✅ तैयार! गैलरी में सेव हो गया (PersonalAssistant / Camera एल्बम)।");
        } else {
            File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM);
            dir.mkdirs();
            File out = new File(dir, name);
            java.nio.file.Files.copy(temp.toPath(), out.toPath());
            temp.delete();
            MediaScannerConnection.scanFile(getApplicationContext(), new String[]{out.getPath()}, new String[]{"video/mp4"},
                    (path, uri) -> done(uri, "✅ तैयार! गैलरी में सेव हो गया (PersonalAssistant / Camera एल्बम)।"));
        }
    }

    private void show(String s) {
        runOnUiThread(() -> status.setText(s));
    }

    private void done(Uri uri, String message) {
        runOnUiThread(() -> {
            busy = false;
            result = uri;
            status.setText(message);
            make.setEnabled(true);
            share.setEnabled(uri != null);
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        });
    }

    private void shareVideo() {
        if (result == null) return;
        Intent send = new Intent(Intent.ACTION_SEND).setType("video/mp4")
                .putExtra(Intent.EXTRA_STREAM, result).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(send, "शेयर करें"));
        } catch (ActivityNotFoundException e) {
            status.setText("शेयर करने वाली ऐप नहीं मिली।");
        }
    }

    private TextView label(LinearLayout box, String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(18);
        t.setPadding(0, 24, 0, 8);
        box.addView(t);
        return t;
    }

    private ArrayAdapter<String> adapter(String[] items) {
        return new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items);
    }

    private Spinner spinner(LinearLayout box, String... items) {
        Spinner s = new Spinner(this);
        s.setAdapter(adapter(items));
        box.addView(s);
        return s;
    }

    private Button button(LinearLayout box, String s, Runnable action) {
        Button b = new Button(this);
        b.setText(s);
        b.setOnClickListener(v -> action.run());
        box.addView(b);
        return b;
    }

    @Override protected void onDestroy() {
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }
}
