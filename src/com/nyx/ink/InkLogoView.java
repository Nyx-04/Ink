package com.nyx.ink;

import android.content.Context;
import android.graphics.*;
import android.view.View;

public class InkLogoView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path pathI = new Path();
    private final Path pathNk = new Path();

    public InkLogoView(Context ctx) {
        super(ctx);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(0xFF2B5B84);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);

        pathI.moveTo(38, 14);
        pathI.cubicTo(24, 14, 18, 22, 30, 22);
        pathI.cubicTo(39, 22, 46, 16, 48, 12);
        pathI.cubicTo(42, 28, 34, 46, 26, 56);
        pathI.cubicTo(21, 62, 13, 60, 17, 53);
        pathI.cubicTo(20, 48, 30, 49, 41, 47);

        pathNk.moveTo(52, 46);
        pathNk.cubicTo(55, 37, 58, 32, 60, 32);
        pathNk.cubicTo(62, 32, 59, 42, 58, 46);
        pathNk.cubicTo(62, 37, 68, 32, 72, 32);
        pathNk.cubicTo(75, 32, 72, 42, 74, 45);
        pathNk.cubicTo(76, 47, 81, 44, 87, 37);
        pathNk.cubicTo(95, 27, 102, 15, 104, 10);
        pathNk.cubicTo(105, 7, 101, 12, 97, 24);
        pathNk.cubicTo(93, 35, 90, 43, 89, 47);
        pathNk.moveTo(92, 40);
        pathNk.cubicTo(98, 35, 105, 30, 109, 31);
        pathNk.cubicTo(112, 32, 106, 38, 97, 40);
        pathNk.cubicTo(102, 41, 107, 47, 113, 47);
        pathNk.cubicTo(118, 47, 123, 43, 127, 40);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float s = Math.min(getWidth() / 150f, getHeight() / 68f);
        canvas.save();
        canvas.scale(s, s);
        paint.setStrokeWidth(3.6f);
        canvas.drawPath(pathI, paint);
        canvas.drawPath(pathNk, paint);
        canvas.restore();
    }
}
