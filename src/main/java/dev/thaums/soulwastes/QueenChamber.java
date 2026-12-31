package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import static dev.thaums.soulwastes.RuinBuilder.fringe;
import static dev.thaums.soulwastes.SoulBlocks.*;
import static net.minecraft.world.level.block.Blocks.CANDLE;
import static net.minecraft.world.level.block.Blocks.CAVE_AIR;
import static net.minecraft.world.level.block.Blocks.NETHER_BRICKS;

/** An independent, fully lined eastern wing. Only the landing touches the
 * Grand Shaft. All coordinates, including the brood, are clipped per chunk. */
final class QueenChamber {
    static final int OFFSET=21, LEGACY=12, SINGLE=18, HEIGHT=20;
    private static final int R=8;

    // Meet the first raised gallery, one square before its top stair.
    static BlockPos landing(DeepPlan plan) {
        return new BlockPos(plan.east,plan.decks[1],plan.south+plan.decks[1]-6);
    }

    static void build(RuinBuilder b, DeepPlan plan,int height) {
        var shaft=b.at(landing(plan));
        boolean expanded=height==HEIGHT;
        if (expanded) QueenWing.build(shaft,plan.decks[1]);
        else single(shaft,height);
        if (shaft.intersects(10,0,6)) gate(shaft,expanded ? QueenWing.RADIUS : R);
        b.brood(landing(plan).offset(OFFSET,2,0),height);
    }

    private static void single(RuinBuilder shaft,int height) {
        if (!shaft.intersects(OFFSET,0,R)) return;
        boolean tall=height>LEGACY;
        var room=shaft.at(new BlockPos(OFFSET,0,0));
        // The ribs form a stepped vault over a recessed ring of ossuaries.
        for (int x=-R;x<=R;x++) for (int z=-R;z<=R;z++) {
            int a=Math.max(Math.abs(x),Math.abs(z)), t=Math.min(Math.abs(x),Math.abs(z));
            int d=Math.max(a,a+t-4);
            boolean rib=t==0 || t==4 || a==t;
            int roof=height-Math.max(0,d-3);
            Direction face=Math.abs(x)>Math.abs(z) ? (x<0 ? Direction.EAST : Direction.WEST)
                    : (z<0 ? Direction.SOUTH : Direction.NORTH);
            for (int y=-1;y<=height;y++) {
                if (y==-1 || a==R || y==height) room.put(x,y,z,WARD_STONE);
                else if (y==0) room.put(x,y,z,d==3 || d==6 ? CHISELED : rib ? CUT : SMOOTH);
                else if (d>7 || y>=roof) room.put(x,y,z,NETHER_BRICKS);
                else if (d==7 && rib || y==roof-1 && rib)
                    room.put(x,y,z,y%3==1 ? CHISELED : CUT);
                else if (tall && d==7 && (y==6 || y==11)) room.put(x,y,z,CUT);
                else if (d==7 && (y==2 || y==4 || tall && (y==8 || y==10))) room.put(x,y,z,OSSUARY.facing(face));
                else if (d==7 && y<=(tall ? 11 : 5)) room.put(x,y,z,SMOOTH);
                else room.put(x,y,z,CAVE_AIR);
            }
            if (d==6 && (t==0 || t==4)) {
                room.put(x,1,z,CHISELED);
                room.put(x,2,z,STATUE.facing(face));
                room.put(x,3,z,CUT);
                room.put(x,4,z,CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES,3).setValue(CandleBlock.LIT,true));
            }
            if (d==5 && (t==2 || a==t) || d==2 && t==2 || a==0) {
                // Keep the flight volume clear beneath the canopy.
                int end=tall ? roof-3 : d==2 ? 8 : 6;
                room.put(x,roof-1,z,CAP);
                for (int y=roof-2;y>end;y--) room.put(x,y,z,SpoulVine.link());
                room.put(x,end,z,fringe(true));
            }
            if (tall && d==6 && t==3) {
                room.put(x,9,z,CUT);
                room.put(x,8,z,SpoulVine.link());
                room.put(x,7,z,fringe(true));
            }
        }
    }

    private static void gate(RuinBuilder shaft,int radius) {
        for (int z=-1;z<=1;z++) for (int y=1;y<=3;y++) shaft.put(6,y,z,CAVE_AIR);
        // Reinforce the whole connector, including its floor and ceiling.
        for (int x=7;x<=OFFSET-radius+2;x++) for (int z=-2;z<=2;z++) {
            var p=shaft.at(new BlockPos(x,0,z));
            boolean jamb=Math.abs(z)==2;
            for (int y=0;y<=4;y++) {
                if (x>=9 && x<=OFFSET-radius && (jamb || y==0 || y==4)) p.put(0,y,0,WARD_STONE);
                else if (jamb || y==0 || y==4) p.put(0,y,0,y==2 ? CHISELED : CUT);
                else if (x==9) p.put(0,y,0,WARD.defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.WEST)
                        .setValue(CryptWard.ROYAL,true).setValue(CryptWard.PANEL,(3-y)*3+z+1));
                else p.put(0,y,0,CAVE_AIR);
            }
        }
    }
}
