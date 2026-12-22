package app.nexiquar.quar.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Vero Liquid Glass per le Mini: sfondo aurora colorato, e ogni pannello/bottone/campo
 * campiona lo sfondo dietro di sé, lo sfoca (backdrop blur), lo rifrange leggermente
 * (scala 1.05 dal centro), aggiunge tinta, riflesso speculare in alto, bordo luminoso
 * con frangia cromatica e ombra morbida. Niente tinte piatte finte.
 */
final class Glass {
    static int color = Color.rgb(18, 92, 210);
    private static Bitmap backdrop;      // aurora sfocata, alla dimensione della root
    private static int backdropX, backdropY;
    private static final Paint P = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint P2 = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    private Glass() {}

    static int darken(int c, float f) {
        return Color.rgb((int) (Color.red(c) * f), (int) (Color.green(c) * f),
                (int) (Color.blue(c) * Math.min(1f, f + 0.2f)));
    }
    static int withAlpha(int c, int a) { return Color.argb(a, Color.red(c), Color.green(c), Color.blue(c)); }
    static int mix(int a, int b, float t) {
        return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    /** Disegna l'aurora (gradiente + macchie di colore) su un canvas w×h. */
    static void drawAurora(Canvas c, int w, int h) {
        P.setShader(new LinearGradient(0, 0, w, h,
                new int[]{color, darken(color, 0.45f), Color.rgb(16, 14, 40)},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, P);
        P.setShader(null);
        blob(c, w * 0.85f, h * 0.10f, w * 0.75f, mix(color, Color.WHITE, 0.35f), 170);
        blob(c, w * 0.08f, h * 0.42f, w * 0.65f, Color.rgb(0, 200, 255), 110);
        blob(c, w * 0.92f, h * 0.78f, w * 0.70f, Color.rgb(255, 80, 200), 90);
        blob(c, w * 0.25f, h * 0.95f, w * 0.60f, mix(color, Color.YELLOW, 0.25f), 80);
    }
    private static void blob(Canvas c, float x, float y, float r, int col, int alpha) {
        P.setShader(new RadialGradient(x, y, r,
                new int[]{withAlpha(col, alpha), withAlpha(col, 0)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, P);
        P.setShader(null);
    }

    /** Vista di sfondo a tutto schermo. */
    static final class AuroraView extends View {
        AuroraView(Context ctx) { super(ctx); }
        protected void onDraw(Canvas c) { drawAurora(c, getWidth(), getHeight()); }
    }

    /** Cattura l'aurora alla dimensione della root e la sfoca (downscale+upscale filtrato). */
    static void captureBackdrop(View root) {
        int w = root.getWidth(), h = root.getHeight();
        if (w <= 0 || h <= 0) return;
        int[] loc = new int[2]; root.getLocationOnScreen(loc);
        backdropX = loc[0]; backdropY = loc[1];
        int sw = Math.max(8, w / 14), sh = Math.max(8, h / 14);
        Bitmap small = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
        Canvas sc = new Canvas(small);
        sc.scale((float) sw / w, (float) sh / h);
        drawAurora(sc, w, h);
        // secondo passaggio più piccolo = blur più morbido
        Bitmap tiny = Bitmap.createScaledBitmap(small, Math.max(4, sw / 2), Math.max(4, sh / 2), true);
        backdrop = Bitmap.createScaledBitmap(tiny, w, h, true);
        small.recycle(); tiny.recycle();
        root.invalidate();
    }

    /**
     * Disegna il vetro dentro bounds (coordinate locali della view):
     * backdrop sfocato campionato + rifrazione + tinta + speculare + bordo.
     * tint: colore della tinta; tintAlpha 0-255; primary: tinta colore app.
     */
    static void paint(Canvas c, View v, RectF b, float radius, int tint, int tintAlpha) {
        float d = v.getResources().getDisplayMetrics().density;
        // ombra morbida sotto il vetro
        P.setShader(null); P.setStyle(Paint.Style.FILL);
        P.setColor(Color.argb(70, 0, 0, 20));
        c.drawRoundRect(new RectF(b.left, b.top + 3 * d, b.right, b.bottom + 3 * d), radius, radius, P);

        Path clip = new Path();
        clip.addRoundRect(b, radius, radius, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        if (backdrop != null) {
            int[] loc = new int[2]; v.getLocationOnScreen(loc);
            int x = loc[0] - backdropX, y = loc[1] - backdropY;
            int bw = Math.max(1, (int) b.width()), bh = Math.max(1, (int) b.height());
            // rifrazione: campiona un'area leggermente più piccola e la allarga (lente)
            int insetX = Math.max(1, bw / 18), insetY = Math.max(1, bh / 18);
            Rect src = new Rect(x + insetX, y + insetY, x + bw - insetX, y + bh - insetY);
            RectF dst = new RectF(b.left - 2 * d, b.top - 2 * d, b.right + 2 * d, b.bottom + 2 * d);
            P2.setAlpha(255);
            c.drawBitmap(backdrop, src, dst, P2);
        } else {
            P.setColor(darken(color, 0.6f));
            c.drawRect(b, P);
        }
        // tinta vetro
        P.setColor(withAlpha(tint, tintAlpha));
        c.drawRect(b, P);
        // riflesso speculare diagonale in alto
        P.setShader(new LinearGradient(b.left, b.top, b.left, b.top + b.height() * 0.55f,
                new int[]{Color.argb(120, 255, 255, 255), Color.argb(0, 255, 255, 255)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(b, P);
        P.setShader(null);
        // luce interna in basso (rimbalzo)
        P.setShader(new LinearGradient(b.left, b.bottom - b.height() * 0.35f, b.left, b.bottom,
                new int[]{Color.argb(0, 255, 255, 255), Color.argb(45, 255, 255, 255)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(b, P);
        P.setShader(null);
        c.restore();

        // bordo luminoso: bianco in alto, colore in basso + frangia cromatica
        P.setStyle(Paint.Style.STROKE);
        P.setStrokeWidth(Math.max(1f, 1.2f * d));
        P.setShader(new LinearGradient(b.left, b.top, b.left, b.bottom,
                new int[]{Color.argb(230, 255, 255, 255), Color.argb(90, 255, 255, 255),
                        withAlpha(mix(color, Color.WHITE, 0.4f), 160)},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        RectF rim = new RectF(b.left + P.getStrokeWidth() / 2, b.top + P.getStrokeWidth() / 2,
                b.right - P.getStrokeWidth() / 2, b.bottom - P.getStrokeWidth() / 2);
        c.drawRoundRect(rim, radius, radius, P);
        P.setShader(null);
        P.setStrokeWidth(Math.max(1f, 0.8f * d));
        P.setColor(Color.argb(70, 0, 220, 255));
        c.drawRoundRect(new RectF(rim.left + 1.5f * d, rim.top, rim.right, rim.bottom), radius, radius, P);
        P.setColor(Color.argb(55, 255, 80, 200));
        c.drawRoundRect(new RectF(rim.left, rim.top, rim.right - 1.5f * d, rim.bottom), radius, radius, P);
        P.setStyle(Paint.Style.FILL);
    }

    private static RectF bounds(View v, float insetDp) {
        float d = v.getResources().getDisplayMetrics().density;
        float i = insetDp * d;
        return new RectF(i, i, v.getWidth() - i, v.getHeight() - i);
    }
    private static float rad(View v, float dp) { return dp * v.getResources().getDisplayMetrics().density; }

    static class Layout extends LinearLayout {
        int tint = Color.WHITE, alpha = 70; float radiusDp = 28;
        Layout(Context ctx) { super(ctx); setBackgroundColor(Color.TRANSPARENT); setClipToPadding(false); }
        protected void onDraw(Canvas c) {
            paint(c, this, bounds(this, 1), rad(this, radiusDp), tint, alpha);
            super.onDraw(c);
        }
    }

    static class Btn extends Button {
        boolean primary;
        Btn(Context ctx) {
            super(ctx);
            setBackgroundColor(Color.TRANSPARENT);
            setStateListAnimator(null);
            setElevation(0);
        }
        protected void onDraw(Canvas c) {
            paint(c, this, bounds(this, 2), rad(this, 22),
                    primary ? color : Color.WHITE, primary ? 205 : 175);
            super.onDraw(c);
        }
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                animate().scaleX(0.94f).scaleY(0.94f).setDuration(90).start();
            } else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                animate().scaleX(1f).scaleY(1f).setDuration(320)
                        .setInterpolator(new OvershootInterpolator(2.2f)).start();
            }
            return super.onTouchEvent(e);
        }
    }

    static class Field extends EditText {
        int alpha = 215;
        Field(Context ctx) { super(ctx); setBackgroundColor(Color.TRANSPARENT); setElevation(0); }
        protected void onDraw(Canvas c) {
            paint(c, this, bounds(this, 1), rad(this, 18), Color.WHITE, alpha);
            super.onDraw(c);
        }
    }

    static class Pill extends TextView {
        Pill(Context ctx) { super(ctx); setBackgroundColor(Color.TRANSPARENT); }
        protected void onDraw(Canvas c) {
            paint(c, this, bounds(this, 1), rad(this, 18), Color.WHITE, 80);
            super.onDraw(c);
        }
    }
}
