package dev.thaums.soulwastes;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

import static net.minecraft.world.level.block.Blocks.*;

/** Local -Z leads out. All decisions use local coordinates so that clipped
 * pieces agree on the edges of the tunnel, alcoves and hanging lights. */
final class LairInterior {
    private final RuinBuilder b;
    private final long seed;
    private final boolean nether;
    private final Block stone, trim, lamp;

    private LairInterior(RuinBuilder b, long seed, boolean nether) {
        this.b=b;
        this.seed=seed;
        this.nether=nether;
        stone=nether ? NETHERRACK : TUFF;
        trim=nether ? SoulBlocks.CUT : POLISHED_TUFF;
        lamp=nether ? SOUL_LANTERN : LANTERN;
    }

    static void carve(RuinBuilder b, long seed, boolean nether) {
        var room=new LairInterior(b,seed,nether);
        room.excavate();
        room.furnish();
    }

    private int grain(int x,int y,int z) {
        return (int)(net.minecraft.util.Mth.getSeed(x,y,z)^seed) & 15;
    }

    private Block rock(int x,int y,int z) {
        int n=grain(x,y,z);
        if (n<9) return stone;
        if (nether) return n<13 ? BLACKSTONE : SoulBlocks.SANDSTONE;
        return n<13 ? ANDESITE : COBBLED_DEEPSLATE;
    }

    private int height(int x,int z) {
        double radius=x*x*.011+z*z*.013;
        double alcove=(Math.abs(x)-7)*(Math.abs(x)-7)*.061+(z-2)*(z-2)*.058;
        double hollow=Math.max(11.6-9*radius,7.1-5*alcove);
        int h=(int)Math.floor(hollow+grain(x,0,z)*.10-.6);
        if (z<=-6 && Math.abs(x)<=2) h=Math.max(h,Math.abs(x)==2 ? 3 : 4);
        return h<2 ? 0 : h;
    }

    private void excavate() {
        // Protect the threshold from later sandstone formations and plants.
        // Stop the walls one block earlier so the path opens into the cave.
        for (int x=-1;x<=1;x++) {
            b.put(x,-1,-CollectorLair.MOUTH,stone);
            b.put(x,0,-CollectorLair.MOUTH,trim);
            for (int y=1;y<=3;y++) b.put(x,y,-CollectorLair.MOUTH,CAVE_AIR);
        }
        for (int z=1-CollectorLair.MOUTH;z<=11;z++) for (int x=-12;x<=12;x++) {
            int h=height(x,z);
            int rim=Math.max(Math.max(height(x-1,z),height(x+1,z)),Math.max(height(x,z-1),height(x,z+1)));
            if (h==0 && rim==0) continue;
            // Seal aquifers and lava pockets up to the taller neighbouring column.
            for (int y=-2;y<=Math.max(rim,h)+1;y++) {
                if (y>0 && y<=h) b.put(x,y,z,CAVE_AIR);
                else if (y==0 && h>0 && Math.abs(x)<=1 && z<=1)
                    b.put(x,y,z,grain(x,y,z)<6 ? trim : nether ? SOUL_SOIL : GRAVEL);
                else b.put(x,y,z,rock(x,y,z));
            }
            if (h>2 && Math.abs(x)>=4 && grain(x,3,z)<4)
                b.put(x,1,z,nether ? SoulBlocks.SHROOM : BROWN_MUSHROOM);
        }
    }

    private void pendant(int x,int z,int y) {
        int h=height(x,z);
        if (nether) {
            b.put(x,h,z,SoulBlocks.CAP);
            for (int i=h-1;i>y;i--) b.put(x,i,z,SpoulVine.link());
            b.put(x,y,z,SoulBlocks.VINE.defaultBlockState().setValue(SpoulVine.FRUIT,2));
        } else {
            for (int i=h;i>y;i--) b.put(x,i,z,IRON_CHAIN);
            b.put(x,y,z,lamp.defaultBlockState().setValue(LanternBlock.HANGING,true));
        }
    }

