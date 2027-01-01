package dev.thaums.soulwastes;

import net.minecraft.core.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.List;
import java.util.Set;

import static dev.thaums.soulwastes.SoulBlocks.*;
import static dev.thaums.soulwastes.SoulBlocks.VINE;
import static dev.thaums.soulwastes.SoulBlocks.SANDSTONE;
import static dev.thaums.soulwastes.CatacombPlan.*;
import static net.minecraft.world.level.block.Blocks.*;

/** All coordinates are relative to the surface entrance. Never read or write a neighbor chunk. */
final class RuinBuilder {
    static final int FLOOR = -16;
    private final WorldGenLevel level;
    private final BoundingBox clip;
    private final BlockPos origin;
    private final long seed;
    private final Rotation rotation;

    RuinBuilder(WorldGenLevel level, BoundingBox clip, BlockPos origin, long seed) {
        this(level,clip,origin,seed,Rotation.NONE);
    }

    private RuinBuilder(WorldGenLevel level, BoundingBox clip, BlockPos origin, long seed, Rotation rotation) {
        this.level = level;
        this.clip = clip;
        this.origin = origin;
        this.seed = seed;
        this.rotation = rotation;
    }

    RandomSource random(long salt) { return RandomSource.create(seed ^ salt); }

    RuinBuilder at(BlockPos offset) {
        return new RuinBuilder(level,clip,origin.offset(offset.rotate(rotation)),seed ^ offset.asLong(),rotation);
    }

    RuinBuilder facing(Direction entrance) {
        var turn = switch (entrance) {
            case EAST -> Rotation.CLOCKWISE_90;
            case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
        return new RuinBuilder(level,clip,origin,seed,turn);
    }

    private BlockPos world(int x,int y,int z) {
        return rotation==Rotation.NONE ? origin.offset(x,y,z) : origin.offset(new BlockPos(x,y,z).rotate(rotation));
    }

    void sleeper(int x,int y,int z) {
        if (!inside(x,y,z)) return;
        var ghoul=WastesMobs.GHOUL.create(level.getLevel(),EntitySpawnReason.STRUCTURE);
        if (ghoul==null) return;
        ghoul.snapTo(origin.offset(x,y,z),180,0);
        ghoul.sleepInGrave();
        level.addFreshEntity(ghoul);
    }

    void sentry(BlockPos pos,Direction face,boolean buried) {
        sentry(pos,face,buried,0);
    }

    void royalSentry(BlockPos pos,Direction face,int regalia) {
        sentry(pos,face,false,regalia);
    }

    private void sentry(BlockPos pos,Direction face,boolean buried,int regalia) {
        int x=pos.getX(),y=pos.getY(),z=pos.getZ();
        if (buried) tomb(x,y,z,OPEN,face);
        else put(x,y,z,CAVE_AIR);
        put(x,y+1,z,CAVE_AIR);
        put(x,y+2,z,CAVE_AIR);
        if (!inside(x,y,z)) return;
        var body=WastesMobs.DRAUGR.create(level.getLevel(),EntitySpawnReason.STRUCTURE);
        if (body==null) return;
        body.arm(RandomSource.create(seed ^ pos.asLong()),regalia);
        if (buried) body.posture(Draugr.INTERRED);
        float yaw=rotation.rotate(face).toYRot();
        body.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(world(x,y,z)).add(0,buried ? 3/16.0 : 0,0),yaw,0);
        body.setYHeadRot(yaw);
        body.setYBodyRot(yaw);
        level.addFreshEntity(body);
    }

    void nobleRipper(BlockPos post,Direction face,BlockPos heart) {
        var at=world(post.getX(),post.getY(),post.getZ());
        if (!clip.isInside(at)) return;
        var noble=WastesMobs.RIPPER.create(level.getLevel(),EntitySpawnReason.STRUCTURE);
        if (noble==null) return;
        float yaw=rotation.rotate(face).toYRot();
        noble.snapTo(at,yaw,0);
        noble.setYHeadRot(yaw);
        noble.setYBodyRot(yaw);
        noble.noble(at,origin.offset(heart.rotate(rotation)));
        level.addFreshEntity(noble);
    }

