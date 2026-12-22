package com.boss.assistant;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.style.ForegroundColorSpan;

/** Draws one 2D frame. Characters and places are picked from words in the line. Logical size 480 x 854. */
class Scene {
    static final int W = 480, H = 854;
    private static final int NARRATOR = 0, FARMER = 1, RICH = 2, CHILD = 3;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final LinearGradient[] sky = new LinearGradient[5];
    private final int[] colors = {0xffff5c8a, 0xffffc928, 0xff43c96b, 0xff35a0f0, 0xffb45be0};

    Scene() {
        // day, night, rain, evening, party
        int[][] c = {{0xff5bb8f5, 0xfffff0c0}, {0xff0a1030, 0xff4b2d6e}, {0xff39445f, 0xff93a9bd},
                {0xff6a2a8c, 0xffffb066}, {0xffd6337c, 0xffffd36b}};
        for (int i = 0; i < 5; i++) sky[i] = new LinearGradient(0, 0, 0, H, c[i][0], c[i][1], Shader.TileMode.CLAMP);
        text.setFakeBoldText(true);
    }

    private static boolean has(String s, String... words) {
        for (String w : words) if (s.contains(w)) return true;
        return false;
    }

    /** choice: -1 automatic, 0 day, 1 night, 2 rain, 3 party. */
    void draw(Canvas c, int choice, int index, float t, float dur, float mouth, String line) {
        int theme;
        if (choice >= 0) theme = choice == 3 ? 4 : choice;
        else if (has(line, "बारिश", "तूफ़ान", "तूफान")) theme = 2;
        else if (has(line, "रात", "अंधेरा", "सपन")) theme = 1;
        else if (has(line, "खुश", "जश्न", "त्योहार", "सीख", "जीत")) theme = 4;
        else theme = index % 2 == 0 ? 0 : 3;

        c.save();
        float zoom = 1f + 0.09f * Math.min(1, t / Math.max(dur, 0.1f));
        if (index % 2 == 1) zoom = 1.09f - (zoom - 1f);
        c.scale(zoom, zoom, W / 2f, 600);
        background(c, theme, t);
        props(c, line, t);
        cast(c, line, t, mouth);
        weather(c, theme, t);
        c.restore();

        caption(c, line, index, t, dur);
        float flash = 1 - t / 0.18f;
        if (flash > 0 && index > 0) {
            p.setColor(0xffffffff);
            p.setAlpha((int) (flash * 200));
            c.drawRect(0, 0, W, H, p);
            p.setAlpha(255);
        }
    }

