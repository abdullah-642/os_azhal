package io.azhal.launcher;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.util.Calendar;
import java.util.Locale;

/**
 * Azhal's own icons for the basic system apps: a filled gradient plate and a
 * simple white symbol, drawn in code so they stay sharp at any size.
 * Colours come from the Azhal palette (teal, orange, sadu red, sand, ink).
 */
final class IconPack {
    static final int NONE = 0, PHONE = 1, MESSAGES = 2, CAMERA = 3, SETTINGS = 4, CLOCK = 5,
            CALENDAR = 6, FILES = 7, CONTACTS = 8, PHOTOS = 9;

    private static final int WHITE = 0xFFFFFFFF;

    private IconPack() {
    }

    static int kind(String pkg) {
        switch (pkg) {
            case "com.google.android.dialer":
            case "com.android.dialer":
                return PHONE;
            case "com.google.android.apps.messaging":
            case "com.android.messaging":
                return MESSAGES;
            case "com.android.camera2":
            case "com.google.android.GoogleCamera":
            case "com.android.camera":
                return CAMERA;
            case "com.android.settings":
                return SETTINGS;
            case "com.google.android.deskclock":
            case "com.android.deskclock":
                return CLOCK;
            case "com.google.android.calendar":
            case "com.android.calendar":
                return CALENDAR;
            case "com.google.android.documentsui":
            case "com.android.documentsui":
            case "com.google.android.apps.nbu.files":
                return FILES;
            case "com.google.android.contacts":
            case "com.android.contacts":
                return CONTACTS;
            case "com.google.android.apps.photos":
            case "com.android.gallery3d":
                return PHOTOS;
            default:
                return NONE;
        }
    }

