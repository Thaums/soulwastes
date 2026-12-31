package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import java.util.*;

import static dev.thaums.soulwastes.DeepPlan.*;

/** The entire plan is relative to the centre of the royal nursery, on the
 * lowest paving. Build a sparse maze around the protected 79x79 core.
 * Every floor can take a different path between the same vertical wells. */
final class CryptMaze {
    static final int INNER=QueenWing.SPAN+QueenChamber.OFFSET, WELL=64, OUTER=78, RADIUS=86;
    final CryptLayout layout;
    private final BlockPos throne, stairs;
    private static final int[] AXIS={-OUTER,-WELL,-INNER,-32,-16,0,16,32,INNER,WELL,OUTER};
    private static final int[] SIGNS={-1,1};
    record Sentry(BlockPos at,Direction wall,boolean buried,boolean bell) {}
    final List<Sentry> sentries=new ArrayList<>();
    final List<BlockPos> scouts=new ArrayList<>();
    private final DeepPlan plan;
    private final Random random;
    private final int high;
    private final Map<BlockPos,Room> tombs=new LinkedHashMap<>();
    private final Set<BlockPos> wells=new LinkedHashSet<>();
    private final Map<BlockPos,Direction.Axis> lanes=new HashMap<>();
    private final Set<BlockPos> tall=new HashSet<>();
    private final List<List<BlockPos>> patrols=new ArrayList<>();

    CryptMaze(DeepPlan plan,long seed,CryptLayout layout) {
        this.layout=layout;
        throne=layout.throne();
        stairs=layout.stairs();
        this.plan=plan;
        random=new Random(seed ^ 0x435259505453L);
        high=top(plan.decks.length);
        // Give each patrol its own pair of wells. One leg follows the
        // processional nave, the other steps out into the flanking crypts.
        for (int side : SIGNS) {
            for (int end : SIGNS) {
                int z=side*INNER, a=end*16, b=end*WELL;
                int step=random.nextBoolean() ? side*WELL : side*OUTER;
                int first=random.nextBoolean() ? 16 : 32;
                int last=random.nextBoolean() ? INNER : WELL;
                circuit(List.of(point(a,z),point(b,z)),List.of(point(a,z),point(end*first,z),
                        point(end*first,step),point(end*last,step),point(end*last,z),point(b,z)),true);
                for (int x : new int[]{32,INNER}) tall.add(point(end*x,z));
            }
            int x=side*WELL, outer=side*OUTER;
            int north=random.nextBoolean() ? -16 : -32, south=random.nextBoolean() ? 16 : 32;
            circuit(List.of(point(x,-32),point(x,0),point(x,32)),
                    List.of(point(x,-32),point(x,north),point(outer,north),
                            point(outer,south),point(x,south),point(x,32)),false);
        }
        // Reserve tall, single-entrance rooms before drawing the smaller
        // galleries over them. Vary which wing carries the extra treasury.
        var loot=new ArrayList<>(List.of(Room.VAULT,Room.VAULT,Room.VAULT,
                Room.NEST,Room.NEST,Room.CRYPT,Room.CRYPT,Room.CRYPT));
        for (int i=0;i<2;i++) if (random.nextBoolean()) loot.set(7-i,Room.VAULT);
        Collections.shuffle(loot,random);
        for (int side : SIGNS) {
            for (int sign : SIGNS) {
                int x=sign*(random.nextBoolean() ? 16 : 32);
                tombs.put(point(x,side*OUTER),loot.removeLast());
                int z=sign*(random.nextBoolean() ? 16 : 32);
                tombs.put(point(side*OUTER,z),loot.removeLast());
            }
        }
        tall.addAll(tombs.keySet());
        for (int i=0;i<plan.decks.length;i++) new Deck(i).carve();
        populate(seed);
    }

    private static BlockPos point(int x,int z) { return new BlockPos(x,0,z); }

