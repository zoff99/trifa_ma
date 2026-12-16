package com.zoffcc.applications.trifa;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.style.ReplacementSpan;

/**
 * A small rounded badge inside a text, used for the group roles in the
 * participants list (Founder, Moderator, Observer): optional icon + text.
 * With a background color of 0 the badge gets a dashed outline instead.
 */
public class ChatRoleBadgeSpan extends ReplacementSpan
{
    private final int bg_color;
    private final int fg_color;
    private final Drawable icon;
    private final float density;

    /** Inner spacing of the badge, in dp. */
    private static final float PAD_START_DP = 5f;
    private static final float PAD_END_DP = 8f;
    private static final float ICON_DP = 13f;
    private static final float GAP_DP = 3f;
    private static final float DASH_DP = 3f;
    private static final float TEXT_SCALE = 0.85f;

    ChatRoleBadgeSpan(int bg_color, int fg_color, Drawable icon, float density)
    {
        this.bg_color = bg_color;
        this.fg_color = fg_color;
        this.icon = icon;
        this.density = density;
    }

    private float icon_width()
    {
        return (icon == null) ? 0f : (ICON_DP + GAP_DP) * density;
    }

    @Override
    public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm)
    {
        final float old_size = paint.getTextSize();
        paint.setTextSize(old_size * TEXT_SCALE);
        final float width = paint.measureText(text, start, end);
        paint.setTextSize(old_size);
        return (int) (PAD_START_DP * density + icon_width() + width + PAD_END_DP * density);
    }

    @Override
    public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom,
                     Paint paint)
    {
        try
        {
            final float old_size = paint.getTextSize();
            final int old_color = paint.getColor();
            final Paint.Style old_style = paint.getStyle();
            final boolean old_fake_bold = paint.isFakeBoldText();

            paint.setTextSize(old_size * TEXT_SCALE);
            final float text_width = paint.measureText(text, start, end);
            final float width = PAD_START_DP * density + icon_width() + text_width + PAD_END_DP * density;
            final Paint.FontMetrics fm = paint.getFontMetrics();
            final float height = (fm.descent - fm.ascent) + 2 * density;
            final float box_top = y + fm.ascent - density;
            final RectF box = new RectF(x, box_top, x + width, box_top + height);
            final float radius = height / 2f;

            if (bg_color != 0)
            {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(bg_color);
                canvas.drawRoundRect(box, radius, radius, paint);
            }
            else
            {
                // dashed outline (observer: can only read)
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(density);
                paint.setColor(fg_color);
                paint.setPathEffect(new DashPathEffect(new float[]{DASH_DP * density, 2 * density}, 0));
                canvas.drawRoundRect(box, radius, radius, paint);
                paint.setPathEffect(null);
            }

            float cursor = x + PAD_START_DP * density;
            if (icon != null)
            {
                final int size = (int) (ICON_DP * density);
                final int icon_top = (int) (box.centerY() - size / 2f);
                icon.setBounds((int) cursor, icon_top, (int) cursor + size, icon_top + size);
                icon.setTint(fg_color);
                icon.draw(canvas);
                cursor += icon_width();
            }

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(fg_color);
            paint.setFakeBoldText(bg_color != 0);
            canvas.drawText(text, start, end, cursor, y, paint);

            paint.setTextSize(old_size);
            paint.setColor(old_color);
            paint.setStyle(old_style);
            paint.setFakeBoldText(old_fake_bold);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
