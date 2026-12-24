package com.chintamani.tictactoe;

import android.content.Context;
import android.widget.TextView;

// A board square: always as tall as it is wide
public class SquareCell extends TextView {
    public SquareCell(Context context) { super(context); }

    @Override protected void onMeasure(int width, int height) {
        super.onMeasure(width, width);
    }
}
