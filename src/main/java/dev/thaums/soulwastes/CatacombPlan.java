package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

import java.util.*;

/** One spanning tree with extra loops. Every crypt has a route back to the stairwell. */
final class CatacombPlan {
    static final int SIDE = 5, CELLS = SIDE * SIDE, ENTRY = CELLS / 2, STRIDE = 20;
    static final int RISE = 5;
    enum Room { STAIR, VAULT, NEST, CRYPT, HALL, SHAFT }
    private final List<EnumSet<Direction>> upper = new ArrayList<>();
    private final Set<Integer> shafts = new HashSet<>();
    final boolean tiered;
    private final EnumSet<Direction>[] exits;
    private final int vault, nest;
    final int[] patrols;
    private final Map<Integer, List<Integer>> routes = new HashMap<>();

    CatacombPlan(long seed) { this(seed,true); }

    @SuppressWarnings("unchecked")
    CatacombPlan(long seed, boolean tiered) {
        this.tiered = tiered;
        for (int j=0; j<CELLS; j++) upper.add(EnumSet.noneOf(Direction.class));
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
        if (tiered) {
            patrols = new int[3];
            addGalleries(random);
            return;
        }
        // Preserve the single-storey floor plan of existing structure starts.
        var candidates = new ArrayList<Integer>();
        for (int cell = 0; cell < CELLS; cell++) if (room(cell) == Room.HALL) candidates.add(cell);
        patrols = new int[Math.min(3, candidates.size())];
        for (int j = 0; j < patrols.length; j++) patrols[j] = candidates.remove(random.nextInt(candidates.size()));

        // Preserve the original posts and maze RNG. Grow out both sides of each
        // post, preferring through halls and spreading patrols over different wings.
        var used = new HashSet<Integer>();
        for (int post : patrols) used.add(post);
        for (int post : patrols) {
            var cells = new ArrayList<Integer>();
            cells.add(post);
            while (cells.size()<5) {
                boolean forward = extend(cells,used);
                boolean backward = cells.size()<5 && extend(cells.reversed(),used);
                if (!forward && !backward) break;
            }
            used.addAll(cells);
            routes.put(post,cells);
        }
    }

    // Candidate wings are simple five-room paths. Keep the central stair and
    // all four corner chambers intact. Enumerate once, independent of world seed.
    private static final List<List<Integer>> WINGS = new ArrayList<>();
    static {
        for (int i=0; i<CELLS; i++) wing(new ArrayList<>(),i);
    }

    private static void wing(List<Integer> path, int cell) {
        if (cell==ENTRY || Math.abs(x(cell))==40 && Math.abs(z(cell))==40 || path.contains(cell)) return;
        path.add(cell);
        if (path.size()==5) {
            if (path.getFirst()<path.getLast()) WINGS.add(List.copyOf(path));
        } else {
            for (var d : Direction.Plane.HORIZONTAL)
                if (inside(cell,d)) wing(path,neighbor(cell,d));
        }
        path.removeLast();
    }

    private void addGalleries(RandomSource random) {
        // Rank by existing open passages. Backtrack when a wing would leave
        // too little space for the other two. Guards never share a flight lane.
        var choices = new ArrayList<>(WINGS);
        for (int i=choices.size()-1; i>0; i--) Collections.swap(choices,i,random.nextInt(i+1));
        choices.sort(Comparator.comparingInt(this::missingDoors));
        var picked = new ArrayList<List<Integer>>();
        if (!pick(choices,0,picked)) throw new IllegalStateException("No disjoint gallery wings");
        for (int i=0; i<picked.size(); i++) {
            var cells = picked.get(i);
            shafts.add(cells.getFirst());
            shafts.add(cells.getLast());
            int post = cells.get(1+random.nextInt(3));
            patrols[i] = post;
            routes.put(post,cells);
            for (int j=1; j<cells.size(); j++) {
                int a = cells.get(j-1), b = cells.get(j);
                join(a,toward(a,b));
                upper.get(a).add(toward(a,b));
                upper.get(b).add(toward(b,a));
            }
        }
        // Side galleries join the upper wings without forcing the patrols
        // to converge at their intersections.
        for (int a=0; a<CELLS; a++) if (!upper.get(a).isEmpty()) {
            for (var d : List.of(Direction.EAST,Direction.SOUTH)) if (inside(a,d)) {
                int b = neighbor(a,d);
                if (!upper.get(b).isEmpty() && !upper.get(a).contains(d) && random.nextInt(3)!=0) {
                    upper.get(a).add(d);
                    upper.get(b).add(d.getOpposite());
                }
            }
        }
    }

