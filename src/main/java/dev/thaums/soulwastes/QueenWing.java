package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.levelgen.structure.Structure.GenerationContext;
import net.minecraft.world.phys.Vec3;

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
            if (d==5 && t==3 || a==3 && t==3 || v==Vault.GARDEN && d==6 && t>=4) {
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
        // Draw the same clusters in every clip. Keep the middle, the
        // sentinels, the lamps and both mouths of each vault clear.
        var random=room.random(0x5048414e5441534dL);
        for (int i : new int[]{-1,1}) for (int j : new int[]{-1,1}) {
            int x=i*(3+random.nextInt(2)), z=j*(2+random.nextInt(2));
            room.put(x,floor+1,z,EGG.facing(Direction.UP));
            room.put(x+i,floor+1,z,EGG.facing(Direction.UP));
            if (random.nextBoolean()) room.put(x,floor+1,z+j,EGG.facing(Direction.UP));
            if (random.nextBoolean()) room.put(x+i,floor+1,z-j,EGG.facing(Direction.UP));

            int a=random.nextBoolean() ? 2 : 4;
            room.put(a*i,crown-2,j,EGG.facing(Direction.DOWN));
            room.put(a*i,crown-2,j*2,EGG.facing(Direction.DOWN));
            if (random.nextBoolean()) room.put((a+1)*i,crown-2,j*2,EGG.facing(Direction.DOWN));
        }
        // Two blind walls per room. The central rib and its flanking
        // brick courses provide solid backing between the burial niches.
        for (var neighbour : new Vault[]{v.next(),v.previous()}) {
            int dx=Integer.signum(neighbour.x-v.x), dz=Integer.signum(neighbour.z-v.z);
            var face=dx!=0 ? (dx>0 ? Direction.EAST : Direction.WEST)
                    : (dz>0 ? Direction.SOUTH : Direction.NORTH);
            for (int band : new int[]{6,11,v==Vault.NURSERY ? 13 : 16}) {
                int side=random.nextBoolean() ? 1 : -1;
                int y=floor+band;
                for (int t=0;t<=2;t++) {
                    if (t==2 && random.nextBoolean()) continue;
                    room.put(-8*dx+t*side*dz,y,-8*dz+t*side*dx,EGG.facing(face));
                }
                room.put(-8*dx,y+1,-8*dz,EGG.facing(face));
            }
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
