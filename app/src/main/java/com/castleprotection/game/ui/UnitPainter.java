package com.castleprotection.game.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;

import com.castleprotection.game.model.Player;
import com.castleprotection.game.model.Unit;
import com.castleprotection.game.model.UnitType;

import java.util.EnumMap;

/**
 * Draws a unit "token": team-coloured disc + white vector icon + HP / energy bars.
 * Shared by the board and by the drag shadow so both look identical.
 */
public final class UnitPainter {

    private static final int HP_HIGH = 0xFF66BB6A;
    private static final int HP_MID = 0xFFFFCA28;
    private static final int HP_LOW = 0xFFEF5350;
    private static final int ENERGY = 0xFF4FC3F7;

    private final Context context;
    private final EnumMap<UnitType, Drawable> icons = new EnumMap<>(UnitType.class);
    private final Paint discPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint();

    public UnitPainter(Context context) {
        this.context = context;
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setColor(0xFFFFFFFF);
    }

    private Drawable icon(UnitType type) {
        Drawable d = icons.get(type);
        if (d == null) {
            // mutate() so changing alpha/bounds here doesn't affect the same drawable elsewhere (palette)
            d = context.getDrawable(type.iconRes).mutate();
            icons.put(type, d);
        }
        return d;
    }

    /** Disc + icon only. alpha is 0..1. */
    public void drawToken(Canvas canvas, UnitType type, Player owner, float cx, float cy,
                          float radius, float alpha) {
        int a = Math.round(alpha * 255);
        boolean castle = type == UnitType.CASTLE;
        float r = castle ? radius * 1.1f : radius;

        discPaint.setColor(owner.color);
        discPaint.setAlpha(a);
        rimPaint.setStrokeWidth(r * 0.12f);
        rimPaint.setAlpha(a);
        if (castle) {
            canvas.drawRoundRect(cx - r, cy - r, cx + r, cy + r, r * 0.3f, r * 0.3f, discPaint);
            canvas.drawRoundRect(cx - r, cy - r, cx + r, cy + r, r * 0.3f, r * 0.3f, rimPaint);
        } else {
            canvas.drawCircle(cx, cy, r, discPaint);
            canvas.drawCircle(cx, cy, r, rimPaint);
        }

        Drawable d = icon(type);
        int half = Math.round(r * 0.65f);
        d.setBounds(Math.round(cx) - half, Math.round(cy) - half, Math.round(cx) + half, Math.round(cy) + half);
        d.setAlpha(a);
        d.draw(canvas);
    }

    /** Full board representation of a live unit. */
    public void drawUnit(Canvas canvas, Unit unit, float cx, float cy, float radius, float alpha) {
        drawToken(canvas, unit.type, unit.owner, cx, cy, radius, alpha);

        float w = radius * 1.8f;
        float h = Math.max(3f, radius * 0.16f);
        float left = cx - w / 2f;
        float top = cy + radius * (unit.type == UnitType.CASTLE ? 1.15f : 1.0f) - h * 0.5f;

        float hp = unit.hpFraction();
        drawBar(canvas, left, top, w, h, hp, hp > 0.6f ? HP_HIGH : hp > 0.3f ? HP_MID : HP_LOW, alpha);
        drawBar(canvas, left, top + h + 1f, w, h, unit.energyFraction(), ENERGY, alpha);
    }

    private void drawBar(Canvas canvas, float left, float top, float w, float h, float fraction,
                         int color, float alpha) {
        int a = Math.round(alpha * 255);
        barPaint.setColor(0xCC000000);
        barPaint.setAlpha(Math.round(alpha * 0xCC));
        canvas.drawRect(left, top, left + w, top + h, barPaint);
        barPaint.setColor(color);
        barPaint.setAlpha(a);
        canvas.drawRect(left, top, left + w * Math.max(0f, Math.min(1f, fraction)), top + h, barPaint);
    }
}
