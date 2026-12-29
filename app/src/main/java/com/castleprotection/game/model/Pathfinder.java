package com.castleprotection.game.model;

import com.castleprotection.game.hex.Hex;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * "Where can this unit go this turn?" using Dijkstra's algorithm with terrain move costs.
 *
 * Rules: rivers / per-unit impassable terrain block, enemy units block,
 * friendly units can be passed through but not stopped on.
 *
 * Reference: https://www.redblobgames.com/pathfinding/a-star/introduction.html
 *            (section "Dijkstra's Algorithm") and
 *            https://www.redblobgames.com/grids/hexagons/#range-obstacles
 */
public final class Pathfinder {

    private Pathfinder() {}

    /** Result of a search: cost to every reachable hex plus breadcrumbs to rebuild paths. */
    public static final class Reachability {
        private final Hex origin;
        private final Map<Hex, Integer> cost = new HashMap<>();
        private final Map<Hex, Hex> cameFrom = new HashMap<>();
        private final Set<Hex> destinations = new HashSet<>();

        Reachability(Hex origin) {
            this.origin = origin;
        }

        public boolean isDestination(Hex h) {
            return destinations.contains(h);
        }

        public Set<Hex> destinations() {
            return Collections.unmodifiableSet(destinations);
        }

        public int costTo(Hex h) {
            Integer c = cost.get(h);
            return c == null ? Integer.MAX_VALUE : c;
        }

        /** Path from origin to target, both inclusive. Empty if unreachable. */
        public List<Hex> pathTo(Hex target) {
            LinkedList<Hex> path = new LinkedList<>();
            if (!cost.containsKey(target)) return path;
            for (Hex h = target; h != null; h = cameFrom.get(h)) {
                path.addFirst(h);
                if (h.equals(origin)) break;
            }
            return path;
        }
    }

    private static final class Node {
        final Hex hex;
        final int cost;

        Node(Hex hex, int cost) {
            this.hex = hex;
            this.cost = cost;
        }
    }

    public static Reachability compute(GameState state, Unit unit) {
        HexMap map = state.getMap();
        Hex origin = unit.getPosition();
        int budget = unit.movementPoints();
        Reachability result = new Reachability(origin);

        // PriorityQueue(int, Comparator): the (Comparator)-only constructor needs API 24
        PriorityQueue<Node> open = new PriorityQueue<>(16, (a, b) -> Integer.compare(a.cost, b.cost));
        result.cost.put(origin, 0);
        open.add(new Node(origin, 0));

        while (!open.isEmpty()) {
            Node current = open.poll();
            if (current.cost > result.cost.get(current.hex)) continue; // stale queue entry

            for (Hex next : current.hex.neighbors()) {
                if (!map.contains(next)) continue;
                int step = map.get(next).moveCostFor(unit.type);
                if (step == Terrain.IMPASSABLE) continue;
                Unit occupant = state.unitAt(next);
                if (occupant != null && occupant.owner != unit.owner) continue;

                int newCost = current.cost + step;
                if (newCost > budget) continue;
                Integer known = result.cost.get(next);
                if (known == null || newCost < known) {
                    result.cost.put(next, newCost);
                    result.cameFrom.put(next, current.hex);
                    open.add(new Node(next, newCost));
                }
            }
        }

        for (Hex h : result.cost.keySet()) {
            if (!h.equals(origin) && state.unitAt(h) == null) result.destinations.add(h);
        }
        return result;
    }
}
