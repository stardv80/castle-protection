package com.castleprotection.game.model;

/**
 * Terrain of a single hex.
 *
 * baseMoveCost      movement points needed to ENTER the hex (IMPASSABLE = never)
 * defenseBonus      % added to the defence of a unit standing here
 * rangeBonus        extra max range for ranged units standing here (high ground)
 *
 * Per-unit exceptions (horses and catapults can't climb mountains, etc.) live in moveCostFor().
 */
public enum Terrain {
    //        label         colour       move  def%  range
    GRASS   ("Grassland",  0xFF8BC34A,   1,     0,   0),
    FOREST  ("Forest",     0xFF558B2F,   2,    25,   0),
    HILL    ("Hills",      0xFFBCAAA4,   2,    15,   1),
    MOUNTAIN("Mountains",  0xFF90A4AE,   3,    40,   1),
    RIVER   ("River",      0xFF1E88E5,  -1,     0,   0),
    BRIDGE  ("Bridge",     0xFF1E88E5,   1,   -10,   0);

    public static final int IMPASSABLE = -1;

    public final String label;
    public final int color;
    public final int baseMoveCost;
    public final int defenseBonus;
    public final int rangeBonus;

    Terrain(String label, int color, int baseMoveCost, int defenseBonus, int rangeBonus) {
        this.label = label;
        this.color = color;
        this.baseMoveCost = baseMoveCost;
        this.defenseBonus = defenseBonus;
        this.rangeBonus = rangeBonus;
    }

    public int moveCostFor(UnitType unit) {
        if (baseMoveCost == IMPASSABLE) return IMPASSABLE;
        boolean heavy = unit.trait == UnitType.Trait.MOUNTED || unit.trait == UnitType.Trait.SIEGE;
        if (this == MOUNTAIN && heavy) return IMPASSABLE;
        if (this == FOREST && heavy) return 3;
        return baseMoveCost;
    }

    public boolean canHost(UnitType unit) {
        return moveCostFor(unit) != IMPASSABLE;
    }
}