    void hallLarva(BlockPos pos) {
        int x=pos.getX(),y=pos.getY(),z=pos.getZ();
        if (!inside(x,y,z)) return;
        var larva=WastesMobs.LARVA.create(level.getLevel(),EntitySpawnReason.STRUCTURE);
        if (larva==null) return;
        larva.snapTo(world(x,y,z),0,0);
        level.addFreshEntity(larva);
    }

    void statue(int x,int y,int z,FuneraryStatue statue,Direction face) {
        var state=statue.facing(face);
        for (var part : FuneraryStatue.FIGURE)
            put(x,y+part.offset,z,state.setValue(FuneraryStatue.PART,part));
    }

    void tomb(int x,int y,int z,Sarcophagus stone,Direction face) {
        put(x,y,z,stone.part(face,Sarcophagus.Section.HEAD));
        put(x+face.getStepX(),y,z+face.getStepZ(),stone.part(face,Sarcophagus.Section.FOOT));
        // A single roll per tomb, even when the halves generate in separate chunks.
        if (stone==TOMB && inside(x,y,z) && level.getBlockEntity(world(x,y,z)) instanceof ClosedSarcophagus.Storage storage)
            storage.setLootTable(Ruins.SARCOPHAGUS,seed ^ world(x,y,z).asLong());
    }

    void collector(Direction face, boolean infested) {
        if (!inside(0,2,1)) return;
        var type = infested ? WastesMobs.INFESTED_COLLECTOR : WastesMobs.COLLECTOR;
        var trader = type.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
        if (trader == null) return;
        trader.snapTo(world(0,2,1), face.toYRot(), 0);
        level.addFreshEntity(trader);
    }

    void regent() {
        if (!inside(0,10,0)) return;
        var royal=WastesMobs.REGENT.create(level.getLevel(),EntitySpawnReason.STRUCTURE);
        if (royal==null) return;
        royal.snapTo(world(0,10,0),rotation.rotate(Direction.WEST).toYRot(),0);
        royal.bind(origin,rotation);
        level.addFreshEntity(royal);
    }

    void brood(BlockPos center,int height) { brood(center,height,null); }

