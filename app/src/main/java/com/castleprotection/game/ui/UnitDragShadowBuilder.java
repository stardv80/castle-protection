package com.castleprotection.game.ui;

import android.graphics.Canvas;
import android.graphics.Point;
import android.view.View;

import com.castleprotection.game.model.Player;
import com.castleprotection.game.model.UnitType;

/**
 * The image that follows the finger during an Android drag-and-drop operation.
 * By default Android uses a snapshot of the dragged View; we draw a unit token instead.
 *
 * Reference: https://developer.android.com/guide/topics/ui/drag-drop#AboutDragShadowBuilder
 */
public class UnitDragShadowBuilder extends View.DragShadowBuilder {

    private final UnitPainter painter;
    private final UnitType type;
    private final Player owner;
    private final int sizePx;

    public UnitDragShadowBuilder(View view, UnitPainter painter, UnitType type, Player owner, int sizePx) {
        super(view);
        this.painter = painter;
        this.type = type;
        this.owner = owner;
        this.sizePx = Math.max(sizePx, 24);
    }

    @Override
    public void onProvideShadowMetrics(Point outShadowSize, Point outShadowTouchPoint) {
        outShadowSize.set(sizePx, sizePx);
        outShadowTouchPoint.set(sizePx / 2, sizePx / 2);   // finger at the token centre
    }

    @Override
    public void onDrawShadow(Canvas canvas) {
        painter.drawToken(canvas, type, owner, sizePx / 2f, sizePx / 2f, sizePx * 0.42f, 0.85f);
    }
}
