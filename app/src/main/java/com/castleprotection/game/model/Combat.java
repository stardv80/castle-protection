package com.castleprotection.game.model;

import com.castleprotection.game.hex.Hex;

import java.util.Random;

/**
 * Damage formula and counter-attacks.
 *
 *   attackPower  = attack * typeBonus * woundFactor * fatigueFactor
 *   defensePower = defense * (1 + terrainDefenseBonus%)
 *   damage       = attackPower * 1.5 * luck(0.85..1.15) * 10 / (10 + defensePower)
 *
 * The 10 / (10 + defense) shape means defence always helps but never makes a unit immune.
 * If the defender survives and the attacker is inside the defender's own range, the defender
 * strikes back at COUNTER_STRENGTH.
 */
public final class Combat {

    public static final float COUNTER_STRENGTH = 0.5f;

    private Combat() {}

    public static final class Result {
        public final Unit attacker;
        public final Unit defender;
        public final int damage;
        public final int counterDamage;   // 0 = no counter-attack

        Result(Unit attacker, Unit defender, int damage, int counterDamage) {
            this.attacker = attacker;
            this.defender = defender;
            this.damage = damage;
            this.counterDamage = counterDamage;
        }
    }

    /** Max range including high-ground bonus for ranged units. */
    public static int maxRange(HexMap map, Unit unit) {
        int range = unit.type.maxRange;
        if (unit.type.isRanged()) range += map.get(unit.getPosition()).rangeBonus;
        return range;
    }

    public static boolean inRange(HexMap map, Unit attacker, Hex target) {
        int d = attacker.getPosition().distanceTo(target);
        return d >= attacker.type.minRange && d <= maxRange(map, attacker);
    }

    static Result resolve(HexMap map, Unit attacker, Unit defender, Random rnd) {
        int damage = defender.applyDamage(rollDamage(map, attacker, defender, 1f, rnd));
        attacker.markAttacked();

        int counter = 0;
        if (defender.isAlive() && inRange(map, defender, attacker.getPosition())) {
            counter = attacker.applyDamage(rollDamage(map, defender, attacker, COUNTER_STRENGTH, rnd));
        }
        return new Result(attacker, defender, damage, counter);
    }

    private static int rollDamage(HexMap map, Unit attacker, Unit defender, float strength, Random rnd) {
        float power = attacker.type.attack * attacker.type.bonusAgainst(defender.type) * strength;
        power *= 0.5f + 0.5f * attacker.hpFraction();                         // wounded hit softer
        if (attacker.getEnergy() < attacker.type.maxEnergy / 3) power *= 0.75f; // tired hit softer

        float defense = defender.type.defense
                * (1f + map.get(defender.getPosition()).defenseBonus / 100f);
        float luck = 0.85f + rnd.nextFloat() * 0.3f;

        int damage = Math.round(power * 1.5f * luck * 10f / (10f + defense));
        return Math.max(1, damage);
    }
}
