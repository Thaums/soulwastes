package dev.thaums.soulwastes;

import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.loot.LootTable;

import static dev.thaums.soulwastes.SoulBlocks.*;
import static dev.thaums.soulwastes.SoulBlocks.VINE;
import static dev.thaums.soulwastes.CatacombPlan.*;
import static net.minecraft.world.level.block.Blocks.*;

/** All coordinates are relative to the surface entrance. Never read or write a neighbor chunk. */
final class RuinBuilder {
    static final int FLOOR = -16;
    private final WorldGenLevel level;
    private final BoundingBox clip;
    private final BlockPos origin;
    private final long seed;

    RuinBuilder(WorldGenLevel level, BoundingBox clip, BlockPos origin, long seed) {
        this.level = level;
        this.clip = clip;
        this.origin = origin;
        this.seed = seed;
    }

    void build(Ruins.Kind kind) {
        if (kind == Ruins.Kind.CATACOMBS) {
            var plan = new CatacombPlan(seed);
            for (int cell = 0; cell < CELLS; cell++) {
                int x = x(cell), z = z(cell);
                if (!intersects(x, z, STRIDE/2)) continue;
                var room = plan.room(cell);
                int r = room == Room.HALL ? 3 : 6;
                chamber(x, z, room, r);
                for (var dir : plan.exits(cell)) passage(x, z, dir, r);
                if (room == Room.HALL) {
                    for (int patrol : plan.patrols) if (patrol == cell) {
                        var dir = plan.exits(cell).iterator().next();
                        guard(x, z, x+dir.getStepX()*13, z+dir.getStepZ()*13);
                    }
                }
            }
        } else if (kind == Ruins.Kind.MAUSOLEUM) {
            chamber(0, 0, Room.STAIR, 7);
            tomb(0, 5);
            chest(0, FLOOR+1, -5, Ruins.CRYPT);
        }
        if (intersects(0,0,7)) {
            surface(kind);
            if (kind != Ruins.Kind.SHRINE) stairwell();
        }
    }

    private boolean intersects(int x, int z, int r) {
        return origin.getX()+x+r >= clip.minX() && origin.getX()+x-r <= clip.maxX()
                && origin.getZ()+z+r >= clip.minZ() && origin.getZ()+z-r <= clip.maxZ();
    }

    private boolean inside(int x, int y, int z) {
        return clip.isInside(origin.getX()+x, origin.getY()+y, origin.getZ()+z);
    }

    private void put(int x, int y, int z, Block block) {
        put(x,y,z,block.defaultBlockState());
    }

    private void put(int x, int y, int z, BlockState state) {
        if (inside(x,y,z)) level.setBlock(origin.offset(x,y,z), state, Block.UPDATE_CLIENTS);
    }

    private void chest(int x, int y, int z, ResourceKey<LootTable> table) {
        if (inside(x,y,z)) Ruins.chest(level, origin.offset(x,y,z), table, seed ^ BlockPos.asLong(x,y,z));
    }

    private void light(int x, int y, int z) {
        put(x,y,z, SoulBlocks.FRUIT.defaultBlockState().setValue(SpoulVine.Fruit.SIDE, 2));
    }

