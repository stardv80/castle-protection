package com.castleprotection.game.model;

import com.castleprotection.game.hex.Hex;

/**
 * One piece on the board: its type (static stats) plus mutable per-game state.
 *
 * Turn rules per unit:
 *  - it may MOVE once, then ATTACK once (attacking first ends its movement)
 *  - moving spends 1 energy per movement point, attacking spends ATTACK_ENERGY_COST
 *  - at the start of its owner's turn it regains ENERGY_REGEN energy,
 *    plus REST_BONUS if it neither moved nor attacked during the previous turn
 *
 * Mutators are package-private: only GameState changes units, so the rules live in one place.
 */
public class Unit {

    public static final int ATTACK_ENERGY_COST = 3;
    public static final int ENERGY_REGEN = 3;
    public static final int REST_BONUS = 3;

    private static int nextId = 1;

    public final int id;
    public final UnitType type;
    public final Player owner;

    private Hex position;
    private int hp;
    private int energy;
    private boolean hasMoved;
    private boolean hasAttacked;

    Unit(UnitType type, Player owner, Hex position) {
        this.id = nextId++;
        this.type = type;
        this.owner = owner;
        this.position = position;
        this.hp = type.maxHp;
        this.energy = type.maxEnergy;
    }

    public Hex getPosition() { return position; }
    public int getHp() { return hp; }
    public int getEnergy() { return energy; }
    public boolean hasMoved() { return hasMoved; }
    public boolean hasAttacked() { return hasAttacked; }

    public boolean isAlive() {
        return hp > 0;
    }

    public float hpFraction() {
        return hp / (float) type.maxHp;
    }

    public float energyFraction() {
        return energy / (float) type.maxEnergy;
    }

    /** Movement points available right now (limited by both the unit's speed and its energy). */
    public int movementPoints() {
        if (hasMoved || hasAttacked) return 0;
        return Math.min(type.movement, energy);
    }

    public boolean canMove() {
        return movementPoints() > 0;
    }

    public boolean canAttack() {
        return !hasAttacked && energy >= ATTACK_ENERGY_COST;
    }

    public boolean isExhausted() {
        return !canMove() && !canAttack();
    }

    // ---- mutators used by GameState / Combat ---------------------------------------------------

    void placeAt(Hex hex) {
        position = hex;
    }

    void moveTo(Hex destination, int energyCost) {
        position = destination;
        energy = Math.max(0, energy - energyCost);
        hasMoved = true;
    }

    void markAttacked() {
        energy = Math.max(0, energy - ATTACK_ENERGY_COST);
        hasAttacked = true;
    }

    /** @return damage actually taken (never more than remaining hp) */
    int applyDamage(int damage) {
        int taken = Math.min(damage, hp);
        hp -= taken;
        return taken;
    }

    void startTurn() {
        int regen = ENERGY_REGEN + (hasMoved || hasAttacked ? 0 : REST_BONUS);
        energy = Math.min(type.maxEnergy, energy + regen);
        hasMoved = false;
        hasAttacked = false;
    }
}
