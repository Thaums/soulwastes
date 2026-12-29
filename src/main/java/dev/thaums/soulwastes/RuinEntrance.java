package dev.thaums.soulwastes;

import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

import static dev.thaums.soulwastes.RuinBuilder.*;
import static dev.thaums.soulwastes.SoulBlocks.*;
import static dev.thaums.soulwastes.SoulBlocks.SANDSTONE;
import static net.minecraft.world.level.block.Blocks.CAVE_AIR;
import static net.minecraft.world.level.block.Blocks.NETHER_BRICKS;
import static net.minecraft.world.level.block.Blocks.SOUL_SAND;

/** The open ruins share a carved base, a frieze and broken sandstone corbels.
 * Roll the entire design on every visit, even when only one corner is in this chunk. */
final class RuinEntrance {
    private final RuinBuilder b;
    private final RandomSource random;

    RuinEntrance(RuinBuilder builder, long seed) {
        b = builder;
        random = RandomSource.create(seed);
    }

    void build(Ruins.Kind kind, int extra) {
        boolean shrine = kind == Ruins.Kind.SHRINE;
        int radius = shrine ? 4 : 5;
        for (int x=-radius-1; x<=radius+1; x++) for (int z=-radius-1; z<=radius+1; z++) {
            int a = Math.max(Math.abs(x), Math.abs(z));
            int d = x*x + z*z;
            boolean approach = !shrine && Math.abs(x)<=2 && z<0;
            if (!approach && a>radius-1 && d>radius*radius+random.nextInt(12)) continue;
            boolean rubble = a>=radius && !approach;
            var floor = random.nextInt(6)==0 ? SANDSTONE : SOUL_SAND;
            boolean chip = rubble && random.nextInt(5)==0;
            boolean tuft = !approach && random.nextInt(shrine ? 6 : 11)==0;
            // Leave some of the original slope between the fragments.
            if (rubble && b.solid(x,1,z) && b.solid(x,2,z)) continue;
            for (int y=1; y<=(rubble ? 3 : 6); y++) b.put(x,y,z,CAVE_AIR);
            for (int y=-1; y>=-8 && !b.solid(x,y,z); y--) b.put(x,y,z,SANDSTONE);
            b.put(x,0,z,floor);
            if (chip) b.put(x,1,z,SLAB);
            else if (tuft) b.put(x,1,z,SHROOM);
        }
        if (shrine) shrine();
        else {
            descent(extra);
            gateway(kind == Ruins.Kind.CATACOMBS);
        }
    }

    private void post(int x, int z, int height) {
        b.put(x,-1,z,SANDSTONE);
        b.put(x,0,z,CUT);
        for (int y=1; y<=height; y++)
            b.put(x,y,z,y==1 ? SMOOTH : y==2 ? CHISELED : SANDSTONE);
    }

    private static Direction outward(int side) {
        return side<0 ? Direction.WEST : Direction.EAST;
    }

    private void support(int x, int z) {
        for (int y=0; y>=-3 && !b.solid(x,y,z); y--) b.put(x,y,z,SANDSTONE);
    }

    private void gateway(boolean catacombs) {
        int damaged = random.nextBoolean() ? 1 : -1;
        for (int side : new int[]{-1,1}) {
            Direction face = outward(side);
            int x = 4*side;
            int height = catacombs || side!=damaged ? 4 : 3;
            post(x,-4,height);
            support(x,-5);
            support(x+side,-4);
            b.put(x,1,-5,stairs(Direction.SOUTH,false));
            b.put(x+side,1,-4,SLAB);
            b.put(x,height+1,-4,stairs(face.getOpposite(),false));
            b.put(x-side,height,-4,stairs(face,true));
            b.put(x-side,height+1,-4,SANDSTONE);
            b.put(x-2*side,height+1,-4,SLAB);
            b.put(x-2*side,height,-4,fringe(true));

            // The lower arch descends with the stair. Its two shoulders are
            // worn independently, with part of the crown missing at one end.
            post(side*2,-3,side==damaged ? 2 : 3);
            b.put(side*2,side==damaged ? 3 : 4,-3,SLAB);
            post(side*2,-1,2);
            b.put(side*2,3,-1,stairs(face.getOpposite(),false));
            b.put(side,2,-1,stairs(face,true));
            b.put(side,3,-1,side==damaged ? SLAB : SANDSTONE);
            for (int z=-2; z<=1; z++) {
                if (z==-1) continue;
                b.put(side*2,1,z,z==-2 || side!=damaged ? SLAB : SANDSTONE);
            }
            b.put(side*2,1,2,SHROOM);
            if (catacombs) {
                post(x,3,side==damaged ? 2 : 3);
                b.put(x,side==damaged ? 3 : 4,3,SLAB);
                b.put(x-side,1,3,stairs(face,false));
            }
        }
        b.put(0,3,-1,SANDSTONE);
        b.put(0,4,-1,SLAB);
        b.put(0,2,-1,fringe(false));
        for (int x=-1; x<=1; x++) b.put(x,1,0,SANDSTONE);
    }

