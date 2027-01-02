package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

import static dev.thaums.soulwastes.RuinBuilder.fringe;
import static dev.thaums.soulwastes.SoulBlocks.*;
import static net.minecraft.world.level.block.Blocks.CAVE_AIR;
import static net.minecraft.world.level.block.Blocks.NETHER_BRICKS;

/** The carver, the Queen and her returning brood use the same
 * doorways. Coordinates start at the paving below the Queen's spawn. */
final class QueenWing {
    static final int RADIUS=11, WIDTH=32, DEPTH=36;
    static final int EXTENSION=39+QueenChamber.OFFSET+WIDTH+RADIUS-48;

    static final int SPAN=28;
    enum Vault {
        NURSERY(0,0,0), RELIQUARY(WIDTH,0,5), GARDEN(WIDTH,-DEPTH,-4), CHOIR(0,-DEPTH,6),
        // Keep the four original ordinals for existing Queens. The eight
        // perimeter rooms run clockwise, with four spokes from the nursery.
        HEART(0,0,0), WEST(-SPAN,0,7), NW(-SPAN,-SPAN,1), NORTH(0,-SPAN,6),
        NE(SPAN,-SPAN,0), EAST(SPAN,0,5), SE(SPAN,SPAN,2), SOUTH(0,SPAN,7), SW(-SPAN,SPAN,1);

        final int x,z,sill; // floor of the tunnel to the next vault
        Vault(int x,int z,int sill) { this.x=x; this.z=z; this.sill=sill; }
        static final Vault[] RING={NURSERY,RELIQUARY,GARDEN,CHOIR};
        static final Vault[] SANCTUM={HEART,WEST,NW,NORTH,NE,EAST,SE,SOUTH,SW};
        static final Vault[] PERIMETER={WEST,NW,NORTH,NE,EAST,SE,SOUTH,SW};
        boolean central() { return ordinal()>=HEART.ordinal(); }
        Vault[] rooms() { return central() ? SANCTUM : RING; }
        private Vault around(int step) {
            if (!central()) return RING[Math.floorMod(ordinal()+step,RING.length)];
            return PERIMETER[Math.floorMod(ordinal()-WEST.ordinal()+step,PERIMETER.length)];
        }
        Vault next() { return around(1); }
        Vault previous() { return around(-1); }
        // Ward ambience probes hundreds of points per tick. Reuse the
        // connections instead of rebuilding a list for each tunnel check.
        private static final List<List<Vault>> EXITS=java.util.Arrays.stream(values()).map(Vault::connections).toList();
        List<Vault> exits() { return EXITS.get(ordinal()); }
        private List<Vault> connections() {
            if (this==HEART) return List.of(WEST,NORTH,EAST,SOUTH);
            if (central() && (x==0 || z==0)) return List.of(next(),previous(),HEART);
            return List.of(next(),previous());
        }
        int passage(Vault other) {
            if (this==HEART || other==HEART) return switch (this==HEART ? other : this) {
                case WEST -> 4;
                case NORTH -> 0;
                case EAST -> 7;
                case SOUTH -> 3;
                default -> throw new IllegalArgumentException("No radial shaft");
            };
            return next()==other ? sill : other.sill;
        }
        Vec3 center(Vec3 nest) { return nest.add(x,0,z); }
        Vec3 lane(Vec3 nest,Vault other) { return center(nest).add(0,passage(other)+1,0); }
    }

    static void sanctum(RuinBuilder b,int landing,CryptLayout layout) {
        for (var v : Vault.SANCTUM) {
            if (b.intersects(v.x,v.z,RADIUS))
                vault(b.at(new BlockPos(v.x,0,v.z)),v,0,22,layout.shaft());
        }
        for (var v : Vault.PERIMETER) tunnel(b,v,v.next());
        for (var v : Vault.HEART.exits()) tunnel(b,Vault.HEART,v);
        var gate=b.at(layout.landing(landing)).facing(layout.shaftFacing());
        if (gate.intersects(10,0,6)) {
            QueenChamber.gate(gate,RADIUS);
            // Cut through any projecting ledges just inside the vault.
            for (int z=-1;z<=1;z++) for (int j=1;j<=3;j++) gate.put(QueenChamber.OFFSET-8,j,z,CAVE_AIR);
        }
        b.brood(BlockPos.ZERO.above(2),QueenChamber.HEIGHT,layout.gate(landing));
    }

