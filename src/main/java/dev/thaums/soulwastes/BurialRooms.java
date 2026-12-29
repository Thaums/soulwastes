package dev.thaums.soulwastes;

import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.level.block.state.properties.SlabType;

import static dev.thaums.soulwastes.CatacombPlan.*;
import static dev.thaums.soulwastes.RuinBuilder.*;
import static dev.thaums.soulwastes.SoulBlocks.*;
import static dev.thaums.soulwastes.SoulBlocks.SANDSTONE;
import static dev.thaums.soulwastes.SoulBlocks.SAND;
import static dev.thaums.soulwastes.TombTraps.Output;
import static net.minecraft.world.level.block.Blocks.*;

/** Each room rolls its decoration independently of which chunks intersect it.
 * Coordinates start on the local paving, including in deep catacombs. */
final class BurialRooms {
    private final RuinBuilder b;
    private final TombTraps traps;
    private final long seed;
    private static final BlockState LEDGE = SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP);

    BurialRooms(RuinBuilder builder, long seed) {
        this.b = builder;
        this.seed = seed;
        traps = new TombTraps(b);
    }

    private static BlockState candles(int n) {
        return CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES,n).setValue(CandleBlock.LIT,true);
    }

    private static BlockState skull(Direction facing) {
        // Standing skull rotation stores the placer's yaw, looking into the niche.
        return SKELETON_SKULL.defaultBlockState().setValue(SkullBlock.ROTATION,
                RotationSegment.convertToSegment(facing.getOpposite().toYRot()));
    }

    // A roofed family tomb and an open processional gate have distinct silhouettes.
    void memorial(Ruins.Kind kind) {
        if (kind==Ruins.Kind.MAUSOLEUM) {
            for (int side : new int[]{-1,1}) {
                for (int z=-3; z<=3; z++) {
                    int x=side*4;
                    b.put(x,0,z,CUT);
                    b.put(x,1,z,SMOOTH);
                    if (z%3==0) {
                        for (int y=2; y<=4; y++) b.put(x,y,z,y==3 ? CHISELED : CUT);
                        b.put(x-side,4,z,stairs(side>0 ? Direction.EAST : Direction.WEST,true));
                    } else {
                        b.put(x,2,z,SOUL_SAND);
                        b.put(x,3,z,SoulBlocks.GLASS);
                        b.put(x,4,z,CUT);
                    }
                }
                for (int x=1; x<=3; x++) {
                    b.put(x*side,1,3,CUT);
                    b.put(x*side,2,3,x==2 ? CHISELED : NETHER_BRICKS);
                    b.put(x*side,3,3,x==2 ? SoulBlocks.GLASS : SMOOTH);
                    b.put(x*side,4,3,CUT);
                }
            }
            for (int x=-4; x<=4; x++) for (int z=-3; z<=3; z++) {
                if (x==(seed<0 ? 3 : -3) && z>=2) continue;
                b.put(x,5,z,Math.abs(x)==4 || Math.abs(z)==3 ? CUT : NETHER_BRICKS);
                if (Math.abs(x)<=2) b.put(x,6,z,Math.abs(x)==2 ? SLAB : SANDSTONE);
            }
            b.put(0,5,-3,CHISELED);
            b.put(0,4,2,fringe(true));
        } else {
            for (int sign : new int[]{-1,1}) {
                b.put(sign*4,0,0,SMOOTH);
                b.put(sign*4,1,0,CHISELED);
                b.put(sign*4,2,0,skull(Direction.NORTH));
                b.put(sign*4,0,1,CUT);
                b.put(sign*4,1,1,SLAB);
            }
        }
    }

    void mausoleum() {
        // The stairs descend down the east wall. Leave the passage from
        // the bottom landing (x=2..4, z=-6) open to the first offering.
        for (var dir : new Direction[]{Direction.WEST,Direction.SOUTH})
            loculi(dir,6,0,3,false);
        for (int x=-5; x<=2; x++) {
            if (x==-4 || x==-3 || x==0 || x==1) {
                b.put(x,4,-2,stairs(Direction.SOUTH,true));
            } else {
                for (int y=1; y<=4; y++) b.put(x,y,-2,y==2 ? CHISELED : SMOOTH);
            }
            b.put(x,5,-2,CUT);
            b.put(x,6,-2,NETHER_BRICKS);
        }
        // A stepped stone canopy with four posts and a recessed effigy.
        for (int x=-2; x<=2; x++) for (int z=0; z<=4; z++) {
            boolean edge = Math.abs(x)==2 || z==0 || z==4;
            if (Math.abs(x)==2 && (z==0 || z==4)) {
                for (int y=1; y<=4; y++) b.put(x,y,z,y==2 ? CHISELED : y==3 ? WALL : CUT);
            }
            b.put(x,5,z,edge ? LEDGE : NETHER_BRICKS.defaultBlockState());
            if (!edge) b.put(x,6,z,SLAB);
        }
        sarcophagus(0,2,false);
        for (int sign : new int[]{-1,1}) {
            b.put(sign,4,2,CAP);
            b.put(sign,3,2,fringe(true));
        }
        boolean trapped = (seed&1)==0;
        ossuary(trapped,0);
        if (trapped) {
            // A skull on the headstone conceals a second independent sensor.
            b.put(0,1,3,OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING,Direction.UP));
            b.put(0,0,4,SEAL);
        }
        // The western side is opposite the stair foot. The lit plinth and
        // the horizontal repeater can both be reached from behind the screen.
        if (trapped) traps.lock(0,-5,-1,(seed&2)==0 ? Output.GRAVE : Output.POISON);
    }

    void catacomb(CatacombPlan plan, int cell) {
        var random = RandomSource.create(seed);
        var room = plan.room(cell);
        int r = radius(room);
        if (room==Room.HALL || room==Room.SHAFT) {
            for (var dir : Direction.Plane.HORIZONTAL) {
                if (!plan.exits(cell).contains(dir)) loculi(dir,r-1,0,1,false);
                if (!plan.upperExits(cell).isEmpty() && !plan.upperExits(cell).contains(dir))
                    bay(dir,r-1,RISE+1,1);
            }
        } else if (room!=Room.NEST) {
            for (var dir : Direction.Plane.HORIZONTAL) {
                if (plan.exits(cell).contains(dir)) continue;
                if (room==Room.CRYPT || room==Room.VAULT)
                    loculi(dir,r-1,room==Room.VAULT ? -1 : 0,2,room==Room.CRYPT && random.nextInt(5)==0);
            }
        }
        furnishings(room,random);
        for (var dir : Direction.Plane.HORIZONTAL) {
            if (!plan.exits(cell).contains(dir)) continue;
            passage(dir,r,plan.upperExits(cell).contains(dir));
            // Only the lower-index end owns a tripwire. Never touch the
            // shared seam at t=10, which either half may write last.
            if (cell>neighbor(cell,dir)) continue;
            if (plan.alarmCrossing(cell,dir)) traps.wire(dir,true);
            else if (random.nextInt(10)==0) traps.wire(dir,random.nextBoolean());
        }
    }

    void deepTomb(DeepPlan.Site site) {
        if (site.room()==DeepPlan.Room.NEST) return;
        boolean vault=site.room()==DeepPlan.Room.VAULT;
        int r=site.room().radius-1;
        for (var d : Direction.Plane.HORIZONTAL) {
            if (site.exits().contains(d)) continue;
            boolean alarm=!vault && (seed+d.ordinal())%4==0;
            loculi(d,r,vault ? -1 : 0,2,alarm);
            if (!alarm) b.put(d.getStepX()*r,vault ? 1 : 2,d.getStepZ()*r,OSSUARY.facing(d.getOpposite()));
            b.put(d.getStepX()*r,vault ? 3 : 4,d.getStepZ()*r,BONES.facing(d.getOpposite()));
        }
        if (vault) {
            for (int side : new int[]{-1,1}) {
                b.put(side*4,0,3,CHISELED);
                b.put(side*4,1,3,STATUE);
            }
        } else {
            // The original treasure and observer circuits occupy the central
            // three courses. Keep damaged burials and sleepers off that line.
            int x=seed<0 ? -3 : 3;
            b.put(x,0,-3,SAND);
            b.put(x,1,-3,seed%2==0 ? CRACKED : OPEN);
            b.put(x,0,-2,SOUL_SAND);
            b.put(x,1,-2,BONES);
            b.sleeper(x,1,-2);
            b.put(-x,1,3,OVERGROWN);
            b.put(-x,1,2,SHROOM);
        }
    }

    void furnishings(Room room, RandomSource random) {
        if (room==Room.VAULT) {
            for (int x=0; x<2; x++) {
                b.put(x,0,-1,SLAB);
                b.put(x,0,1,SLAB);
            }
            traps.lock(0,0,-1,Output.BELL);
            traps.lock(1,0,1,Output.GRAVE);
        } else if (room==Room.CRYPT) {
            crypt(random);
        }
    }

    private void passage(Direction dir, int r, boolean upper) {
        var side = dir.getClockWise();
        for (int sign : new int[]{-1,1}) {
            int dx=sign*side.getStepX(), dz=sign*side.getStepZ();
            for (int t=Math.max(r,6); t<=7; t++) {
                int x=t*dir.getStepX()+2*dx, z=t*dir.getStepZ()+2*dz;
                b.put(x,1,z,LEDGE);
                b.put(x,2,z,t==7 ? skull(sign>0 ? side.getOpposite() : side)
                        : sign>0 ? candles(2) : SLAB.defaultBlockState());
                b.put(x,3,z,SLAB);
                b.put(x,4,z,NETHER_BRICKS);
                if (upper && t==7) {
                    b.put(x,6,z,CUT);
                    b.put(x,7,z,skull(sign>0 ? side.getOpposite() : side));
                    b.put(x,8,z,SLAB);
                }
            }
        }
    }

    private void crypt(RandomSource random) {
        int style=random.nextInt(3);
        if (style==0) {
            // Family vault. A pair of graves leaves a clear central aisle.
            sarcophagus(-3,0,false);
            sarcophagus(3,0,false);
            b.put(0,0,0,CHISELED);
            b.put(0,1,0,candles(4));
        } else {
            sarcophagus(0,0,true);
            if (random.nextInt(4)==0) traps.lock(0,0,random.nextBoolean() ? 1 : -1,
                    random.nextBoolean() ? Output.BELL : Output.GRAVE);
            if (style==2) ossuary(random.nextBoolean(),-3);
        }
        for (int side : new int[]{-1,1}) {
            b.put(side*3,7,side*3,CAP);
            b.put(side*3,6,side*3,fringe(true));
            b.put(side*3,1,-side*3,SHROOM);
        }
    }

    private void sarcophagus(int x, int z, boolean treasure) {
        for (int dz=-1; dz<=1; dz++) {
            for (int dx=-1; dx<=1; dx++) {
                b.put(x+dx,0,z+dz,NETHER_BRICKS);
                b.put(x+dx,1,z+dz,dx==0 ? CUT : SLAB);
            }
        }
        b.put(x,1,z+1,CHISELED);
        b.put(x,2,z+1,skull(Direction.NORTH));
        b.put(x-1,1,z+1,SMOOTH);
        b.put(x+1,1,z+1,SMOOTH);
        b.put(x-1,2,z+1,candles(2));
        b.put(x+1,2,z+1,candles(3));
        if (treasure) b.chest(x,1,z,Ruins.CRYPT);
        else {
            b.put(x,2,z,SLAB);
            b.put(x,2,z-1,SLAB);
        }
    }

    // Repeated horizontal graves in the blind bays. Full ledges support the
    // skulls, ribs and candles without item entities or per-tick decoration.
    private void loculi(Direction dir, int depth, int floor, int half, boolean trapped) {
        bay(dir,depth,floor+1,half);
        bay(dir,depth,floor+3,half);
        if (trapped) {
            int x=dir.getStepX(),z=dir.getStepZ();
            var side=dir.getClockWise();
            b.put(x*depth,floor+2,z*depth,BONE_BLOCK);
            b.put(x*depth+side.getStepX(),floor+2,z*depth+side.getStepZ(),OBSERVER.defaultBlockState()
                    .setValue(ObserverBlock.FACING,side.getOpposite()));
            b.put(x*depth+2*side.getStepX(),floor+2,z*depth+2*side.getStepZ(),SEAL);
        }
    }

    private void bay(Direction dir, int depth, int y, int half) {
        var side = dir.getClockWise();
        for (int i=-half; i<=half; i++) {
            int x=depth*dir.getStepX()+i*side.getStepX(), z=depth*dir.getStepZ()+i*side.getStepZ();
            b.put(x,y,z,LEDGE);
            if (i==-half || i==half && y>2) b.put(x,y+1,z,skull(dir.getOpposite()));
            else if (i==half || i==0 && y>2) b.put(x,y+1,z,candles(2));
            else if (i==0) b.put(x,y+1,z,BONE_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS,side.getAxis()));
            else b.put(x,y+1,z,i<0 ? SLAB : CAVE_AIR);
            b.put(x,y+2,z,LEDGE);
        }
    }

    private void ossuary(boolean trapped, int pitX) {
        // Stay inside the four-block foundation. The west ladder climbs
        // into a side aisle, giving a second way in behind the tomb.
        for (int x=-5; x<=2; x++) for (int z=-2; z<=5; z++) {
            b.put(x,-4,z,Math.abs(x+z)%3==0 ? SOUL_SAND : NETHER_BRICKS);
            for (int y=-3; y<=-1; y++) {
                boolean wall = x==-5 || z==-2 || x==2 || z==5;
                b.put(x,y,z,!wall ? CAVE_AIR : y==-2 ? BONE_BLOCK : CUT);
            }
        }
        for (int x=-4; x<=1; x++) {
            if (x==0 || x==-3) continue;
            for (int y=-3; y<=-1; y++) b.put(x,y,2,y==-2 ? CHISELED : NETHER_BRICKS);
        }
        for (int z=-1; z<=1; z++) {
            b.put(-4,-3,z,CUT);
            b.put(-4,-2,z,z==0 ? candles(3) : skull(Direction.EAST));
        }
        b.put(-1,-1,4,CAP);
        b.put(-1,-2,4,fringe(true));
        b.put(0,-4,4,CUT);
        b.chest(0,-3,4,Ruins.CRYPT);
        for (int y=-3; y<=-1; y++) b.put(-4,y,4,LADDER.defaultBlockState().setValue(LadderBlock.FACING,Direction.EAST));
        b.put(-4,0,4,DARK_OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF,Half.TOP)
                .setValue(TrapDoorBlock.FACING,Direction.EAST));
        b.put(-4,1,4,CAVE_AIR);
        b.put(-4,2,4,CAVE_AIR);
        if (trapped) {
            traps.pit(pitX,-1);
            traps.gate(0,-4,3);
            b.put(-1,-4,3,SEAL);
        }
    }
}