    void brood(BlockPos center,int height,BlockPos gate) {
        var nest=origin.offset(center);
        if (clip.isInside(nest)) {
            var queen=WastesMobs.QUEEN.create(level.getLevel(),EntitySpawnReason.STRUCTURE);
            if (queen!=null) {
                queen.snapTo(nest,90,0);
                queen.bind(origin,height,gate!=null);
                if (gate!=null) queen.royalGate=origin.offset(gate);
                level.addFreshEntity(queen);
            }
        }
        if (gate!=null) return; // The nine-room ward has its own Draugr garrison.
        for (int sign : new int[]{-1,1}) {
            var pos=nest.offset(-2,-1,sign*5);
            if (!clip.isInside(pos)) continue;
            var husk=EntityTypes.SKELETON.create(level.getLevel(),EntitySpawnReason.STRUCTURE);
            if (husk==null) continue;
            husk.snapTo(pos,sign*90+90,0);
            husk.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.STONE_SWORD));
            LooseSouls.empty(husk);
            husk.setPersistenceRequired();
            level.addFreshEntity(husk);
        }
    }

    void guide(BlockPos from,BlockPos chest) {
        if (!clip.isInside(origin.offset(from))) return;
        var soul=WastesMobs.SOUL.create(level.getLevel(),EntitySpawnReason.STRUCTURE);
        if (soul==null) return;
        soul.snapTo(origin.offset(from),0,0);
        soul.setNature(LostSouls.Nature.KIND);
        soul.guide.bind(origin.offset(chest));
        soul.setPersistenceRequired();
        level.addFreshEntity(soul);
    }

    void vessel(BlockPos at,Direction facing) {
        var pos=origin.offset(at);
        if (!clip.isInside(pos)) return;
        var stand=EntityTypes.ARMOR_STAND.create(level.getLevel(),EntitySpawnReason.STRUCTURE);
        if (stand==null) return;
        stand.snapTo(pos,facing.toYRot(),0);
        stand.setShowArms(true);
        stand.setNoBasePlate(true);
        stand.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.SKELETON_SKULL));
        for (var slot : new EquipmentSlot[]{EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET}) {
            var garment=new ItemStack(slot==EquipmentSlot.CHEST ? Items.LEATHER_CHESTPLATE
                    : slot==EquipmentSlot.LEGS ? Items.LEATHER_LEGGINGS : Items.LEATHER_BOOTS);
            garment.set(DataComponents.DYED_COLOR,new DyedItemColor(0x392C2B));
            stand.setItemSlot(slot,garment);
        }
        level.addFreshEntity(stand);
    }

    void patrol(List<BlockPos> circuit) {
        if (clip.isInside(origin.offset(circuit.getFirst()))) {
            var route = circuit.stream().map(origin::offset).toList();
            guard(route.getFirst(),route);
        }
    }

    void build(Ruins.Kind kind) {
        build(kind, 0);
    }

    void build(Ruins.Kind kind, int extra) {
        build(kind,extra,true,kind!=Ruins.Kind.SHRINE);
    }

    void build(Ruins.Kind kind, int extra, boolean tiered, boolean burials) {
        build(kind,extra,tiered,burials,0);
    }

    void build(Ruins.Kind kind, int extra, boolean tiered, boolean burials, int levels) {
        build(kind,extra,tiered,burials,levels,true);
    }

    void build(Ruins.Kind kind, int extra, boolean tiered, boolean burials, int levels, boolean spiral) {
        build(kind,extra,tiered,burials,levels,spiral,true);
    }

    void build(Ruins.Kind kind, int extra, boolean tiered, boolean burials, int levels, boolean spiral, boolean alignVault) {
        build(kind,extra,tiered,burials,levels,spiral,alignVault,true);
    }

    void build(Ruins.Kind kind,int extra,boolean tiered,boolean burials,int levels,boolean spiral,boolean alignVault,boolean grand) {
        build(kind,extra,tiered,burials,levels,spiral,alignVault,grand,grand ? QueenChamber.HEIGHT : 0);
    }

    void build(Ruins.Kind kind,int extra,boolean tiered,boolean burials,int levels,boolean spiral,boolean alignVault,boolean grand,int nurseryHeight) {
        build(kind,extra,tiered,burials,levels,spiral,alignVault,grand,nurseryHeight,null);
    }

    void build(Ruins.Kind kind,int extra,boolean tiered,boolean burials,int levels,boolean spiral,boolean alignVault,boolean grand,int nurseryHeight,DeepPlan plan) {
        // Rooms, loot and patrols share one translated origin. The gateway stays at the surface.
        var lower = extra == 0 ? this : new RuinBuilder(level, clip, origin.below(extra), seed);
        if (levels>=3 && kind==Ruins.Kind.CATACOMBS) {
            var bottom = lower.origin.above(FLOOR-DeepPlan.top(levels));
            if (plan==null) plan=new DeepPlan(seed,levels);
            if (plan.maze!=null) bottom=bottom.subtract(plan.maze.layout.stairs());
            new DeepCatacomb(new RuinBuilder(level,clip,bottom,seed),seed,plan,spiral).build(alignVault,grand,nurseryHeight);
        } else if (kind != Ruins.Kind.SHRINE) lower.underground(kind,tiered,burials);
        if (intersects(0,0,7)) {
            pack(-6,6,extra>0 ? -7 : -6,6,kind == Ruins.Kind.SHRINE ? -6 : FLOOR+9-extra,-3);
            new RuinEntrance(this,seed).build(kind, extra);
            if (burials) new BurialRooms(this,seed).memorial(kind);
            if (levels==1 && kind==Ruins.Kind.MAUSOLEUM) {
                new Mausoleum(this,seed).build();
            }
        }
    }

    // Cave carvers run after the base terrain was checked. Seal local pockets
    // before carving the rooms, without changing stone or reading another chunk.
    void pack(int x0, int x1, int z0, int z1, int bottom, int top) {
        var pos = new BlockPos.MutableBlockPos();
        for (int x=Math.max(clip.minX(),origin.getX()+x0); x<=Math.min(clip.maxX(),origin.getX()+x1); x++)
            for (int z=Math.max(clip.minZ(),origin.getZ()+z0); z<=Math.min(clip.maxZ(),origin.getZ()+z1); z++)
                for (int y=origin.getY()+bottom; y<=origin.getY()+top; y++) {
                    pos.set(x,y,z);
                    if (!clip.isInside(pos)) continue;
                    var state = level.getBlockState(pos);
                    if (state.isAir() || !state.getFluidState().isEmpty())
                        level.setBlock(pos, NETHERRACK.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
    }

    private void underground(Ruins.Kind kind, boolean tiered, boolean burials) {
        if (kind == Ruins.Kind.CATACOMBS) {
            var plan = new CatacombPlan(seed,tiered);
            for (int cell=0; cell<CELLS; cell++) {
                int x = x(cell), z = z(cell);
                if (!intersects(x,z,STRIDE/2)) continue;
                int r = radius(plan.room(cell))+1;
                pack(x-r,x+r,z-r,z+r,FLOOR-5,FLOOR+10);
                for (var dir : plan.exits(cell)) {
                    int dx=dir.getStepX()*STRIDE/2, dz=dir.getStepZ()*STRIDE/2;
                    pack(x+Math.min(-4,dx),x+Math.max(4,dx),z+Math.min(-4,dz),z+Math.max(4,dz),FLOOR-3,FLOOR+7);
                }
                for (var dir : plan.upperExits(cell)) {
                    int dx=dir.getStepX()*STRIDE/2, dz=dir.getStepZ()*STRIDE/2;
                    pack(x+Math.min(-4,dx),x+Math.max(4,dx),z+Math.min(-4,dz),z+Math.max(4,dz),FLOOR+4,FLOOR+10);
                }
            }
            for (int cell = 0; cell < CELLS; cell++) {
                int x = x(cell), z = z(cell);
                if (!intersects(x, z, STRIDE/2)) continue;
                var room = plan.room(cell);
                int r = radius(room);
                if (room!=Room.SHAFT) chamber(x, z, room, r, plan.exits(cell),burials);
                for (var dir : plan.exits(cell)) passage(x, z, dir, r);
                if (!plan.upperExits(cell).isEmpty()) {
                    var local = new RuinBuilder(level,clip,origin.offset(x,FLOOR,z),seed);
                    new FlightGallery(local).build(plan,cell,r);
                }
            }
            if (burials) {
                for (int cell=0; cell<CELLS; cell++) {
                    if (!intersects(x(cell),z(cell),STRIDE/2)) continue;
                    long roomSeed = seed ^ (cell+1)*0x9e3779b97f4a7c15L;
                    var local = new RuinBuilder(level,clip,origin.offset(x(cell),FLOOR,z(cell)),roomSeed);
                    new BurialRooms(local,roomSeed).catacomb(plan,cell);
                }
            }
            for (int cell : plan.patrols) {
                var start = origin.offset(x(cell),FLOOR+1,z(cell));
                if (clip.isInside(start)) guard(start,plan.route(cell,start));
            }
        } else if (kind == Ruins.Kind.MAUSOLEUM) {
            pack(-8,8,-8,8,FLOOR-5,FLOOR+10);
            chamber(0, 0, Room.STAIR, 7, Set.of(),burials);
            if (burials) new BurialRooms(new RuinBuilder(level,clip,origin.above(FLOOR),seed),seed).mausoleum();
            else tomb(0, 5);
            mausoleumChest(0, -5);
        }
    }

    static int radius(Room room) {
        return switch (room) {
            case HALL -> 3;
            case STAIR, VAULT -> 7;
            default -> 6;
        };
    }

    boolean intersects(int x, int z, int r) {
        if (rotation!=Rotation.NONE) {
            var p=world(x,0,z);
            return clip.intersects(p.getX()-r,p.getZ()-r,p.getX()+r,p.getZ()+r);
        }
        return origin.getX()+x+r >= clip.minX() && origin.getX()+x-r <= clip.maxX()
                && origin.getZ()+z+r >= clip.minZ() && origin.getZ()+z-r <= clip.maxZ();
    }

    private boolean inside(int x, int y, int z) {
        if (rotation!=Rotation.NONE) return clip.isInside(world(x,y,z));
        return clip.isInside(origin.getX()+x, origin.getY()+y, origin.getZ()+z);
    }

    void put(int x, int y, int z, Block block) {
        put(x,y,z,block.defaultBlockState());
    }

    void put(int x, int y, int z, BlockState state) {
        if (inside(x,y,z)) level.setBlock(world(x,y,z), rotation==Rotation.NONE ? state : state.rotate(rotation), Block.UPDATE_CLIENTS);
    }

    void chest(int x, int y, int z, ResourceKey<LootTable> table) {
        if (inside(x,y,z)) Ruins.chest(level, origin.offset(x,y,z), table, seed ^ BlockPos.asLong(x,y,z));
    }

    void dispenser(int x, int y, int z, Direction facing, boolean splash) {
        if (!inside(x,y,z)) return;
        put(x,y,z,DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING,facing));
        if (level.getBlockEntity(origin.offset(x,y,z)) instanceof DispenserBlockEntity dispenser) {
            var ammo = PotionContents.createItemStack(splash ? Items.SPLASH_POTION : Items.TIPPED_ARROW,Potions.POISON);
            if (!splash) ammo.setCount(3);
            dispenser.setItem(4,ammo);
        }
    }

    boolean solid(int x, int y, int z) {
        return inside(x,y,z) && level.getBlockState(origin.offset(x,y,z)).isSolid();
    }

    static BlockState stairs(Direction facing, boolean inverted) {
        return STAIRS.defaultBlockState().setValue(StairBlock.FACING,facing)
                .setValue(StairBlock.HALF,inverted ? Half.TOP : Half.BOTTOM);
    }

    static BlockState fringe(boolean ripe) {
        return VINE.defaultBlockState().setValue(SpoulVine.FRUIT,ripe ? 2 : 0);
    }

    private static final BlockState SHELF = SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP);

    void chamber(int cx, int cz, Room room, int r, Set<Direction> exits, boolean burials) {
        boolean hall = room==Room.HALL;
        int floor = room==Room.VAULT ? FLOOR-1 : FLOOR;
        int roof = FLOOR + (hall ? 6 : 8);
        for (int dx=-r; dx<=r; dx++) for (int dz=-r; dz<=r; dz++) {
            int x=cx+dx, z=cz+dz;
            if (!inside(x,floor,z)) continue;
            int a=Math.max(Math.abs(dx),Math.abs(dz)), b=Math.min(Math.abs(dx),Math.abs(dz));
            // Cross the brick borders with narrow, sand-filled paths. Keep
            // firm paving in the centre and right at the stair landings.
            boolean soft = room==Room.NEST || hall && b<=1
                    || !hall && b<2 && a>1 && a<r-2;
            put(x,floor-3,z,SANDSTONE);
            put(x,floor-2,z,soft ? SOUL_SAND : SANDSTONE);
            put(x,floor-1,z,soft ? SOUL_SAND : SANDSTONE);
            Block paving = soft ? sand(x,z) : a==r-2 || b==2 ? NETHER_BRICKS : b<=1 ? SANDSTONE : SMOOTH;
            if (room==Room.VAULT && (dx==-2 || dx==3 || Math.abs(dz)==2) && a<=3) paving = NETHER_BRICKS;
            put(x,floor,z,paving);
            for (int y=floor+1; y<roof; y++) {
                Block block = CAVE_AIR;
                if (a==r) {
                    block = y==roof-1 ? CUT : b>=r-2 || hall ? SOUL_SAND : NETHER_BRICKS;
                } else if (y==roof-1 && (a==r-2 || b==2 && !hall)) {
                    block = SANDSTONE;
                }
                put(x,y,z,block);
            }
            put(x,roof,z,a>=r-1 ? SANDSTONE : SOUL_SAND);
        }
        if (hall) return;
        for (var dir : Direction.Plane.HORIZONTAL)
            gallery(cx,cz,dir,r,floor,exits.contains(dir));

        switch (room) {
            case STAIR -> entranceLights();
            case NEST -> nest(cx,cz);
            case VAULT -> vault(cx,cz,burials);
            case CRYPT -> {
                if (burials) break;
                tomb(cx,cz);
                if (((cx/STRIDE + cz/STRIDE) & 1)==0) chest(cx,FLOOR+1,cz,Ruins.CRYPT);
                for (int side : new int[]{-1,1}) {
                    put(cx+side*3,FLOOR+7,cz+side*3,CAP);
                    put(cx+side*3,FLOOR+6,cz+side*3,fringe(true));
                    put(cx+side*3,FLOOR+1,cz-side*3,SHROOM);
                }
            }
        }
    }

    // A shared bay for each room wall. Blind bays have two burial shelves
    // set against recessed Nether brick. Open bays lead to the next gallery.
    private void gallery(int cx, int cz, Direction dir, int r, int floor, boolean open) {
        var side = dir.getClockWise();
        int roof = FLOOR+8;
        for (int s=1-r; s<r; s++) {
            int x=cx+(r-1)*dir.getStepX()+s*side.getStepX();
            int z=cz+(r-1)*dir.getStepZ()+s*side.getStepZ();
            if (!inside(x,floor,z)) continue;
            int a = Math.abs(s);
            if (a==r-1) {
                for (int y=floor+1; y<roof; y++) put(x,y,z,SOUL_SAND);
            } else if (a==r-2) {
                brickPost(x,floor,z,roof);
            } else if (open && a>2) {
                for (int y=floor+1; y<roof; y++) put(x,y,z,y>=roof-2 ? CUT : SOUL_SAND);
            } else if (open ? a==2 : a==r-3) {
                pier(x,floor,z,roof);
            } else if (open) {
                if (floor<FLOOR) put(x,FLOOR,z,stairs(dir,false));
                for (int y=FLOOR+5; y<roof; y++) put(x,y,z,y==FLOOR+5 ? CUT : SANDSTONE);
                if (a==1) put(x,FLOOR+4,z,stairs(s>0 ? side : side.getOpposite(),true));
            } else {
                put(x,floor+2,z,SLAB);
                put(x,floor+4,z,SHELF);
                if (a==r-4) put(x,floor+5,z,stairs(s>0 ? side : side.getOpposite(),true));
                for (int y=floor+6; y<roof; y++) put(x,y,z,y==floor+6 ? CUT : SANDSTONE);
            }
        }
    }

    private void pier(int x, int floor, int z, int roof) {
        for (int y=floor+1; y<roof; y++)
            put(x,y,z,y==floor+2 ? CHISELED : y==floor+1 || y==floor+3 ? SMOOTH : CUT);
    }

    private void brickPost(int x, int floor, int z, int roof) {
        for (int y=floor+1; y<roof; y++)
            put(x,y,z,y==floor+1 || y>=roof-2 ? NETHER_BRICKS : NETHER_BRICK_FENCE);
    }

    private void entranceLights() {
        for (int sx : new int[]{-1,1}) for (int sz : new int[]{-1,1}) {
            int x=sx*5, z=sz*5;
            put(x,FLOOR+1,z,NETHER_BRICK_FENCE);
            put(x,FLOOR+2,z,SoulBlocks.FRUIT.defaultBlockState().setValue(SpoulVine.Fruit.SIDE,1));
            for (int y=4; y<=7; y++) put(x,FLOOR+y,z,STEM);
            for (int i=0; i<2; i++) {
                int u=x-(i==0 ? sx : 0), v=z-(i==1 ? sz : 0);
                if (u==4) continue; // Keep the return flight clear.
                put(u,FLOOR+6,v,CAP);
                put(u,FLOOR+5,v,fringe(false));
            }
            if (sx<0) {
                put(x+1,FLOOR+1,z-sz,SHROOM);
                put(x+1,FLOOR+6,z-sz,CAP);
                put(x+1,FLOOR+5,z-sz,fringe(false));
                put(x+2,FLOOR+1,z-sz,SHROOM);
            }
        }
    }

    private void nest(int cx, int cz) {
        // Preserve a continuous sand lid over both prizes. The spawner samples
        // only one block up, so give it shallow hollows among the outer roots.
        for (int dx=-3; dx<=3; dx++) for (int dz=-3; dz<=3; dz++) {
            int a = Math.abs(dx), b = Math.abs(dz);
            if (a>=2 && b>=2 && a+b<=5) {
                put(cx+dx,FLOOR,cz+dz,CAVE_AIR);
                put(cx+dx,FLOOR-1,cz+dz,SOUL_SAND);
                put(cx+dx,FLOOR-2,cz+dz,SOUL_SAND);
            }
        }
        int handed = (seed & 1)==0 ? -1 : 1;
        for (int sz : new int[]{-1,1}) {
            int sx = handed*sz;
            int x=cx+sx*3, z=cz+sz*3;
            int top = FLOOR + (sz>0 ? 5 : 4);
            for (int y=FLOOR+1; y<=top-2; y++) put(x,y,z,STEM);
            put(x-sx,top-2,z,STEM);
            put(x-sx,top-1,z,STEM);
            for (int i=-1; i<=1; i++) for (int j=-1; j<=1; j++) {
                if (i==-1 && j==1) continue;
                int u=x+sx*(i-1), v=z+sz*j;
                put(u,top,v,CAP);
                if (i==0 && j==0) continue;
                if (i==1 && j==-1 || i==-1 && j==0) put(u,top-1,v,fringe(i==-1));
                else if (j==1) put(u,top-1,v,fringe(false));
            }
            put(x-sx,top+1,z,SHROOM);
            put(x-sx,top-1,z-sz,fringe(false));
            put(x,FLOOR+1,z-2*sz,SHROOM);
            put(x-2*sx,FLOOR+1,z,SHROOM);
            put(x,FLOOR+1,cz-sz*3,SHROOM);
            put(x-sx,FLOOR+1,cz-sz,SHROOM);
            put(cx-sx,FLOOR+1,z-sz,SHROOM);
            put(cx,FLOOR+1,z,SHROOM);
            put(x,FLOOR+7,cz-sz*2,CAP);
            put(x,FLOOR+6,cz-sz*2,fringe(false));
        }
        put(cx,FLOOR,cz,SOUL_SAND);
        put(cx+2,FLOOR,cz,SOUL_SAND);
        put(cx,FLOOR-1,cz,SPAWNER);
        if (inside(cx,FLOOR-1,cz) && level.getBlockEntity(origin.offset(cx,FLOOR-1,cz)) instanceof SpawnerBlockEntity spawner)
            spawner.setEntityId(WastesMobs.GHOUL,RandomSource.create(seed));
        chest(cx+2,FLOOR-1,cz,Ruins.CRYPT);
    }

    private void tomb(int cx, int cz) {
        for (int dx=-1; dx<=1; dx++) for (int dz=-1; dz<=1; dz++) {
            put(cx+dx,FLOOR,cz+dz,NETHER_BRICKS);
            if (dx==0) put(cx,FLOOR+1,cz+dz,dz==0 ? CHISELED : CUT);
            else put(cx+dx,FLOOR+1,cz+dz,SLAB);
        }
        put(cx,FLOOR+2,cz+1,SHROOM);
    }

    private void mausoleumChest(int x, int z) {
        for (int sign : new int[]{-1,1}) {
            put(x+sign,FLOOR+1,z,CHISELED);
            put(x+sign,FLOOR+2,z,SLAB);
            put(x+sign,FLOOR+6,z,CAP);
            put(x+sign,FLOOR+5,z,fringe(true));
        }
        if (!inside(x,FLOOR+1,z)) return;
        Ruins.chest(level,origin.offset(x,FLOOR+1,z),
                SoulBlocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING,Direction.SOUTH),Ruins.CRYPT,seed);
    }

    private void vault(int cx, int cz, boolean burials) {
        // The floor drops at the thresholds so the original chest and lock
        // coordinates now sit one step above it on a carved dais.
        for (int dx=-1; dx<=2; dx++) for (int dz=-1; dz<=1; dz++)
            put(cx+dx,FLOOR,cz+dz,dx==-1 || dx==2 ? CHISELED : NETHER_BRICKS);
        for (int sign : new int[]{-1,1}) {
            for (int x=0; x<=1; x++)
                put(cx+x,FLOOR,cz+2*sign,stairs(sign<0 ? Direction.SOUTH : Direction.NORTH,false));
            put(cx+(sign<0 ? -1 : 2),FLOOR+1,cz,WALL);
        }
        for (int i=0; i<=1; i++) {
            put(cx+i,FLOOR,cz,REDSTONE_BLOCK);
            var state = SoulBlocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING,Direction.NORTH)
                    .setValue(ChestBlock.TYPE,i==0 ? ChestType.LEFT : ChestType.RIGHT);
            if (inside(cx+i,FLOOR+1,cz))
                Ruins.chest(level,world(cx+i,FLOOR+1,cz),state.rotate(rotation),Ruins.VAULT,seed+i);
        }
        // A central cluster of pendant lights and a smaller light in each bay.
        for (int x=-1; x<=2; x++) for (int z=-1; z<=1; z++) {
            int u=cx+x, v=cz+z;
            boolean middle = x==0 || x==1;
            put(u,FLOOR+7,v,CAP);
            boolean longDrop = middle && (z==0 || z==2*x-1);
            if (longDrop) put(u,FLOOR+6,v,SpoulVine.link());
            put(u,FLOOR+(longDrop ? 5 : 6),v,fringe(z==0 || longDrop));
        }
        for (int x : new int[]{-4,4}) for (int z : new int[]{-4,4}) {
            put(cx+x,FLOOR+7,cz+z,CAP);
            put(cx+x,FLOOR+6,cz+z,fringe(true));
        }
        for (int dx : new int[]{-3,3}) {
            var start = world(cx+dx,FLOOR+1,cz-(burials ? 2 : 1));
            if (clip.isInside(start)) guard(start,List.of(start));
        }
    }

    void guard(BlockPos start, List<BlockPos> route) {
        var guard = WastesMobs.RIPPER.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
        if (guard == null) return;
        var facing = rotation.rotate(Direction.NORTH);
        guard.snapTo(start, facing.toYRot(), 0);
        guard.setYHeadRot(facing.toYRot());
        guard.setYBodyRot(facing.toYRot());
        guard.guard(start, route);
        guard.setCustomName(Ripper.GUARD_NAME);
        guard.setPersistenceRequired();
        level.addFreshEntity(guard);
    }

    private Block sand(int x, int z) {
        return Math.floorMod(seed + x*31L + z*17L, 23) == 0 ? SoulBlocks.SAND : SOUL_SAND;
    }

    private void passage(int cx, int cz, Direction dir, int radius) {
        var side = dir.getClockWise();
        for (int t=radius; t<=STRIDE/2; t++) for (int s=-3; s<=3; s++) {
            int x=cx+t*dir.getStepX()+s*side.getStepX();
            int z=cz+t*dir.getStepZ()+s*side.getStepZ();
            if (!inside(x,FLOOR,z)) continue;
            int a = Math.abs(s);
            boolean arch = t==3 || t==8;
            boolean border = t==radius || t==STRIDE/2 || t==STRIDE/2-2;
            put(x,FLOOR-2,z,a<=1 ? SOUL_SAND : SANDSTONE);
            put(x,FLOOR-1,z,a<=1 ? SOUL_SAND : SANDSTONE);
            put(x,FLOOR,z,a>=2 || border ? NETHER_BRICKS : t==9 ? CUT : sand(x,z));
            for (int y=1; y<=5; y++)
                put(x,FLOOR+y,z,a!=3 ? CAVE_AIR : arch ? NETHER_BRICKS : y==5 ? SANDSTONE : SOUL_SAND);
            put(x,FLOOR+6,z,SANDSTONE);
            if (a==3) continue;
            if (arch) {
                if (a==2) pier(x,FLOOR,z,FLOOR+6);
                else {
                    put(x,FLOOR+5,z,CUT);
                    if (a==1) put(x,FLOOR+4,z,stairs(s<0 ? side.getOpposite() : side,true));
                }
            } else if (a==2) {
                if (t==5 || t==10) brickPost(x,FLOOR,z,FLOOR+6);
                else {
                    put(x,FLOOR+5,z,SHELF);
                    if (Math.floorMod(seed+x*17L+z*31L,11)==0) put(x,FLOOR+1,z,SHROOM);
                }
            } else if (a==0 && (t==5 || t==10)) {
                put(x,FLOOR+5,z,CAP);
                put(x,FLOOR+4,z,fringe(t==10 && Math.floorMod(seed+x*3L+z*7L,3)==0));
            }
        }
    }
}