    static void build(RuinBuilder shaft,int deck) {
        var wing=shaft.at(new BlockPos(QueenChamber.OFFSET,0,0));
        for (var v : Vault.RING) {
            if (!wing.intersects(v.x,v.z,RADIUS)) continue;
            // Sink the outer rooms so even the highest gallery has a full
            // vault beneath the lava sea. Keep the landing flush at the gate.
            boolean entry=v==Vault.NURSERY;
            vault(wing.at(new BlockPos(v.x,0,v.z)),v,entry ? 0 : -deck-2,entry ? QueenChamber.HEIGHT : 22-deck,null);
        }
        for (var v : Vault.RING) tunnel(wing,v,v.next());
    }

    private static boolean garden(Vault v) { return v==Vault.GARDEN || v==Vault.NW || v==Vault.SE; }
    private static boolean choir(Vault v) { return v==Vault.CHOIR || v==Vault.NE || v==Vault.WEST || v==Vault.HEART; }
    private static boolean reliquary(Vault v) { return v==Vault.RELIQUARY || v==Vault.SW || v==Vault.EAST; }

    private static boolean lamp(Vault v,int a,int t,int d) {
        return d==5 && t==3 || a==3 && t==3 || garden(v) && d==6 && t>=4;
    }

    private record Seat(BlockPos at,Direction facing,int regalia) {}

    // Four blocks of fill at the shallowest point. Both interfaces are
    // reconstructed from the room seed even when a chunk clips a mound.
    private static final class Hoard {
        final Direction bank;
        final List<Seat> nobles=new ArrayList<>(8);
        final Set<BlockPos> reserved=new HashSet<>();
        final int[][] surface=new int[15][15];
        final int[][] bones=new int[15][15];

        Hoard(RuinBuilder room,Vault v) {
            var random=room.random(0x484f415244L);
            for (int[] row : surface) java.util.Arrays.fill(row,-1);
            for (int[] row : bones) java.util.Arrays.fill(row,-3);
            for (int sx : new int[]{-1,1}) for (int sz : new int[]{-1,1}) {
                mound(bones,sx*(2+random.nextInt(4)),sz*(2+random.nextInt(4)),-2,2+random.nextDouble());
                mound(surface,sx*(3+random.nextInt(4)),sz*(3+random.nextInt(4)),2,1.5+random.nextDouble()*.6);
            }
            for (int x=-7;x<=7;x++) for (int z=-7;z<=7;z++) {
                int a=Math.max(Math.abs(x),Math.abs(z)), t=Math.min(Math.abs(x),Math.abs(z));
                // Leave a shallow, sunken landing between the four banks.
                if (a<=1) {
                    bones[x+7][z+7]=-3;
                    surface[x+7][z+7]=-1;
                    continue;
                }
                int top=Math.max(top(x,z),bones[x+7][z+7]+2);
                // Keep the low flights clear and seats level beneath fixed furnishings.
                if (t<=2) top=Math.min(top,0);
                if (a==7 && t==5 || garden(v) && a+t>=10
                        || reliquary(v) && Math.abs(z)>=6 && (Math.abs(x)==2 || Math.abs(x)==4)) top=0;
                surface[x+7][z+7]=top;
            }

            // Level a small patch on the shoulder of one bank. It stays
            // between the seats, outside the Queen's central landing.
            bank=Direction.from2DDataValue(room.random(0x4e4f424c45L).nextInt(4));
            for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) {
                var tile=BlockPos.ZERO.relative(bank,4).offset(x,0,z);
                surface[tile.getX()+7][tile.getZ()+7]=0;
                reserved.add(tile.above());
            }

            // Plan before writing any columns so seats crossing a chunk boundary
            // have the same floor on both sides. Keep the low passages clear.
            var seats=room.random(0x42555249414cL);
            var crowns=room.random(0x43524f574eL);
            int first=crowns.nextInt(8), second=(first+1+crowns.nextInt(7))%8;
            for (int sx : new int[]{-1,1}) for (int sz : new int[]{-1,1}) {
                for (int side=0;side<2;side++) {
                    int x=(side==0 ? 4+seats.nextInt(2) : 2+seats.nextInt(2))*sx;
                    int z=(side==0 ? 2+seats.nextInt(2) : 4+seats.nextInt(2))*sz;
                    // Keep the two footprints in this quadrant separate.
                    if (side==0 && Math.abs(z)==3) x=5*sx;
                    if (side==1 && Math.abs(x)==3) z=5*sz;
                    var facing=side==0 ? sx<0 ? Direction.EAST : Direction.WEST
                            : sz<0 ? Direction.SOUTH : Direction.NORTH;
                    int seat=nobles.size();
                    seat(x,z,facing,seat==first || seat==second ? Draugr.CROWNED : Draugr.NOBLE);
                }
            }
        }

