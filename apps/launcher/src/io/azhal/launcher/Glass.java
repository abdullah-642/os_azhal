package io.azhal.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * The one glass material of OS azhal: dock, folders, widgets and the search pill.
 *
 * Layers, bottom to top: blurred wallpaper (Android 12+), dark translucent fill,
 * a soft inner shadow along the top, a 1dp rim that is bright at the top left and
 * fades towards the bottom right, then the children. The outline is a squircle.
 */
public class Glass extends FrameLayout {
    /** Edge refraction (AGSL, Android 13+). Turn off with: am start ... --ez refraction false */
    static boolean refraction = true;
    /** Blur radius in dp. Lower it if the frame rate drops. */
    static float blurDp = 22f;

    private final float dp;
    private final float corner;
    private final double exponent;
    private final Path path = new Path();
    private final Path rimPath = new Path();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lift = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ImageView backdrop;

    public Glass(Context c, float cornerPx) {
        this(c, cornerPx, Shapes.EXPONENT);
    }

    public Glass(Context c, float cornerPx, double exponent) {
        super(c);
        this.exponent = exponent;
        dp = c.getResources().getDisplayMetrics().density;
        corner = cornerPx;
        fill.setColor(0x66000000);          // black, 40%
        lift.setColor(0x1CFFFFFF);          // keeps the glass readable on a black wallpaper
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(1f, dp));
        addView(new Tint(c), new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                if (Build.VERSION.SDK_INT >= 33 && !path.isEmpty()) o.setPath(path);
                else o.setRoundRect(0, 0, v.getWidth(), v.getHeight(),
                        Math.min(corner, Math.min(v.getWidth(), v.getHeight()) / 2f) * (exponent < 4 ? 0.7f : 0.45f));
            }
        });
        setClipToOutline(true);
    }

    /** Darker or lighter glass: the translucent fill and the faint white lift over it. */
    public void setTone(int fillColor, int liftColor) {
        fill.setColor(fillColor);
        lift.setColor(liftColor);
        invalidate();
    }

    /**
     * Puts the wallpaper behind the glass so it can be blurred.
     *
     * @param left position of this view on screen
     * @param top  position of this view on screen
     */
    public void setBackdrop(Bitmap wallpaper, int screenWidth, int left, int top) {
        if (wallpaper == null) return;
        if (Build.VERSION.SDK_INT < 31) {
            fill.setColor(0xD9121214);      // no blur before Android 12: a fixed, more opaque fill
            return;
        }
        if (backdrop == null) {
            backdrop = new ImageView(getContext());
            backdrop.setScaleType(ImageView.ScaleType.MATRIX);
            addView(backdrop, 0, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
        }
        Matrix m = new Matrix();
        float scale = (float) screenWidth / wallpaper.getWidth();
        m.setScale(scale, scale);
        m.postTranslate(-left, -top);
        backdrop.setImageMatrix(m);
        backdrop.setImageBitmap(wallpaper);
        applyEffect();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        path.set(Shapes.squircle(0, 0, w, h, corner, exponent));
        float s = rim.getStrokeWidth() / 2f;
        rimPath.set(Shapes.squircle(s, s, w - s, h - s, corner - s, exponent));
        rim.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0x59FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x1FFFFFFF},
                new float[]{0f, 0.42f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        shade.setShader(new LinearGradient(0, 0, 0, dp * 14, 0x30000000, 0x00000000, Shader.TileMode.CLAMP));
        invalidateOutline();
        applyEffect();
    }

    private void applyEffect() {
        if (backdrop == null || getWidth() == 0 || Build.VERSION.SDK_INT < 31) return;
        Fx.apply(backdrop, getWidth(), getHeight(), dp);
    }

    private final class Tint extends View {
        Tint(Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas c) {
            if (Build.VERSION.SDK_INT < 33) c.clipPath(path);
            c.drawPath(path, fill);
            c.drawPath(path, lift);
            c.drawRect(0, 0, getWidth(), dp * 14, shade);
            c.drawPath(rimPath, rim);
        }
    }

    /** Kept apart so the classes it needs are only loaded on Android 12 and newer. */
    private static final class Fx {
        private static final String REFRACT =
                "uniform shader content;"
                        + "uniform float2 size;"
                        + "uniform float edge;"
                        + "half4 main(float2 p) {"
                        + "  float2 c = size * 0.5;"
                        + "  float2 q = c - abs(p - c);"
                        + "  float k = clamp(1.0 - min(q.x, q.y) / edge, 0.0, 1.0);"
                        + "  k = k * k;"
                        + "  float2 v = p - c;"
                        + "  return content.eval(p - v / max(length(v), 0.001) * k * edge * 0.6);"
                        + "}";

        static void apply(View target, int w, int h, float dp) {
            RenderEffect effect = RenderEffect.createBlurEffect(blurDp * dp, blurDp * dp, Shader.TileMode.CLAMP);
            if (refraction && Build.VERSION.SDK_INT >= 33) {
                try {
                    RuntimeShader shader = new RuntimeShader(REFRACT);
                    shader.setFloatUniform("size", w, h);
                    shader.setFloatUniform("edge", dp * 18);
                    effect = RenderEffect.createChainEffect(
                            RenderEffect.createRuntimeShaderEffect(shader, "content"), effect);
                } catch (RuntimeException ignored) {
                    // plain blur
                }
            }
            target.setRenderEffect(effect);
        }
    }
}
