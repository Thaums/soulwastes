package dev.thaums.soulwastes;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.properties.Half;

import static net.minecraft.world.level.block.Blocks.*;
import static dev.thaums.soulwastes.SoulBlocks.CHISELED;
import static dev.thaums.soulwastes.SoulBlocks.CUT;

/** Local floor coordinates. The lock, sensor, delay and output are independent
 * blocks. Removing a repeater or silencing a bell works without a special tool. */
final class TombTraps {
    private final RuinBuilder b;
    TombTraps(RuinBuilder builder) { b = builder; }

    enum Output { BELL, GRAVE, POISON }

    void lock(int x, int z, int sign, Output output) {
        Direction back = sign<0 ? Direction.EAST : Direction.WEST;
        b.put(x,0,z,REDSTONE_BLOCK);
        b.put(x+sign,0,z,OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING,back));
        b.put(x+2*sign,-1,z,CUT);
        b.put(x+2*sign,0,z,REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING,back)
                .setValue(RepeaterBlock.DELAY,3));
        b.put(x+3*sign,0,z,CHISELED);
        switch (output) {
            case BELL -> b.put(x+3*sign,1,z,BELL);
            case GRAVE -> b.put(x+3*sign,1,z,SoulBlocks.SEAL);
            case POISON -> b.dispenser(x+3*sign,1,z,back,true);
        }
    }

    // At the ninth course the two side columns are recessed. The hooks
    // strongly power their backing blocks and the devices resting on top.
    void wire(Direction dir, boolean alarm) {
        Direction cross = dir.getClockWise();
        int x=9*dir.getStepX(), z=9*dir.getStepZ();
        for (var side : new Direction[]{cross,cross.getOpposite()}) {
            int dx=side.getStepX(), dz=side.getStepZ();
            b.put(x+3*dx,1,z+3*dz,CHISELED);
            b.put(x+2*dx,1,z+2*dz,TRIPWIRE_HOOK.defaultBlockState()
                    .setValue(TripWireHookBlock.FACING,side.getOpposite())
                    .setValue(TripWireHookBlock.ATTACHED,true));
            if (alarm && side==cross) b.put(x+3*dx,2,z+3*dz,BELL);
            else b.dispenser(x+3*dx,2,z+3*dz,side.getOpposite(),false);
        }
        boolean eastWest = cross.getAxis()==Direction.Axis.X;
        var wire = TRIPWIRE.defaultBlockState().setValue(TripWireBlock.ATTACHED,true)
                .setValue(TripWireBlock.EAST,eastWest).setValue(TripWireBlock.WEST,eastWest)
                .setValue(TripWireBlock.NORTH,!eastWest).setValue(TripWireBlock.SOUTH,!eastWest);
        for (int i=-1; i<=1; i++) {
            b.put(x+i*cross.getStepX(),0,z+i*cross.getStepZ(),CUT);
            b.put(x+i*cross.getStepX(),1,z+i*cross.getStepZ(),wire);
        }
    }

    // Two pressure plates in the approach open the adjacent floor leaves.
    // A separate ladder and a side crawlway remain usable after they close.
    void pit(int x, int z) {
        for (int dx=0; dx<2; dx++) {
            b.put(x+dx,0,z-1,CUT);
            b.put(x+dx,1,z-1,STONE_PRESSURE_PLATE);
            b.put(x+dx,0,z,IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF,Half.TOP)
                    .setValue(TrapDoorBlock.FACING,Direction.NORTH));
        }
    }

    // The pressure plate powers the piston via the block it sits on. Standing
    // off the plate reopens the low lintel, so a trapped player can get out.
    void gate(int x, int y, int z) {
        b.put(x,y,z,CUT);
        b.put(x,y+1,z,STONE_PRESSURE_PLATE);
        b.put(x,y,z-1,STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING,Direction.UP));
        b.put(x,y+1,z-1,CHISELED);
        b.put(x,y+2,z-1,CAVE_AIR);
        b.put(x,y+3,z-1,CAVE_AIR);
        b.put(x,y+4,z-1,CUT);
    }
}
