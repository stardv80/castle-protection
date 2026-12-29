package com.castleprotection.game.hex;

import android.graphics.Path;

/**
 * Converts between hex coordinates and screen pixels for POINTY-TOP hexagons.
 *
 * Geometry of a pointy-top hex with "size" s (centre -> corner distance):
 *   width  = sqrt(3) * s      (horizontal distance between neighbours)
 *   height = 2 * s            (vertical spacing between rows is 1.5 * s)
 *
 * Reference: https://www.redblobgames.com/grids/hexagons/#hex-to-pixel
 *            https://www.redblobgames.com/grids/hexagons/#pixel-to-hex
 *            https://www.redblobgames.com/grids/hexagons/#rounding
 */
public final class HexLayout {

    private static final float SQRT3 = (float) Math.sqrt(3);

    private float size = 1f;
    private float originX;  // pixel centre of Hex(0,0)
    private float originY;

    /** Choose the biggest hex size so a cols x rows board fits inside the view, centred. */
    public void fit(int viewWidth, int viewHeight, int cols, int rows, float padding) {
        float byWidth = (viewWidth - 2 * padding) / (SQRT3 * (cols + 0.5f));
        float byHeight = (viewHeight - 2 * padding) / (1.5f * rows + 0.5f);
        size = Math.max(1f, Math.min(byWidth, byHeight));

        float boardWidth = SQRT3 * size * (cols + 0.5f);
        float boardHeight = size * (1.5f * rows + 0.5f);
        originX = (viewWidth - boardWidth) / 2f + SQRT3 * size / 2f;
        originY = (viewHeight - boardHeight) / 2f + size;
    }

    public float getSize() {
        return size;
    }

    public float centerX(Hex h) {
        // odd rows are shifted right by half a hex
        return originX + SQRT3 * size * (h.col + 0.5f * (h.row & 1));
    }

    public float centerY(Hex h) {
        return originY + 1.5f * size * h.row;
    }

    /** Hexagon outline. inset shrinks it a little so neighbouring outlines don't overlap. */
    public Path hexPath(Hex h, float inset) {
        float cx = centerX(h);
        float cy = centerY(h);
        float r = size - inset;
        Path path = new Path();
        for (int i = 0; i < 6; i++) {
            // pointy-top: first corner at -30 degrees
            double angle = Math.toRadians(60 * i - 30);
            float x = cx + r * (float) Math.cos(angle);
            float y = cy + r * (float) Math.sin(angle);
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        path.close();
        return path;
    }

    /** Which hex is under a pixel (may be outside the map - check with HexMap.contains()). */
    public Hex pixelToHex(float px, float py) {
        float x = (px - originX) / size;
        float y = (py - originY) / size;
        // inverse of the hex->pixel matrix, gives FRACTIONAL axial coordinates
        float q = SQRT3 / 3f * x - 1f / 3f * y;
        float r = 2f / 3f * y;
        return axialRound(q, r);
    }

    /** Round fractional axial coords to the nearest real hex (cube rounding). */
    private static Hex axialRound(float q, float r) {
        float s = -q - r;
        int rq = Math.round(q);
        int rr = Math.round(r);
        int rs = Math.round(s);
        float dq = Math.abs(rq - q);
        float dr = Math.abs(rr - r);
        float ds = Math.abs(rs - s);
        // the component with the largest rounding error is recomputed from the other two (q+r+s=0)
        if (dq > dr && dq > ds) {
            rq = -rr - rs;
        } else if (dr > ds) {
            rr = -rq - rs;
        }
        return Hex.fromAxial(rq, rr);
    }
}
