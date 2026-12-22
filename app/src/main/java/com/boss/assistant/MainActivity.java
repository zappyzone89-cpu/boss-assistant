package com.boss.assistant;

import android.Manifest;
import android.app.Activity;
import android.app.TimePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.net.Uri;
import android.provider.AlarmClock;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    private Speaker speaker;
    private TextView status;
    private EditText task;
    private LinearLayout box;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        speaker = new Speaker(this, false);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 96, 48, 48);

        status = new TextView(this);
        status.setTextSize(20);
        box.addView(status);

        android.widget.ImageView banner = new android.widget.ImageView(this);
        banner.setImageResource(R.drawable.banner);
        banner.setAdjustViewBounds(true);
        box.addView(banner, 0);

        button("🎤 बोलकर बताइए", this::listen);
        EditText typed = new EditText(this);
        typed.setHint("या यहाँ लिखिए: YouTube खोलो");
        box.addView(typed);
        button("▶ लिखा हुआ काम करो", () -> command(typed.getText().toString()));
        button("🎬 वीडियो बनाओ", () -> startActivity(new Intent(this, VideoActivity.class)));
        button("🕐 टाइम बताओ", this::tellTime);

        task = new EditText(this);
        task.setHint("उठकर क्या करना है? जैसे: रनिंग पर जाना है");
        task.setText(Alarms.prefs(this).getString("task", ""));
        box.addView(task);

        button("⏰ अलार्म का समय चुनें", () -> new TimePickerDialog(this,
                (v, h, m) -> setAlarm(h, m, task.getText().toString()), 5, 0, false).show());
        button("अलार्म बंद करें", () -> {
            Alarms.cancel(this);
            stopService(new Intent(this, AlarmService.class));
            refresh();
        });
        button("नोटिफिकेशन की अनुमति (वैकल्पिक)", () -> new android.app.AlertDialog.Builder(this)
                .setTitle("नोटिफिकेशन पढ़ने की अनुमति")
                .setMessage("बाकी सब सुविधाएँ इसके बिना भी चलती हैं।\n\nअगर स्विच धुंधला दिखे या 'Restricted setting' लिखा आए:\n1. 'ऐप की सेटिंग' खोलें\n2. ऊपर ⋮ दबाकर 'Allow restricted settings' चुनें\n3. वापस आकर अनुमति दें")
                .setPositiveButton("अनुमति दें", (d, w) -> open(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)))
                .setNeutralButton("ऐप की सेटिंग", (d, w) -> open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:" + getPackageName()))))
                .show());

        toggle("नोटिफिकेशन बोलकर बताओ", "read", true);
        toggle("मैसेज का टेक्स्ट भी पढ़ो", "body", false);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        setContentView(scroll);

        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override protected void onResume() {
        super.onResume();
        Alarms.schedule(this);
        refresh();
    }

    private void button(String label, Runnable action) {
        Button x = new Button(this);
        x.setText(label);
        x.setOnClickListener(v -> action.run());
        box.addView(x);
    }

    private void toggle(String label, String key, boolean def) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setPadding(0, 24, 0, 24);
        s.setChecked(Alarms.prefs(this).getBoolean(key, def));
        s.setOnCheckedChangeListener((v, on) -> Alarms.prefs(this).edit().putBoolean(key, on).apply());
        box.addView(s);
    }

    private void refresh() {
        boolean on = Alarms.prefs(this).getBoolean("on", false);
        status.setText(on ? "नमस्ते बॉस! अलार्म: " + Alarms.timeText(Alarms.prefs(this).getInt("hour", 5), Alarms.prefs(this).getInt("minute", 0))
                : "नमस्ते बॉस! कोई अलार्म नहीं है।");
    }

    private void setAlarm(int h, int m, String what) {
        Alarms.save(this, h, m, what);
        task.setText(what);
        refresh();
        speaker.say("ठीक है बॉस, रोज़ " + Alarms.timeText(h, m) + " पर उठाऊँगा।");
    }

    private void tellTime() {
        Calendar c = Calendar.getInstance();
        speaker.say("बॉस, अभी " + Alarms.timeText(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)) + " हुए हैं।");
    }

    private void listen() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN");
        try {
            startActivityForResult(i, 2);
        } catch (ActivityNotFoundException e) {
            speaker.say("इस फ़ोन में आवाज़ पहचानने की सुविधा नहीं मिली।");
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req != 2 || res != RESULT_OK || data == null) return;
        ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (r != null && !r.isEmpty()) command(r.get(0));
    }

    /** Simple keyword commands in Hindi or English. */
    private void command(String said) {
        String s = said.toLowerCase(Locale.ROOT).trim();
        if (s.isEmpty()) return;
        Matcher timer = Pattern.compile("(\\d{1,4})\\s*(मिनट|सेकंड|सेकेंड|minute|second)").matcher(s);
        Matcher clock = Pattern.compile("(\\d{1,2})(?::(\\d{2}))?\\s*बजे").matcher(s);
        Matcher phone = Pattern.compile("\\+?\\d[\\d ]{5,}\\d").matcher(s);
        if (has(s, "वीडियो बना", "video bana", "make video")) {
            startActivity(new Intent(this, VideoActivity.class));
        } else if (has(s, "टॉर्च", "torch", "flashlight", "फ्लैशलाइट")) {
            torch(!has(s, "बंद", "off", "band"));
        } else if (has(s, "टाइमर", "timer") && timer.find()) {
            int n = Integer.parseInt(timer.group(1));
            boolean minutes = timer.group(2).startsWith("मि") || timer.group(2).startsWith("min");
            open(new Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, minutes ? n * 60 : n)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, false));
        } else if (has(s, "उठा", "अलार्म", "alarm") && clock.find()) {
            int h = Integer.parseInt(clock.group(1));
            int min = clock.group(2) == null ? 0 : Integer.parseInt(clock.group(2));
            if (h > 23 || min > 59) return;
            if (has(s, "शाम", "दोपहर") && h < 12) h += 12;
            if (s.contains("रात")) {
                if (h == 12) h = 0;
                else if (h >= 6 && h < 12) h += 12;
            }
            setAlarm(h, min, said);
        } else if (has(s, "कॉल", "फोन लगा", "फ़ोन लगा", "call") && phone.find()) {
            open(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone.group().replace(" ", ""))));
        } else if (has(s, "सर्च", "खोजो", "search")) {
            String q = s.replaceAll("(youtube|यूट्यूब|google|गूगल) (पर|पे|में)", "")
                    .replaceAll("सर्च करो|सर्च|खोजो|search", "").trim();
            String base = has(s, "youtube", "यूट्यूब")
                    ? "https://www.youtube.com/results?search_query=" : "https://www.google.com/search?q=";
            open(new Intent(Intent.ACTION_VIEW, Uri.parse(base + Uri.encode(q))));
        } else if (has(s, "खोलो", "खोल दो", "ओपन", "open", "kholo")) {
            openApp(s.replaceAll("खोल दो|खोलो|ओपन करो|ओपन|open|kholo", "").trim());
        } else if (has(s, "टाइम", "समय", "कितने बजे", "time")) {
            tellTime();
        } else {
            speaker.say("बॉस, यह काम अभी मुझे नहीं आता।");
        }
    }

    private static boolean has(String s, String... words) {
        for (String w : words) if (s.contains(w)) return true;
        return false;
    }

    private void open(Intent i) {
        try {
            startActivity(i);
        } catch (ActivityNotFoundException | SecurityException e) {
            speaker.say("बॉस, यह इस फ़ोन में नहीं खुल पाया।");
        }
    }

    private void torch(boolean on) {
        CameraManager cm = getSystemService(CameraManager.class);
        try {
            for (String id : cm.getCameraIdList()) {
                if (Boolean.TRUE.equals(cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) {
                    cm.setTorchMode(id, on);
                    return;
                }
            }
        } catch (CameraAccessException | IllegalArgumentException e) {
            speaker.say("बॉस, टॉर्च चालू नहीं हो पाई।");
        }
    }

    private void openApp(String name) {
        String[][] alias = {{"यूट्यूब", "youtube"}, {"व्हाट्सएप", "whatsapp"}, {"व्हाट्सऐप", "whatsapp"}, {"वॉट्सऐप", "whatsapp"},
                {"इंस्टाग्राम", "instagram"}, {"फेसबुक", "facebook"}, {"फ़ेसबुक", "facebook"}, {"क्रोम", "chrome"},
                {"कैमरा", "camera"}, {"सेटिंग", "settings"}, {"फोटो", "photos"}, {"गैलरी", "gallery"}};
        for (String[] a : alias) if (name.contains(a[0])) name = a[1];
        if (name.equals("settings")) { open(new Intent(Settings.ACTION_SETTINGS)); return; }
        if (name.equals("camera")) { open(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)); return; }
        PackageManager pm = getPackageManager();
        String want = name.replace(" ", "");
        String found = null;
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            String label = r.loadLabel(pm).toString().toLowerCase(Locale.ROOT).replace(" ", "");
            if (label.equals(want)) { found = r.activityInfo.packageName; break; }
            if (!want.isEmpty() && label.contains(want)) found = r.activityInfo.packageName;
        }
        Intent launch = found == null ? null : pm.getLaunchIntentForPackage(found);
        if (launch != null) open(launch);
        else speaker.say("बॉस, " + name + " ऐप नहीं मिली।");
    }

    @Override protected void onDestroy() {
        speaker.close();
        super.onDestroy();
    }
}
