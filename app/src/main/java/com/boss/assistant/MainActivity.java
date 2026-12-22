package com.boss.assistant;

import android.Manifest;
import android.app.Activity;
import android.app.TimePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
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

        button("🎤 बोलकर बताइए", this::listen);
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
        button("नोटिफिकेशन की अनुमति दें", () -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));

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

    /** Understands "सुबह 5 बजे उठाना", "शाम 6:30 बजे ..." and "टाइम बताओ". */
    private void command(String said) {
        Matcher m = Pattern.compile("(\\d{1,2})(?::(\\d{2}))?\\s*बजे").matcher(said);
        if (m.find()) {
            int h = Integer.parseInt(m.group(1));
            int min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            if (h < 24 && min < 60) {
                boolean pm = said.contains("शाम") || said.contains("दोपहर") || said.contains("रात") || said.contains("p.m");
                if (pm && h < 12 && !(said.contains("रात") && h < 4)) h += 12;
                if (h == 12 && said.contains("रात")) h = 0;
                setAlarm(h, min, said);
                return;
            }
        }
        if (said.contains("टाइम") || said.contains("समय") || said.contains("कितने बजे")) tellTime();
        else speaker.say("बॉस, यह काम अभी मुझे नहीं आता।");
    }

    @Override protected void onDestroy() {
        speaker.close();
        super.onDestroy();
    }
}
