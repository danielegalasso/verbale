package it.verbale;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Il tracciato del microfono: serve a vedere a colpo d'occhio che sta davvero sentendo. */
final class Trace extends View {
    private final float[] levels = new float[64];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    Trace(Context c) {
        super(c);
        paint.setColor(c.getColor(R.color.ink));
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    void push(int amplitude) {
        System.arraycopy(levels, 1, levels, 0, levels.length - 1);
        levels[levels.length - 1] = (float) Math.sqrt(amplitude / 32767f);
        invalidate();
    }

    void clear() {
        java.util.Arrays.fill(levels, 0);
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float step = getWidth() / (float) levels.length;
        float mid = getHeight() / 2f;
        paint.setStrokeWidth(step * 0.45f);
        for (int i = 0; i < levels.length; i++) {
            float half = Math.max(1, levels[i] * (mid - step));
            float x = step * (i + 0.5f);
            c.drawLine(x, mid - half, x, mid + half, paint);
        }
    }
}
