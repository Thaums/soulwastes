package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.*;

import java.util.*;

import static dev.thaums.soulwastes.CatacombPlan.*;

public class WastesTests {
    @GameTest public void doubleHeightGalleries(GameTestHelper h) {
        for (int seed=0; seed<256; seed++) {
            var plan = new CatacombPlan(seed);
            var copy = new CatacombPlan(seed);
            var occupied = new HashSet<Integer>();
            for (int post : plan.patrols) {
                var start = new BlockPos(x(post),0,z(post));
                var route = plan.route(post,start);
                h.assertTrue(route.contains(start) && route.getFirst().equals(route.getLast())
                        && route.equals(copy.route(post,start)), "unstable guard circuit");
                int shafts=0, length=0;
                for (int i=1; i<route.size(); i++) {
                    var a = route.get(i-1);
                    var b = route.get(i);
                    int from = nearestCell(a), to = nearestCell(b);
                    h.assertTrue(plan.room(from)==Room.SHAFT || plan.room(from)==Room.HALL,
                            "tall crypt intrudes into a gallery");
                    length += a.distManhattan(b);
                    if (from==to) {
                        h.assertTrue(plan.room(from)==Room.SHAFT && a.distManhattan(b)==RISE, "missing shaft");
                        shafts++;
                    } else {
                        var exits = a.getY()==0 ? plan.exits(from) : plan.upperExits(from);
                        h.assertTrue(a.getY()==b.getY() && a.distManhattan(b)==STRIDE
                                && exits.stream().anyMatch(d -> neighbor(from,d)==to), "blocked patrol lane");
                    }
                }
                h.assertTrue(shafts==2 && length==170, "short patrol");
                for (int cell : route.stream().mapToInt(WastesTests::nearestCell).distinct().toArray())
                    h.assertTrue(occupied.add(cell), "patrol lanes overlap");
            }
        }
        h.succeed();
    }

    @GameTest public void legacyGuardRoutesFollowGalleries(GameTestHelper h) {
        for (long seed=1; seed<=256; seed++) {
            var plan = new CatacombPlan(seed,false);
            var copy = new CatacombPlan(seed,false);
            for (int cell : plan.patrols) {
                var start = new BlockPos(x(cell),11,z(cell));
                var path = plan.route(cell,start);
                h.assertTrue(path.contains(start) && path.equals(copy.route(cell,start)), "lost guard post");
                int length = 0;
                for (int i=1; i<path.size(); i++) {
                    var a = path.get(i-1);
                    var b = path.get(i);
                    var step = b.subtract(a);
                    h.assertTrue(step.getY()==0 && (step.getX()==0 ^ step.getZ()==0), "cut a corner");
                    length += a.distManhattan(b);
                    int from = nearestCell(a), to = nearestCell(b);
                    if (from!=to) h.assertTrue(plan.exits(from).stream().anyMatch(dir -> neighbor(from,dir)==to),
                            "patrol went through a wall");
                }
                h.assertTrue(length>=26 && length<=92, "patrol length outside expected range");
            }
        }
        h.succeed();
    }

    private static int nearestCell(BlockPos point) {
        return ENTRY + Math.round((float)point.getX()/STRIDE) + SIDE*Math.round((float)point.getZ()/STRIDE);
    }

    @GameTest public void connectedMazes(GameTestHelper h) {
        var layouts = new HashSet<String>();
        for (long seed = 1; seed <= 128; seed++) {
            var plan = new CatacombPlan(seed);
            var queue = new ArrayDeque<Integer>();
            var seen = new HashSet<Integer>();
            var signature = new StringBuilder();
            queue.add(ENTRY);
            while (!queue.isEmpty()) {
                int cell = queue.removeFirst();
                if (!seen.add(cell)) continue;
                signature.append(plan.exits(cell));
                for (var d : plan.exits(cell)) {
                    int next = neighbor(cell, d);
                    h.assertTrue(plan.exits(next).contains(d.getOpposite()), "unpaired doorway");
                    queue.add(next);
                }
            }
            h.assertTrue(seen.size() == CELLS && plan.patrols.length == 3, "unreachable room or no patrol");
            layouts.add(signature.toString());
        }
        h.assertTrue(layouts.size() > 120, "repetitive maze layouts");
        h.succeed();
    }

