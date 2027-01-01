package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;

import static dev.thaums.soulwastes.SoulBlocks.*;
import static dev.thaums.soulwastes.RuinBuilder.*;
import static net.minecraft.world.level.block.Blocks.*;

/** Local west opens into the maze and local east faces the royal gate.
 * A sunken floor gives 25 clear blocks without lifting the crown far out
 * of the lava sea. The central column is also an existing patrol lane. */
final class GrandShaft {
    static final int RADIUS=9, FLOOR_Y=-3, ROOF=23;
    static final BlockPos[] BERTHS={new BlockPos(-6,20,3),new BlockPos(6,20,3)};
    private static final int[] SIDES={-1,1};

    static void build(RuinBuilder b,DeepPlan plan) {
        for (int x=-RADIUS;x<=RADIUS;x++) for (int z=-RADIUS;z<=RADIUS;z++) {
            int a=Math.max(Math.abs(x),Math.abs(z)), t=Math.min(Math.abs(x),Math.abs(z));
            b.put(x,FLOOR_Y,z,a==5 || a==2 ? CHISELED : t==0 ? CUT : SMOOTH);
            b.put(x,ROOF,z,a==4 || t==0 ? CHISELED : a%3==0 ? NETHER_BRICKS : CUT);
            var facing=x==-8 ? Direction.EAST : x==8 ? Direction.WEST : z<0 ? Direction.SOUTH : Direction.NORTH;
            for (int y=FLOOR_Y+1;y<ROOF;y++) {
                // Keep a continuous shell behind the shallow burial niches.
                if (a==9) b.put(x,y,z,NETHER_BRICKS);
                else if (a==8 && (t==2 || t==5 || t==8))
                    b.put(x,y,z,y%4==1 ? CHISELED : y%2==0 ? CUT : SMOOTH);
                else if (a==8 && (y&1)==0)
                    b.put(x,y,z,(x+z+y)%3==0 ? OSSUARY.defaultBlockState() : BONES.facing(facing));
                else if (a==8) b.put(x,y,z,SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP));
                else b.put(x,y,z,CAVE_AIR);
            }
            for (int y : plan.decks) {
                if (a>=6 && a<=8) b.put(x,y,z,a==6 ? CUT : SMOOTH);
                if (Math.abs(z)==5 && Math.abs(x)<2) b.put(x,y,z,CHISELED);
                // Flank the west entrance. The Regent spans three blocks with its claws raised.
                if (x==-6 && Math.abs(z)==3 && y+3<19)
                    b.statue(x,y+1,z,y==0 ? REGENT_STATUE : RIPPER_STATUE,Direction.EAST);
                int lamp=x<0 && -x==a ? 5 : 4;
                if (a==7 && t==lamp) b.put(x,y,z,SoulBlocks.GLASS);
                if (a==6 && t==lamp) {
                    b.put(x,y,z,CAP);
                    b.put(x,y-1,z,fringe(true));
                }
            }
            if (a>=6 && a<9 && (plan.decks.length<5 || t>=2)) b.put(x,19,z,a==6 ? CHISELED : CUT);
            if (a==5 && t==5) {
                b.put(x,22,z,CAP);
                b.put(x,21,z,SpoulVine.link());
                b.put(x,20,z,fringe(true));
            }
        }
        if (plan.maze!=null) {
            // The outer approach crosses both the outer wall and the inset niches.
            for (int y : plan.decks) for (int z=-1;z<=1;z++)
                for (int j=1;j<=3;j++) b.put(-8,y+j,z,CAVE_AIR);
        }
        // Each bridge ends short of the opposing balcony. Stagger the
        // breaks, leaving a continuous flight line through the central void.
        for (int i=0;i<plan.decks.length;i++) {
            int y=plan.decks[i];
            for (int sign : SIDES) {
                for (int x=2;x<=5;x++) for (int z=-1;z<=1;z++) {
                    if (x==2 && (z==sign || i==0 || i==plan.decks.length-1)) continue;
                    b.put(sign*x,y,z,x==2 ? CUT : z==0 ? SMOOTH : CUT);
                }
                if (i>0 && i<plan.decks.length-1) {
                    b.put(sign*3,y+1,sign,CHISELED);
                    b.put(sign*3,y+2,sign,candles());
                }
            }
        }
        // Climb the east and south galleries. Cut headroom after building
        // every deck, including the next landing and its hanging lights.
        int high=DeepPlan.top(plan.decks.length);
        for (int j=0;j<=high;j++) {
            int x=Math.min(6,17-j), z=Math.min(6,j-5);
            for (int y=j+1;y<=j+3;y++) b.put(x,y,z,CAVE_AIR);
            if (j==0) b.put(x,j,z,CHISELED);
            else b.put(x,j,z,stairs(j<=11 ? Direction.SOUTH : Direction.WEST,false));
        }
        for (var berth : BERTHS) {
            int x=berth.getX(), z=berth.getZ();
            b.tomb(x,20,z,OPEN,Direction.SOUTH);
            b.put(x,20,z-1,candles());
            b.put(x,20,z+2,candles());
            b.put(x,22,z,CAP);
        }
        // A plate drives a real repeater, carved backing block and bell.
        // The offset circuits can be cut, moved or fired from either end.
        for (int side : SIDES) {
            int y=side<0 ? 0 : DeepPlan.top(plan.decks.length), z=side*7;
            b.put(-3,y+1,z,STONE_PRESSURE_PLATE);
            b.put(-2,y-1,z,CUT);
            b.put(-2,y,z,REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING,Direction.WEST)
                    .setValue(RepeaterBlock.DELAY,3));
            b.put(-1,y,z,CHISELED);
            b.put(-1,y+1,z,BELL);
            // A floor-to-floor phase route beside the north and south bells.
            for (int d : plan.decks) b.put(4,d,z,SoulBlocks.GLASS);
            for (int x : new int[]{-4,4}) {
                b.put(x,-2,side*4,CHISELED);
                b.statue(x,-1,side*4,DRAUGR_STATUE,side>0 ? Direction.NORTH : Direction.SOUTH);
            }
        }
        for (int x=-1;x<=1;x++) for (int z=-2;z<=1;z++) b.put(x,-2,z,x==0 ? CUT : SMOOTH);
        b.tomb(0,-1,0,TOMB,Direction.NORTH);
        for (int x : SIDES) for (int z : new int[]{-2,1}) b.put(x,-1,z,candles());
        b.regent();
    }

    private static net.minecraft.world.level.block.state.BlockState candles() {
        return CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES,3).setValue(CandleBlock.LIT,true);
    }
}