    private void furnish() {
        // Back wall and counter face the cave mouth. Leave space for a full wingspan.
        for (int s : new int[]{-1,1}) {
            pendant(s*3,-2,6);
            pendant(s*5,3,4);
            for (int i=0;i<3;i++) {
                int z=-14+i*4;
                b.put(2*s,1,z,trim);
                b.put(2*s,2,z,lamp);
            }
            for (int z=-1;z<=4;z++) {
                b.put(7*s,1,z,trim);
                if (z==-1 || z==4) {
                    for (int y=2;y<=4;y++) b.put(7*s,y,z,nether ? SoulBlocks.CHISELED : STRIPPED_SPRUCE_LOG);
                    b.put(7*s,5,z,lamp);
                } else {
                    b.put(7*s,4,z,nether ? SoulBlocks.SLAB : SPRUCE_SLAB);
                    b.put(7*s,2,z,shelf(s,z));
                    if (z==1 || z==3) b.put(7*s,3,z,nether ? SoulBlocks.SHROOM : FLOWER_POT);
                }
            }
            for (int i=0;i<3;i++) {
                int x=s*(4+i), z=-4+i;
                b.put(x,1,z,i==0 ? trim : rock(x,1,z));
                if (i==0) b.put(x,2,z,lamp);
                if (i==1) b.put(x,2,z,nether ? SoulBlocks.SHROOM : DECORATED_POT);
            }
            b.put(s*3,1,-1,trim);
            b.put(s*3,2,-1,lamp);
        }
        for (int x=-2;x<=2;x++) {
            b.put(x,1,-1,nether ? SoulBlocks.SANDSTONE : STRIPPED_SPRUCE_LOG);
            b.put(x,2,-1,nether ? SoulBlocks.SLAB : SPRUCE_SLAB);
        }
        // The light over the counter falls on the stock and the visitor.
        pendant(0,1,6);
        if (nether) b.put(0,7,1,SHROOMLIGHT);
        if (nether) grove();
        else portal();
    }

    private BlockState shelf(int s, int z) {
        if (nether) return switch (z) {
            case 1 -> SOUL_SOIL.defaultBlockState();
            case 2 -> SoulBlocks.GLASS.defaultBlockState();
            default -> SoulBlocks.OSSUARY.defaultBlockState();
        };
        return z==2 ? BOOKSHELF.defaultBlockState() : BARREL.defaultBlockState()
                .setValue(BarrelBlock.FACING,s>0 ? Direction.WEST : Direction.EAST);
    }

    private void portal() {
        // A repairable 3x4 portal with a fallen upper corner and a missing upright.
        for (int z=4;z<=6;z++) for (int x=-3;x<=3;x++)
            b.put(x,0,z,grain(x,0,z)<4 ? NETHERRACK : CRACKED_STONE_BRICKS);
        for (int x=-2;x<=2;x++) {
            b.put(x,1,5,OBSIDIAN);
            if (x<=0) b.put(x,6,5,x==-2 ? CRYING_OBSIDIAN : OBSIDIAN);
        }
        for (int y=2;y<=5;y++) {
            b.put(-2,y,5,OBSIDIAN);
            if (y<=3) b.put(2,y,5,OBSIDIAN);
        }
        b.put(3,1,4,CRYING_OBSIDIAN);
        b.put(3,1,5,OBSIDIAN);
        b.put(2,1,3,BLACKSTONE_SLAB);
        b.put(-3,1,4,SOUL_LANTERN);
        b.put(-1,1,3,CARTOGRAPHY_TABLE);
        b.put(-1,2,3,CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES,3).setValue(CandleBlock.LIT,true));
    }

    private void grove() {
        for (int s:new int[]{-1,1}) {
            int x=s*3, top=s>0 ? 5 : 4;
            for (int y=1;y<top;y++) b.put(x,y,5,SoulBlocks.STEM);
            for (int dx=-2;dx<=2;dx++) for (int z=4;z<=6;z++)
                if (Math.abs(dx)+Math.abs(z-5)<3) b.put(x+dx,top,z,SoulBlocks.CAP);
            b.put(x,top+1,5,SoulBlocks.SHROOM);
            b.put(x-s,top-1,4,SpoulVine.link());
            b.put(x-s,top-2,4,SoulBlocks.VINE.defaultBlockState().setValue(SpoulVine.FRUIT,2));
            for (int j=0;j<3;j++) {
                b.put(s*(j+1),1,6,SOUL_SOIL);
                b.put(s*(j+1),2,6,SoulBlocks.SHROOM);
            }
        }
        b.put(0,1,5,SOUL_CAMPFIRE);
    }
}
