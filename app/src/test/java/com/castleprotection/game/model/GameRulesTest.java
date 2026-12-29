package com.castleprotection.game.model;

import com.castleprotection.game.hex.Hex;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Plain JVM tests of the game rules (no device needed): ./gradlew test */
public class GameRulesTest {

    private GameState game;

    @Before
    public void setUp() {
        game = new GameState();
        game.newGame();
    }

    @Test
    public void hexDistanceAndNeighbours() {
        Hex a = new Hex(2, 2);
        for (Hex n : a.neighbors()) assertEquals(1, a.distanceTo(n));
        assertEquals(3, new Hex(0, 0).distanceTo(new Hex(3, 0)));
        assertEquals(2, new Hex(0, 0).distanceTo(new Hex(1, 2)));
    }

    @Test
    public void riverSplitsMapAndOnlyBridgesCross() {
        for (int i = 0; i < 50; i++) {
            game.newGame();
            HexMap map = game.getMap();
            // flood fill from the left edge without stepping on bridges: must never reach the right edge
            Set<Hex> seen = new HashSet<>();
            Deque<Hex> todo = new ArrayDeque<>();
            for (int r = 0; r < map.rows(); r++) todo.add(new Hex(0, r));
            while (!todo.isEmpty()) {
                Hex h = todo.poll();
                if (!map.contains(h) || !seen.add(h)) continue;
                Terrain t = map.get(h);
                if (t == Terrain.RIVER || t == Terrain.BRIDGE) continue;
                assertTrue("land path around the river at " + h, h.col < map.cols() - 1);
                todo.addAll(h.neighbors());
            }
        }
    }

    @Test
    public void deploymentRules() {
        Hex inZone = freeDeployHex(Player.BLUE, UnitType.FOOTMAN);
        assertNull(game.checkDeploy(UnitType.FOOTMAN, inZone));
        assertNotNull(game.checkDeploy(UnitType.FOOTMAN, new Hex(GameState.COLS / 2, 0)));
        assertNotNull(game.checkDeploy(UnitType.CASTLE, inZone));

        assertTrue(game.deploy(UnitType.FOOTMAN, inZone));
        assertEquals(GameState.STARTING_GOLD - UnitType.FOOTMAN.cost, game.getGold(Player.BLUE));
        assertNotNull(game.checkDeploy(UnitType.ARCHER, inZone)); // occupied

        Unit footman = game.unitAt(inZone);
        assertTrue(game.undeploy(footman));
        assertEquals(GameState.STARTING_GOLD, game.getGold(Player.BLUE));
    }

    @Test
    public void movementRespectsBudgetAndEnergy() {
        Hex start = freeDeployHex(Player.BLUE, UnitType.CAVALRY);
        game.deploy(UnitType.CAVALRY, start);
        game.finishDeployment();
        game.finishDeployment();
        assertEquals(GameState.Phase.BATTLE, game.getPhase());

        Unit cav = game.unitAt(start);
        Pathfinder.Reachability reach = game.reachableFor(cav);
        assertNotNull(reach);
        assertFalse(reach.destinations().isEmpty());
        for (Hex h : reach.destinations()) {
            assertTrue(reach.costTo(h) <= UnitType.CAVALRY.movement);
            assertTrue(game.getMap().get(h).canHost(UnitType.CAVALRY));
            assertEquals(h, reach.pathTo(h).get(reach.pathTo(h).size() - 1));
        }

        Hex dest = reach.destinations().iterator().next();
        int cost = reach.costTo(dest);
        assertTrue(game.move(cav, dest, reach));
        assertEquals(dest, cav.getPosition());
        assertEquals(UnitType.CAVALRY.maxEnergy - cost, cav.getEnergy());
        assertFalse(cav.canMove());
        assertNull(game.reachableFor(cav));
    }

    @Test
    public void destroyingCastleEndsGame() {
        game.finishDeployment();
        game.finishDeployment();
        Unit blueCastle = game.castleOf(Player.BLUE);
        Unit redCastle = game.castleOf(Player.RED);
        // put the red castle next to the blue one (test-only shortcut)
        redCastle.placeAt(blueCastle.getPosition().neighbors().get(0));

        int safety = 200;
        while (game.getPhase() == GameState.Phase.BATTLE && safety-- > 0) {
            Unit attacker = game.castleOf(game.getCurrentPlayer());
            Unit target = game.castleOf(game.getCurrentPlayer().opponent());
            assertNotNull(game.attack(attacker, target));
            if (game.getPhase() == GameState.Phase.BATTLE) game.endTurn();
        }
        assertEquals(GameState.Phase.GAME_OVER, game.getPhase());
        assertNotNull(game.getWinner());
    }

    private Hex freeDeployHex(Player p, UnitType type) {
        HexMap map = game.getMap();
        for (int r = 0; r < map.rows(); r++) {
            for (int c = 0; c < map.cols(); c++) {
                Hex h = new Hex(c, r);
                if (game.isInDeployZone(p, h) && game.unitAt(h) == null && map.get(h).canHost(type)) return h;
            }
        }
        throw new AssertionError("no free deploy hex");
    }
}
