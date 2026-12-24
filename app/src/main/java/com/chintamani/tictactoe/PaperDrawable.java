package com.chintamani.tictactoe;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

// The squared-paper background
public class PaperDrawable extends Drawable {
    private final Paint paint = new Paint();
    private final float density;

    PaperDrawable(float density) { this.density = density; }

    @Override public void draw(Canvas canvas) {
        Rect b = getBounds();
        canvas.drawColor(0xFFFBFDFF);
        paint.setColor(0xFFD6E4F3);
        float step = 24 * density;
        for (float y = 0; y < b.height(); y += step) canvas.drawRect(0, y, b.width(), y + density, paint);
        for (float x = 0; x < b.width(); x += step) canvas.drawRect(x, 0, x + density, b.height(), paint);
    }

    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(ColorFilter filter) { }
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}