    private void checkTread(GameTestHelper h, BlockPos p, Direction up) {
        var level = h.getLevel();
        var tread = level.getBlockState(p);
        h.assertTrue(tread.is(SoulBlocks.STAIRS) && tread.getValue(StairBlock.FACING)==up,
                "missing or reversed stair at "+p);
        for (int y=1; y<=3; y++)
            h.assertTrue(level.getBlockState(p.above(y)).getCollisionShape(level,p.above(y)).isEmpty(),
                    "low ceiling above "+p);
    }

    @GameTest public void separateRuinGrids(GameTestHelper h) {
        var sets = h.getLevel().registryAccess().lookupOrThrow(Registries.STRUCTURE_SET);
        var small = sets.getOrThrow(ResourceKey.create(Registries.STRUCTURE_SET, SoulWastes.id("ruins"))).value();
        var large = sets.getOrThrow(ResourceKey.create(Registries.STRUCTURE_SET, SoulWastes.id("catacombs"))).value();
        var ruins = (RandomSpreadStructurePlacement)small.placement();
        var maze = (RandomSpreadStructurePlacement)large.placement();
        h.assertTrue(ruins.spacing()==10 && ruins.separation()==6 && small.structures().size()==2,
                "Small ruins lost their original spacing");
        h.assertTrue(maze.spacing()==14 && maze.separation()==10 && large.structures().size()==1
                && large.structures().getFirst().structure().is(SoulWastes.id("catacombs")), "Wrong catacomb placement");
        int kept=0, blocked=0;
        for (long seed : new long[]{1, 1337, -27, 981713}) {
            // Build actual piece bounds independently of the fast region lookup.
            var footprints = new ArrayList<BoundingBox>();
            var accepted = new ArrayList<BoundingBox>();
            for (int x=-140; x<=140; x+=14) for (int z=-140; z<=140; z+=14) {
                var cp = maze.getPotentialStructureChunk(seed,x,z);
                if (!maze.applyAdditionalChunkRestrictions(cp.x(),cp.z(),seed)) continue;
                var axes=CryptLayout.choose(seed,cp);
                var box=new Ruins.Piece(Ruins.Kind.CATACOMBS,cp.getMiddleBlockPosition(70),
                        seed,30,4,axes).getBoundingBox();
                footprints.add(box);
                if (!RuinSite.crowded(maze,seed,cp,axes)) {
                    h.assertTrue(accepted.stream().noneMatch(box::intersects),"Overlapping mazes at "+cp);
                    accepted.add(box);
                }
            }
            for (int x=-120; x<=120; x+=10) for (int z=-120; z<=120; z+=10) {
                var cp = ruins.getPotentialStructureChunk(seed,x,z);
                int cx=cp.getMiddleBlockX(), cz=cp.getMiddleBlockZ();
                for (int r : new int[]{Ruins.Kind.SHRINE.radius, Ruins.Kind.MAUSOLEUM.radius, CollectorLair.MOUTH}) {
                    boolean expected = footprints.stream().anyMatch(box -> box.intersects(cx-r,cz-r,cx+r,cz+r));
                    h.assertTrue(RuinSite.overlapsCatacomb(maze,seed,cp,r)==expected,"Wrong exclusion at "+cp);
                    if (r==Ruins.Kind.MAUSOLEUM.radius) {
                        if (expected) blocked++;
                        else kept++;
                    }
                }
            }
        }
        h.assertTrue(blocked>0 && kept>3*blocked,"Catacombs crowding out small ruins");
        h.succeed();
    }

