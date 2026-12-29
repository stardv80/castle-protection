package com.castleprotection.game.model;

import com.castleprotection.game.hex.Hex;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Builds a random but fair-ish battlefield:
 *  1. scatter clusters of forest / hills / mountains
 *  2. carve a river from the top edge to the bottom edge through the middle, with 3 bridges
 *  3. clear the area around both castles
 */
final class MapGenerator {

    private MapGenerator() {}

    static HexMap generate(int cols, int rows, Random rnd, Hex blueCastle, Hex redCastle) {
        HexMap map = new HexMap(cols, rows);
        scatterClusters(map, rnd);
        carveRiver(map, rnd);
        clearAround(map, blueCastle);
        clearAround(map, redCastle);
        return map;
    }

    private static void scatterClusters(HexMap map, Random rnd) {
        int clusters = map.cols() * map.rows() / 12;
        for (int i = 0; i < clusters; i++) {
            Hex center = new Hex(rnd.nextInt(map.cols()), rnd.nextInt(map.rows()));
            int roll = rnd.nextInt(6);
            Terrain t = roll < 3 ? Terrain.FOREST : roll < 5 ? Terrain.HILL : Terrain.MOUNTAIN;
            map.set(center, t);
            for (Hex n : center.neighbors()) {
                if (rnd.nextFloat() < 0.45f) map.set(n, t);
            }
        }
    }

    /**
     * Each next river cell is chosen among the two cells directly BELOW the current one
     * (south-west / south-east neighbours). Because consecutive cells are true neighbours,
     * the river has no diagonal gaps and really splits the map in two; bridges are the crossings.
     */
    private static void carveRiver(HexMap map, Random rnd) {
        int center = map.cols() / 2;
        int col = center;
        List<Hex> river = new ArrayList<>();

        for (int row = 0; row < map.rows(); row++) {
            Hex h = new Hex(col, row);
            river.add(h);
            map.set(h, Terrain.RIVER);

            // odd-r: below an even row are cols (c-1, c); below an odd row are cols (c, c+1)
            int southWest = (row & 1) == 0 ? col - 1 : col;
            int southEast = southWest + 1;
            if (southWest < center - 1) col = southEast;
            else if (southEast > center + 1) col = southWest;
            else col = rnd.nextBoolean() ? southWest : southEast;
        }

        int rows = map.rows();
        int[] bridgeRows = {1 + rnd.nextInt(2), rows / 2, rows - 2 - rnd.nextInt(2)};
        for (int r : bridgeRows) {
            Hex bridge = river.get(r);
            map.set(bridge, Terrain.BRIDGE);
            // make sure cavalry / catapults can actually reach the bridge
            for (Hex n : bridge.neighbors()) {
                if (map.contains(n) && map.get(n) == Terrain.MOUNTAIN) map.set(n, Terrain.GRASS);
            }
        }
    }

    private static void clearAround(HexMap map, Hex castle) {
        map.set(castle, Terrain.GRASS);
        for (Hex n : castle.neighbors()) {
            if (map.contains(n) && map.get(n) != Terrain.RIVER && map.get(n) != Terrain.BRIDGE) {
                map.set(n, Terrain.GRASS);
            }
        }
    }
}
