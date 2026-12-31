package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

import java.util.*;

/** Coordinates are relative to the lowest paving. Each bank shares its burial
 * wells across floors, but the connecting galleries are chosen per storey. */
final class DeepPlan {
    enum Room {
        SHAFT(7), GRAND(9), COURT(5), BEND(3), STAIR(7), NEST(6), VAULT(7), CRYPT(6), CROSSING(4), ARCHIVE(5), SEALED(5), COLLAPSED(5);
        final int radius;
        Room(int r) { radius = r; }
    }
    enum Passage {
        PROCESSION(7,8), GALLERY(5,5), AISLE(3,3), DIG(2,2), FLIGHT(3,4);
        final int width, height;
        Passage(int w,int h) { width=w; height=h; }
    }
    record Site(BlockPos at, Room room, int height, Set<Direction> exits) {}
    record Link(Site from, Site to, Direction dir, Passage type, boolean wired) {
        int length() { return from.at.distManhattan(to.at); }
        int middle() { return (length()+from.room.radius-to.room.radius)/2; }
        BlockPos wire() { return from.at.relative(dir,middle()).above(); }
    }

    // The same twenty-block clear shaft fits below the lava sea. Extra storeys
    // divide the space into narrower aisles, without shortening the great halls.
    private static final int[][] DECKS = {{0,6,12},{0,5,10,14},{0,4,8,12,16}};
    static int top(int count) { return count<3 ? 0 : DECKS[count-3][count-1]; }
    final int[] decks;
    final Map<BlockPos, Site> sites = new LinkedHashMap<>();
    final List<Link> links = new ArrayList<>();
    final List<List<BlockPos>> circuits = new ArrayList<>();
    final int west, east, north, south;
    private final RandomSource random;

    final CryptMaze maze;
    DeepPlan(long seed,int count) { this(seed,count,null); }

