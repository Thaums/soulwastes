package dev.thaums.soulwastes;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.LadderBlock;

import java.util.Set;

import static dev.thaums.soulwastes.CatacombPlan.*;
import static dev.thaums.soulwastes.RuinBuilder.*;
import static dev.thaums.soulwastes.SoulBlocks.*;
import static net.minecraft.world.level.block.Blocks.CAVE_AIR;
import static net.minecraft.world.level.block.Blocks.LADDER;
import static net.minecraft.world.level.block.Blocks.NETHER_BRICKS;
import static net.minecraft.world.level.block.Blocks.NETHER_BRICK_FENCE;
import static net.minecraft.world.level.block.Blocks.SOUL_SAND;

/** A balcony five blocks above the lower hall, all inside the original rock envelope. */
final class FlightGallery {
    private final RuinBuilder b;

    FlightGallery(RuinBuilder builder) { b = builder; }

    void build(CatacombPlan plan, int cell, int radius) {
        var upstairs = plan.upperExits(cell);
        var downstairs = plan.exits(cell);
        if (plan.room(cell)==Room.SHAFT) shaft(downstairs,upstairs);
        else landing(upstairs);
        for (var dir : upstairs) bridge(dir,radius,downstairs.contains(dir));
    }

    private void shaft(Set<Direction> lower, Set<Direction> upper) {
        // Leave a five-by-five opening with uninterrupted sightlines through both floors.
        for (int x=-6; x<=6; x++) for (int z=-6; z<=6; z++) {
            int a=Math.max(Math.abs(x),Math.abs(z)), d=Math.min(Math.abs(x),Math.abs(z));
            boolean wall = a==6 || a+d>=10;
            for (int y=-3; y<0; y++) b.put(x,y,z,y==-1 ? SOUL_SAND : SANDSTONE);
            b.put(x,0,z,a==3 || d==3 || a==0 ? NETHER_BRICKS : a==2 ? CUT : SANDSTONE);
            for (int y=1; y<=8; y++) {
                if (wall) b.put(x,y,z,y==4 || y==8 ? CUT : d==2 ? SMOOTH : SOUL_SAND);
                else if (y==RISE && a>=3) b.put(x,y,z,a==3 ? CUT : d<=1 ? NETHER_BRICKS : SANDSTONE);
                else b.put(x,y,z,CAVE_AIR);
            }
            b.put(x,9,z,a==3 || a==1 ? CUT : a==0 ? CHISELED : NETHER_BRICKS);
        }
        for (var dir : Direction.Plane.HORIZONTAL) {
            doorway(dir,0,lower.contains(dir));
            doorway(dir,RISE,upper.contains(dir));
        }
        for (int sx : new int[]{-1,1}) for (int sz : new int[]{-1,1}) {
            int x=4*sx, z=4*sz;
            // Tall carved buttresses, skirted by paired lights and broken rails.
            for (int y=1; y<=8; y++) b.put(x,y,z,y==2 || y==7 ? CHISELED : y==4 || y==6 ? CUT : SMOOTH);
            b.put(3*sx,4,3*sz,CHISELED);
            b.put(3*sx,6,3*sz,WALL);
            b.put(3*sx,9,3*sz,CAP);
            b.put(3*sx,8,3*sz,fringe(true));
            b.put(3*sx,5,z,CAP);
            b.put(3*sx,4,z,SpoulVine.link());
            b.put(3*sx,3,z,fringe(true));
            if (sx==sz) {
                // Ladders and their backing piers are in the same x column.
                var ladder = LADDER.defaultBlockState().setValue(LadderBlock.FACING,sz>0 ? Direction.NORTH : Direction.SOUTH);
                for (int y=1; y<=RISE; y++) b.put(x,y,3*sz,ladder);
                b.put(x,6,z,CHISELED);
            } else {
                b.put(x,6,3*sz,SLAB);
                b.put(3*sx,6,z,SHROOM);
            }
        }
    }

    private void doorway(Direction dir, int floor, boolean open) {
        var side = dir.getClockWise();
        for (int s=-2; s<=2; s++) {
            int x=6*dir.getStepX()+s*side.getStepX(), z=6*dir.getStepZ()+s*side.getStepZ();
            if (open && Math.abs(s)<2) {
                for (int y=1; y<=3; y++) b.put(x,floor+y,z,CAVE_AIR);
            } else {
                x-=dir.getStepX();
                z-=dir.getStepZ();
                if (Math.abs(s)==2) {
                    for (int y=1; y<=3; y++) b.put(x,floor+y,z,y==2 ? CHISELED : NETHER_BRICKS);
                } else {
                    b.put(x,floor+1,z,SLAB);
                    b.put(x,floor+3,z,stairs(dir,true));
                    if (s==0) b.put(x,floor+2,z,CHISELED);
                }
            }
        }
    }

    private void landing(Set<Direction> exits) {
        for (int x=-3; x<=3; x++) for (int z=-3; z<=3; z++) {
            int a = Math.max(Math.abs(x),Math.abs(z));
            b.put(x,RISE,z,a==0 ? CHISELED : a==2 ? NETHER_BRICKS : SANDSTONE);
            for (int y=6; y<=8; y++) b.put(x,y,z,a==3 ? y==7 ? CUT : NETHER_BRICKS : CAVE_AIR);
            b.put(x,9,z,a==1 ? SMOOTH : SANDSTONE);
            if (Math.abs(x)==2 && Math.abs(z)==2) {
                // Keep all five blocks of turning space clear below the vines.
                b.put(x,9,z,CAP);
                b.put(x,8,z,fringe(true));
            }
        }
        for (var dir : Direction.Plane.HORIZONTAL) if (!exits.contains(dir))
            b.put(3*dir.getStepX(),7,3*dir.getStepZ(),CHISELED);
    }

    private void bridge(Direction dir, int radius, boolean paired) {
        var side = dir.getClockWise();
        for (int t=radius; t<=STRIDE/2; t++) for (int s=-3; s<=3; s++) {
            int x=t*dir.getStepX()+s*side.getStepX(), z=t*dir.getStepZ()+s*side.getStepZ();
            int a = Math.abs(s);
            boolean pier = t==radius || t==8;
            // Preserve the anchor of the pendant below a shared floor.
            if (!(paired && a==0 && (t==5 || t==10)))
                b.put(x,RISE,z,a==2 ? CUT : pier ? NETHER_BRICKS : a==0 ? SANDSTONE : SOUL_SAND);
            for (int y=6; y<=8; y++) {
                if (a==3) b.put(x,y,z,y==7 ? NETHER_BRICKS : SOUL_SAND);
                else if (a==2 && pier) b.put(x,y,z,y==7 ? CHISELED : SMOOTH);
                else if (a==2 && t==10) b.put(x,y,z,y==7 ? NETHER_BRICK_FENCE : CUT);
                else b.put(x,y,z,CAVE_AIR);
            }
            b.put(x,9,z,pier ? CUT : SANDSTONE);
            if (a==2 && t==9) {
                b.put(x,9,z,CAP);
                b.put(x,8,z,fringe(true));
            }
        }
    }
}
