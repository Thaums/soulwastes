package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import java.util.Set;
import static dev.thaums.soulwastes.DeepPlan.*;
import static dev.thaums.soulwastes.RuinBuilder.*;
import static dev.thaums.soulwastes.SoulBlocks.*;
import static dev.thaums.soulwastes.SoulBlocks.SANDSTONE;
import static dev.thaums.soulwastes.SoulBlocks.SAND;
import static net.minecraft.world.level.block.Blocks.*;

/** Build the solid envelope first. Only the current chunk is touched, including
 * when a well, trap or patrol straddles several chunks. */
final class DeepCatacomb {
    private final RuinBuilder b;
    private final DeepPlan plan;
    private final long seed;
    private final boolean spiral;

    DeepCatacomb(RuinBuilder b,long seed,int levels) {
        this(b,seed,levels,true);
    }

    DeepCatacomb(RuinBuilder b,long seed,int levels,boolean spiral) {
        this(b,seed,new DeepPlan(seed,levels),spiral);
    }

    DeepCatacomb(RuinBuilder b,long seed,DeepPlan plan,boolean spiral) {
        this.b=b;
        this.seed=seed;
        this.spiral=spiral;
        this.plan=plan;
    }

    void build() {
        build(true);
    }

    void build(boolean alignVault) { build(alignVault,true); }

    void build(boolean alignVault,boolean grand) { build(alignVault,grand,grand ? QueenChamber.HEIGHT : 0); }

    void build(boolean alignVault,boolean grand,int nurseryHeight) {
        for (var s : plan.sites.values()) {
            var p=s.at();
            int r=s.room().radius+1;
            if (!b.intersects(p.getX(),p.getZ(),r)) continue;
            if ((s.room()==Room.SHAFT || s.room()==Room.GRAND) && p.getY()!=0) continue;
            int packTop=switch (s.room()) {
                // The Grand Shaft has a solid cap. Stop its wider backfill
                // below that cap, where it meets the Queen's Ward roof.
                case GRAND -> GrandShaft.ROOF-1;
                case SHAFT -> 22;
                case STAIR, NEST, CRYPT, VAULT -> 9;
                default -> s.height()+2;
            };
            b.at(p).pack(-r,r,-r,r,-5,packTop);
        }
        for (var l : plan.links) {
            if (!near(l)) continue;
            int r=l.type().width/2+2;
            var a=l.from().at();
            var end=l.to().at();
            b.pack(Math.min(a.getX(),end.getX())-r,Math.max(a.getX(),end.getX())+r,
                    Math.min(a.getZ(),end.getZ())-r,Math.max(a.getZ(),end.getZ())+r,
                    a.getY()-1,a.getY()+l.type().height+2);
        }
        for (var s : plan.sites.values()) {
            var p=s.at();
            if (!b.intersects(p.getX(),p.getZ(),s.room().radius)) continue;
            var local=b.at(p);
            switch (s.room()) {
                case SHAFT -> {
                    if (p.getY()!=0 || plan.maze==null && grand && p.getX()==plan.east && p.getZ()==plan.south) continue;
                    if (plan.maze!=null && plan.maze.rotated(p)) local=local.facing(Direction.EAST);
                    shaft(local,p);
                }
                case GRAND -> {
                    if (p.getY()==0) GrandShaft.build(local.facing(plan.maze.layout.shaftFacing()),plan);
                }
                case VAULT, NEST, CRYPT -> tomb(local,s,seed,alignVault);
                default -> chamber(local,s);
            }
        }
        if (grand && plan.maze==null && b.intersects(plan.east,plan.south,GrandShaft.RADIUS))
            GrandShaft.build(b.at(new BlockPos(plan.east,0,plan.south)),plan);
        for (var l : plan.links) if (near(l)) passage(l);
        for (var l : plan.links) RuinDecay.passage(b,l,seed);
        for (var l : plan.links) if (l.type()==Passage.PROCESSION) sentries(l);
        if (spiral) for (var l : plan.links) {
            if (l.to().room()==Room.SEALED) CryptWard.build(b,l);
        }
        if (plan.maze!=null) {
            fragileFloors();
            for (var post : plan.maze.sentries) {
                var p=post.at();
                var flank=post.wall().getClockWise();
                b.sentry(p,post.wall().getOpposite(),post.buried());

                if (post.bell()) {
                    var q=p.relative(flank);
                    b.put(q.getX(),q.getY(),q.getZ(),CHISELED);
                    b.put(q.getX(),q.getY()+1,q.getZ(),BELL);
                }
            }
            for (var scout : plan.maze.scouts) b.hallLarva(scout);
            QueenWing.sanctum(b,plan.decks[1],plan.maze.layout);
        } else if (nurseryHeight>0) QueenChamber.build(b,plan,nurseryHeight);
        for (var circuit : plan.circuits) b.patrol(circuit);
    }