    private void background(Canvas c, int theme, float t) {
        p.setShader(sky[theme]);
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);
        if (theme == 0 || theme == 3) {
            p.setColor(0x44fff3a0);
            c.drawCircle(390, 280, 70 + 6 * sin(t * 2), p);
            p.setColor(0xffffcd28);
            c.drawCircle(390, 280, 46, p);
            cloud(c, (t * 25) % (W + 220) - 110, 310);
            cloud(c, (t * 14 + 300) % (W + 220) - 110, 250);
        }
        if (theme == 1) {
            p.setColor(0xfffaf5d7);
            c.drawCircle(390, 280, 40, p);
            for (int i = 0; i < 50; i++) {
                p.setColor(0xffffffff);
                p.setAlpha(120 + (int) (110 * sin(t * 3 + i)));
                c.drawCircle((i * 97) % W, (i * 193) % 450, 1.5f + i % 3, p);
            }
            p.setAlpha(255);
        }
        boolean dark = theme == 1 || theme == 2;
        hill(c, 560, dark ? 0xff26314a : 0xff8fbf7a, 0);
        hill(c, 620, dark ? 0xff1f3b35 : 0xff6fb35a, 2);
        p.setColor(dark ? 0xff2d2a45 : 0xff55a84a);
        c.drawRect(-60, 690, W + 60, H + 60, p);
        p.setColor(dark ? 0xff4a4258 : 0xffc99a62);
        c.drawOval(-80, 730, W + 80, 840, p);
    }

    private void hill(Canvas c, float y, int color, float phase) {
        path.reset();
        path.moveTo(-60, H);
        for (int x = -60; x <= W + 60; x += 20) path.lineTo(x, y + 40 * sin(x / 90f + phase));
        path.lineTo(W + 60, H);
        path.close();
        p.setColor(color);
        c.drawPath(path, p);
    }

    private void cloud(Canvas c, float x, float y) {
        p.setColor(0xddffffff);
        c.drawCircle(x, y, 28, p);
        c.drawCircle(x + 34, y - 14, 36, p);
        c.drawCircle(x + 72, y + 2, 27, p);
    }

    private void props(Canvas c, String s, float t) {
        if (has(s, "स्कूल", "पढ़")) {
            house(c, 90, 480, 300, 200, 0xfff3d27a, 0xffb5452f);
            p.setColor(0xff4a2c20);
            p.setTextSize(34);
            p.setFakeBoldText(true);
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText("स्कूल", 240, 530, p);
            p.setTextAlign(Paint.Align.LEFT);
        } else if (has(s, "गाँव", "गांव", "घर", "झोपड़")) {
            house(c, 15, 560, 130, 100, 0xffd9a066, 0xff8a5a2b);
            house(c, 330, 545, 135, 115, 0xffeac7a0, 0xffa8432f);
        } else {
            tree(c, 55, 620, t);
            tree(c, 430, 590, t + 1);
        }
    }

    private void house(Canvas c, float x, float y, float w, float h, int wall, int roof) {
        p.setColor(wall);
        c.drawRect(x, y, x + w, y + h, p);
        path.reset();
        path.moveTo(x - 18, y);
        path.lineTo(x + w / 2, y - h * 0.55f);
        path.lineTo(x + w + 18, y);
        path.close();
        p.setColor(roof);
        c.drawPath(path, p);
        p.setColor(0xff5a3825);
        c.drawRect(x + w * 0.4f, y + h * 0.45f, x + w * 0.6f, y + h, p);
        p.setColor(0xff9fd8ff);
        c.drawRect(x + w * 0.12f, y + h * 0.4f, x + w * 0.3f, y + h * 0.65f, p);
        c.drawRect(x + w * 0.7f, y + h * 0.4f, x + w * 0.88f, y + h * 0.65f, p);
    }

    private void tree(Canvas c, float x, float y, float t) {
        p.setColor(0xff76492b);
        c.drawRect(x - 12, y - 40, x + 12, y + 90, p);
        float sway = 5 * sin(t * 2);
        p.setColor(0xff3f9b4a);
        c.drawCircle(x + sway, y - 100, 55, p);
        c.drawCircle(x - 38 + sway, y - 58, 40, p);
        c.drawCircle(x + 38 + sway, y - 58, 40, p);
    }

    private void cast(Canvas c, String s, float t, float mouth) {
        boolean farmer = has(s, "रामू", "किसान", "गरीब", "मज़दूर", "मजदूर");
        boolean rich = has(s, "सेठ", "अमीर", "धनीराम", "मालिक", "राजा");
        boolean child = has(s, "बेटा", "बेटी", "बच्च");
        if (has(s, "गाड़ी", "कार ")) car(c, 345, 700, t);
        if (has(s, "थैला", "पैस", "खज़ाना", "सोना")) bag(c, 240, 730, t);
        int[] who = new int[3];
        int n = 0;
        if (farmer) who[n++] = FARMER;
        if (rich) who[n++] = RICH;
        if (child) who[n++] = CHILD;
        if (n == 0) who[n++] = NARRATOR;
        float slide = Math.max(0, 1 - t * 3);
        slide *= slide * 300;
        for (int i = 0; i < n; i++) {
            float x = W * (i + 1f) / (n + 1) + (i == 0 ? -slide : slide);
            float size = (n == 1 ? 1.15f : n == 2 ? 0.92f : 0.75f) * (who[i] == CHILD ? 0.75f : 1);
            person(c, who[i], x, 790, size, t + i, i == 0 ? mouth : 0);
        }
    }

    /** x, feet: where the character stands. */
    private void person(Canvas c, int who, float x, float feet, float size, float t, float mouth) {
        c.save();
        c.translate(x, feet);
        p.setColor(0x44000000);
        c.drawOval(-70 * size, -12 * size, 70 * size, 14 * size, p);
        c.scale(size, size);
        c.translate(0, -300 + 4 * sin(t * 2.4f));
        int shirt = who == FARMER ? 0xffe8e2cf : who == RICH ? 0xff27356e : who == CHILD ? 0xff2fa8e0 : 0xfff55a46;
        int pants = who == FARMER ? 0xffcbb894 : who == RICH ? 0xff1b2040 : 0xff3b4a6b;
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(34);
        p.setColor(pants);
        c.drawLine(-28, 200, -32, 290, p);
        c.drawLine(28, 200, 32, 290, p);
        p.setColor(shirt);
        c.drawRoundRect(new RectF(-70, 65, 70, 225), 42, 42, p);
        float wave = 24 * sin(t * 4);
        p.setStrokeWidth(26);
        c.drawLine(-60, 105, -112, 90 + wave, p);
        c.drawLine(60, 105, 100, 170 - wave / 3, p);
        p.setColor(0xffe2a97c);
        c.drawCircle(-115, 87 + wave, 17, p);
        c.drawCircle(102, 176 - wave / 3, 17, p);
        c.drawCircle(-86, 0, 18, p);
        c.drawCircle(86, 0, 18, p);
        c.drawCircle(0, 0, 88, p);
        p.setColor(0xff2d1c19);
        c.drawArc(new RectF(-92, -96, 92, 40), 180, 180, false, p);
        if (who == FARMER) {
            p.setColor(0xfff08a24);
            c.drawRoundRect(new RectF(-98, -108, 98, -46), 32, 32, p);
            c.drawCircle(52, -108, 24, p);
        } else if (who == RICH) {
            p.setColor(0xff111111);
            c.drawRect(-58, -160, 58, -72, p);
            c.drawRect(-102, -84, 102, -66, p);
            p.setColor(0xffffc928);
            c.drawRect(-58, -100, 58, -86, p);
            c.drawCircle(0, 130, 13, p);
        }
        boolean blink = t % 3.4f < 0.13f;
        for (int side = -1; side <= 1; side += 2) {
            float ex = side * 32;
            if (blink) {
                p.setColor(0xff2d1c19);
                p.setStrokeWidth(5);
                c.drawLine(ex - 13, -2, ex + 13, -2, p);
            } else {
                p.setColor(0xffffffff);
                c.drawCircle(ex, -3, 15, p);
                p.setColor(0xff2d1c19);
                c.drawCircle(ex + 3 * sin(t), 0, 9, p);
            }
        }
        p.setColor(0xff641a20);
        c.drawOval(-22 - 8 * mouth, 40 - 18 * mouth, 22 + 8 * mouth, 48 + 24 * mouth, p);
        if (who == RICH || who == FARMER) {
            p.setColor(0xff2d1c19);
            p.setStrokeWidth(9);
            c.drawLine(0, 28, -32, 36, p);
            c.drawLine(0, 28, 32, 36, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        c.restore();
    }

    private void car(Canvas c, float x, float y, float t) {
        float dx = x + 3 * sin(t * 20);
        p.setColor(0xffd93636);
        c.drawRoundRect(new RectF(dx - 115, y - 60, dx + 115, y), 24, 24, p);
        c.drawRoundRect(new RectF(dx - 65, y - 110, dx + 60, y - 40), 30, 30, p);
        p.setColor(0xffbfe8ff);
        c.drawRect(dx - 48, y - 96, dx - 5, y - 62, p);
        c.drawRect(dx + 5, y - 96, dx + 45, y - 62, p);
        for (int side = -1; side <= 1; side += 2) {
            p.setColor(0xff1c1c1c);
            c.drawCircle(dx + side * 68, y, 30, p);
            p.setColor(0xffcccccc);
            c.drawCircle(dx + side * 68, y, 12, p);
        }
    }

    private void bag(Canvas c, float x, float y, float t) {
        p.setColor(0xffb0803f);
        c.drawOval(x - 45, y - 45, x + 45, y + 45, p);
        c.drawRect(x - 16, y - 66, x + 16, y - 35, p);
        p.setColor(0xffffd83d);
        for (int i = 0; i < 6; i++) c.drawCircle(x - 60 + i * 24, y - 80 - 24 * Math.abs(sin(t * 4 + i)), 11, p);
    }

    private void weather(Canvas c, int theme, float t) {
        if (theme == 2) {
            p.setColor(0xaadcebff);
            p.setStrokeWidth(2.5f);
            for (int i = 0; i < 90; i++) {
                float x = (i * 97) % (W + 60), y = ((i * 193) + t * (600 + i % 7 * 40)) % H;
                c.drawLine(x, y, x - 6, y + 24, p);
            }
        } else if (theme == 4) {
            for (int i = 0; i < 45; i++) {
                p.setColor(colors[i % colors.length]);
                float y = ((i * 193) + t * (60 + i % 5 * 25)) % H;
                c.drawCircle((i * 97) % W + 14 * sin(t * 2 + i), y, 4 + i % 6, p);
            }
        }
    }

    /** Big caption; the word being spoken is highlighted. Style changes per scene. */
    private void caption(Canvas c, String line, int index, float t, float dur) {
        int[] box = {0xe6281646, 0xf2ffffff, 0xe6c2185b, 0xe60b6b50};
        int[] ink = {0xffffffff, 0xff241447, 0xffffffff, 0xffffffff};
        int[] mark = {0xffffd21f, 0xffe0245e, 0xffffe14d, 0xffffe14d};
        int style = index % 4;
        text.setColor(ink[style]);
        text.setTextSize(line.length() > 90 ? 27 : 36);

        SpannableString s = new SpannableString(line);
        int at = (int) (line.length() * Math.min(0.999f, t / Math.max(0.1f, dur - 0.1f)));
        int from = line.lastIndexOf(' ', at) + 1, to = line.indexOf(' ', at);
        if (to < 0) to = line.length();
        if (from < to) s.setSpan(new ForegroundColorSpan(mark[style]), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

        StaticLayout l = StaticLayout.Builder.obtain(s, 0, s.length(), text, W - 80)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).build();
        float pop = Math.min(1, 0.85f + t * 1.2f);
        c.save();
        c.scale(pop, pop, W / 2f, 100);
        p.setColor(box[style]);
        c.drawRoundRect(new RectF(22, 50, W - 22, 96 + l.getHeight()), 30, 30, p);
        c.translate(40, 73);
        l.draw(c);
        c.restore();
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }
}
