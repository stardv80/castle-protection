package com.castleprotection.game.model;

import com.castleprotection.game.hex.Hex;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * The whole game, independent of Android UI. Views READ from it and call its methods to act;
 * it validates every action and notifies the Listener when something changes.
 *
 * Flow:  DEPLOY (Blue, then Red, spend gold by dragging units into your zone)
 *     -> BATTLE (alternate turns; each unit may move then attack)
 *     -> GAME_OVER (a castle was destroyed)
 */
public class GameState {

    public enum Phase { DEPLOY, BATTLE, GAME_OVER }

    public interface Listener {
        void onStateChanged();

        void onMessage(String message);
    }

    public static final int COLS = 13;
    public static final int ROWS = 9;
    public static final int DEPLOY_DEPTH = 3;   // columns from each edge where a side may deploy
    public static final int STARTING_GOLD = 20;

    private final Random rnd = new Random();
    private final List<Unit> units = new ArrayList<>();
    private final EnumMap<Player, Integer> gold = new EnumMap<>(Player.class);

    private HexMap map;
    private Phase phase;
    private Player current;
    private int turn;
    private Player winner;
    private Listener listener;

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void newGame() {
        units.clear();
        Hex blueCastle = new Hex(1, ROWS / 2);
        Hex redCastle = new Hex(COLS - 2, ROWS / 2);
        map = MapGenerator.generate(COLS, ROWS, rnd, blueCastle, redCastle);
        units.add(new Unit(UnitType.CASTLE, Player.BLUE, blueCastle));
        units.add(new Unit(UnitType.CASTLE, Player.RED, redCastle));

        for (Player p : Player.values()) gold.put(p, STARTING_GOLD);
        phase = Phase.DEPLOY;
        current = Player.BLUE;
        turn = 0;
        winner = null;
        info("New game. Blue: drag units from the panel into the shaded zone.");
        changed();
    }

    // ---- queries ------------------------------------------------------------------------------

    public HexMap getMap() { return map; }
    public Phase getPhase() { return phase; }
    public Player getCurrentPlayer() { return current; }
    public int getTurn() { return turn; }
    public Player getWinner() { return winner; }

    public int getGold(Player p) {
        Integer g = gold.get(p);
        return g == null ? 0 : g;
    }

    public List<Unit> getUnits() {
        return Collections.unmodifiableList(units);
    }

    public Unit unitAt(Hex h) {
        for (Unit u : units) {
            if (u.getPosition().equals(h)) return u;
        }
        return null;
    }

    public Unit castleOf(Player p) {
        for (Unit u : units) {
            if (u.owner == p && u.type == UnitType.CASTLE) return u;
        }
        return null;
    }

    public boolean isInDeployZone(Player p, Hex h) {
        if (!map.contains(h)) return false;
        return p == Player.BLUE ? h.col < DEPLOY_DEPTH : h.col >= COLS - DEPLOY_DEPTH;
    }

    // ---- deployment ---------------------------------------------------------------------------

    /** @return null if the deployment is legal, otherwise a human readable reason. */
    public String checkDeploy(UnitType type, Hex h) {
        if (phase != Phase.DEPLOY) return "Deployment is over.";
        if (!type.isDeployable()) return "Castles are placed automatically.";
        if (!map.contains(h)) return "Drop the unit on the board.";
        if (!isInDeployZone(current, h)) return "Deploy inside your shaded zone.";
        if (unitAt(h) != null) return "That hex is occupied.";
        if (!map.get(h).canHost(type)) return type.label + " cannot stand on " + map.get(h).label + ".";
        if (getGold(current) < type.cost) return "Not enough gold for a " + type.label + ".";
        return null;
    }

    public boolean deploy(UnitType type, Hex h) {
        String error = checkDeploy(type, h);
        if (error != null) {
            info(error);
            return false;
        }
        units.add(new Unit(type, current, h));
        gold.put(current, getGold(current) - type.cost);
        changed();
        return true;
    }

    public String checkRelocate(Unit u, Hex h) {
        if (phase != Phase.DEPLOY) return "Deployment is over.";
        if (u.owner != current || !u.type.isDeployable()) return "You can't move that.";
        if (!isInDeployZone(current, h)) return "Keep units inside your zone.";
        Unit other = unitAt(h);
        if (other != null && other != u) return "That hex is occupied.";
        if (!map.get(h).canHost(u.type)) return u.type.label + " cannot stand on " + map.get(h).label + ".";
        return null;
    }

