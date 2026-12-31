package com.github.biphqq3j.gara_sms;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/** Motif of perforated telegraph tape. */
public final class Tape extends View {
    private final Paint holes = new Paint(Paint.ANTI_ALIAS_FLAG);
    public Tape(Context c, AttributeSet attrs) {
        super(c, attrs);
        holes.setColor(0xff94ada0);
    }
    @Override protected void onDraw(Canvas canvas) {
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; (i+1)*8*d < getWidth(); i++) {
            float x = (i*8+4)*d;
            canvas.drawCircle(x, getHeight()/2f, d, holes);
            if (i%3 != 0) canvas.drawCircle(x, 2*d, 1.5f*d, holes);
            if (i%4 < 2) canvas.drawCircle(x, getHeight()-2*d, 1.5f*d, holes);
        }
    }
}
