package com.castleprotection.game.model;

import com.castleprotection.game.hex.Hex;

/** Rectangular board of hex terrain, stored as cells[row][col] (odd-r offset layout). */
public class HexMap {

    private final int cols;
    private final int rows;
    private final Terrain[][] cells;

    public HexMap(int cols, int rows) {
        this.cols = cols;
        this.rows = rows;
        this.cells = new Terrain[rows][cols];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                cells[r][c] = Terrain.GRASS;
            }
        }
    }

    public int cols() { return cols; }
    public int rows() { return rows; }

    public boolean contains(Hex h) {
        return h != null && h.col >= 0 && h.col < cols && h.row >= 0 && h.row < rows;
    }

    public Terrain get(Hex h) {
        return cells[h.row][h.col];
    }

    void set(Hex h, Terrain terrain) {
        if (contains(h)) cells[h.row][h.col] = terrain;
    }
}