    private void surface(Ruins.Kind kind) {
        boolean shrine = kind == Ruins.Kind.SHRINE;
        int span = shrine ? 4 : 5;
        var random = RandomSource.create(seed);
        for (int x = -span; x <= span; x++) for (int z = -span; z <= span; z++) {
            int d = Math.max(Math.abs(x), Math.abs(z));
            if (d == span && Math.abs(x) >= span-1 && random.nextBoolean()) continue;
            // Reserve the approach from later grove decoration, including
            // the space directly above the stair opening.
            for (int y = 1; y <= 6; y++) put(x,y,z,CAVE_AIR);
            for (int y = -1; y >= -7; y--) {
                if (!inside(x,y,z) || level.getBlockState(origin.offset(x,y,z)).isSolid()) break;
                put(x,y,z, SoulBlocks.SANDSTONE);
            }
            boolean worn = random.nextInt(4)==0;
            put(x,0,z, d == span-1 && !worn ? CUT : worn && d>=span-1 ? SOUL_SAND : SoulBlocks.SANDSTONE);
            if (d == span && Math.abs(x)>1 && z!=-span && random.nextInt(3)==0) {
                if (random.nextBoolean()) put(x,1,z,SLAB);
                else {
                    put(x,1,z,random.nextInt(5)==0 ? CHISELED : SoulBlocks.SANDSTONE);
                    put(x,2,z,SHROOM);
                }
            } else if (worn && d == span && x!=0) put(x,1,z,SHROOM);
        }
        for (int sx : new int[]{-1,1}) for (int sz : new int[]{-1,1}) {
            int x = (span-1)*sx, z = (span-1)*sz;
            int height = sz == -1 || kind == Ruins.Kind.CATACOMBS ? 4 : 1 + random.nextInt(3);
            if (shrine && sz == -1) height = 3;
            for (int y = 1; y <= height; y++)
                put(x,y,z, y == 2 ? CHISELED : random.nextBoolean() ? CUT : SoulBlocks.SANDSTONE);
            if (height < 4 && sz == 1 && random.nextBoolean()) put(x,height+1,z,SLAB);
            else {
                put(x,height+1,z,random.nextBoolean() ? SMOOTH : SoulBlocks.SANDSTONE);
                if (random.nextBoolean()) put(x,height+2,z,SHROOM);
            }
            if (!shrine) {
                int length = kind == Ruins.Kind.CATACOMBS ? 4 : 1+random.nextInt(2);
                for (int j = 1; j <= length; j++) put(x,height+1,z-sz*j, SoulBlocks.SANDSTONE);
                put(x,height,z-sz, VINE.defaultBlockState().setValue(SpoulVine.FRUIT, 2));
            }
        }
        if (shrine) {
            // A broken arch. One shoulder survives, the opposite half has
            // toppled into the paving. Leave a navigable gap on both sides.
            int side = random.nextBoolean() ? 1 : -1;
            for (int sign : new int[]{1,-1}) {
                int x = sign*side;
                put(2*x,3,-3,CUT);
                put(2*x,4,-3,sign>0 ? SoulBlocks.SANDSTONE : SLAB);
                put(2*x,2,-3,SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP));
                if (sign>0) {
                    put(x,4,-3,SoulBlocks.SANDSTONE);
                    put(x,5,-3,SLAB);
                    light(x,3,-3);
                } else {
                    put(x,1,-3,SoulBlocks.SANDSTONE);
                    put(x,2,-3,SHROOM);
                }
            }
        } else {
            for (int x = -span+2; x <= span-2; x++) {
                int y = Math.abs(x) <= 1 ? 6 : 5;
                put(x,y,-span+1, x == 0 ? CHISELED : SoulBlocks.SANDSTONE);
                if (Math.abs(x) <= 1) put(x,5,-span+1,random.nextBoolean() ? CUT : SoulBlocks.SANDSTONE);
                if (random.nextBoolean()) put(x,y+1,-span+1,random.nextInt(3)==0 ? SLAB : SHROOM);
            }
            light(0,4,-span+1);
        }
        if (kind == Ruins.Kind.CATACOMBS) {
            for (int i = -3; i <= 3; i++) {
                put(i,5,4,CUT);
                for (int sign : new int[]{-1,1}) {
                    put(sign*3,5,i,NETHER_BRICKS);
                    put(sign*3,6,i,SMOOTH);
                    put(i,6,sign*3,SMOOTH);
                }
            }
            for (int dx : new int[]{-3,3}) {
                put(dx,6,-4,CHISELED);
                put(dx,7,-4,NETHER_BRICK_SLAB);
                put(dx,4,0, VINE.defaultBlockState().setValue(SpoulVine.FRUIT,2));
                for (int y=1; y<=4; y++) put(dx,y,-4,y == 2 ? CHISELED : NETHER_BRICKS);
            }
        }
        if (!shrine) return;