    private int missingDoors(List<Integer> cells) {
        int count = 0;
        for (int i=1; i<cells.size(); i++) {
            int a=cells.get(i-1);
            if (!exits(a).contains(toward(a,cells.get(i)))) count++;
        }
        return count;
    }

    private static boolean pick(List<List<Integer>> choices, int start, List<List<Integer>> picked) {
        if (picked.size()==3) return true;
        for (int i=start; i<choices.size(); i++) {
            var wing = choices.get(i);
            if (picked.stream().anyMatch(p -> !Collections.disjoint(p,wing))) continue;
            picked.add(wing);
            if (pick(choices,i+1,picked)) return true;
            picked.removeLast();
        }
        return false;
    }

    Set<Direction> upperExits(int cell) { return upper.get(cell); }

    // A guaranteed alarm crossing on a lower patrol leg, independent of the
    // optional upper shortcuts and of which chunk generates first.
    boolean alarmCrossing(int cell, Direction dir) {
        if (!tiered) return false;
        var wing = routes.get(patrols[0]);
        int a = wing.get(0), b = wing.get(1);
        return cell==Math.min(a,b) && neighbor(cell,dir)==Math.max(a,b);
    }

    private boolean extend(List<Integer> path, Set<Integer> used) {
        int end = path.getLast();
        if (room(end)!=Room.HALL && room(end)!=Room.CRYPT) return false;
        int best = -1, score = -1;
        for (var direction : exits(end)) {
            int next = neighbor(end,direction);
            if (path.contains(next)) continue;
            boolean through = room(next)==Room.HALL || room(next)==Room.CRYPT && exits(next).size()>1;
            int value = (used.contains(next) ? 0 : 1) + (through ? 2 : 0);
            if (value > score) { best = next; score = value; }
        }
        if (best<0) return false;
        path.add(best);
        return true;
    }

    List<BlockPos> route(int post, BlockPos start) {
        var cells = routes.get(post);
        var points = new ArrayList<BlockPos>(cells.size());
        if (tiered) {
            for (int cell : cells) points.add(start.offset(x(cell)-x(post),0,z(cell)-z(post)));
            for (int i=cells.size()-1; i>=0; i--) points.add(points.get(i).above(RISE));
            points.add(points.getFirst());
            return List.copyOf(points);
        }
        for (int i=0; i<cells.size(); i++) {
            int cell = cells.get(i);
            var point = start.offset(x(cell)-x(post),0,z(cell)-z(post));
            if (room(cell)==Room.HALL) {
                points.add(point);
            } else if (i==0 || i==cells.size()-1) {
                // Keep clear of the stairwell, vault sentries and mushroom nest.
                int adjacent = cells.get(i==0 ? 1 : i-1);
                points.add(point.relative(toward(cell,adjacent),room(cell)==Room.CRYPT ? 3 : 7));
            } else {
                // The three-block-wide lane around a tomb clears both the
                // central sarcophagus and the stone piers flanking each exit.
                var in = toward(cell,cells.get(i-1));
                var out = toward(cell,cells.get(i+1));
                var entry = point.relative(in,3);
                var exit = point.relative(out,3);
                points.add(entry);
                if (in.getOpposite()==out) {
                    points.add(entry.relative(in.getClockWise(),3));
                    points.add(exit.relative(in.getClockWise(),3));
                } else points.add(entry.relative(out,3));
                points.add(exit);
            }
        }
        return List.copyOf(points);
    }

    private static Direction toward(int cell, int adjacent) {
        for (var dir : Direction.Plane.HORIZONTAL)
            if (neighbor(cell,dir)==adjacent) return dir;
        throw new IllegalArgumentException("Disconnected patrol cells");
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
        if (shafts.contains(cell)) return Room.SHAFT;
        // A crypt's sarcophagus and high roof would obstruct both flight lanes.
        if (!upper.get(cell).isEmpty()) return Room.HALL;
        if (cell == vault) return Room.VAULT;
        if (cell == nest) return Room.NEST;
        return cell % 2 == 0 && cell / SIDE % 2 == 0 || exits[cell].size() == 1 ? Room.CRYPT : Room.HALL;
    }
}