        private void seat(int x,int z,Direction face,int regalia) {
            // The sword now rests across the feet, on the tile directly ahead.
            var base=new BlockPos(x,0,z);
            var tiles=List.of(base,base.relative(face));
            int height=top(x,z);
            for (var p : tiles) {
                if (Math.min(Math.abs(p.getX()),Math.abs(p.getZ()))<=2) height=Math.min(height,0);
                height=Math.max(height,bones[p.getX()+7][p.getZ()+7]+2);
            }
            nobles.add(new Seat(base.atY(height+1),face,regalia));
            for (var p : tiles) {
                surface[p.getX()+7][p.getZ()+7]=height;
                reserved.add(p.atY(height+1));
            }
        }

        private static void mound(int[][] heights,int cx,int cz,int peak,double width) {
            for (int x=-7;x<=7;x++) for (int z=-7;z<=7;z++) {
                int h=peak-(int)(Math.hypot(x-cx,z-cz)/width);
                heights[x+7][z+7]=Math.max(heights[x+7][z+7],h);
            }
        }

        int top(int x,int z) { return surface[x+7][z+7]; }

        void column(RuinBuilder room,int x,int z,int d) {
            // Continue the unbroken Queen's seal under and around the lowered bed.
            room.put(x,-5,z,WARD_STONE);
            if (d==8) {
                for (int y=-4;y<-1;y++) room.put(x,y,z,WARD_STONE);
                return;
            }
            for (int y=-4;y<=top(x,z);y++)
                room.put(x,y,z,y<=bones[x+7][z+7] ? BONE_PILE : COINS);
            if (top(x,z)<0) room.put(x,0,z,CAVE_AIR);
        }
    }

    // The outer galleries show the human court. In the heart, the Queen looks down
    // on the transformed guardians. Keep the older four-room wing as built.
    private static FuneraryStatue galleryFigure(Vault v,int tier) {
        if (tier==0 && reliquary(v)) return DRAUGR_STATUE;
        if (!v.central()) return GOLDEN_RIPPER_STATUE;
        if (v==Vault.HEART) return tier==0 ? GOLDEN_RIPPER_STATUE : GOLDEN_HUMAN_QUEEN_STATUE;
        return tier%2==0 ? GOLDEN_HUMAN_RIPPER_STATUE : GOLDEN_HUMAN_REGENT_STATUE;
    }

    private static void vault(RuinBuilder room,Vault v,int floor,int crown,Direction shaft) {
        var hoard=v.central() ? new Hoard(room,v) : null;
        for (int x=-RADIUS;x<=RADIUS;x++) for (int z=-RADIUS;z<=RADIUS;z++) {
            if (!room.intersects(x,z,0)) continue;
            int a=Math.max(Math.abs(x),Math.abs(z)), t=Math.min(Math.abs(x),Math.abs(z));
            int d=Math.max(a,a+t-5);
            int roof=crown-1-Math.max(0,d-6);
            boolean rib=t==0 || t==5 || a==t;
            Direction face=Math.abs(x)>Math.abs(z) ? (x<0 ? Direction.EAST : Direction.WEST)
                    : (z<0 ? Direction.SOUTH : Direction.NORTH);
            for (int y=floor-1;y<=crown;y++) {
                int h=y-floor;
                if (h<0 || a==RADIUS || y==crown) room.put(x,y,z,WARD_STONE);
                else if (h==0) room.put(x,y,z,d==3 || d==7 ? CHISELED : rib ? CUT : SMOOTH);
                else if (d>9 || y>roof) room.put(x,y,z,NETHER_BRICKS);
                else if (y==roof || d==9 && (rib || h%5==0))
                    room.put(x,y,z,rib && h%5==1 ? CHISELED : rib || d==9 ? CUT : SMOOTH);
                else if (d==9 && (h%5==2 || h%5==4))
                    room.put(x,y,z,v.central() ? (h%5==2 ? GILDED_OSSUARY.defaultBlockState() : GOLDEN_SKULL.facing(face))
                            : reliquary(v) || h%5==2 ? OSSUARY.defaultBlockState() : BONES.facing(face));
                else if (d==9) room.put(x,y,z,NETHER_BRICKS);
                else if (d==8 && t==5) room.put(x,y,z,h%5==1 ? CHISELED : CUT);
                else if (d==8 && h%5==0 && (choir(v) || t>=3)) room.put(x,y,z,CUT);
                else room.put(x,y,z,CAVE_AIR);
            }
            if (hoard!=null && d<=8) hoard.column(room,x,z,d);
            if (d==8 && t==3) {
                for (int y=floor+5;y<roof;y+=5) {
                    room.put(x,y-1,z,SpoulVine.link());
                    room.put(x,y-2,z,fringe(true));
                }
            }
            if (d==7 && t==5) {
                room.put(x,floor+1,z,CHISELED);
                room.statue(x,floor+2,z,galleryFigure(v,0),face);

                if (choir(v)) for (int y=floor+6,tier=1;y<roof-3;y+=5,tier++) {
                    // The central vault has a single four-armed Regent in each corner on these tiers.
                    if (v==Vault.HEART && (y==6 || y==11)) continue;
                    room.put(x,y-1,z,CUT);
                    room.put(x,y,z,CHISELED);
                    room.statue(x,y+1,z,galleryFigure(v,tier),face);
                }
            }
            // A ring of hanging lights frames the open vertical flight lane.
            if (lamp(v,a,t,d)) {
                int drop=garden(v) ? 2+Math.floorMod(x+3*z,5) : a==3 ? 2 : 3;
                room.put(x,roof,z,CAP);
                for (int k=1;k<drop;k++) room.put(x,roof-k,z,SpoulVine.link());
                room.put(x,roof-drop,z,fringe(true));
            }
        }
        for (int i : new int[]{-1,1}) for (int j : new int[]{-1,1}) {
            if (reliquary(v)) {
                for (int k=2;k<=4;k+=2) {
                    var dir=j<0 ? Direction.SOUTH : Direction.NORTH;
                    room.tomb(k*i,floor+1,7*j,TOMB,dir);
                }
            } else if (garden(v)) {
                // The caps grow into the corners, clear of both flight lanes.
                int cap=floor+5+(i+1)+(j+1)/2;
                for (int y=floor+1;y<cap;y++) room.put(6*i,y,6*j,STEM);
                for (int u=4;u<=7;u++) for (int w=4;w<=7;w++) {
                    if (u+w<10 || u+w>13) continue;
                    int x=i*u, z=j*w;
                    room.put(x,cap,z,CAP);
                    if (u+w==10) room.put(x,cap-1,z,fringe(true));
                    if ((u+w)%2==1) room.put(x,cap+1,z,SHROOM);
                    if (!v.central()) room.put(x,floor,z,ROOTED);
                    if (u+w==11 || u==4) room.put(x,floor+1,z,SHROOM);
                }
            }
        }
        if (v==Vault.HEART) for (int i : new int[]{-1,1}) for (int j : new int[]{-1,1}) {
            for (int h : new int[]{6,11}) {
                room.put(i*6,h,j*6,CHISELED);
                room.statue(i*6,h+1,j*6,GOLDEN_REGENT_STATUE,j<0 ? Direction.SOUTH : Direction.NORTH);
                room.put(i*6,h+4,j*6,CAP);
            }
        }
        if (hoard!=null) garrison(room,hoard,v,shaft);
        clutches(room,hoard,v,floor,crown,shaft);
    }

    private static boolean gateWall(Vault v,Direction outward) {
        return v.x==outward.getStepX()*SPAN && v.z==outward.getStepZ()*SPAN;
    }

    private static void garrison(RuinBuilder room,Hoard hoard,Vault v,Direction shaft) {
        for (var seat : hoard.nobles) room.royalSentry(seat.at,seat.facing,seat.regalia);
        room.nobleRipper(BlockPos.ZERO.relative(hoard.bank,4).above(),hoard.bank.getOpposite(),new BlockPos(-v.x,0,-v.z));
        var random=room.random(0x4c45444745L);
        // Bracket the periphery, inside the tunnel cuts (radius eight).
        // The end of each ledge keys into the vertical rib at offset five.
        // The royal gate can be two tiles off axis. Leave that whole wall
        // free so a 1.9-wide responder can clear the inner lip of the seal.
        var wall=gateWall(v,shaft) ? shaft.getClockWise() : Direction.from2DDataValue(random.nextInt(4));
        for (int i=0;i<3;i++,wall=wall.getClockWise()) {
            int height=(i==0 || garden(v)) ? 10 : 5;
            int side=random.nextBoolean() ? -1 : 1;
            var anchor=BlockPos.ZERO.relative(wall,7).above(height);
            var along=wall.getClockWise();
            // Her 3.2-block hitbox sweeps into the second tile on each side.
            for (int t=3;t<=4;t++) {
                var p=anchor.relative(along,t*side);
                room.put(p.getX(),height,p.getZ(),t==3 ? CHISELED : CUT);
                if (t==4) room.put(p.getX(),height-1,p.getZ(),CUT);
            }
            room.royalSentry(anchor.relative(along,3*side).above(),wall.getOpposite(),Draugr.MARKSMAN);
        }
    }

    private static void clutches(RuinBuilder room,Hoard hoard,Vault v,int floor,int crown,Direction shaft) {
        // Rebuild the same list in every chunk clip. Only put() is clipped,
        // so a clutch can spread straight across a chunk boundary.
        var random=room.random(0x5048414e5441534dL);
        var ground=new ArrayList<BlockPos>();
        var ceiling=new ArrayList<BlockPos>();
        for (int x=-6;x<=6;x++) for (int z=-6;z<=6;z++) {
            int a=Math.max(Math.abs(x),Math.abs(z)), t=Math.min(Math.abs(x),Math.abs(z));
            int d=Math.max(a,a+t-5);
            if (d>6) continue;
            if (!lamp(v,a,t,d)) ceiling.add(new BlockPos(x,crown-2,z));
            // Keep a landing, a route in from the seal and room around the sentinels.
            if (a<3 || v==Vault.NURSERY && (x<0 && Math.abs(z)<=1 || x==-2 && Math.abs(z)==5)) continue;
            if (reliquary(v) && Math.abs(z)==6 && (Math.abs(x)==2 || Math.abs(x)==4)) continue;
            if (garden(v) && Math.abs(x)+Math.abs(z)>=10) continue;
            var tile=new BlockPos(x,(hoard==null ? floor : hoard.top(x,z))+1,z);
            if (hoard==null || !hoard.reserved.contains(tile)) ground.add(tile);
        }
        spread(room,random,ground,Direction.UP,(v.central() ? 4 : 3)+random.nextInt(2));
        spread(room,random,ceiling,Direction.DOWN,2+random.nextInt(2));

        if (v.central()) {
            // Grow beside and above the arches. Never place a sac over a
            // doorway the tunnel carver is about to cut through the rib.
            for (var face : Direction.Plane.HORIZONTAL) {
                var wall=new ArrayList<BlockPos>();
                var outward=face.getOpposite();
                boolean gate=outward==shaft && gateWall(v,outward);
                int sill=gate ? 5 : -20;
                for (var other : v.exits()) {
                    if (Integer.signum(other.x-v.x)==outward.getStepX() &&
                            Integer.signum(other.z-v.z)==outward.getStepZ()) sill=v.passage(other);
                }
                for (int h=2;h<=crown-floor-5;h++) for (int t=-4;t<=4;t++) {
                    if (h>=sill-1 && h<=sill+10) continue;
                    if (h%5==0 && (choir(v) || Math.abs(t)>=3)) continue;
                    if (h%5==4 && t!=0 || Math.abs(t)==3 && h%5>=3) continue;
                    wall.add(BlockPos.ZERO.relative(outward,8).relative(face.getClockWise(),t).above(h+floor));
                }
                spread(room,random,wall,face,1+random.nextInt(2));
            }
            return;
        }
        // Use the two walls opposite the tunnels. Leave the vines, ledges,
        // gate and recessed skeletal remains intact.
        for (var neighbour : new Vault[]{v.next(),v.previous()}) {
            int dx=Integer.signum(neighbour.x-v.x), dz=Integer.signum(neighbour.z-v.z);
            var face=dx!=0 ? (dx>0 ? Direction.EAST : Direction.WEST)
                    : (dz>0 ? Direction.SOUTH : Direction.NORTH);
            var wall=new ArrayList<BlockPos>();
            for (int h=2;h<=crown-floor-5;h++) for (int t=-4;t<=4;t++) {
                if (v==Vault.NURSERY && dx==1 && h<=4 && Math.abs(t)<=2) continue;
                if (h%5==0 && (choir(v) || Math.abs(t)>=3)) continue;
                if (h%5==4 && t!=0 && !reliquary(v)) continue;
                if (Math.abs(t)==3 && h%5>=3) continue;
                wall.add(new BlockPos(-8*dx+t*dz,floor+h,-8*dz+t*dx));
            }
            spread(room,random,wall,face,2+random.nextInt(2));
        }
    }

    private static void spread(RuinBuilder room,RandomSource random,List<BlockPos> free,Direction face,int patches) {
        var edge=new ArrayList<BlockPos>();
        for (int i=0;i<patches && !free.isEmpty();i++) {
            edge.add(free.remove(random.nextInt(free.size())));
            int size=8+random.nextInt(9);
            while (size-->0 && !edge.isEmpty()) {
                var p=edge.remove(random.nextInt(edge.size()));
                room.put(p.getX(),p.getY(),p.getZ(),EGG.facing(face));
                for (var step : Direction.values()) {
                    if (step.getAxis()==face.getAxis()) continue;
                    var next=p.relative(step);
                    if (free.remove(next)) edge.add(next);
                    else if (face==Direction.UP) {
                        if (free.remove(next.above())) edge.add(next.above());
                        else if (free.remove(next.below())) edge.add(next.below());
                    }
                }
            }
            // Leave a ragged gap between neighbouring patches.
            edge.clear();
        }
    }

    static boolean contains(boolean central,int deck,int x,int y,int z) {
        for (var v : central ? Vault.SANCTUM : Vault.RING) {
            int dx=Math.abs(x-v.x), dz=Math.abs(z-v.z);
            boolean sunk=!central && v!=Vault.NURSERY;
            int floor=central ? -4 : sunk ? -deck-2 : 0;
            int ceiling=central ? 22 : sunk ? 22-deck : QueenChamber.HEIGHT;
            if (dx<=9 && dz<=9 && dx+dz<=14 && y>floor && y<ceiling) return true;
            // The cut through the wall counts too. Don't include the galleries
            // above a low connector, or the space between diagonal rooms.
            if (dx>5 && dz>5) continue;
            for (var other : v.exits()) {
                int h=y-v.passage(other);
                if (h<1 || h>=10) continue;
                if (v.x==other.x && dx<=5 && (z-v.z)*(z-other.z)<=0
                        || v.z==other.z && dz<=5 && (x-v.x)*(x-other.x)<=0) return true;
            }
        }
        return false;
    }

    private static void tunnel(RuinBuilder wing,Vault from,Vault to) {
        int dx=Integer.signum(to.x-from.x), dz=Integer.signum(to.z-from.z);
        int length=Math.abs(to.x-from.x)+Math.abs(to.z-from.z);
        for (int i=8;i<=length-8;i++) {
            int cx=from.x+i*dx, cz=from.z+i*dz;
            if (!wing.intersects(cx,cz,6)) continue;
            int end=Math.min(i,length-i);
            boolean arch=end%4==0;
            for (int side=-6;side<=6;side++) {
                int x=cx+side*dz, z=cz-side*dx, s=Math.abs(side);
                int roof=10-Math.max(0,s-3);
                for (int y=-1;y<=10;y++) {
                    int h=from.passage(to)+y;
                    // Close the shell right up to the shell of each room.
                    if (y==10 || y==-1 || end>=RADIUS && s==6) wing.put(x,h,z,WARD_STONE);
                    else if (y==0) wing.put(x,h,z,s==4 ? CHISELED : arch || s==0 ? CUT : SMOOTH);
                    else if (s==6 || y>=roof) wing.put(x,h,z,arch ? CUT : NETHER_BRICKS);
                    else if (s==5 && arch) wing.put(x,h,z,y==1 || y==6 ? CHISELED : CUT);
                    else if (s==5 && end%4==2 && y>=5) {
                        if (y==5) wing.put(x,h,z,fringe(true));
                        else if (y==6) wing.put(x,h,z,SpoulVine.link());
                        else wing.put(x,h,z,CAP);
                    } else wing.put(x,h,z,CAVE_AIR);
                }
            }
        }
    }
}