        put(0,1,0,CHISELED);
        put(0,2,0,SHROOM);
        put(random.nextBoolean() ? 1 : -1,1,0,SLAB);
        int x = random.nextBoolean() ? 5 : -5, z = random.nextInt(7)-3;
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            for (int y = -3; y <= 0; y++) put(x+i,y,z+j, y == -3 ? SoulBlocks.SANDSTONE : SOUL_SAND);
            put(x+i,1,z+j,CAVE_AIR);
            put(x+i,2,z+j,CAVE_AIR);
        }
        chest(x,-2,z,Ruins.REMAINS);
    }

    // Sixteen descending steps around a three-block-wide core. The landing
    // opens into a ring of walkable floor at the bottom of the stairwell.
    private void stairwell() {
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            int d = Math.max(Math.abs(x), Math.abs(z));
            for (int y = FLOOR+1; y <= 0; y++) {
                if (d == 3 && y < FLOOR+6) continue;
                put(x,y,z,d == 2 ? CAVE_AIR : y % 4 == 0 ? CHISELED : CUT);
            }
        }
        // Mark the safe first step and keep arrivals from walking straight
        // off the deep side of the stairwell.
        for (int i = -3; i <= 3; i++) {
            if (i != -2) put(i,1,-3,NETHER_BRICK_SLAB);
            put(i,1,3,NETHER_BRICK_SLAB);
            put(-3,1,i,NETHER_BRICK_SLAB);
            put(3,1,i,NETHER_BRICK_SLAB);
        }
        put(-2,0,-3,CHISELED);
        int x = -2, z = -2;
        int y = -1;
        for (var dir : new Direction[]{Direction.EAST,Direction.SOUTH,Direction.WEST,Direction.NORTH}) {
            for (int j = 0; j < 4; j++) {
                if (j == 0) put(x,y,z,SMOOTH);
                else put(x,y,z,NETHER_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,dir.getOpposite()));
                put(x,y-1,z,CUT);
                if (j == 1) put(x-dir.getStepZ(), y+2, z+dir.getStepX(), SHROOMLIGHT);
                x += dir.getStepX();
                z += dir.getStepZ();
                y--;
            }
        }
    }

    private void chamber(int cx, int cz, Room room, int r) {
        boolean hall = room == Room.HALL;
        int high = hall ? 6 : 8;
        for (int dx=-r; dx<=r; dx++) for (int dz=-r; dz<=r; dz++) {
            int x=cx+dx, z=cz+dz;
            if (!inside(x,FLOOR,z)) continue;
            int a=Math.max(Math.abs(dx),Math.abs(dz)), b=Math.min(Math.abs(dx),Math.abs(dz));
            boolean corner = b >= r-1;
            boolean pillar = a == r-1 && b == r-2;
            boolean soft = room == Room.NEST || hall && b < 2;
            put(x,FLOOR-3,z, SoulBlocks.SANDSTONE);
            put(x,FLOOR-2,z, SoulBlocks.SANDSTONE);
            put(x,FLOOR-1,z,soft ? SOUL_SAND : SoulBlocks.SANDSTONE);
            put(x,FLOOR,z, soft ? sand(x,z) : a == r-2 ? NETHER_BRICKS : a == r-1 ? CUT : SoulBlocks.SANDSTONE);
            for (int y=1;y<high;y++) {
                Block block = CAVE_AIR;
                if (a == r) block = y <= 1 || y == high-1 || y == 4 ? CUT : NETHER_BRICKS;
                else if (corner) block = y == 2 || y == 5 ? CHISELED : SMOOTH;
                else if (pillar) block = y % 4 == 0 ? CHISELED : CUT;
                else if (a == r-1 && y == high-1) block = CUT;
                put(x,FLOOR+y,z,block);
            }
            put(x,FLOOR+high,z, a == r-2 ? NETHER_BRICKS : SoulBlocks.SANDSTONE);
        }
        if (hall) return;
        for (int sx : new int[]{-1,1}) for (int sz : new int[]{-1,1}) {
            int x = cx+sx*(r-2), z = cz+sz*(r-2);
            put(x,FLOOR+7,z,CAP);
            put(x,FLOOR+6,z,VINE.defaultBlockState().setValue(SpoulVine.FRUIT, 2));
            if (room == Room.NEST) put(x,FLOOR+1,z,SHROOM);
        }
        if (room == Room.VAULT) vault(cx,cz);
        if (room == Room.NEST) {
            // A spawner samples at most one block above itself. A recessed
            // sand ring leaves spawnable air at that height around the cache.
            for (int dx=-3; dx<=3; dx++) for (int dz=-3; dz<=3; dz++) {
                if (dx >= -1 && Math.abs(dz) <= 1) continue;
                put(cx+dx,FLOOR,cz+dz,CAVE_AIR);
                put(cx+dx,FLOOR-1,cz+dz,SOUL_SAND);
                put(cx+dx,FLOOR-2,cz+dz,SOUL_SAND);
            }
            put(cx,FLOOR-1,cz,SPAWNER);
            if (inside(cx,FLOOR-1,cz) && level.getBlockEntity(origin.offset(cx,FLOOR-1,cz)) instanceof SpawnerBlockEntity spawner)
                spawner.setEntityId(WastesMobs.GHOUL, RandomSource.create(seed));
            chest(cx+2,FLOOR-1,cz,Ruins.CRYPT);
        }
        if (room == Room.CRYPT) {
            tomb(cx,cz);
            if (((cx/STRIDE + cz/STRIDE) & 1) == 0) chest(cx,FLOOR+1,cz,Ruins.CRYPT);
        }
    }

    private void tomb(int cx, int cz) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            put(cx+x,FLOOR,cz+z,NETHER_BRICKS);
            if (x == 0) put(cx,FLOOR+1,cz+z, z == 0 ? CHISELED : CUT);
        }
        put(cx,FLOOR+2,cz+1,SHROOM);
    }

    private void vault(int cx, int cz) {
        for (int x = -1; x <= 2; x++) for (int z = -1; z <= 1; z++)
            put(cx+x,FLOOR,cz+z,NETHER_BRICKS);
        for (int i = 0; i <= 1; i++) {
            put(cx+i,FLOOR,cz,REDSTONE_BLOCK);
            var state = SoulBlocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING,Direction.NORTH)
                    .setValue(ChestBlock.TYPE, i == 0 ? ChestType.LEFT : ChestType.RIGHT);
            if (inside(cx+i,FLOOR+1,cz))
                Ruins.chest(level, origin.offset(cx+i,FLOOR+1,cz), state, Ruins.VAULT, seed+i);
        }
        for (int dx : new int[]{-3,3}) guard(cx+dx,cz-1,cx+dx,cz-1);
    }

    private void guard(int x, int z, int endX, int endZ) {
        if (!inside(x,FLOOR+1,z)) return;
        var guard = WastesMobs.RIPPER.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
        if (guard == null) return;
        var start = origin.offset(x,FLOOR+1,z);
        guard.snapTo(start, 180, 0);
        guard.guard(start, origin.offset(endX,FLOOR+1,endZ));
        guard.setCustomName(Component.translatable("entity.soulwastes.ripper_guard"));
        guard.setPersistenceRequired();
        level.addFreshEntity(guard);
    }

    private Block sand(int x, int z) {
        return Math.floorMod(seed + x*31L + z*17L, 23) == 0 ? SoulBlocks.SAND : SOUL_SAND;
    }

    private void passage(int cx, int cz, Direction dir, int radius) {
        var side = dir.getClockWise();
        for (int t = radius; t <= STRIDE/2; t++) for (int s = -3; s <= 3; s++) {
            int x = cx + t*dir.getStepX() + s*side.getStepX();
            int z = cz + t*dir.getStepZ() + s*side.getStepZ();
            if (!inside(x,FLOOR,z)) continue;
            boolean arch = t == radius || t == 9;
            int a = Math.abs(s);
            put(x,FLOOR-2,z, SoulBlocks.SANDSTONE);
            put(x,FLOOR-1,z, a <= 1 ? SOUL_SAND : SoulBlocks.SANDSTONE);
            put(x,FLOOR,z, a <= 1 ? sand(x,z) : NETHER_BRICKS);
            for (int y = 1; y <= 5; y++) {
                Block block = CAVE_AIR;
                if (a == 3) block = y == 2 ? CHISELED : CUT;
                else if (arch && a == 2) block = y == 3 ? CHISELED : NETHER_BRICKS;
                else if (arch && y == 5) block = a == 0 ? CHISELED : CUT;
                put(x,FLOOR+y,z,block);
            }
            put(x,FLOOR+6,z, SoulBlocks.SANDSTONE);
        }
    }
}
