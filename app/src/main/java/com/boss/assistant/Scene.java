package com.boss.assistant;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

/** Draws one 2D animation frame: background, effects, talking character and caption. */
class Scene {
    static final int W = 480, H = 848;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final LinearGradient[] sky = new LinearGradient[4];
    private final int[] colors = {0xffff5c8a, 0xffffc928, 0xff43c96b, 0xff35a0f0, 0xffb45be0};

    Scene() {
        int[][] c = {{0xff7ec8f5, 0xfffff0c0}, {0xff0d1238, 0xff4b2d6e}, {0xff465272, 0xff9db4c8}, {0xff7a2a8c, 0xffff9a6b}};
        for (int i = 0; i < 4; i++) sky[i] = new LinearGradient(0, 0, 0, H, c[i][0], c[i][1], Shader.TileMode.CLAMP);
        text.setColor(0xffffffff);
        text.setFakeBoldText(true);
    }

    /** theme: 0 day, 1 night, 2 rain, 3 party. t in seconds, mouth 0..1. */
    void draw(Canvas c, int theme, float t, float mouth, String caption) {
        p.setShader(sky[theme]);
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);
        if (theme == 0) {
            p.setColor(0xffffcd28);
            c.drawCircle(390, 110, 48 + 4 * sin(t * 2), p);
            p.setColor(0xddffffff);
            float x = (t * 30) % (W + 200) - 100;
            c.drawCircle(x, 170, 30, p);
            c.drawCircle(x + 35, 155, 40, p);
            c.drawCircle(x + 75, 172, 30, p);
        }
        for (int i = 0; i < 60; i++) {
            float x = (i * 97) % W, y = (i * 193) % H;
            if (theme == 1) {
                p.setColor(0xffffffff);
                p.setAlpha(120 + (int) (110 * sin(t * 3 + i)));
                c.drawCircle(x, y * 0.6f, 1.5f + i % 3, p);
            } else if (theme == 2) {
                p.setColor(0xaadcebff);
                p.setStrokeWidth(2);
                float yy = (y + t * (500 + i % 7 * 40)) % H;
                c.drawLine(x, yy, x - 5, yy + 22, p);
            } else if (theme == 3) {
                p.setColor(colors[i % colors.length]);
                c.drawCircle(x + 14 * sin(t + i), (y - t * (40 + i % 5 * 14) % H + H * 10) % H, 4 + i % 8, p);
            }
        }
        p.setAlpha(255);
        p.setColor(theme == 1 ? 0xff2d2a45 : 0xff5cb558);
        c.drawOval(-200, 700, W + 200, 1100, p);
        character(c, W / 2f, 560 + 5 * sin(t * 2.2f), t, mouth);

        text.setTextSize(caption.length() > 90 ? 24 : 30);
        StaticLayout l = StaticLayout.Builder.obtain(caption, 0, caption.length(), text, W - 80)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).build();
        float rise = Math.max(0, 1 - t * 3) * 30;
        p.setColor(0xd9281646);
        c.drawRoundRect(new RectF(24, 60 + rise, W - 24, 100 + rise + l.getHeight()), 28, 28, p);
        c.save();
        c.translate(40, 80 + rise);
        l.draw(c);
        c.restore();
    }

    private void character(Canvas c, float x, float y, float t, float mouth) {
        p.setColor(0xfff55a46);
        c.drawRoundRect(new RectF(x - 75, y + 65, x + 75, y + 220), 45, 45, p);
        p.setStrokeWidth(26);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(x - 62, y + 105, x - 118, y + 78 + 20 * sin(t * 5), p);
        c.drawLine(x + 62, y + 105, x + 100, y + 172, p);
        p.setColor(0xffe8b287);
        c.drawCircle(x - 120, y + 74 + 20 * sin(t * 5), 17, p);
        c.drawCircle(x + 102, y + 178, 17, p);
        c.drawCircle(x - 88, y, 18, p);
        c.drawCircle(x + 88, y, 18, p);
        c.drawCircle(x, y, 90, p);
        p.setColor(0xff2d1c19);
        c.drawArc(new RectF(x - 94, y - 98, x + 94, y + 40), 180, 180, false, p);
        boolean blink = t % 3.4f < 0.13f;
        for (int side = -1; side <= 1; side += 2) {
            float ex = x + side * 32;
            if (blink) {
                p.setColor(0xff2d1c19);
                p.setStrokeWidth(5);
                c.drawLine(ex - 13, y - 2, ex + 13, y - 2, p);
            } else {
                p.setColor(0xffffffff);
                c.drawCircle(ex, y - 3, 15, p);
                p.setColor(0xff2d1c19);
                c.drawCircle(ex, y, 9, p);
            }
        }
        p.setColor(0xff641a20);
        c.drawOval(x - 22 - 8 * mouth, y + 40 - 18 * mouth, x + 22 + 8 * mouth, y + 48 + 22 * mouth, p);
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }
}