    /** Fills a size x size square; the caller cuts it to the icon shape. */
    static void draw(Canvas c, int kind, float s) {
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setColor(WHITE);
        fill.setColor(WHITE);
        Path p = new Path();

        switch (kind) {
            case PHONE: {
                plate(c, s, 0xFF2FD9B8, 0xFF0F9A80);
                line.setStrokeWidth(s * 0.105f);
                p.moveTo(s * 0.35f, s * 0.31f);
                p.cubicTo(s * 0.33f, s * 0.54f, s * 0.47f, s * 0.67f, s * 0.69f, s * 0.65f);
                c.drawPath(p, line);
                c.drawCircle(s * 0.35f, s * 0.31f, s * 0.082f, fill);
                c.drawCircle(s * 0.69f, s * 0.65f, s * 0.082f, fill);
                break;
            }
            case MESSAGES: {
                plate(c, s, 0xFF3ADB86, 0xFF179A55);
                c.drawRoundRect(s * 0.22f, s * 0.26f, s * 0.78f, s * 0.65f, s * 0.17f, s * 0.17f, fill);
                p.moveTo(s * 0.57f, s * 0.60f);
                p.lineTo(s * 0.73f, s * 0.78f);
                p.lineTo(s * 0.72f, s * 0.56f);
                p.close();
                c.drawPath(p, fill);
                break;
            }
            case CAMERA: {
                plate(c, s, 0xFFD2D5DA, 0xFF8B8E95);
                fill.setColor(0xFF2A2B30);
                c.drawCircle(s * 0.5f, s * 0.5f, s * 0.30f, fill);
                fill.setColor(0xFF0C0C0F);
                c.drawCircle(s * 0.5f, s * 0.5f, s * 0.215f, fill);
                line.setColor(0xFFFF7A1A);
                line.setStrokeWidth(s * 0.022f);
                c.drawCircle(s * 0.5f, s * 0.5f, s * 0.215f, line);
                fill.setColor(0x59FFFFFF);
                c.drawCircle(s * 0.43f, s * 0.43f, s * 0.05f, fill);
                fill.setColor(0xFF2A2B30);
                c.drawCircle(s * 0.81f, s * 0.20f, s * 0.035f, fill);
                break;
            }
            case SETTINGS: {
                plate(c, s, 0xFF55555C, 0xFF26262A);
                fill.setColor(0xFFECECEF);
                for (int i = 0; i < 8; i++) {
                    c.save();
                    c.rotate(i * 45f, s * 0.5f, s * 0.5f);
                    c.drawRoundRect(s * 0.445f, s * 0.19f, s * 0.555f, s * 0.36f, s * 0.025f, s * 0.025f, fill);
                    c.restore();
                }
                c.drawCircle(s * 0.5f, s * 0.5f, s * 0.235f, fill);
                fill.setColor(0xFF3A3A40);
                c.drawCircle(s * 0.5f, s * 0.5f, s * 0.105f, fill);
                break;
            }
            case CLOCK: {
                plate(c, s, 0xFF2A2A31, 0xFF0B0B0D);
                line.setStrokeWidth(s * 0.05f);
                c.drawCircle(s * 0.5f, s * 0.5f, s * 0.30f, line);
                c.drawLine(s * 0.5f, s * 0.5f, s * 0.5f, s * 0.32f, line);
                c.drawLine(s * 0.5f, s * 0.5f, s * 0.63f, s * 0.57f, line);
                line.setColor(0xFFFF7A1A);
                line.setStrokeWidth(s * 0.026f);
                c.drawLine(s * 0.5f, s * 0.5f, s * 0.38f, s * 0.65f, line);
                fill.setColor(0xFFFF7A1A);
                c.drawCircle(s * 0.5f, s * 0.5f, s * 0.04f, fill);
                break;
            }
            case CALENDAR: {
                plate(c, s, 0xFFD4483F, 0xFF96241F);
                c.drawRoundRect(s * 0.21f, s * 0.25f, s * 0.79f, s * 0.80f, s * 0.10f, s * 0.10f, fill);
                c.drawRoundRect(s * 0.335f, s * 0.17f, s * 0.395f, s * 0.32f, s * 0.03f, s * 0.03f, fill);
                c.drawRoundRect(s * 0.605f, s * 0.17f, s * 0.665f, s * 0.32f, s * 0.03f, s * 0.03f, fill);
                Paint day = new Paint(Paint.ANTI_ALIAS_FLAG);
                day.setColor(0xFFB5322E);
                day.setTypeface(Typeface.DEFAULT_BOLD);
                day.setTextAlign(Paint.Align.CENTER);
                day.setTextSize(s * 0.34f);
                String text = String.format(Locale.forLanguageTag("ar-SA-u-nu-arab"), "%d",
                        Calendar.getInstance().get(Calendar.DAY_OF_MONTH));
                c.drawText(text, s * 0.5f, s * 0.575f - (day.ascent() + day.descent()) / 2f, day);
                break;
            }
            case FILES: {
                plate(c, s, 0xFFFFA05C, 0xFFEC660A);
                c.drawRoundRect(s * 0.21f, s * 0.29f, s * 0.53f, s * 0.50f, s * 0.06f, s * 0.06f, fill);
                c.drawRoundRect(s * 0.21f, s * 0.38f, s * 0.79f, s * 0.73f, s * 0.075f, s * 0.075f, fill);
                break;
            }
            case CONTACTS: {
                plate(c, s, 0xFFC2B291, 0xFF87765A);
                c.drawCircle(s * 0.5f, s * 0.39f, s * 0.125f, fill);
                c.drawArc(new RectF(s * 0.25f, s * 0.58f, s * 0.75f, s * 0.98f), 180, 180, true, fill);
                break;
            }
            case PHOTOS: {
                Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                bg.setShader(new LinearGradient(0, 0, s, s, 0xFF23CFB0, 0xFFFF8A33, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, s, s, bg);
                c.drawCircle(s * 0.66f, s * 0.35f, s * 0.08f, fill);
                p.moveTo(s * 0.20f, s * 0.72f);
                p.lineTo(s * 0.40f, s * 0.43f);
                p.lineTo(s * 0.54f, s * 0.62f);
                p.lineTo(s * 0.63f, s * 0.52f);
                p.lineTo(s * 0.80f, s * 0.72f);
                p.close();
                line.setStrokeWidth(s * 0.05f);
                c.drawPath(p, fill);
                c.drawPath(p, line);
                break;
            }
            default:
                break;
        }
    }

    /** Vertical gradient plate. */
    static void plate(Canvas c, float s, int top, int bottom) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, s, top, bottom, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, s, s, p);
    }
}