    private void circuit(List<BlockPos> lower,List<BlockPos> upper,boolean eastWest) {
        var a=lower.getFirst();
        var b=lower.getLast();
        wells.add(a);
        wells.add(b);
        var axis=eastWest ? Direction.Axis.X : Direction.Axis.Z;
        lanes.put(a,axis);
        lanes.put(b,axis);
        var route=new ArrayList<BlockPos>(lower);
        for (var p : upper.reversed()) {
            var q=p.above(high);
            if (!route.getLast().equals(q)) route.add(q);
        }
        patrols.add(route);
        var stops=new ArrayList<BlockPos>();
        for (var p : route) stops.add(p.above());
        if (random.nextBoolean()) {
            Collections.reverse(stops);
            Collections.rotate(stops,lower.size());
        }
        stops.add(stops.getFirst());
        plan.circuits.add(List.copyOf(stops));
    }

    boolean rotated(BlockPos at) { return lanes.get(at)==Direction.Axis.Z; }

    private record Edge(BlockPos a,BlockPos b) {}

    private final class Deck {
        final int y,h,index;
        final Map<BlockPos,Room> rooms=new LinkedHashMap<>();
        final Set<BlockPos> fixed=new HashSet<>();
        final List<Edge> paths=new ArrayList<>();
        final Map<BlockPos,BlockPos> parents=new HashMap<>();
        final Map<BlockPos,Integer> degree=new HashMap<>();
        final Map<BlockPos,BlockPos> leaves=new LinkedHashMap<>();
        final Set<Edge> beats=new HashSet<>();

        Deck(int i) {
            index=i;
            y=plan.decks[i];
            h=y==high ? 20-y : plan.decks[i+1]-y-1;
            for (int x : AXIS) for (int z : AXIS) {
                if (Math.max(Math.abs(x),Math.abs(z))<INNER) continue;
                if (y!=high && Math.abs(x)==OUTER && Math.abs(z)==OUTER) continue;
                var foot=point(x,z);
                if (y<10 && tall.contains(foot)) continue;
                var pos=foot.above(y);
                if (foot.equals(throne)) reserve(pos,Room.GRAND);
                else if (wells.contains(foot)) reserve(pos,Room.SHAFT);
                // Keep one outer bay per wing even after pruning. Its outer wall
                // is always closed, so it can house a sentry without blocking a door.
                else if (Math.abs(x)==OUTER && z==0 || Math.abs(z)==OUTER && x==0) reserve(pos,Room.CROSSING);
                else if (y==high && foot.equals(stairs)) reserve(pos,Room.STAIR);
                else rooms.put(pos,Room.CROSSING);
                parents.put(pos,pos);
            }
            if (y==high) {
                int diagonal=random.nextBoolean() ? 1 : -1;
                for (int x : SIGNS) for (int z : SIGNS) {
                    var tip=point(x*OUTER,z*OUTER).above(y);
                    boolean seal=x*z==diagonal;
                    rooms.remove(tip);
                    leaf(point(x*OUTER,z*WELL).above(y),seal ? tip : tip.relative(z<0 ? Direction.SOUTH : Direction.NORTH,3),
                            seal ? Room.SEALED : Room.COLLAPSED);
                }
            }
            if (y==0) for (var e : tombs.entrySet()) {
                var p=e.getKey();
                var approaches=new ArrayList<BlockPos>();
                for (var dir : Direction.Plane.HORIZONTAL) {
                    var approach=next(p,dir);
                    if (approach!=null && rooms.containsKey(approach) && !leaves.containsKey(approach)
                            && !approach.equals(throne)) approaches.add(approach);
                }
                leaf(approaches.get(random.nextInt(approaches.size())),p,e.getValue());
            }
        }

        void reserve(BlockPos p,Room type) {
            fixed.add(p);
            rooms.put(p,type);
        }

        void leaf(BlockPos approach,BlockPos end,Room type) {
            fixed.add(approach);
            reserve(end,type);
            leaves.put(end,approach);
        }

        BlockPos next(BlockPos p,Direction dir) {
            boolean x=dir.getAxis()==Direction.Axis.X;
            int i=Arrays.binarySearch(AXIS,x ? p.getX() : p.getZ())+dir.getStepX()+dir.getStepZ();
            if (i<0 || i>=AXIS.length) return null;
            return x ? new BlockPos(AXIS[i],y,p.getZ()) : new BlockPos(p.getX(),y,AXIS[i]);
        }

