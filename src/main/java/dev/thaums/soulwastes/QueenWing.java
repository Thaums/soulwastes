package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.levelgen.structure.Structure.GenerationContext;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

import static dev.thaums.soulwastes.RuinBuilder.fringe;
import static dev.thaums.soulwastes.SoulBlocks.*;
import static net.minecraft.world.level.block.Blocks.CANDLE;
import static net.minecraft.world.level.block.Blocks.CAVE_AIR;
import static net.minecraft.world.level.block.Blocks.NETHER_BRICKS;

/** One circuit. The carver, the Queen and her returning brood use the same
 * doorways. Coordinates start at the paving below the Queen's spawn. */
final class QueenWing {
    static final int RADIUS=11, WIDTH=32, DEPTH=36;
    static final int EXTENSION=39+QueenChamber.OFFSET+WIDTH+RADIUS-48;

    enum Vault {
        NURSERY(0,0,0), RELIQUARY(WIDTH,0,5), GARDEN(WIDTH,-DEPTH,-4), CHOIR(0,-DEPTH,6);

        final int x,z,sill; // floor of the tunnel to the next vault
        Vault(int x,int z,int sill) { this.x=x; this.z=z; this.sill=sill; }
        static final Vault[] RING=values();
        Vault next() { return RING[(ordinal()+1)%RING.length]; }
        Vault previous() { return RING[(ordinal()+RING.length-1)%RING.length]; }
        int passage(Vault other) { return next()==other ? sill : other.sill; }
        Vec3 center(Vec3 nest) { return nest.add(x,0,z); }
        Vec3 lane(Vec3 nest,Vault other) { return center(nest).add(0,passage(other)+1,0); }
    }

    static boolean fits(GenerationContext ctx,BlockPos base,DeepPlan plan) {
        var start=base.offset(QueenChamber.landing(plan)).east(QueenChamber.OFFSET);
        // The three sunken vaults share a foundation below the deep galleries.
        // Sample the footprint in one batch, without requesting adjacent chunks.
        var rock=RuinSite.terrain(ctx,start.getX()+WIDTH/2,start.getZ()-DEPTH/2);
        if (!rock.solid(DEPTH/2+RADIUS,base.getY()-3,base.getY()+10)) return false;
        int top=start.getY()+QueenChamber.HEIGHT;
        return top<31 || RuinSite.terrain(ctx,start.getX(),start.getZ()).solid(RADIUS,31,top+1);
    }

    static void build(RuinBuilder shaft,int deck) {
        var wing=shaft.at(new BlockPos(QueenChamber.OFFSET,0,0));
        for (var v : Vault.RING) {
            if (!wing.intersects(v.x,v.z,RADIUS)) continue;
            // Sink the outer rooms so even the highest gallery has a full
            // vault beneath the lava sea. Keep the landing flush at the gate.
            boolean entry=v==Vault.NURSERY;
            vault(wing.at(new BlockPos(v.x,0,v.z)),v,entry ? 0 : -deck-2,entry ? QueenChamber.HEIGHT : 22-deck);
        }
        for (var v : Vault.RING) tunnel(wing,v);
    }

    private static boolean lamp(Vault v,int a,int t,int d) {
        return d==5 && t==3 || a==3 && t==3 || v==Vault.GARDEN && d==6 && t>=4;
    }

