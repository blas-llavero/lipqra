package com.blasllavero.lipqra;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.widget.ImageButton;

/** Draw two curved arrows at device density. The button is outside the camera buffer. */
final class SwitchCameraButton extends ImageButton {
  private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final RectF orbit = new RectF(-12, -12, 12, 12);

  SwitchCameraButton(Context context) {
    super(context);
    GradientDrawable circle = new GradientDrawable();
    circle.setShape(GradientDrawable.OVAL);
    circle.setColor(0xDB0A182A);
    circle.setStroke(
        Math.max(1, Math.round(getResources().getDisplayMetrics().density)), 0x70FFFFFF);
    setBackground(new RippleDrawable(ColorStateList.valueOf(0x6060EBC3), circle, null));
    setFocusable(true);
    setElevation(4 * getResources().getDisplayMetrics().density);
    ink.setStrokeCap(Paint.Cap.ROUND);
    ink.setStrokeJoin(Paint.Join.ROUND);
    ink.setStrokeWidth(2.7f);
  }

  void update(String label, boolean front) {
    setContentDescription(label);
    setTooltipText(label);
    setSelected(front);
    invalidate();
  }

  @Override
  protected void onDraw(Canvas c) {
    super.onDraw(c);
    c.save();
    c.translate(getWidth() / 2f, getHeight() / 2f);
    float unit = Math.min(getWidth(), getHeight()) / 48f;
    c.scale(unit, unit);
    ink.setStyle(Paint.Style.FILL);
    ink.setColor(isSelected() ? 0xff60ebc3 : Color.WHITE);
    c.drawCircle(0, 0, 3.8f, ink);
    ink.setStyle(Paint.Style.STROKE);
    ink.setColor(Color.WHITE);
    c.rotate(-14);
    for (int i = 0; i < 2; i++) {
      c.drawArc(orbit, 212, 148, false, ink);
      c.drawLine(12, 0, 6, -3.6f, ink);
      c.drawLine(12, 0, 16.3f, -5.1f, ink);
      c.rotate(180);
    }
    c.restore();
  }
}