        BlockPos root(BlockPos p) {
            var r=parents.get(p);
            if (r.equals(p)) return p;
            var top=root(r);
            parents.put(p,top);
            return top;
        }

        void add(Edge e) {
            paths.add(e);
            degree.merge(e.a,1,Integer::sum);
            degree.merge(e.b,1,Integer::sum);
            parents.put(root(e.a),root(e.b));
        }

        // Insert every intermediate junction so side alleys can meet the beat.
        void patrol(BlockPos a,BlockPos b) {
            var dir=Direction.getNearest(b.subtract(a),Direction.NORTH);
            while (!a.equals(b)) {
                var q=next(a,dir);
                var e=new Edge(a,q);
                fixed.add(a);
                fixed.add(q);
                beats.add(e);
                add(e);
                a=q;
            }
        }

        void carve() {
            if (y==0 || y==high) for (var route : patrols) {
                for (int i=1;i<route.size();i++) {
                    var a=route.get(i-1);
                    var b=route.get(i);
                    if (a.getY()!=y || b.getY()!=y) continue;
                    if (y==0 && a.getZ()==b.getZ()) {
                        var e=new Edge(a,b);
                        beats.add(e);
                        add(e);
                    } else patrol(a,b);
                }
            }
            var candidates=new ArrayList<Edge>();
            for (var p : rooms.keySet()) {
                if (leaves.containsKey(p)) continue;
                for (var dir : List.of(Direction.EAST,Direction.SOUTH)) {
                    var q=next(p,dir);
                    if (q==null || !rooms.containsKey(q) || leaves.containsKey(q)) continue;
                    // Only the outer doorway enters the Grand Shaft. Keep
                    // the working pressure plates and staircase on its flanks.
                    if (dir.getAxis()!=layout.shaft().getAxis() && (rooms.get(p)==Room.GRAND || rooms.get(q)==Room.GRAND)) continue;
                    var e=new Edge(p,q);
                    if (!beats.contains(e) && !beats.contains(new Edge(q,p))) candidates.add(e);
                }
            }
            Collections.shuffle(candidates,random);
            for (var e : candidates) {
                if (!root(e.a).equals(root(e.b)) || random.nextInt(9)==0) add(e);
            }
            // Trim varying depths of blind excavations. Discard any islands
            // cut off by the tall naves on the lower floors.
            var connected=new HashSet<BlockPos>();
            for (var well : wells) connected.add(root(well.above(y)));
            paths.removeIf(e->!connected.contains(root(e.a)));
            int prune=random.nextInt(3)+1;
            for (int j=0;j<prune;j++) for (var it=paths.iterator();it.hasNext();) {
                var e=it.next();
                if ((degree.get(e.a)==1 && !fixed.contains(e.a) || degree.get(e.b)==1 && !fixed.contains(e.b))
                        && random.nextInt(4)!=0) {
                    it.remove();
                    degree.merge(e.a,-1,Integer::sum);
                    degree.merge(e.b,-1,Integer::sum);
                }
            }
            leaves.forEach((p,a)->paths.add(new Edge(a,p)));
            for (var edge : paths) {
                var a=site(edge.a);
                var b=site(edge.b);
                boolean beat=beats.contains(edge);
                boolean nave=beat && y==0 && edge.a.getZ()==edge.b.getZ();
                boolean trap=!beat && !leaves.containsKey(edge.b) && a.room()!=Room.GRAND && b.room()!=Room.GRAND
                        && edge.a.distManhattan(edge.b)>=a.room().radius+b.room().radius+4
                        && (plan.links.stream().noneMatch(Link::wired) || random.nextInt(12)==0);
                Passage type=nave ? Passage.PROCESSION : beat ? h>=4 ? Passage.FLIGHT : Passage.AISLE :
                        b.room()==Room.SEALED || b.room()==Room.COLLAPSED ? Passage.DIG :
                        a.room()==Room.GRAND || b.room()==Room.GRAND ? Passage.AISLE :
                        trap ? h>=5 ? Passage.GALLERY : Passage.AISLE :
                        index!=1 && !leaves.containsKey(edge.b) && random.nextInt(5)==0 ? Passage.DIG :
                        h>=5 && random.nextBoolean() ? Passage.GALLERY : Passage.AISLE;
                plan.link(a,b,type,trap);
            }

        }

