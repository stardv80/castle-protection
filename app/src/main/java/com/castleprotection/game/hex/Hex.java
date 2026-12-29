package com.castleprotection.game.hex;

import java.util.ArrayList;
import java.util.List;

/**
 * Immutable address of one hexagonal cell.
 *
 * Stored as "odd-r" OFFSET coordinates (pointy-top hexes, every odd row shoved right by half a
 * hex) because that maps 1:1 onto a rectangular 2D array: {@code cells[row][col]}.
 *
 * Math such as distance is far simpler in AXIAL/CUBE coordinates, so we convert on the fly.
 *
 * Reference (the best hex-grid article there is, everything here comes from it):
 *   https://www.redblobgames.com/grids/hexagons/
 *   - "Offset coordinates"   -> odd-r layout
 *   - "Coordinate conversion" -> offset <-> axial
 *   - "Neighbors"            -> the DIRECTIONS table below
 *   - "Distances"            -> distanceTo()
 */
public final class Hex {

    public final int col;
    public final int row;

    public Hex(int col, int row) {
        this.col = col;
        this.row = row;
    }

    /** Neighbour deltas {dCol, dRow} for odd-r layout, indexed by row parity (0 = even, 1 = odd). */
    private static final int[][][] DIRECTIONS = {
            {{+1, 0}, {0, -1}, {-1, -1}, {-1, 0}, {-1, +1}, {0, +1}},   // even rows
            {{+1, 0}, {+1, -1}, {0, -1}, {-1, 0}, {0, +1}, {+1, +1}}    // odd rows
    };

    /** The 6 surrounding cells. Some may lie outside the map, check with HexMap.contains(). */
    public List<Hex> neighbors() {
        List<Hex> result = new ArrayList<>(6);
        for (int[] d : DIRECTIONS[row & 1]) {
            result.add(new Hex(col + d[0], row + d[1]));
        }
        return result;
    }

    // ---- axial conversion --------------------------------------------------------------------

    public int axialQ() {
        return col - (row - (row & 1)) / 2;
    }

    public int axialR() {
        return row;
    }

    public static Hex fromAxial(int q, int r) {
        return new Hex(q + (r - (r & 1)) / 2, r);
    }

    /** Number of steps between two hexes (cube distance). */
    public int distanceTo(Hex other) {
        int dq = axialQ() - other.axialQ();
        int dr = axialR() - other.axialR();
        return (Math.abs(dq) + Math.abs(dr) + Math.abs(dq + dr)) / 2;
    }

    // ---- value semantics so Hex works as a HashMap / HashSet key -----------------------------

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Hex)) return false;
        Hex h = (Hex) o;
        return col == h.col && row == h.row;
    }

    @Override
    public int hashCode() {
        return 31 * col + row;
    }

    @Override
    public String toString() {
        return "(" + col + "," + row + ")";
    }
}
