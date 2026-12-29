package com.castleprotection.game.model;

import com.castleprotection.game.R;

/**
 * Static stats of every kind of piece. Tweak the table to rebalance the game; add a row
 * (plus an icon and a palette entry in activity_main.xml) to add a new unit.
 *
 * cost      gold spent during deployment
 * maxHp     health
 * attack    base damage factor
 * defense   reduces incoming damage
 * movement  movement points per turn (terrain costs are subtracted)
 * min/max   attack range in hexes (1 = melee / adjacent only)
 * maxEnergy stamina: moving costs 1 per movement point, attacking costs Unit.ATTACK_ENERGY_COST
 */
public enum UnitType {
    //                                                   cost  hp  atk def mov min max nrg
    CASTLE  ("Castle",   R.drawable.ic_unit_castle,   Trait.STRUCTURE, 0, 60,  6,  8,  0,  1,  2, 10,
            "Your stronghold. Cannot move. If it falls, you lose."),
    FOOTMAN ("Footman",  R.drawable.ic_unit_footman,  Trait.FOOT,      2, 20,  6,  4,  3,  1,  1, 10,
            "Cheap sword infantry. Strong vs Spearmen."),
    SPEARMAN("Spearman", R.drawable.ic_unit_spearman, Trait.FOOT,      3, 22,  5,  5,  3,  1,  1, 10,
            "Shield wall. Deals double damage to Cavalry."),
    ARCHER  ("Archer",   R.drawable.ic_unit_archer,   Trait.FOOT,      3, 14,  5,  2,  3,  2,  3, 10,
            "Shoots 2-3 hexes (+1 on hills/mountains). Can't fight adjacent enemies."),
    CAVALRY ("Cavalry",  R.drawable.ic_unit_cavalry,  Trait.MOUNTED,   4, 24,  8,  3,  5,  1,  1, 12,
            "Fast horsemen. Strong vs Archers and Catapults. Can't enter mountains."),
    CATAPULT("Catapult", R.drawable.ic_unit_catapult, Trait.SIEGE,     5, 16, 10,  1,  2,  2,  4,  8,
            "Slow siege engine, range 2-4. Double damage to Castles.");

    public enum Trait { FOOT, MOUNTED, SIEGE, STRUCTURE }

    public final String label;
    public final int iconRes;
    public final Trait trait;
    public final int cost;
    public final int maxHp;
    public final int attack;
    public final int defense;
    public final int movement;
    public final int minRange;
    public final int maxRange;
    public final int maxEnergy;
    public final String description;

    UnitType(String label, int iconRes, Trait trait, int cost, int maxHp, int attack, int defense,
             int movement, int minRange, int maxRange, int maxEnergy, String description) {
        this.label = label;
        this.iconRes = iconRes;
        this.trait = trait;
        this.cost = cost;
        this.maxHp = maxHp;
        this.attack = attack;
        this.defense = defense;
        this.movement = movement;
        this.minRange = minRange;
        this.maxRange = maxRange;
        this.maxEnergy = maxEnergy;
        this.description = description;
    }

    public boolean isRanged() {
        return maxRange > 1;
    }

    public boolean isDeployable() {
        return this != CASTLE;
    }

    /**
     * Rock-paper-scissors damage multipliers:
     * Footman > Spearman > Cavalry > Archer > Footman, Catapult > Castle.
     */
    public float bonusAgainst(UnitType target) {
        switch (this) {
            case FOOTMAN:
                return target == SPEARMAN ? 1.5f : 1f;
            case SPEARMAN:
                return target == CAVALRY ? 2f : 1f;
            case CAVALRY:
                return (target == ARCHER || target == CATAPULT) ? 1.5f : 1f;
            case ARCHER:
                return target == FOOTMAN ? 1.25f : 1f;
            case CATAPULT:
                return target == CASTLE ? 2f : 1f;
            default:
                return 1f;
        }
    }
}