    @GameTest public void ruinSitesRejectCliffs(GameTestHelper h) {
        for (var kind : Ruins.Kind.values()) {
            h.assertTrue(RuinSite.descent(kind,60,(r,lo,hi) -> true)==0, "rejected solid ground");
            h.assertTrue(RuinSite.descent(kind,60,(r,lo,hi) -> r<6)<0, "unsupported apron or cache");
        }
        var maze = Ruins.Kind.CATACOMBS;
        h.assertTrue(RuinSite.descent(Ruins.Kind.MAUSOLEUM,60,(r,lo,hi) -> hi<44 || lo>44)<0,
                "crypt in a cavern under a thin shelf");
        h.assertTrue(RuinSite.descent(maze,60,(r,lo,hi) -> r<47)<0, "far rooms over a drop");
        h.assertTrue(RuinSite.descent(maze,60,(r,lo,hi) -> hi<30 || lo>30 && r<40)<0,
                "stairs cross a void on the way to deep rock");
        h.assertTrue(RuinSite.descent(maze,60,(r,lo,hi) -> r<40 || hi<30)==34,
                "no deeper route with solid stairs");
        h.succeed();
    }

    @GameTest public void deepCatacombStairs(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(0,135,0));
        var ctx = StructurePieceSerializationContext.fromLevel(level);
        int extra = 34;
        var piece = new Ruins.Piece(Ruins.Kind.CATACOMBS,at,61,extra);
        var loaded = (Ruins.Piece)Ruins.PIECE.load(ctx,piece.createTag(ctx));
        h.assertTrue(loaded.tiered && loaded.burials && loaded.getLocatorPosition().equals(at) && loaded.extraDescent()==extra,
                "stair depth or surface entrance changed on reload");
        var old = piece.createTag(ctx);
        old.remove("Burials");
        h.assertTrue(!((Ruins.Piece)Ruins.PIECE.load(ctx,old)).burials,"old ruins acquired partial circuits");
        old.remove("Galleries");
        h.assertTrue(!((Ruins.Piece)Ruins.PIECE.load(ctx,old)).tiered,"old maze acquired phantom shafts");
        var clip = new BoundingBox(at).inflatedBy(8,21+extra,8);
        new RuinBuilder(level,clip,at,loaded.seed).build(loaded.kind,loaded.extraDescent());
        int y = -7;
        for (int left=extra; left>0;) {
            int length = RuinEntrance.flightLength(left);
            h.assertTrue(length>=4 && length<=8, "invalid switchback length");
            for (int i=0; i<length; i++) {
                checkTread(h,at.offset(3,y-i,3-i),Direction.SOUTH);
                checkTread(h,at.offset(0,y-length-i,4-length+i),Direction.NORTH);
            }
            for (int x=-1; x<=4; x++) {
                for (var turn : List.of(at.offset(x,y,4),at.offset(x,y-length,3-length)))
                    h.assertTrue(level.getBlockState(turn).isSolid() && level.isEmptyBlock(turn.above())
                            && level.isEmptyBlock(turn.above(2)), "blocked switchback at "+turn);
            }
            y -= 2*length;
            left -= 2*length;
        }
        for (int z=3; z>=-5; z--) checkTread(h,at.offset(3,z-10-extra,z),Direction.SOUTH);
        var base = at.above(RuinBuilder.FLOOR-extra);
        h.assertTrue(level.isEmptyBlock(base.offset(3,1,-6)) && level.isEmptyBlock(base.offset(3,2,-6)),
                "sealed bottom landing");
        for (var dir : Direction.Plane.HORIZONTAL) for (int i=0;i<=8;i++)
            for (int j=1; j<=2; j++) h.assertTrue(level.isEmptyBlock(base.relative(dir,i).above(j)),
                    "blocked deep passage");
        h.succeed();
    }

    @GameTest public void fallenShrine(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(0,220,0));
        var clip = new BoundingBox(at).inflatedBy(7,10,7);
        new RuinBuilder(level,clip,at,81).build(Ruins.Kind.SHRINE);
        int buried = 0, carvings = 0, vines = 0;
        for (var q : BlockPos.betweenClosed(at.offset(-6,-3,-6),at.offset(6,6,6))) {
            var state = level.getBlockState(q);
            if (state.is(SoulBlocks.CHEST)) {
                h.assertTrue(level.getBlockState(q.above()).is(Blocks.SOUL_SAND)
                        && level.getBlockState(q.above(2)).is(Blocks.SOUL_SAND), "exposed shrine cache");
                buried++;
            }
            if (state.is(SoulBlocks.CHISELED)) carvings++;
            if (state.is(SoulBlocks.VINE)) {
                h.assertTrue(state.canSurvive(level,q), "detached shrine growth");
                vines++;
            }
        }
        h.assertTrue(buried==1 && carvings>=3 && vines>=2, "incomplete shrine");
        h.succeed();
    }

    @GameTest public void ruinStairs(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(0,265,0));
        for (var kind : List.of(Ruins.Kind.CATACOMBS,Ruins.Kind.MAUSOLEUM)) {
            var clip = new BoundingBox(at).inflatedBy(8,20,8);
            new RuinBuilder(level,clip,at,kind.ordinal()+39).build(kind);
            for (int z=-3; z<=3; z++) for (int x=-1; x<=1; x++)
                checkTread(h,at.offset(x,-3-z,z),Direction.NORTH);
            for (int x=-1; x<=4; x++) {
                var landing = at.offset(x,-7,4);
                h.assertTrue(level.getBlockState(landing).isSolid() && level.isEmptyBlock(landing.above())
                        && level.isEmptyBlock(landing.above(2)), "blocked turn on the landing");
            }
            for (int z=3; z>=-5; z--) for (int x=3; x<=4; x++)
                checkTread(h,at.offset(x,z-10,z),Direction.SOUTH);
            var base = at.above(RuinBuilder.FLOOR);
            for (int x=2; x<=4; x++) for (int y=1; y<=2; y++)
                h.assertTrue(level.isEmptyBlock(base.offset(x,y,-6)), "sealed stair exit");
            if (kind==Ruins.Kind.CATACOMBS) {
                for (var dir : Direction.Plane.HORIZONTAL) for (int i=0;i<=8;i++)
                    for (int y=1; y<=2; y++)
                        h.assertTrue(level.isEmptyBlock(base.relative(dir,i).above(y)), "blocked "+dir+" aisle");
            } else {
                h.assertTrue(level.getBlockState(base.offset(0,1,-5)).is(SoulBlocks.CHEST)
                        && level.isEmptyBlock(base.offset(0,2,-5)), "missing or obstructed mausoleum chest");
            }
            at = at.above(32);
        }
        h.succeed();
    }

    @GameTest public void vaultAndGhoulNest(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(new BlockPos(0,170,0));
        var ctx = StructurePieceSerializationContext.fromLevel(level);
        var piece = new Ruins.Piece(Ruins.Kind.CATACOMBS,origin,61);
        var loaded = (Ruins.Piece)Ruins.PIECE.load(ctx,piece.createTag(ctx));
        h.assertTrue(loaded.getLocatorPosition().equals(origin) && loaded.seed == 61 && loaded.kind == piece.kind,
                "changed ruin on reload");
        var plan = new CatacombPlan(loaded.seed);
        for (int cell=0; cell<CELLS; cell++) {
            if (plan.room(cell)!=Room.VAULT && plan.room(cell)!=Room.NEST) continue;
            // The corner rooms are 40 blocks out in both axes. Test each clip
            // over the ticking GameTest chunk so its entities can be queried
            // immediately, even when the template borders an unloaded chunk.
            var center = ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(
                    origin.getY() + RuinBuilder.FLOOR + (plan.room(cell)==Room.NEST ? 16 : 0));
            var entrance = center.offset(-x(cell),-RuinBuilder.FLOOR,-z(cell));
            var clip = new BoundingBox(center).inflatedBy(7,10,7);
            new RuinBuilder(level,clip,entrance,loaded.seed).build(loaded.kind);
            if (plan.room(cell)==Room.NEST) {
                h.assertTrue(level.getBlockEntity(center.below()) instanceof SpawnerBlockEntity spawner
                        && spawner.getSpawner().getOrCreateDisplayEntity(level,center.below()) instanceof SpoulGhoul,
                        "missing concealed Ghoul spawner");
                h.assertTrue(level.getBlockState(center.east(2).below()).is(SoulBlocks.CHEST), "missing nest loot");
                h.assertTrue(level.getBlockState(center).is(Blocks.SOUL_SAND)
                        && level.getBlockState(center.east(2)).is(Blocks.SOUL_SAND),"exposed nest loot or spawner");
                for (var q : BlockPos.betweenClosed(center.offset(-5,0,-5),center.offset(5,7,5))) {
                    var state = level.getBlockState(q);
                    if (state.is(SoulBlocks.SHROOM) || state.is(SoulBlocks.VINE))
                        h.assertTrue(state.canSurvive(level,q),"unsupported fungus at "+q);
                }
                var p = SpiritTests.player(h,1.5);
                p.snapTo(Vec3.atBottomCenterOf(center.above()));
                var spawner = (SpawnerBlockEntity)level.getBlockEntity(center.below());
                var box = new AABB(center).inflate(5);
                for (int tick=0; tick<1200 && level.getEntitiesOfClass(SpoulGhoul.class,box).isEmpty(); tick++)
                    SpawnerBlockEntity.serverTick(level,center.below(),spawner.getBlockState(),spawner);
                h.assertTrue(!level.getEntitiesOfClass(SpoulGhoul.class,box).isEmpty(),"buried spawner unable to spawn");

            } else {
                var at = center.above();
                var state = level.getBlockState(at);
                h.assertTrue(level.getBlockState(center.north(2)).is(SoulBlocks.STAIRS)
                        && level.isEmptyBlock(center.north(3)), "vault dais is flush with the floor");
                h.assertTrue(state.is(SoulBlocks.CHEST) && CursedChest.locked(level,at,state), "vault is unlocked");
                var joined = ChestBlock.getContainer(SoulBlocks.CHEST,state,level,at,false);
                h.assertTrue(joined != null && joined.getContainerSize()==54, "vault not double");
                level.removeBlock(center,false);
                h.assertTrue(CursedChest.locked(level,at,state), "one redstone block opened the vault");
                level.removeBlock(center.east(),false);
                h.assertTrue(!CursedChest.locked(level,at,state), "vault stayed locked");
                h.assertTrue(level.getEntitiesOfClass(Ripper.class,new AABB(at).inflate(5)).size()==2, "missing guards");
            }
        }
        h.succeed();
    }

    @GameTest public void formationGap(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(1,127,1));
        var along = Direction.Plane.HORIZONTAL.getRandomDirection(RandomSource.create(49));
        for (int x=-8; x<=8; x++) for (int z=-4; z<=4; z++)
            level.setBlockAndUpdate(at.relative(along,x).relative(along.getClockWise(),z)
                    .above(x<-1 ? -2 : x>1 ? 1 : 0), Blocks.SOUL_SAND.defaultBlockState());
        for (int y=4;y<=7;y++) level.setBlockAndUpdate(at.above(y),Blocks.CAVE_AIR.defaultBlockState());
        h.assertTrue(!Outcrop.place(level,at,RandomSource.create(49),Outcrop.Shape.ARCH),"arch cut into protected air");
        for (var p : BlockPos.betweenClosed(at.offset(-8,-1,-8),at.offset(8,8,8)))
            h.assertTrue(!level.getBlockState(p).is(SoulBlocks.SANDSTONE),"failed arch left a partial support");
        for (int y=4;y<=7;y++) level.setBlockAndUpdate(at.above(y),Blocks.AIR.defaultBlockState());
        var random = RandomSource.create(49);
        h.assertTrue(Outcrop.place(level,at,random,Outcrop.Shape.ARCH), "failed arch");
        for (var p : BlockPos.betweenClosed(at.offset(-1,1,-1),at.offset(1,2,1)))
            h.assertTrue(level.isEmptyBlock(p),"arch is impassable");
        boolean cap = false;
        for (int y=4;y<=7;y++) cap |= level.getBlockState(at.above(y)).is(SoulBlocks.SANDSTONE);
        h.assertTrue(cap, "arch has no span");
        h.succeed();
    }

    @GameTest public void sandstoneShelves(GameTestHelper h) {
        var level = h.getLevel();
        var base = h.absolutePos(new BlockPos(0,198,0));
        for (var shape : List.of(Outcrop.Shape.BOULDER,Outcrop.Shape.PEDESTAL)) {
            for (var p : BlockPos.betweenClosed(base.offset(-5,0,-5),base.offset(5,0,5)))
                level.setBlockAndUpdate(p,Blocks.SOUL_SAND.defaultBlockState());
            h.assertTrue(Outcrop.place(level,base,RandomSource.create(12),shape),"missing "+shape);
            var blocks = new HashSet<BlockPos>();
            int[] layers = new int[8];
            for (var p : BlockPos.betweenClosed(base.offset(-5,1,-5),base.offset(5,7,5))) {
                var state = level.getBlockState(p);
                if (state.is(SoulBlocks.SANDSTONE) || state.is(SoulBlocks.SLAB)) {
                    layers[p.getY()-base.getY()]++;
                    blocks.add(p.immutable());
                    if (state.is(SoulBlocks.SLAB)) h.assertTrue(!level.isEmptyBlock(p.below()),"floating chip");
                }
            }
            var queue = new ArrayDeque<BlockPos>();
            queue.add(base.above());
            while (!queue.isEmpty()) {
                var p = queue.remove();
                if (blocks.remove(p)) for (var d : Direction.values()) queue.add(p.relative(d));
            }
            h.assertTrue(blocks.isEmpty(),"detached "+shape);
            if (shape==Outcrop.Shape.PEDESTAL)
                h.assertTrue(Math.max(layers[5],layers[6])>layers[3],"capstone has no overhang");
            else h.assertTrue(layers[1]>layers[2] && layers[2]>=2 && layers[4]==0,"missing low terraces");
            base = base.above(10);
        }
        h.succeed();
    }

    @GameTest public void terraceContours(GameTestHelper h) {
        int bare = 0, transitions = 0;
        var heights = new HashSet<Integer>();
        for (int z=-64;z<64;z++) {
            int previous = -1;
            for (int x=-64;x<64;x++) {
                var profile = SoulTerrain.profile(1,x,z);
                int sand = profile.sand(1,50);
                if (sand==0) bare++;
                if (previous>=0 && (sand==0)!=(previous==0)) transitions++;
                previous = sand;
                heights.add(profile.rise());
                h.assertTrue(profile.deposit()>=7,"shallow sandstone bed");
            }
        }
        h.assertTrue(heights.equals(Set.of(0,1,2,3)),"missing terrace level");
        h.assertTrue(bare>4000 && bare<10000 && transitions<3000,"no broad mixed paths");
        h.succeed();
    }

    @GameTest public void wildCanopy(GameTestHelper h) {
        var level = h.getLevel();
        var root = h.absolutePos(new BlockPos(0,95,0));
        level.setBlockAndUpdate(root.below(), Blocks.SOUL_SAND.defaultBlockState());
        h.assertTrue(SpoulGrowth.tree(level,root,RandomSource.create(4),true),"failed giant");
        var blocks = new HashSet<BlockPos>();
        var tiers = new HashSet<Integer>();
        int fruits = 0;
        boolean bend = false, undergrowth = false;
        for (var p : BlockPos.betweenClosed(root.offset(-9,0,-9),root.offset(9,16,9))) {
            var s = level.getBlockState(p);
            if (s.is(SoulBlocks.CAP) || s.is(SoulBlocks.STEM)) blocks.add(p.immutable());
            if (s.is(SoulBlocks.STEM) && (p.getX()!=root.getX() || p.getZ()!=root.getZ())) bend = true;
            if (s.is(SoulBlocks.CAP)) tiers.add(p.getY());
            if (s.is(SoulBlocks.SHROOM) && level.getBlockState(p.below()).is(SoulBlocks.CAP)) undergrowth = true;
            if (s.is(SoulBlocks.VINE) && s.getValue(SpoulVine.FRUIT)==2) {
                fruits++;
                h.assertTrue(level.isEmptyBlock(p.below()),"lamp touches lower shelf");
                var link = p.above();
                if (level.getBlockState(link).equals(SpoulVine.extension())) link = link.above();
                h.assertTrue(level.getBlockState(link).equals(SpoulVine.link()),"missing hanging stalk");
                h.assertTrue(level.getBlockState(link.above()).is(SoulBlocks.CAP),"lamp too far from cap to regrow");
            }
        }
        h.assertTrue(bend && tiers.size()>=4 && undergrowth,"missing branches, tiers or small fungi");
        h.assertTrue(fruits>0 && fruits<=6,"fruit count outside canopy budget");
        var queue = new ArrayDeque<BlockPos>();
        queue.add(root);
        while (!queue.isEmpty()) {
            var p = queue.remove();
            if (blocks.remove(p)) for (var dir : Direction.values()) queue.add(p.relative(dir));
        }
        h.assertTrue(blocks.isEmpty(),"disconnected stem or floating cap");
        h.succeed();
    }

    @GameTest public void compactCanopies(GameTestHelper h) {
        var level = h.getLevel();
        var root = h.absolutePos(new BlockPos(0,145,0));
        level.setBlockAndUpdate(root.below(), Blocks.SOUL_SAND.defaultBlockState());
        var random = RandomSource.create(222);
        for (int sample=0; sample<32; sample++) {
            SoulBlocks.SHROOM.plant(level,root,true);
            h.assertTrue(SpoulGrowth.tree(level,root,random,false),"clear growing space rejected");
            int lights = 0;
            for (var p : BlockPos.betweenClosed(root.offset(-4,0,-4),root.offset(4,8,4))) {
                var s = level.getBlockState(p);
                if (s.isAir()) continue;
                h.assertTrue(Math.abs(p.getX()-root.getX())<=3 && Math.abs(p.getZ()-root.getZ())<=3
                        && p.getY()<root.getY()+8,"cultivated cap exceeds 7x7x8");
                if (s.is(SoulBlocks.VINE) && s.getLightEmission()>0) lights++;
                level.setBlock(p,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
            }
            h.assertTrue(lights==1,"expected a single cultivated lamp");
        }
        h.succeed();
    }

    @GameTest public void cliffShelfAndStalk(GameTestHelper h) {
        var level = h.getLevel();
        // Keep the test cliff clear of the nearby mock ruins. Wild shelves require ordinary air.
        var wall = h.absolutePos(new BlockPos(0,118,0)).south(112);
        for (var pos : BlockPos.betweenClosed(wall.offset(1,-5,-4),wall.offset(5,4,6)))
            level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
        for (var pos : BlockPos.betweenClosed(wall.offset(0,-5,-4),wall.offset(0,4,4)))
            level.setBlockAndUpdate(pos, SoulBlocks.SANDSTONE.defaultBlockState());
        h.assertTrue(SpoulGrowth.shelf(level,wall,Direction.EAST,RandomSource.create(33)),"missing cliff shelf");
        h.assertTrue(level.getBlockState(wall.east()).is(SoulBlocks.STEM)
                && level.getBlockState(wall.east(2)).is(SoulBlocks.CAP),"shelf separated from wall");
        var cap = wall.south(6);
        level.setBlockAndUpdate(cap,SoulBlocks.CAP.defaultBlockState());
        var tip = cap.below(3);
        level.setBlockAndUpdate(cap.below(),SpoulVine.link());
        level.setBlockAndUpdate(cap.below(2),SpoulVine.extension());
        var bare = SoulBlocks.VINE.defaultBlockState().setValue(SpoulVine.FRUIT,1);
        level.setBlockAndUpdate(tip,bare);
        var random = RandomSource.create(6);
        for (int i=0;i<24 && level.getBlockState(tip)==bare;i++)
            SoulBlocks.VINE.randomTick(bare,level,tip,random);
        h.assertTrue(level.getBlockState(tip).getLightEmission()==11,"long vine failed to regrow");
        level.removeBlock(cap,false);
        h.assertTrue(level.isEmptyBlock(tip) && level.isEmptyBlock(cap.below()),"unsupported vine survived");
        h.succeed();
    }

    @GameTest public void guideWithBottle(GameTestHelper h) { follow(h,true); }
    @GameTest public void guideWithoutBottle(GameTestHelper h) { follow(h,false); }

    private void follow(GameTestHelper h, boolean bottle) {
        var p = SpiritTests.player(h,1.5);
        var level = p.level();
        var pos = h.absolutePos(new BlockPos(1,bottle?194:223,1));
        var grave = pos.east(15).below(2);
        Ruins.chest(level,grave,Ruins.REMAINS,92);
        level.setBlockAndUpdate(grave.above(),Blocks.SOUL_SAND.defaultBlockState());
        var soul = h.spawn(WastesMobs.SOUL,1,2,1);
        soul.setNature(LostSouls.Nature.KIND);
        soul.setPos(Vec3.atCenterOf(pos));
        p.snapTo(soul.position().add(0,0,-1));
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.GLASS_BOTTLE,2));
        LostSouls.interact(p,InteractionHand.MAIN_HAND,soul);
        h.assertTrue(soul.isAlive() && p.getMainHandItem().getCount()==2, "caught the guide early");
        for (int i=0;i<3;i++) {
            p.snapTo(soul.position().add(0,0,-1));
            for (int j=0;j<17;j++) soul.customServerAiStep(level);
            if (i==0) h.assertTrue(soul.getX()>pos.getX()+4 && soul.getX()<grave.getX()-5, "guide skipped the first stop");
        }
        h.assertTrue(soul.blockPosition().equals(grave.above(2)) && !soul.isInvisible(), "guide off target");
        p.snapTo(Vec3.atCenterOf(grave.north(2)));
        if (!bottle) p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        level.removeBlock(grave.above(),false);
        var hit = new BlockHitResult(Vec3.atCenterOf(grave),Direction.UP,grave,false);
        level.getBlockState(grave).useWithoutItem(level,p,hit);
        h.assertTrue(p.containerMenu!=p.inventoryMenu,"couldn't loot remains");
        p.closeContainer();
        if (bottle) {
            h.assertTrue(soul.isRemoved() && p.getMainHandItem().getCount()==1 &&
                    p.getInventory().contains(new ItemStack(LostSouls.bottles.get(LostSouls.Nature.KIND))), "bottle not filled");
        } else {
            h.assertTrue(!level.getEntitiesOfClass(ExperienceOrb.class,p.getBoundingBox().inflate(2)).isEmpty(),"no XP");
            for (int i=0; i<25; i++) soul.customServerAiStep(level);
            h.assertTrue(soul.isRemoved(),"guide never ascended");
        }
        h.succeed();
    }
}
