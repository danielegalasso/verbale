package it.verbale;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Cerchio rosso per registrare, quadrato per fermare. */
final class RecordButton extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean recording;

    RecordButton(Context c) {
        super(c);
        setClickable(true);
        setFocusable(true);
        setContentDescription("Registra");
    }

    void setRecording(boolean value) {
        if (value == recording) return;
        recording = value;
        setContentDescription(value ? "Ferma la registrazione" : "Registra");
        invalidate();
    }

    @Override protected void drawableStateChanged() {
        super.drawableStateChanged();
        setAlpha(isPressed() ? 0.7f : 1f);
    }

    @Override protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(cx, cy);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(r * 0.07f);
        paint.setColor(getContext().getColor(isFocused() ? R.color.ink : R.color.muted));
        c.drawCircle(cx, cy, r * 0.94f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(getContext().getColor(R.color.signal));
        if (recording) {
            float h = r * 0.34f;
            c.drawRoundRect(cx - h, cy - h, cx + h, cy + h, r * 0.1f, r * 0.1f, paint);
        } else {
            c.drawCircle(cx, cy, r * 0.74f, paint);
        }
    }
}