        Site site(BlockPos p) {
            var old=plan.sites.get(p);
            if (old!=null) return old;
            Room type=rooms.get(p);
            if (type==Room.CROSSING && !fixed.contains(p)) {
                int n=degree.get(p);
                if (n==1) type=Room.ARCHIVE;
                else if (n==2 && random.nextBoolean()) type=Room.BEND;
                else if (random.nextInt(3)==0) type=Room.COURT;
            }
            return plan.site(p.getX(),y,p.getZ(),type,h);
        }

    }

    static int wing(BlockPos p) {
        return Math.abs(p.getX())>Math.abs(p.getZ()) ? p.getX()<0 ? 0 : 1 : p.getZ()<0 ? 2 : 3;
    }

    // A scout looks for bodies once it sees an intruder. Its starting
    // position never controls which graves contain a usable host.
    private void populate(long seed) {
        var scoutsRandom=new Random(seed ^ 0x4c41525641L);
        var graves=new Random(seed ^ 0x4752415645L);
        for (int y : plan.decks) for (int side=0;side<4;side++) {
            var halls=new ArrayList<BlockPos>();
            var bays=new ArrayList<Sentry>();
            var landings=new ArrayList<Sentry>();
            for (var s : plan.sites.values()) {
                var p=s.at();
                if (p.getY()!=y || wing(p)!=side) continue;
                switch (s.room()) {
                    case CROSSING, COURT, BEND -> {
                        halls.add(p.above(2));
                        var walls=new ArrayList<Direction>();
                        for (var wall : Direction.Plane.HORIZONTAL) if (!s.exits().contains(wall)) walls.add(wall);
                        if (walls.isEmpty()) continue;
                        var wall=walls.get(graves.nextInt(walls.size()));
                        int distance=s.room().radius-1;
                        var at=p.relative(wall,distance);
                        // At a diagonal corner the grave can end up in the
                        // adjacent wing. Always leave a local option.
                        if (wing(at)==side) bays.add(new Sentry(at.above(),wall,
                                distance>=3 && graves.nextBoolean(),distance>=3 && graves.nextInt(4)==0));
                    }
                    case SHAFT -> {
                        // Stay on the outer rim away from the flight lane,
                        // the stairs and the fungal bank on the bottom floor.
                        if (y==0) continue;
                        for (var wall : Direction.Plane.HORIZONTAL) if (!s.exits().contains(wall))
                            landings.add(new Sentry(p.relative(wall,6).above(),wall,false,false));
                    }
                    case CRYPT -> sentries.add(new Sentry(p.offset(3,1,3),Direction.NORTH,true,false));
                    case ARCHIVE, SEALED -> {
                        if (s.room()==Room.SEALED || graves.nextBoolean())
                            sentries.add(new Sentry(p.offset(0,1,-2),Direction.SOUTH,true,false));
                    }
                    case COLLAPSED -> sentries.add(new Sentry(p.offset(3,1,0),Direction.EAST,false,false));
                    default -> {}
                }
            }
            scouts.add(halls.get(scoutsRandom.nextInt(halls.size())));
            Collections.shuffle(bays,graves);
            sentries.addAll(bays.subList(0,Math.min(bays.size(),2+graves.nextInt(2))));
            if (!landings.isEmpty() && graves.nextBoolean())
                sentries.add(landings.get(graves.nextInt(landings.size())));
        }
        // Leave bodies in side passages too. Only sufficiently wide, unwired
        // stretches have a shoulder outside the three-block flight lane.
        for (var l : plan.links) {
            if (l.wired() || l.type()!=Passage.GALLERY || graves.nextInt(4)!=0 ||
                    l.length()-l.from().room().radius-l.to().room().radius<5) continue;
            var wall=graves.nextBoolean() ? l.dir().getClockWise() : l.dir().getCounterClockWise();
            sentries.add(new Sentry(l.wire().relative(wall,2),wall,false,false));
        }
    }
}
