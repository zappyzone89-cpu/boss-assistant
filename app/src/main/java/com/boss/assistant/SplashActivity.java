package com.boss.assistant;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;

/** Shows the banner for two seconds, then opens the assistant. */
public class SplashActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable next = () -> {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ImageView banner = new ImageView(this);
        banner.setImageResource(R.drawable.banner);
        banner.setScaleType(ImageView.ScaleType.FIT_CENTER);
        banner.setBackgroundColor(0xff4d1a68);
        setContentView(banner);
    }

    @Override protected void onStart() {
        super.onStart();
        handler.postDelayed(next, 2000);
    }

    @Override protected void onStop() {
        handler.removeCallbacks(next);
        super.onStop();
    }
}
