package dev.thaums.soulwastes;

import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

import java.util.*;

/** One spanning tree with extra loops. Every crypt has a route back to the stairwell. */
final class CatacombPlan {
    static final int SIDE = 5, CELLS = SIDE * SIDE, ENTRY = CELLS / 2, STRIDE = 20;
    enum Room { STAIR, VAULT, NEST, CRYPT, HALL }
    private final EnumSet<Direction>[] exits;
    private final int vault, nest;
    final int[] patrols;

    @SuppressWarnings("unchecked")
    CatacombPlan(long seed) {
        var random = RandomSource.create(seed);
        int[] corners = {0, SIDE-1, CELLS-1, CELLS-SIDE};
        int i = random.nextInt(4);
        vault = corners[i];
        nest = corners[(i+2)%4];
        exits = new EnumSet[CELLS];
        for (int cell = 0; cell < CELLS; cell++) exits[cell] = EnumSet.noneOf(Direction.class);
        visit(ENTRY, random);
        for (var dir : Direction.Plane.HORIZONTAL) join(ENTRY, dir);
        for (int j = 0; j < 7; j++) {
            int cell = random.nextInt(CELLS);
            var dir = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            if (inside(cell, dir)) join(cell, dir);
        }
        var candidates = new ArrayList<Integer>();
        for (int cell = 0; cell < CELLS; cell++) if (room(cell) == Room.HALL) candidates.add(cell);
        patrols = new int[Math.min(3, candidates.size())];
        for (int j = 0; j < patrols.length; j++) patrols[j] = candidates.remove(random.nextInt(candidates.size()));
    }

    private void visit(int cell, RandomSource random) {
        var dirs = new ArrayList<Direction>(4);
        for (var d : Direction.Plane.HORIZONTAL) if (inside(cell, d)) dirs.add(d);
        while (!dirs.isEmpty()) {
            var dir = dirs.remove(random.nextInt(dirs.size()));
            int next = neighbor(cell, dir);
            if (!exits[next].isEmpty()) continue;
            join(cell, dir);
            visit(next, random);
        }
    }

    private static boolean inside(int cell, Direction dir) {
        int x = cell % SIDE + dir.getStepX(), z = cell / SIDE + dir.getStepZ();
        return x >= 0 && x < SIDE && z >= 0 && z < SIDE;
    }

    static int neighbor(int cell, Direction dir) { return cell + dir.getStepX() + dir.getStepZ()*SIDE; }

    private void join(int cell, Direction dir) {
        exits[cell].add(dir);
        exits[neighbor(cell, dir)].add(dir.getOpposite());
    }

    Set<Direction> exits(int cell) { return exits[cell]; }
    static int x(int cell) { return (cell % SIDE - SIDE/2) * STRIDE; }
    static int z(int cell) { return (cell / SIDE - SIDE/2) * STRIDE; }

    Room room(int cell) {
        if (cell == ENTRY) return Room.STAIR;
        if (cell == vault) return Room.VAULT;
        if (cell == nest) return Room.NEST;
        return cell % 2 == 0 && cell / SIDE % 2 == 0 || exits[cell].size() == 1 ? Room.CRYPT : Room.HALL;
    }
}