    DeepPlan(long seed, int count, CryptLayout layout) {
        decks = DECKS[count-3].clone();
        random = RandomSource.create(seed);
        if (layout!=null) {
            west=-CryptMaze.WELL;
            east=CryptMaze.WELL;
            north=-CryptMaze.INNER;
            south=CryptMaze.INNER;
            maze=new CryptMaze(this,seed,layout);
            return;
        }
        maze=null;
        west = -35-random.nextInt(5);
        east = 35+random.nextInt(5);
        north = -35-random.nextInt(3);
        south = 35+random.nextInt(3);
        int[] rows = {north,0,south};
        int[] columns = {west,west/2,0,east/2,east};
        int high = top(count);
        boolean[] reverse = {random.nextBoolean(),random.nextBoolean(),random.nextBoolean()};
        // Only the two patrol decks span the full width in every bay. On
        // intermediate floors a long crossing can give way to blind branches.
        for (int i=0; i<count; i++) {
            int y=decks[i], h=i==count-1 ? 20-y : decks[i+1]-y-1;
            int crossing = rows[random.nextInt(3)];
            for (int z : rows) {
                var left = site(west,y,z,Room.SHAFT,h);
                var right = site(east,y,z,Room.SHAFT,h);
                if (y==high) {
                    var route=new ArrayList<BlockPos>();
                    route.add(left.at.below(high).above());
                    route.add(right.at.below(high).above());
                    route.add(right.at.above());
                    if (z==0) {
                        var stair=site(0,y,0,Room.STAIR,h);
                        link(right,stair,Passage.FLIGHT,false);
                        link(stair,left,Passage.FLIGHT,false);
                    } else {
                        // An offset upper run disappears around two blind
                        // corners before reaching the opposite balcony.
                        int outer=Integer.signum(z)*44;
                        int a=8+random.nextInt(8), b=-8-random.nextInt(8);
                        var previous=right;
                        for (var bend : List.of(site(a,y,z,Room.BEND,4),site(a,y,outer,Room.BEND,4),
                                site(b,y,outer,Room.BEND,4),site(b,y,z,Room.BEND,4))) {
                            link(previous,bend,Passage.FLIGHT,false);
                            route.add(bend.at.above());
                            previous=bend;
                        }
                        link(previous,left,Passage.FLIGHT,false);
                    }
                    route.add(left.at.above());
                    route.add(route.getFirst());
                    if (reverse[circuits.size()]) {
                        // Reverse the circuit, starting on the opposite floor post.
                        route.removeLast();
                        Collections.reverse(route);
                        Collections.rotate(route,2);
                        route.add(route.getFirst());
                    }
                    circuits.add(List.copyOf(route));
                } else if (i==0 || z==crossing || random.nextInt(4)==0) {
                    var last = left;
                    for (int j=1; j<=4; j++) {
                        int x=columns[j];
                        if (i>0 && j<4 && random.nextBoolean()) continue;
                        var next = j==4 ? right : site(x,y,z,Room.CROSSING,h);
                        Passage style = h>=5 ? Passage.GALLERY : Passage.AISLE;
                        link(last,next,style,i==0 && (j==1 && z==north || random.nextInt(7)==0));
                        last=next;
                    }
                } else {
                    int side = random.nextBoolean() ? west : east;
                    link(side==west ? left : right,site(side/2,y,z,Room.ARCHIVE,h),
                            random.nextBoolean() ? Passage.DIG : Passage.AISLE,false);
                }
            }
            for (int z : new int[]{north,south}) {
                int side = random.nextBoolean() ? west : east;
                for (int x : new int[]{west,east}) {
                    if (i==0 && x!=side || y==high && x==side) continue;
                    var a = at(x,y,0);
                    var b = at(x,y,z);
                    if (i==0) {
                        link(a,b,Passage.DIG,false);
                        continue;
                    }
                    var mid = site(x,y,z/2,Room.CROSSING,h);
                    link(a,mid,Passage.AISLE,false);
                    link(mid,b,random.nextBoolean() ? Passage.DIG : Passage.AISLE,false);
                    if (y==high) {
                        var hidden = site(x/2,y,z/2,z==north ? Room.SEALED : Room.COLLAPSED,h);
                        link(mid,hidden,Passage.DIG,false);
                    }
                }
            }
        }
        // The two ceremonial avenues and four tall rooms occupy several
        // storeys. No intermediate aisle passes through their roof space.
        int vaultSide=random.nextBoolean() ? west : east;
        int vaultRow=random.nextBoolean() ? north : south;
        for (int z : new int[]{north,south}) {
            link(at(0,0,0),at(0,0,z),Passage.PROCESSION,false);
            for (int x : new int[]{west,east}) {
                Room room = x==vaultSide && z==vaultRow ? Room.VAULT
                        : x!=vaultSide && z!=vaultRow ? Room.NEST : Room.CRYPT;
                var tomb = site(x/2,0,z/2,room,7);
                link(at(x/2,0,random.nextBoolean() ? z : 0),tomb,Passage.GALLERY,false);
            }
        }
    }

    Site site(int x,int y,int z,Room room,int h) {
        var p = new BlockPos(x,y,z);
        var site = new Site(p,room,h,EnumSet.noneOf(Direction.class));
        sites.put(p,site);
        return site;
    }
    private Site at(int x,int y,int z) { return sites.get(new BlockPos(x,y,z)); }
    Site find(Room room) { return sites.values().stream().filter(s -> s.room==room).findFirst().orElseThrow(); }

    void link(Site a,Site b,Passage type,boolean wired) {
        int x=b.at.getX()-a.at.getX(), z=b.at.getZ()-a.at.getZ();
        Direction d = x<0 ? Direction.WEST : x>0 ? Direction.EAST : z<0 ? Direction.NORTH : Direction.SOUTH;
        a.exits.add(d);
        b.exits.add(d.getOpposite());
        links.add(new Link(a,b,d,type,wired));
    }
}