    private static void vault(RuinBuilder room,Vault v,int floor,int crown) {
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
                    room.put(x,y,z,(v==Vault.RELIQUARY || h%5==2 ? OSSUARY : BONES).facing(face));
                else if (d==9) room.put(x,y,z,NETHER_BRICKS);
                else if (d==8 && t==5) room.put(x,y,z,h%5==1 ? CHISELED : CUT);
                else if (d==8 && h%5==0 && (v==Vault.CHOIR || t>=3)) room.put(x,y,z,CUT);
                else room.put(x,y,z,CAVE_AIR);
            }
            if (d==8 && t==3) {
                for (int y=floor+5;y<roof;y+=5) {
                    room.put(x,y-1,z,SpoulVine.link());
                    room.put(x,y-2,z,fringe(true));
                }
            }
            if (d==7 && t==5) {
                room.put(x,floor+1,z,CHISELED);
                room.put(x,floor+2,z,STATUE.facing(face));
                room.put(x,floor+3,z,CUT);
                room.put(x,floor+4,z,CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES,3).setValue(CandleBlock.LIT,true));
                if (v==Vault.CHOIR) for (int y=floor+6;y<roof-1;y+=5) {
                    room.put(x,y-1,z,CUT);
                    room.put(x,y,z,CHISELED);
                    room.put(x,y+1,z,STATUE.facing(face));
                }
            }
            // A ring of hanging lights frames the open vertical flight lane.
            if (lamp(v,a,t,d)) {
                int drop=v==Vault.GARDEN ? 2+Math.floorMod(x+3*z,5) : a==3 ? 2 : 3;
                room.put(x,roof,z,CAP);
                for (int k=1;k<drop;k++) room.put(x,roof-k,z,SpoulVine.link());
                room.put(x,roof-drop,z,fringe(true));
            }
        }
        for (int i : new int[]{-1,1}) for (int j : new int[]{-1,1}) {
            if (v==Vault.RELIQUARY) {
                for (int k=2;k<=4;k+=2) {
                    var dir=j<0 ? Direction.SOUTH : Direction.NORTH;
                    room.tomb(k*i,floor+1,7*j,TOMB,dir);
                }
            } else if (v==Vault.GARDEN) {
                // The caps grow into the corners, clear of both flight lanes.
                int cap=floor+5+(i+1)+(j+1)/2;
                for (int y=floor+1;y<cap;y++) room.put(6*i,y,6*j,STEM);
                for (int u=4;u<=7;u++) for (int w=4;w<=7;w++) {
                    if (u+w<10 || u+w>13) continue;
                    int x=i*u, z=j*w;
                    room.put(x,cap,z,CAP);
                    if (u+w==10) room.put(x,cap-1,z,fringe(true));
                    if ((u+w)%2==1) room.put(x,cap+1,z,SHROOM);
                    room.put(x,floor,z,ROOTED);
                    if (u+w==11 || u==4) room.put(x,floor+1,z,SHROOM);
                }
            }
        }
        clutches(room,v,floor,crown);
    }

    private static void clutches(RuinBuilder room,Vault v,int floor,int crown) {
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
            if (v==Vault.RELIQUARY && Math.abs(z)==6 && (Math.abs(x)==2 || Math.abs(x)==4)) continue;
            if (v==Vault.GARDEN && Math.abs(x)+Math.abs(z)>=10) continue;
            ground.add(new BlockPos(x,floor+1,z));
        }
        spread(room,random,ground,Direction.UP,3+random.nextInt(2));
        spread(room,random,ceiling,Direction.DOWN,2+random.nextInt(2));

        // Use the two walls opposite the tunnels. Leave the vines, ledges,
        // gate and recessed skeletal remains intact.
        for (var neighbour : new Vault[]{v.next(),v.previous()}) {
            int dx=Integer.signum(neighbour.x-v.x), dz=Integer.signum(neighbour.z-v.z);
            var face=dx!=0 ? (dx>0 ? Direction.EAST : Direction.WEST)
                    : (dz>0 ? Direction.SOUTH : Direction.NORTH);
            var wall=new ArrayList<BlockPos>();
            for (int h=2;h<=crown-floor-5;h++) for (int t=-4;t<=4;t++) {
                if (v==Vault.NURSERY && dx==1 && h<=4 && Math.abs(t)<=2) continue;
                if (h%5==0 && (v==Vault.CHOIR || Math.abs(t)>=3)) continue;
                if (h%5==4 && t!=0 && v!=Vault.RELIQUARY) continue;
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
                }
            }
            // Leave a ragged gap between neighbouring patches.
            edge.clear();
        }
    }

    private static void tunnel(RuinBuilder wing,Vault from) {
        var to=from.next();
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
                    int h=from.sill+y;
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
