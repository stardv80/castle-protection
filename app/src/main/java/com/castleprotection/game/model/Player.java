package com.castleprotection.game.model;

/** The two sides of a 1:1 (hot-seat) match. */
public enum Player {
    BLUE("Blue", 0xFF1565C0, 0xFF90CAF9),
    RED("Red", 0xFFC62828, 0xFFEF9A9A);

    public final String label;
    public final int color;       // token fill colour
    public final int lightColor;  // text / highlight colour

    Player(String label, int color, int lightColor) {
        this.label = label;
        this.color = color;
        this.lightColor = lightColor;
    }

    public Player opponent() {
        return this == BLUE ? RED : BLUE;
    }
}