    private static boolean clearCenter(Site site) {
        return site!=null && switch (site.room()) {
            case COURT, CROSSING, BEND -> true;
            default -> false;
        };
    }

    // Paving on the entry storey doubles as the ceiling one deck below.
    // Choose by plan, never by inspecting a neighbouring chunk during carving.
    private void fragileFloors() {
        int top=plan.decks[plan.decks.length-1], next=plan.decks[plan.decks.length-2];
        for (var upper : plan.sites.values()) {
            var p=upper.at();
            if (p.getY()!=top || !b.intersects(p.getX(),p.getZ(),1) || !clearCenter(upper)) continue;
            var lower=plan.sites.get(p.atY(next));
            if (!clearCenter(lower) || next+lower.height()+1!=top) continue;
            var random=b.random(0x435241434bL ^ p.asLong());
            if (random.nextInt(3)!=0) continue;
            var room=b.at(p);
            for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) {
                // Bend lamps hang one block diagonally from the center.
                if (x*z!=0 && (lower.room()==Room.BEND || upper.room()==Room.BEND || random.nextBoolean())) continue;
                room.put(x,0,z,CRUMBLING);
            }
        }
    }

    private boolean near(Link l) {
        var p=l.from().at().relative(l.dir(),l.length()/2);
        return b.intersects(p.getX(),p.getZ(),l.length()/2+10);
    }

    static void tomb(RuinBuilder local, Site s, long seed, boolean alignVault) {
        // Model the entire vault in a north-facing local frame, including
        // the wall niches, alarm circuits, guards and both chest halves.
        if (alignVault && s.room()==Room.VAULT && s.exits().size()==1) {
            local = local.facing(s.exits().iterator().next());
            s = new Site(s.at(),s.room(),s.height(),Set.of(Direction.NORTH));
        }
        var room=CatacombPlan.Room.valueOf(s.room().name());
        local.at(BlockPos.ZERO.above(-FLOOR)).chamber(0,0,room,s.room().radius,s.exits(),true);
        long salt=seed ^ s.at().asLong();
        var graves=new BurialRooms(local,salt);
        graves.furnishings(room,RandomSource.create(salt));
        graves.deepTomb(s);
    }

    private void chamber(RuinBuilder local,Site s) {
        int r=s.room().radius;
        int h=s.room()==Room.STAIR ? 7 : s.height();
        for (int x=-r; x<=r; x++) for (int z=-r; z<=r; z++) {
            int d=Math.max(Math.abs(x),Math.abs(z));
            boolean post=s.room()!=Room.BEND && Math.abs(x)==r-1 && Math.abs(z)==r-1;
            local.put(x,0,z,d==r-1 ? NETHER_BRICKS : d==0 ? CHISELED : SMOOTH);
            local.put(x,h+1,z,CUT);
            for (int y=1; y<=h; y++)
                local.put(x,y,z,d==r ? NETHER_BRICKS : post ? y==2 ? CHISELED : CUT : CAVE_AIR);
        }
        if (s.room()==Room.BEND) return;
        if (s.room()==Room.COURT) {
            for (int x : new int[]{-3,3}) for (int z : new int[]{-3,3}) {
                if (h<3 || h<5 && x==z) continue; // Leave both courses of the hanging lamp clear.
                local.statue(x,1,z,DRAUGR_STATUE,z<0 ? Direction.SOUTH : Direction.NORTH);
            }
        }
        for (var dir : Direction.Plane.HORIZONTAL) {
            if (s.exits().contains(dir)) continue;
            var across=dir.getClockWise();
            for (int t=-2; t<=2; t++) {
                var p=BlockPos.ZERO.relative(dir,r).relative(across,t);
                for (int j=2; j<h; j+=2) {
                    local.put(p.getX(),j,p.getZ(),(j+t)%3==0 ? OSSUARY.defaultBlockState() : BONES.facing(dir.getOpposite()));
                }
            }
        }
        if (s.room()==Room.SEALED || s.room()==Room.COLLAPSED || s.room()==Room.ARCHIVE) {
            for (int side : new int[]{-1,1}) {
                // The collapsed passage carves into the back three rows.
                // A transverse pair stays wholly clear of that excavation.
                if (s.room()==Room.COLLAPSED && plan.maze!=null) {
                    local.tomb(-2,1,side*2,side<0 ? OPEN : TOMB,Direction.EAST);
                    continue;
                }
                int z=side*2;
                local.put(0,0,z,side<0 ? SAND : CHISELED);
                local.tomb(0,1,z,side<0 ? OPEN : TOMB,side<0 ? Direction.NORTH : Direction.SOUTH);
                local.put(-1,1,z,BONES);
                local.put(1,1,z,SHROOM);
            }
            if (s.room()==Room.COLLAPSED && plan.maze!=null) {
                local.put(-3,1,0,BONES);
                local.sleeper(-3,1,0);
            } else if (s.room()!=Room.ARCHIVE) local.sleeper(-1,1,-2);
        }
        for (int side : new int[]{-1,1}) {
            local.put(side*(r-2),h,side*(r-2),CAP);
            local.put(side*(r-2),h-1,side*(r-2),fringe(true));
        }
    }

    private void shaft(RuinBuilder local, BlockPos center) {
        int turn=Math.floorMod((int)(seed ^ center.hashCode()),4);
        for (int x=-7; x<=7; x++) for (int z=-7; z<=7; z++) {
            int a=Math.max(Math.abs(x),Math.abs(z)), s=Math.min(Math.abs(x),Math.abs(z));
            local.put(x,0,z,a==4 ? NETHER_BRICKS : a==0 ? CHISELED : SMOOTH);
            for (int y=1; y<=20; y++)
                local.put(x,y,z,a<7 ? CAVE_AIR : s==2 || s==6 ? CUT : NETHER_BRICKS);
            local.put(x,21,z,a==4 ? CHISELED : CUT);
            for (int i=0; i<plan.decks.length; i++) {
                int y=plan.decks[i];
                if (i>0 && (a>=5 || a==4 && s!=2)) {
                    local.put(x,y,z,a==4 ? CUT : SMOOTH);
                    if (a==4 && s==4) {
                        local.put(x,y+1,z,CHISELED);
                        var face=z<0 ? Direction.SOUTH : Direction.NORTH;
                        // The helix puts its corner supports above the lower balconies.
                        if (x*z<0 && i==plan.decks.length-1) local.statue(x,y+2,z,HUMAN_RIPPER_STATUE,face);
                        else local.put(x,y+2,z,OSSUARY);
                    }
                }
                if (a==7 && s>=3 && s<=5) {
                    var inward=x==-7 ? Direction.EAST : x==7 ? Direction.WEST : z<0 ? Direction.SOUTH : Direction.NORTH;
                    local.put(x,y+1,z,CUT);
                    local.put(x,y+2,z,s==4 ? OSSUARY.defaultBlockState() : BONES.facing(inward));
                    local.put(x,y+3,z,SMOOTH);
                }
                if (i>0 && a==4 && s==3 && (x+z+i)%2==0) {
                    local.put(x,y-1,z,fringe(true));
                }
                if (a==7 && s==2) {
                    local.put(x,y+1,z,CHISELED);
                    local.put(x,y+3,z,CUT);
                }
            }
        }
        if (!spiral) for (int i=1; i<plan.decks.length; i++) {
            int y=plan.decks[i];
            // Broken spans project from alternating lips. Leave the central
            // three columns free for a climbing or banking Ripper.
            Direction bridge=Direction.from2DDataValue((turn+i)&3);
            for (var d : new Direction[]{bridge,bridge.getOpposite()}) {
                for (int s=-1; s<=1; s++) {
                    var p=BlockPos.ZERO.relative(d,3).relative(d.getClockWise(),s);
                    local.put(p.getX(),y,p.getZ(),s==1 ? SLAB : CUT);
                    if (s==0) local.put(2*d.getStepX(),y,2*d.getStepZ(),SLAB);
                }
            }
            stair(local,plan.decks[i-1],y,bridge);
        }
        for (int x : new int[]{-3,3}) for (int z : new int[]{-3,3}) {
            local.put(x,20,z,CAP);
            local.put(x,19,z,SpoulVine.link());
            local.put(x,18,z,fringe(true));
            // Keep the pair of graves under the high side of the helix.
            if (spiral && z==SpiralStair.point(turn,0,3).getZ()) continue;
            local.tomb(x,1,z,x*z>0 ? TOMB : OPEN,z<0 ? Direction.NORTH : Direction.SOUTH);
            if (x*z<0) local.put(x,0,z,SAND);
        }
        RuinDecay.shaft(local,turn,plan.decks,seed ^ center.asLong(),spiral);
        if (spiral) SpiralStair.build(local,plan.decks,turn);
    }

    // Each turn climbs around one corner. The next flight starts beyond
    // the doorway on the following wall, reached via the inner balcony.
    private static void stair(RuinBuilder b,int bottom,int top,Direction side) {
        var next=side.getClockWise();
        var corner=BlockPos.ZERO.relative(side,6).relative(next,6);
        int first=(top-bottom)/2;
        for (int i=0; i<top-bottom; i++) {
            var p=i<first ? corner.relative(next,i-first) : corner.relative(side,first-i-1);
            int x=p.getX(), z=p.getZ();
            for (int y=bottom+1; y<=top; y++)
                b.put(x,y,z,y<bottom+i ? NETHER_BRICKS : CAVE_AIR);
            b.put(x,bottom+i,z,stairs(i<first ? next : side.getOpposite(),false));
        }
        int x=corner.getX(), z=corner.getZ();
        for (int y=bottom+1; y<=top; y++)
            b.put(x,y,z,y<=bottom+first ? SMOOTH : CAVE_AIR);
    }

    // Dress the side bays after collapse and reclamation. The centre three
    // blocks of both processional halls remain open for flying patrols.
    private void sentries(Link l) {
        var d=l.dir();
        var side=d.getClockWise();
        var origin=l.from().at();
        var head=origin.relative(d,14).relative(side,3).above();
        b.sentry(head,d.getOpposite(),true);
        for (int t : new int[]{11,21})
            b.sentry(origin.relative(d,t).relative(side,-3).above(),side,false);
        var alarm=origin.relative(d,17).relative(side,3);
        b.put(alarm.getX(),alarm.getY()+1,alarm.getZ(),CHISELED);
        b.put(alarm.getX(),alarm.getY()+2,alarm.getZ(),BELL);
        b.put(alarm.getX(),alarm.getY()+3,alarm.getZ(),CAVE_AIR);
        b.hallLarva(origin.relative(d,10).relative(side,1).above(3));
        b.hallLarva(origin.relative(d,22).relative(side,-1).above(4));
    }

    private void passage(Link l) {
        var d=l.dir();
        var side=d.getClockWise();
        var p=l.from().at();
        int start=l.from().room().radius, end=l.length()-l.to().room().radius;
        int width=l.type().width, h=l.type().height, lo=-(width-1)/2, hi=width/2;
        for (int t=start; t<=end; t++) {
            var center=p.relative(d,t);
            if (!b.intersects(center.getX(),center.getZ(),4)) continue;
            boolean portal=t==start || t==end;
            int clear=portal ? Math.min(h,(t==start ? l.from() : l.to()).height()) : h;
            for (int s=lo-1; s<=hi+1; s++) {
                var q=center.relative(side,s);
                int x=q.getX(), y=q.getY(), z=q.getZ();
                boolean wall=s<lo || s>hi;
                if (portal && wall) continue;
                b.put(x,y,z,s==0 ? SMOOTH : NETHER_BRICKS);
                for (int j=1; j<=clear; j++) {
                    Block block=!wall ? CAVE_AIR : t%5==0 ? j==2 ? CHISELED : CUT : NETHER_BRICKS;
                    b.put(x,y+j,z,block);
                }
                if (!portal) b.put(x,y+h+1,z,CUT);
                if (wall && !portal && h>=3 && t%5!=0) {
                    Direction face=s<lo ? side : side.getOpposite();
                    b.put(x,y+1,z,CUT);
                    b.put(x,y+2,z,t%4==0 ? OSSUARY.defaultBlockState() : BONES.facing(face));
                    if (h>=5) b.put(x,y+4,z,t%3==0 ? OSSUARY.defaultBlockState() : BONES.facing(face));
                }
                if (wall && !portal && h>=3 && t%6==2) {
                    b.put(x,y+3,z,CAP);
                    b.put(x,y+2,z,fringe(true));
                }
            }
            if (l.type()==Passage.PROCESSION && t-1>start && !portal && t%5==4) {
                for (int s : new int[]{-3,3}) {
                    var q=center.relative(side,s);
                    int x=q.getX(), y=q.getY(), z=q.getZ();
                    boolean damaged=Math.floorMod(seed+x+z,4)==0;
                    b.put(x,y,z,damaged ? SAND : CHISELED);
                    b.tomb(x,y+1,z,damaged ? OPEN : TOMB,d.getOpposite());
                }
            }
            if (l.type()==Passage.PROCESSION && !portal && t%5==0) {
                for (int s : new int[]{-3,3}) {
                    var q=center.relative(side,s);
                    for (int j=1; j<=h; j++) b.put(q.getX(),q.getY()+j,q.getZ(),j==2 ? CHISELED : CUT);
                    q=center.relative(side,s>0 ? 2 : -2);
                    b.put(q.getX(),q.getY()+h-1,q.getZ(),stairs(s>0 ? side : side.getOpposite(),true));
                    b.put(q.getX(),q.getY()+h,q.getZ(),CUT);
                }
                b.put(center.getX(),center.getY()+h,center.getZ(),CAP);
                b.put(center.getX(),center.getY()+h-1,center.getZ(),SpoulVine.link());
                b.put(center.getX(),center.getY()+h-2,center.getZ(),fringe(true));
            }
        }
        if (l.type()==Passage.PROCESSION) {
            for (int t : new int[]{start+1,end-1}) {
                var q=p.relative(d,t);
                int arch=Math.min(5,l.from().height()+1);
                for (int s=-3; s<=3; s++) {
                    var face=q.relative(side,s);
                    for (int j=arch+1; j<=h; j++)
                        b.put(face.getX(),q.getY()+j,face.getZ(),j==arch+1 ? s==0 ? CHISELED : CUT : NETHER_BRICKS);
                }
            }
        }
        if (l.to().room()==Room.SEALED || l.to().room()==Room.COLLAPSED) {
            // Legacy saves keep the old glass entrance. New wards are built
            // after the last pass of rubble and fungal growth.
            boolean glazed=l.to().room()==Room.SEALED;
            if (!glazed || !spiral) for (int s=0; s<2; s++) for (int j=1; j<=2; j++) {
                var q=p.relative(d,end).relative(side,s);
                b.put(q.getX(),q.getY()+j,q.getZ(),glazed ? SoulBlocks.GLASS : s==0 && j==1 ? CUT : SOUL_SAND);
                if (!glazed) {
                    q=q.relative(d.getOpposite());
                    b.put(q.getX(),q.getY()+j,q.getZ(),s+j==3 ? CAVE_AIR : j==1 ? SOUL_SAND : GRAVEL);
                }
            }
            var local=b.at(l.to().at());
            local.chest(0,1,0,glazed ? Ruins.SEALED : Ruins.CRYPT);
            if (glazed) b.guide(p.above(),l.to().at().above());
        }
        if (l.wired()) {
            boolean alarm=p.getZ()==plan.north || ((p.asLong() ^ seed)&1)==0;
            if (plan.maze!=null && plan.links.stream().filter(Link::wired).findFirst().orElseThrow()==l) alarm=true;
            new TombTraps(b.at(l.wire().below().relative(d,-9))).wire(d,alarm);
        }
    }
}
