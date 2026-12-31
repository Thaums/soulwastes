package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.CandleBlock;
import static dev.thaums.soulwastes.RuinBuilder.*;
import static dev.thaums.soulwastes.SoulBlocks.*;
import static dev.thaums.soulwastes.SoulBlocks.SANDSTONE;
import static dev.thaums.soulwastes.SoulBlocks.SAND;
import static net.minecraft.world.level.block.Blocks.*;

/** Adapt the same entrance staircase and underground redstone chamber to
 * five different above-ground tombs. The sunken variant starts two blocks lower. */
final class Mausoleum {
    enum Style { FAMILY, NOBLE, GRAND, RUINED, SUNKEN }
    static Style style(long seed) { return Style.values()[Math.floorMod(seed,5)]; }

    private final RuinBuilder b;
    private final Style style;
    private final int broken;

    Mausoleum(RuinBuilder b,long seed) {
        this.b=b;
        style=style(seed);
        broken=seed<0 ? -1 : 1;
    }

    void build() {
        var crypt=b.at(new BlockPos(0,FLOOR,0));
        boolean decayed=style==Style.RUINED || style==Style.SUNKEN;
        crypt.tomb(0,1,2,switch (style) {
            case RUINED -> OPEN;
            case SUNKEN -> CRACKED;
            case FAMILY -> OVERGROWN;
            default -> TOMB;
        },Direction.NORTH);
        crypt.put(0,2,2,CAVE_AIR);
        crypt.put(0,2,1,CAVE_AIR);
        if (decayed) {
            crypt.put(0,0,2,SAND);
            crypt.put(1,1,0,BONES);
            crypt.sleeper(1,1,0);
        }
        for (int s : new int[]{-1,1}) {
            crypt.put(s*2,4,0,STATUE);
            crypt.put(s*3,1,2,BONES);
            crypt.put(s*3,2,5,OSSUARY);
            b.put(s*3,1,-4,CHISELED);
            b.put(s*3,2,-4,STATUE);
            b.put(s*2,1,-4,CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES,3).setValue(CandleBlock.LIT,true));
        }
        switch (style) {
            case FAMILY -> {
                for (int x : new int[]{-3,3}) {
                    for (int z=-2; z<=2; z++) b.put(x,0,z,SMOOTH);
                    b.tomb(x,1,-2,TOMB,Direction.SOUTH);
                    b.tomb(x,1,1,OVERGROWN,Direction.NORTH);
                    b.put(x,2,3,OSSUARY);
                }
            }
            case NOBLE -> {
                for (int x=-3; x<=3; x++) {
                    b.put(x,5,-4,Math.abs(x)==2 ? CHISELED : CUT);
                    b.put(x,6,-4,Math.abs(x)==3 ? SLAB : SMOOTH);
                    if (Math.abs(x)<2) b.put(x,7,-4,x==0 ? CHISELED : SLAB);
                }
                for (int x : new int[]{-3,3}) {
                    b.put(x,0,1,SMOOTH);
                    b.put(x,1,1,CHISELED);
                    b.put(x,2,1,STATUE.facing(x>0 ? Direction.WEST : Direction.EAST));
                }
            }
            case GRAND -> {
                for (int s : new int[]{-1,1}) {
                    for (int z=-4; z<=4; z++) {
                        for (int x=4; x<=6; x++) {
                            b.put(s*x,-1,z,SANDSTONE);
                            b.put(s*x,0,z,SMOOTH);
                            b.put(s*x,5,z,x==6 ? CUT : NETHER_BRICKS);
                            if (x>4) for (int y=1; y<=4; y++) b.put(s*x,y,z,CAVE_AIR);
                        }
                        if (z%2==0) for (int y=1; y<=4; y++) b.put(s*6,y,z,y==2 ? CHISELED : CUT);
                        b.put(s*5,6,z,SLAB);
                    }
                    b.put(s*5,4,0,fringe(true));
                    b.put(s*5,1,-4,CHISELED);
                    b.put(s*5,2,-4,STATUE);
                }
                for (int x=-4; x<=4; x++) for (int z=-4; z<=4; z++) {
                    b.put(x,6,z,Math.abs(x)==4 ? CUT : SMOOTH);
                    if (Math.abs(x)<3 && Math.abs(z)<4) b.put(x,7,z,NETHER_BRICKS);
                    if (Math.abs(x)<=1 && Math.abs(z)<3) b.put(x,8,z,SLAB);
                }
            }
            case RUINED -> {
                for (int x=1; x<=4; x++) for (int z=-2; z<=3; z++) {
                    if (x+z<2) continue;
                    for (int y=x==4 ? 2 : 4; y<=6; y++) b.put(broken*x,y,z,CAVE_AIR);
                    if (x<3) continue;
                    b.put(broken*x,0,z,SOUL_SAND);
                    b.put(broken*x,1,z,z%2==0 ? SHROOM : SLAB);
                }
                b.tomb(-broken*3,1,0,OVERGROWN,Direction.NORTH);
                b.put(-broken*3,5,1,CAP);
                b.put(-broken*3,4,1,SpoulVine.link());
                b.put(-broken*3,3,1,fringe(true));
            }
            case SUNKEN -> {
                for (int x=-2; x<=2; x++) {
                    for (int z=-7; z<=-4; z++) {
                        int y=Math.max(0,-z-5);
                        if (z<-4) b.put(x,y,z,z==-7 ? CUT.defaultBlockState() : stairs(Direction.NORTH,false));
                        for (int j=y+1; j<=y+4; j++) if (z<-4 || Math.abs(x)<2) b.put(x,j,z,CAVE_AIR);
                    }
                }
                for (int x : new int[]{-5,5}) for (int z=-3; z<=3; z++) {
                    b.put(x,2,z,SOUL_SAND);
                    b.put(x,3,z,z%2==0 ? SHROOM : SLAB);
                }
            }
        }
        RuinDecay.mausoleum(b,style,broken);
        // Keep the stair landing, family effigy and its redstone intact.
        crypt.sentry(new BlockPos(-4,1,2),Direction.NORTH,true);
        crypt.sentry(new BlockPos(-5,1,4),Direction.EAST,false);
    }
}
