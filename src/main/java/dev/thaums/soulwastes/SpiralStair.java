package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;

import static dev.thaums.soulwastes.RuinBuilder.*;
import static dev.thaums.soulwastes.SoulBlocks.*;
import static net.minecraft.world.level.block.Blocks.NETHER_BRICKS;

/** A square helix around the open well. Every half-revolution gains one
 * storey, meeting the balcony on alternate sides without crossing a door. */
final class SpiralStair {
    // At the bottom and top the guards fly east-west through the landing.
    // Keep the three central treads flat for the full width of their lane.
    static BlockPos point(int turn,int flight,int step) {
        int x=Math.clamp(6-step,-3,3), z=Math.min(3,Math.min(step,12-step));
        if ((turn&1)!=0) x=-x;
        if ((turn&2)!=0) z=-z;
        return flight%2==0 ? new BlockPos(x,0,z) : new BlockPos(-x,0,-z);
    }

    private static boolean rises(int step,int gain) {
        return switch (step) {
            case 2,4,8,10 -> true;
            case 5,7 -> gain==6;
            case 6 -> gain==5;
            default -> false;
        };
    }

    static void build(RuinBuilder b,int[] decks,int turn) {
        var coping=SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP);
        for (int i=0;i<decks.length-1;i++) {
            int y=decks[i], gain=decks[i+1]-y;
            for (int step=0;step<=12;step++) {
                var p=point(turn,i,step);
                int x=p.getX(),z=p.getZ();
                boolean rise=rises(step,gain);
                if (rise) {
                    var diff=p.subtract(point(turn,i,step-1));
                    var dir=Direction.getNearest(diff,Direction.NORTH);
                    b.put(x,++y,z,stairs(dir,false));
                    // A lip under the nosing ties consecutive risers together.
                    if (y>1) b.put(x,y-1,z,coping);
                } else {
                    b.put(x,y,z,step==3 || step==9 ? CHISELED : CUT);
                }
                if (step==3 || step==9) {
                    // The corner stones cantilever from the wall of the well.
                    int dx=Integer.signum(x), dz=Integer.signum(z);
                    b.put(x+dx,y,z+dz,NETHER_BRICKS);
                    b.put(x+dx,y,z,SMOOTH);
                    b.put(x,y,z+dz,SMOOTH);
                }
            }
        }
        // Broken bridge stubs point to the landings. No part of the staircase
        // enters the central three-by-three column used by the patrols.
        for (int i=1;i<decks.length;i++) {
            int y=decks[i];
            for (int side : new int[]{-1,1}) {
                // The top turn begins below the balcony. Reserve another
                // block at its lip for a banking guard's 1.9-block span.
                if (i<decks.length-1) {
                    b.put(side*2,y,0,side<0 ? FRACTURED : CUT);
                    b.put(side*2,y,side,coping);
                }
                b.put(side*3,y,0,CHISELED);
                for (int z : new int[]{-1,1}) b.put(side*3,y,z,SMOOTH);
            }
        }
    }
}