    public boolean relocate(Unit u, Hex h) {
        String error = checkRelocate(u, h);
        if (error != null) {
            info(error);
            return false;
        }
        u.placeAt(h);
        changed();
        return true;
    }

    /** Take a deployed unit back off the board and refund its cost. */
    public boolean undeploy(Unit u) {
        if (phase != Phase.DEPLOY || u.owner != current || !u.type.isDeployable()) return false;
        units.remove(u);
        gold.put(current, getGold(current) + u.type.cost);
        info(u.type.label + " refunded.");
        changed();
        return true;
    }

    public void finishDeployment() {
        if (phase != Phase.DEPLOY) return;
        if (current == Player.BLUE) {
            current = Player.RED;
            info("Red: deploy your army.");
        } else {
            phase = Phase.BATTLE;
            current = Player.BLUE;
            turn = 1;
            startTurnFor(current);
            info("Battle! Blue moves first.");
        }
        changed();
    }

    // ---- battle -------------------------------------------------------------------------------

    /** Movement options for a unit of the current player, or null if it can't move now. */
    public Pathfinder.Reachability reachableFor(Unit u) {
        if (phase != Phase.BATTLE || u.owner != current || !u.canMove()) return null;
        return Pathfinder.compute(this, u);
    }

    public List<Unit> attackTargets(Unit u) {
        List<Unit> targets = new ArrayList<>();
        if (phase != Phase.BATTLE || u.owner != current || !u.canAttack()) return targets;
        for (Unit other : units) {
            if (other.owner != u.owner && Combat.inRange(map, u, other.getPosition())) targets.add(other);
        }
        return targets;
    }

    public boolean move(Unit u, Hex destination, Pathfinder.Reachability reach) {
        if (phase != Phase.BATTLE || u.owner != current || reach == null
                || !reach.isDestination(destination)) {
            return false;
        }
        u.moveTo(destination, reach.costTo(destination));
        changed();
        return true;
    }

    /** @return the combat result, or null if the attack was illegal. */
    public Combat.Result attack(Unit attacker, Unit defender) {
        if (phase != Phase.BATTLE || attacker.owner != current || defender.owner == current
                || !attacker.canAttack() || !Combat.inRange(map, attacker, defender.getPosition())) {
            return null;
        }
        Combat.Result r = Combat.resolve(map, attacker, defender, rnd);

        StringBuilder msg = new StringBuilder()
                .append(attacker.owner.label).append(' ').append(attacker.type.label)
                .append(" hits ").append(defender.type.label).append(" for ").append(r.damage);
        if (!defender.isAlive()) msg.append(" - destroyed!");
        if (r.counterDamage > 0) {
            msg.append(" Counter: ").append(r.counterDamage);
            if (!attacker.isAlive()) msg.append(" - attacker destroyed!");
        }
        info(msg.toString());

        removeDeadUnits();
        checkVictory();
        changed();
        return r;
    }

    public void endTurn() {
        if (phase != Phase.BATTLE) return;
        current = current.opponent();
        if (current == Player.BLUE) turn++;
        startTurnFor(current);
        info(current.label + "'s turn.");
        changed();
    }

    // ---- internals ----------------------------------------------------------------------------

    private void startTurnFor(Player p) {
        for (Unit u : units) {
            if (u.owner == p) u.startTurn();
        }
    }

    private void removeDeadUnits() {
        // Iterator.remove() rather than removeIf(), which needs API 24
        Iterator<Unit> it = units.iterator();
        while (it.hasNext()) {
            if (!it.next().isAlive()) it.remove();
        }
    }

    private void checkVictory() {
        for (Player p : Player.values()) {
            if (castleOf(p) == null) {
                winner = p.opponent();
                phase = Phase.GAME_OVER;
                info(p.label + "'s castle has fallen. " + winner.label + " wins!");
                return;
            }
        }
    }

    public void info(String message) {
        if (listener != null) listener.onMessage(message);
    }

    private void changed() {
        if (listener != null) listener.onStateChanged();
    }
}
