package io.azhal.launcher;

import android.graphics.Path;

/** Squircle outlines. Every corner on screen uses the exponent of the device frame. */
final class Shapes {
    /** Superellipse exponent, the same one tools/gen_assets.py uses for the phone body. */
    static final double EXPONENT = 5.0;
    /** App icons and folders: a full squircle at 4 reads as a 27% corner radius. */
    static final double ICON = 4.0;

    private Shapes() {
    }

    /**
     * A rectangle whose corners are superellipse arcs.
     *
     * @param corner how far the curve runs along each edge; half the short side gives a full squircle
     */
    static Path squircle(float l, float t, float r, float b, float corner) {
        return squircle(l, t, r, b, corner, EXPONENT);
    }

    /** Same, with a softer exponent for long shapes (dock, pills) that should read as rounder. */
    static Path squircle(float l, float t, float r, float b, float corner, double exponent) {
        float a = Math.max(0f, Math.min(corner, Math.min(r - l, b - t) / 2f));
        float e = (float) (2 / exponent);
        int steps = 24;
        Path p = new Path();
        for (int q = 0; q < 4; q++) {
            for (int i = 0; i <= steps; i++) {
                double u = (Math.PI / 2) * i / steps;
                float c = (float) Math.pow(Math.max(0, Math.cos(u)), e) * a;
                float s = (float) Math.pow(Math.max(0, Math.sin(u)), e) * a;
                float x, y;
                switch (q) {
                    case 0: x = r - a + s; y = t + a - c; break;    // top right
                    case 1: x = r - a + c; y = b - a + s; break;    // bottom right
                    case 2: x = l + a - s; y = b - a + c; break;    // bottom left
                    default: x = l + a - c; y = t + a - s;          // top left
                }
                if (q == 0 && i == 0) p.moveTo(x, y); else p.lineTo(x, y);
            }
        }
        p.close();
        return p;
    }

    static Path squircle(float size) {
        return squircle(0, 0, size, size, size / 2f, ICON);
    }
}