    private void shrine() {
        int side = random.nextBoolean() ? 1 : -1;
        int back = random.nextBoolean() ? 1 : -1;
        for (int sign : new int[]{-1,1}) {
            int x = 3*side, z = 2*sign*back;
            int h = sign>0 ? 4 : 3;
            post(x,z,h);
            b.put(x,1,z+sign*back,SLAB);
            b.put(x-side,1,z,stairs(outward(side),false));
            b.put(x,h+1,z,SLAB);
            b.put(x-side,h,z,stairs(outward(side),true));
            b.put(x-side,h+1,z,SANDSTONE);
            b.put(x-2*side,h+1,z,sign>0 ? SLAB : CAP);
            b.put(x-2*side,h,z,fringe(sign<0));
            if (sign>0) {
                b.put(x,3,z-sign*back,CAP);
                b.put(x,2,z-sign*back,fringe(false));
                b.put(x,4,z-sign*back,SHROOM);
            }
        }
        // The far pair has toppled. A few courses lie half buried in the sand.
        post(-2*side,-3*back,2);
        b.put(-2*side,3,-3*back,SLAB);
        b.put(-2*side,1,-2*back,CAP);
        b.put(-2*side,2,-2*back,SHROOM);
        b.put(-2*side,1,2*back,CHISELED);
        b.put(-2*side,2,2*back,SLAB);
        b.put(-side,1,2*back,stairs(outward(-side),false));
        b.put(-3*side,1,2*back,SLAB);
        b.put(-2*side,1,3*back,SHROOM);
        int x = random.nextBoolean() ? 5 : -5, z = random.nextInt(7)-3;
        for (int i=-1; i<=1; i++) for (int j=-1; j<=1; j++) {
            for (int y=-3; y<=0; y++) b.put(x+i,y,z+j,y==-3 ? SANDSTONE : SOUL_SAND);
            b.put(x+i,1,z+j,CAVE_AIR);
            b.put(x+i,2,z+j,CAVE_AIR);
        }
        b.chest(x,-2,z,Ruins.REMAINS);
    }

    // Seven broad treads, a landing, then nine treads back along the east wall.
    // The return flight straddles the eastern passage, leaving an arch below it.
    private void descent(int extra) {
        int floor = FLOOR-extra;
        for (int x=-2; x<=5; x++) for (int z=-6; z<=6; z++) {
            for (int y=-8-extra; y<0; y++) b.put(x,y,z,SANDSTONE);
            if (x<=2 && z>=-3 && z<=1) b.put(x,0,z,SANDSTONE);
        }
        for (int z=-3; z<=3; z++) {
            int y = -3-z;
            for (int x=-1; x<=1; x++) {
                b.put(x,y,z,stairs(Direction.NORTH,false));
                for (int j=y+1; j<=Math.min(z>=1 ? -1 : 0,y+5); j++) b.put(x,j,z,CAVE_AIR);
            }
            for (int x : new int[]{-2,2}) {
                for (int j=y; j<0 && j<=y+5; j++)
                    b.put(x,j,z,j==y+2 && z%3==0 ? CHISELED : z%3==0 ? CUT : SOUL_SAND);
            }
        }
        int landing = -7;
        landing(landing,4);
        // Each extra pair returns to the same side of the stairwell. Keep
        // both straight runs between four and eight treads for headroom.
        for (int left=extra; left>0;) {
            int length = flightLength(left);
            for (int i=0; i<length; i++) {
                for (int x=3; x<=4; x++) tread(x,landing-i,3-i,Direction.SOUTH);
                for (int x=-1; x<=1; x++) tread(x,landing-length-i,4-length+i,Direction.NORTH);
            }
            landing(landing-length,2-length);
            landing -= 2*length;
            left -= 2*length;
            landing(landing,4);
        }
        for (int z=3; z>=-5; z--) {
            int y = z-10-extra;
            for (int x=3; x<=4; x++) {
                for (int j=floor+1; j<y; j++) {
                    if (Math.abs(z)<=1 && j<=floor+4) continue;
                    b.put(x,j,z,j==floor+2 ? CHISELED : CUT);
                }
                tread(x,y,z,Direction.SOUTH);
            }
        }
        // The foot of the stairs meets the north aisle, behind the pillar.
        for (int x=2; x<=4; x++) for (int y=floor+1; y<=floor+4; y++) b.put(x,y,-6,CAVE_AIR);
    }

    static int flightLength(int remaining) {
        if (remaining<8 || remaining%2!=0) throw new IllegalArgumentException("Invalid stair depth " + remaining);
        int pairs = (remaining+15)/16;
        return remaining/(2*pairs);
    }

    private void tread(int x, int y, int z, Direction up) {
        b.put(x,y,z,stairs(up,false));
        for (int j=1; j<=4; j++) b.put(x,y+j,z,CAVE_AIR);
    }

    private void landing(int y, int startZ) {
        for (int x=-1; x<=4; x++) for (int z=startZ; z<=startZ+1; z++) {
            b.put(x,y,z,z==startZ+1 || x==2 ? NETHER_BRICKS : CUT);
            for (int j=1; j<=4; j++) b.put(x,y+j,z,CAVE_AIR);
        }
        for (int x : new int[]{0,4}) {
            b.put(x,y+5,startZ+1,CAP);
            b.put(x,y+4,startZ+1,fringe(true));
        }
    }
}
