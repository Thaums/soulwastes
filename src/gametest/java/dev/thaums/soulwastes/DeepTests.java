package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.phys.AABB;
import java.util.*;

import static dev.thaums.soulwastes.DeepPlan.*;

public class DeepTests {
    @GameTest public void storeysAndConnections(GameTestHelper h) {
        var ctx=StructurePieceSerializationContext.fromLevel(h.getLevel());
        RuinSite.Rock solid=(r,low,high)->true;
        for (int i=0; i<300; i++) {
            var depth=RuinSite.depth(i,64,32,0,solid,solid);
            int levels=depth.levels();
            h.assertTrue(levels==3+i%3,"missing an eligible floor");
            var plan=new DeepPlan(i,levels);
            var occupied=new HashSet<BlockPos>();
            var kinds=EnumSet.noneOf(Passage.class);
            for (var route : plan.circuits) {
                h.assertTrue(route.getFirst().equals(route.getLast()),"open patrol");
                for (int j=1; j<route.size(); j++) {
                    var a=route.get(j-1);
                    var b=route.get(j);
                    int n=a.distManhattan(b);
                    var v=b.subtract(a);
                    for (int k=0; k<n; k++)
                        h.assertTrue(occupied.add(a.offset(v.getX()*k/n,v.getY()*k/n,v.getZ()*k/n)),"shared patrol lane");
                }
            }
            var seen=new HashSet<BlockPos>();
            seen.add(plan.find(Room.STAIR).at());
            boolean changed;
            do {
                changed=false;
                for (var link : plan.links) {
                    kinds.add(link.type());
                    var a=link.from().at();
                    var b=link.to().at();
                    if (seen.contains(a)) changed|=seen.add(b);
                    if (seen.contains(b)) changed|=seen.add(a);
                }
                for (var site : plan.sites.values()) if (site.room()==Room.SHAFT && seen.contains(site.at()))
                    for (int y : plan.decks) changed|=seen.add(site.at().atY(y));
            } while (changed);
            h.assertTrue(seen.equals(plan.sites.keySet()) && kinds.size()==Passage.values().length,"incomplete plan");
            if (i>=3) continue;
            var entrance=new BlockPos(8,64,8);
            int extra=depth.extra();
            var piece=new Ruins.Piece(Ruins.Kind.CATACOMBS,entrance,i,extra,levels);
            var copy=(Ruins.Piece)Ruins.PIECE.load(ctx,piece.createTag(ctx));
            h.assertTrue(copy.spiral && copy.alignVault && copy.nurseryHeight==QueenChamber.HEIGHT && copy.levels==levels && copy.extraDescent()==extra && copy.getLocatorPosition().equals(entrance)
                    && new DeepPlan(copy.seed,copy.levels).links.equals(plan.links),"changed on reload");
            var old=piece.createTag(ctx);
            old.remove("Spiral");
            old.remove("AlignVault");
            old.remove("BroodWing");
            var single=(Ruins.Piece)Ruins.PIECE.load(ctx,old);
            h.assertTrue(single.nurseryHeight==QueenChamber.SINGLE && single.getLocatorPosition().equals(entrance),
                    "Expanded an existing single vault");
            old.remove("HighVault");
            var legacy=(Ruins.Piece)Ruins.PIECE.load(ctx,old);
            h.assertTrue(!legacy.spiral && !legacy.alignVault && legacy.nurseryHeight==QueenChamber.LEGACY && legacy.levels==levels,"upgraded a partial ruin");
        }
        h.succeed();
    }

    @GameTest public void ruinDecorationMask(GameTestHelper h) {
        for (var block : List.of(SoulBlocks.SANDSTONE,SoulBlocks.CUT,SoulBlocks.SMOOTH,
                SoulBlocks.CHISELED,SoulBlocks.OSSUARY,SoulBlocks.CHEST))
            h.assertTrue(block.defaultBlockState().is(net.minecraft.tags.BlockTags.CANNOT_PLACE_BASALT_PILLAR_ON),
                    "basalt can root on "+block);
        // Two independent decoration passes share the destination protochunk.
        // Force the neighbouring feature to write basalt into actual carved air.
        var level=h.getLevel();
        var step=ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.FEATURES);
        for (var kind : Ruins.Kind.values()) {
            var chunks=StaticCache2D.<GenerationChunkHolder>create(0,0,1,(x,z) ->
                    new GenerationChunkHolder(new ChunkPos(x,z)) {
                        final ProtoChunk chunk=new ProtoChunk(getPos(),UpgradeData.EMPTY,level,level.palettedContainerFactory(),null);
                        @Override public ProtoChunk getChunkIfPresentUnchecked(ChunkStatus status) { return chunk; }
                        @Override public int getTicketLevel() { return 0; }
                        @Override public int getQueueLevel() { return 0; }
                        @Override protected void addSaveDependency(java.util.concurrent.CompletableFuture<?> dependency) {}
                    });
            var center=chunks.get(0,0).getChunkIfPresentUnchecked(ChunkStatus.EMPTY);
            var east=chunks.get(1,0).getChunkIfPresentUnchecked(ChunkStatus.EMPTY);
            var region=new WorldGenRegion(level,chunks,step,center);
            var neighbour=new WorldGenRegion(level,chunks,step,east);
            var origin=center.getPos().getMiddleBlockPosition(72);
            int depth=kind==Ruins.Kind.CATACOMBS ? 3 : kind==Ruins.Kind.MAUSOLEUM ? 1 : 0;
            var piece=new Ruins.Piece(kind,origin,42,0,depth);
            piece.postProcess(region,level.structureManager(),level.getChunkSource().getGenerator(),net.minecraft.util.RandomSource.create(42),
                    new BoundingBox(0,0,0,15,100,15),center.getPos(),origin);
            var floor=kind==Ruins.Kind.SHRINE ? origin : origin.above(RuinBuilder.FLOOR-top(depth));
            int air=0;
            var basalt=Blocks.BASALT.defaultBlockState();
            for (var p : BlockPos.betweenClosed(floor.offset(-2,1,-2),floor.offset(2,4,2))) {
                if (!region.getBlockState(p).is(Blocks.CAVE_AIR)) continue;
                air++;
                h.assertTrue(!neighbour.setBlock(p,basalt,2) && region.getBlockState(p).isAir(),"basalt entered "+kind);
            }
            h.assertTrue(air>0 && neighbour.setBlock(floor.below(10),basalt,2),"missing air or protected outside "+kind);
        }
        h.succeed();
    }

    private static boolean clear(ServerLevel level,BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level,p).isEmpty();
    }

    // Explore actual two-block-high spaces with solid footing. One-block
    // transitions allow stair blocks, but never flight or digging.
    static Set<BlockPos> walk(ServerLevel level,BlockPos start,BoundingBox bounds) {
        var seen=new HashSet<BlockPos>();
        var open=new ArrayDeque<BlockPos>();
        open.add(start);
        seen.add(start);
        while (!open.isEmpty()) {
            var p=open.removeFirst();
            for (var d : Direction.Plane.HORIZONTAL) {
                var q=p.relative(d);
                if (!clear(level,q)) {
                    if (!clear(level,p.above(2))) continue;
                    q=q.above();
                } else if (clear(level,q.below())) {
                    if (!clear(level,q.above())) continue;
                    q=q.below();
                }
                if (!bounds.isInside(q) || seen.contains(q) || !clear(level,q) ||
                        !clear(level,q.above()) || clear(level,q.below())) continue;
                seen.add(q);
                open.addLast(q);
            }
        }
        return seen;
    }

    @GameTest public void shaftStairways(GameTestHelper h) {
        var level=h.getLevel();
        var player=SpiritTests.player(h,1.5);
        for (int n=3; n<=5; n++) {
            var center=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(-54+(n-3)*25);
            var plan=new DeepPlan(n,n);
            var origin=center.offset(-plan.west,0,0);
            var box=new BoundingBox(center).inflatedBy(7,0,7).encapsulate(center.above(22));
            new DeepCatacomb(new RuinBuilder(level,box,origin,n),n,n).build();
            var seen=walk(level,center.east(5).above(),box);
            for (int y : plan.decks) for (var side : Direction.Plane.HORIZONTAL)
                h.assertTrue(seen.contains(center.relative(side,5).above(y+1)),"blocked staircase in "+n+" floors at "+y);
            int turn=Math.floorMod(n ^ new BlockPos(plan.west,0,0).hashCode(),4);
            player.snapTo(Vec3.atBottomCenterOf(center.offset(SpiralStair.point(turn,0,0)).above()));
            for (int i=0;i<n-1;i++) {
                int y=plan.decks[i];
                for (int j=0;j<=12;j++) {
                    var q=SpiralStair.point(turn,i,j);
                    var at=center.offset(q).above(y+1);
                    var tread=level.getBlockState(at);
                    if (tread.is(SoulBlocks.STAIRS)) {
                        var dir=tread.getValue(StairBlock.FACING);
                        h.assertTrue(j>0 && q.relative(dir.getOpposite()).equals(SpiralStair.point(turn,i,j-1)),
                                "backwards stair at "+at);
                        y++;
                        at=at.above();
                    }
                    h.assertTrue(seen.contains(at),"inaccessible tread at "+at);
                    // Walk a real player up without jumping or resetting at a turn.
                    if (j>0) {
                        var delta=q.subtract(SpiralStair.point(turn,i,j-1));
                        var step=Vec3.atLowerCornerOf(delta).scale(0.1).add(0,-0.08,0);
                        for (int k=0;k<10;k++) player.move(MoverType.SELF,step);
                        h.assertTrue(player.position().distanceTo(Vec3.atBottomCenterOf(at))<0.01,
                                "player stuck at "+player.position()+" climbing to "+at);
                    }
                }
                h.assertTrue(y==plan.decks[i+1],"flight missed landing");
            }
            for (int y=1; y<=20; y++)
                h.assertTrue(clear(level,center.above(y)),"shaft blocked");
        }
        h.succeed();
    }

    // Run the actual saved circuit with entity collisions enabled.
    private static void checkPatrol(ServerLevel level, List<BlockPos> expected) {
        var post=expected.getFirst();
        var data = TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        data.store("Patrol",BlockPos.CODEC.listOf(),expected);
        var patrol = GuardPatrol.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data.buildResult()));
        var wild = WastesMobs.RIPPER.create(level,EntitySpawnReason.NATURAL);
        for (var pos : new BlockPos[]{post,expected.get(2).south(5)}) {
            wild.snapTo(Vec3.atBottomCenterOf(pos));
            if (!wild.checkSpawnRules(level,EntitySpawnReason.NATURAL)
                    || !wild.checkSpawnRules(level,EntitySpawnReason.CHUNK_GENERATION))
                throw new AssertionError("Wild Ripper blocked in a gallery at "+pos);
        }
        var guard = WastesMobs.RIPPER.create(level,EntitySpawnReason.LOAD);
        guard.snapTo(Vec3.atBottomCenterOf(post));
        boolean upstairs = false, descended = false, rested = false, rounded = false;
        Vec3 before = Vec3.ZERO;
        int still = 0;
        // A full round trip at patrol speed, including turns over soul sand.
        for (int tick=0; tick<3000; tick++) {
            patrol.tick(level,guard);
            if (tick==0) {
                var saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
                patrol.save(saved);
                var input = TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),saved.buildResult());
                if (!input.read("Patrol",BlockPos.CODEC.listOf()).orElseThrow().equals(expected))
                    throw new AssertionError("Wrong route after loading guard at "+post);
            }
            var motion = guard.getDeltaMovement();
            guard.move(MoverType.SELF,motion);
            if (guard.getDeltaMovement().horizontalDistanceSqr()+1e-9 < motion.horizontalDistanceSqr())
                throw new AssertionError("Patrol slowed at "+guard.position()+" on "+expected);
            upstairs |= guard.getY() >= expected.get(3).getY()-0.1;
            descended |= upstairs && guard.getY()<post.getY()+1.2;
            still = motion.lengthSqr()<0.00001 ? still+1 : 0;
            rested |= still>=12;
            if (motion.length()>0.05 && before.length()>0.05) {
                if (motion.normalize().dot(before.normalize())<0.92)
                    throw new AssertionError("Abrupt turn at "+guard.position());
                rounded |= Math.abs(motion.y)>0.025 && motion.horizontalDistance()>0.025;
            }
            before = motion;
            if (descended && rested && rounded && guard.position().distanceToSqr(Vec3.atBottomCenterOf(post))<2.25)
                return;
        }
        throw new AssertionError("Incomplete patrol from "+post+" at "+guard.position()+" along "+expected
                +", climbed/descended/rested/rounded "+upstairs+"/"+descended+"/"+rested+"/"+rounded);
    }

    static void checkRoutes(ServerLevel level,BoundingBox box,BlockPos floor,DeepPlan plan) {
        var start=floor.offset(plan.find(Room.STAIR).at()).offset(3,1,-6);
        var walk=walk(level,start,box);
        for (var s : plan.sites.values()) {
            var spot=floor.offset(s.at()).above();
            boolean secret=s.room()==Room.SEALED || s.room()==Room.COLLAPSED;
            boolean accessible=false;
            for (var offset : BlockPos.betweenClosed(spot.offset(-3,-1,-3),spot.offset(3,1,3)))
                if (walk.contains(offset)) { accessible=true; break; }
            if (accessible==secret) throw new AssertionError("Unexpected access to "+s+" in "+plan.decks.length+" storeys");
        }
        for (var route : plan.circuits) checkPatrol(level,route.stream().map(floor::offset).toList());
        for (var l : plan.links) if (l.to().room()==Room.SEALED) checkWard(level,floor.offset(l.to().at()),l);
        checkDecay(level,floor,plan);
    }

    private static void checkDecay(ServerLevel level,BlockPos floor,DeepPlan plan) {
        int trunks=0,roots=0,fallen=0;
        for (var link : plan.links) {
            if (link.type()!=Passage.PROCESSION) continue;
            var dir=link.dir();
            var start=floor.offset(link.from().at());
            for (int t=link.from().room().radius+2;t<link.length()-link.to().room().radius-1;t++) {
                for (int x=-3;x<=3;x++) {
                    var base=start.relative(dir,t).relative(dir.getClockWise(),x);
                    if (!level.getBlockState(base.above(9)).isSolid())
                        throw new AssertionError("Open roof over ruined nave at "+base);
                    for (int y=1;y<=8;y++) {
                        var pos=base.above(y);
                        var state=level.getBlockState(pos);
                        if (state.is(SoulBlocks.STEM)) trunks++;
                        if (state.is(SoulBlocks.ROOTS)) roots++;
                        if (state.is(SoulBlocks.SLAB)) fallen++;
                        if (Math.abs(x)<=1 && y<=3 && !clear(level,pos))
                            throw new AssertionError("Blocked processional aisle at "+pos);
                        if ((state.is(SoulBlocks.ROOTS) || state.is(SoulBlocks.SHROOM)
                                || state.is(SoulBlocks.VINE)) && !state.canSurvive(level,pos))
                            throw new AssertionError("Unsupported growth or debris at "+pos+": "+state);
                    }
                }
            }
        }
        if (trunks<5 || roots<4 || fallen<4) throw new AssertionError("Missing overgrown or collapsed bay");
        var cave=plan.links.stream().filter(l->l.to().room()==Room.COLLAPSED).findFirst().orElseThrow();
        var center=floor.offset(cave.to().at());
        if (!(level.getBlockEntity(center.above()) instanceof CursedChest.Storage))
            throw new AssertionError("Collapse buried the loot");
        checkShell(level,center,cave);
    }

    private static void checkShell(ServerLevel level,BlockPos center,Link cave) {
        int h=cave.to().height();
        for (int z=3;z<=10;z++) for (int x=-4;x<=4;x++) for (int y=-2;y<=h+1;y++) {
            var pos=center.relative(cave.dir(),z).relative(cave.dir().getClockWise(),x).above(y);
            var state=level.getBlockState(pos);
            if (!state.getFluidState().isEmpty() || (y==-2 || y==h+1 || z==10 || Math.abs(x)==4)
                    && !state.isCollisionShapeFullBlock(level,pos))
                throw new AssertionError("Leaking grotto at "+pos);
            if ((state.is(SoulBlocks.SHROOM) || state.is(SoulBlocks.ROOTS) || state.is(SoulBlocks.VINE)) && !state.canSurvive(level,pos))
                throw new AssertionError("Unattached growth at "+pos);
        }
    }

    @GameTest public void splitGrotto(GameTestHelper h) {
        var level=h.getLevel();
        // Keep both copies outside the other tests' treasure rooms. This
        // comparison includes the untouched air around the grotto shell.
        var base=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(160).north(192);
        for (int n=3;n<=5;n++) {
            var plan=new DeepPlan(n,n);
            var cave=plan.links.stream().filter(l->l.to().room()==Room.COLLAPSED).findFirst().orElseThrow();
            var center=base.above(14*(n-3));
            var origin=center.subtract(cave.to().at());
            var area=new BoundingBox(center).inflatedBy(10,0,4).encapsulate(center.above(9)).encapsulate(center.below(2));
            RuinDecay.passage(new RuinBuilder(level,area,origin,n),cave,n);
            checkShell(level,center,cave);
            // Recreate the same cavern from strips in reverse order, including
            // a strip beyond both the old room and corridor bounding boxes.
            for (int x=10;x>=-10;x--) {
                var other=center.south(16);
                var strip=new BoundingBox(other.east(x)).inflatedBy(0,0,4)
                        .encapsulate(other.east(x).above(9)).encapsulate(other.east(x).below(2));
                RuinDecay.passage(new RuinBuilder(level,strip,origin.south(16),n),cave,n);
                for (int y=-2;y<=9;y++) for (int z=-4;z<=4;z++) {
                    var pos=center.offset(x,y,z);
                    h.assertTrue(level.getBlockState(pos)==level.getBlockState(pos.south(16)),"grotto seam at "+pos);
                }
            }
        }
        h.succeed();
    }

    @GameTest public void generatedCatacombRoutes(GameTestHelper h) {
        var level=h.getLevel();
        for (int n=3; n<=5; n++) {
            var base=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition((n-3)*60+50).east(112);
            var origin=base.above(16+top(n)+12);
            var piece=new Ruins.Piece(Ruins.Kind.CATACOMBS,origin,n,12,n);
            new RuinBuilder(level,piece.getBoundingBox(),origin,n).build(piece.kind,12,true,true,n);
            var plan=new DeepPlan(n,n);
            RegentTests.checkPairs(level,piece.getBoundingBox());
            checkRoutes(level,piece.getBoundingBox(),base,plan);
            // Start on the opposite upper gallery. The patrol needs to
            // descend a real shaft and approach the tripwire from the aisle.
            var crossing=plan.links.stream().filter(l->l.wired() && l.from().at().getZ()==plan.north)
                    .findFirst().orElseThrow();
            var wire=base.offset(crossing.wire());
            var bell=wire.relative(crossing.dir().getClockWise(),3).above();
            var start=base.offset(plan.circuits.getFirst().getFirst());
            var guard=level.getEntitiesOfClass(Ripper.class,new AABB(start).inflate(1),Ripper::patrolling).getFirst();
            guard.snapTo(Vec3.atBottomCenterOf(base.offset(plan.east,top(n)+1,plan.north)));
            ((BellBlock)Blocks.BELL).attemptToRing(level,bell,Direction.NORTH);
            h.assertTrue(guard.investigating(),"Patrol missed a generated alarm on "+n+" decks");
            for (int tick=0;tick<900 && guard.investigating() && guard.distanceToSqr(Vec3.atCenterOf(wire))>12;tick++) {
                guard.customServerAiStep(level);
                guard.move(MoverType.SELF,guard.getDeltaMovement());
            }
            h.assertTrue(guard.distanceToSqr(Vec3.atCenterOf(wire))<=12,"Patrol stopped at "+guard.position()
                    +" before reaching "+wire+" on "+n+" decks");
            BroodTests.rescue(h,base,plan,guard);
        }
        h.succeed();
    }

    @GameTest public void mausoleumVariants(GameTestHelper h) {
        var level=h.getLevel();
        for (int seed=0; seed<5; seed++) {
            var entrance=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(210).west(56+seed*20);
            var box=new BoundingBox(entrance).inflatedBy(8,21,8);
            new RuinBuilder(level,box,entrance,seed).build(Ruins.Kind.MAUSOLEUM,0,false,true,1);
            RegentTests.checkPairs(level,box);
            var center=entrance.below(16);
            for (int side : new int[]{-1,1}) {
                h.assertTrue(level.getBlockState(center.offset(side*2,2,0)).is(SoulBlocks.HUMAN_REGENT_STATUE),
                        "Missing human Regents in crypt "+seed);
                if (Mausoleum.style(seed)==Mausoleum.Style.NOBLE)
                    h.assertTrue(level.getBlockState(entrance.offset(side*3,2,1)).is(SoulBlocks.HUMAN_QUEEN_STATUE),
                            "Missing human Queen in noble mausoleum");
                if (Mausoleum.style(seed)==Mausoleum.Style.GRAND)
                    h.assertTrue(level.getBlockState(entrance.offset(side*5,2,-4)).is(SoulBlocks.HUMAN_RIPPER_STATUE),
                            "Missing human Ripper at grand entrance");
            }
            h.assertTrue(level.getBlockState(center.offset(-5,6,0)).is(SoulBlocks.ROOTS)
                    && level.getBlockState(center.offset(-5,1,1)).is(SoulBlocks.STEM)==(seed>=3),
                    "wrong degree of mausoleum decay for "+seed);
            for (var q : BlockPos.betweenClosed(center.offset(-4,-3,3),center.offset(-3,3,4)))
                h.assertTrue(level.isEmptyBlock(q),"blocked flight opening in mausoleum "+seed+" at "+q);
            var seen=walk(level,entrance.north(4).above(),box);
            h.assertTrue(seen.contains(center.offset(3,1,-6)) && seen.contains(center.offset(-1,1,-4)),
                    "blocked mausoleum stairs "+seed);
            h.assertTrue(level.getBlockState(center.offset(0,1,2)).getBlock() instanceof FuneraryStone
                    && level.getBlockState(center.offset(0,1,-5)).is(SoulBlocks.CHEST)
                    && level.getBlockState(center.offset(0,-3,4)).is(SoulBlocks.CHEST),"missing offerings "+seed);
        }
        h.succeed();
    }

    // Hold the guard in claw range for longer than its cooldown and windup.
    private static void watchGrave(ServerLevel level, Ripper guard) {
        for (int i=0;i<50;i++) {
            guard.tickCount++;
            guard.customServerAiStep(level);
        }
    }

    @GameTest public void patrolSparesSoullessGhouls(GameTestHelper h) {
        var level=h.getLevel();
        var grave=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(76);
        level.setBlockAndUpdate(grave.below(),Blocks.NETHER_BRICKS.defaultBlockState());
        level.setBlockAndUpdate(grave,SoulBlocks.BONES.defaultBlockState());
        var ghoul=h.spawn(WastesMobs.GHOUL,1,1,1);
        ghoul.snapTo(Vec3.atBottomCenterOf(grave));
        ghoul.setNoAi(false);
        ghoul.sleepInGrave();
        var guard=h.spawn(WastesMobs.RIPPER,1,1,1);
        var post=grave.west(2);
        guard.guard(post,List.of(post,post.south(8)));
        guard.snapTo(Vec3.atBottomCenterOf(post));
        guard.setNoAi(false);
        h.assertTrue(guard.hasLineOfSight(ghoul) && !LooseSouls.hasSoul(ghoul)
                && HostControl.available(ghoul),"Sleeping Ghoul should be a vacant undead host");
        watchGrave(level,guard);
        h.assertTrue(!ghoul.isNoAi() && !ghoul.hasAttached(SoulWastes.EMPTY)
                && ghoul.getAttached(WastesMobs.POSE)==SpoulGhoul.DORMANT,"Patrol consumed a sleeping Ghoul");
        level.removeBlock(grave,false);
        ghoul.tickCount=5;
        ghoul.customServerAiStep(level);
        watchGrave(level,guard);
        h.assertTrue(!ghoul.isNoAi() && !ghoul.hasAttached(SoulWastes.EMPTY)
                && ghoul.getAttached(WastesMobs.POSE)!=SpoulGhoul.DORMANT,"Patrol consumed an awakened Ghoul");
        var soul=h.spawn(WastesMobs.SOUL,1,1,1);
        LostSouls.invade(soul,ghoul);
        watchGrave(level,guard);
        h.assertTrue(!Spirits.occupied(ghoul) && ghoul.isAlive() && !ghoul.isNoAi()
                && !ghoul.hasAttached(SoulWastes.EMPTY) && guard.prey instanceof LostSoul
                && guard.getAttached(WastesMobs.POSE)==Ripper.RAGE,"Patrol failed to eject the occupying soul");
        // watchGrave ticks intent but holds both mobs still. Let the guard
        // catch the fleeing spirit before introducing a second occupant.
        var escaped=guard.prey;
        escaped.snapTo(guard.position());
        watchGrave(level,guard);
        h.assertTrue(escaped.isRemoved() && guard.prey==null,"Patrol kept chasing a caught soul");
        var player=SpiritTests.player(h,1.5);
        player.snapTo(Vec3.atBottomCenterOf(grave.east(2)));
        h.assertTrue(!LooseSouls.rip(ghoul,player),"Scythe found a native Ghoul soul");
        Spirits.separate(player,false);
        Spirits.enter(player,ghoul);
        h.assertTrue(player.getAttached(SoulWastes.HOST)==WastesMobs.GHOUL,"Ghoul refused possession");
        watchGrave(level,guard);
        h.assertTrue(SoulWastes.ghost(player) && ghoul.isAlive() && !Spirits.occupied(ghoul),
                "Patrol failed to eject the player from the Ghoul");
        player.snapTo(Vec3.atBottomCenterOf(grave.east(30)));
        watchGrave(level,guard);
        h.assertTrue(!ghoul.isNoAi() && !ghoul.hasAttached(SoulWastes.EMPTY)
                && guard.getAttached(WastesMobs.POSE)==Ripper.IDLE,"Patrol kept hunting the abandoned Ghoul");
        Spirits.disconnect(player);
        guard.discard();
        ghoul.discard();
        h.succeed();
    }

    @GameTest public void soulsAndSleepers(GameTestHelper h) {
        var p=SpiritTests.player(h,1.5);
        var level=p.level();
        var at=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(293);
        p.snapTo(Vec3.atBottomCenterOf(at));
        var grave=at.east(2);
        level.setBlockAndUpdate(grave,SoulBlocks.BONES.defaultBlockState());
        level.setBlockAndUpdate(grave.above(),Blocks.NETHER_BRICKS.defaultBlockState());
        var timid=h.spawn(WastesMobs.SOUL,1,1,1);
        timid.setNature(LostSouls.Nature.TIMID);
        timid.snapTo(Vec3.atBottomCenterOf(at.south()));
        timid.customServerAiStep(level);
        h.assertTrue(timid.noPhysics && timid.getDeltaMovement().x>0,"timid soul missed a hiding place");
        timid.discard();
        var ghoul=h.spawn(WastesMobs.GHOUL,1,1,1);
        ghoul.snapTo(Vec3.atBottomCenterOf(grave));
        ghoul.sleepInGrave();
        ghoul.tickCount=5;
        p.snapTo(Vec3.atBottomCenterOf(at.west(5)));
        ghoul.customServerAiStep(level);
        h.assertTrue(ghoul.getAttached(WastesMobs.POSE)==SpoulGhoul.DORMANT,"sleeper woke at a distance");
        level.removeBlock(grave,false);
        ghoul.customServerAiStep(level);
        h.assertTrue(ghoul.getAttached(WastesMobs.POSE)!=SpoulGhoul.DORMANT,"disturbed sleeper stayed dormant");
        ghoul.discard();
        h.succeed();
    }

    private static void checkWard(ServerLevel level, BlockPos center, Link link) {
        int r=link.to().room().radius, top=link.to().height()+1;
        var out=link.dir().getOpposite();
        var gate=center.relative(out,r);
        var right=link.dir().getClockWise();
        for (var pos : BlockPos.betweenClosed(center.offset(-r,-1,-r),center.offset(r,top,r))) {
            var offset=pos.subtract(center);
            int y=offset.getY();
            if (y!=-1 && y!=top && Math.max(Math.abs(offset.getX()),Math.abs(offset.getZ()))<r) continue;
            var state=level.getBlockState(pos);
            int s=offset.getX()*right.getStepX()+offset.getZ()*right.getStepZ();
            if (y>0 && y<=3 && Math.abs(s)<=1 && pos.equals(gate.relative(right,s).above(y))) {
                if (!state.is(SoulBlocks.WARD) || state.getValue(CryptWard.ROYAL) || state.getValue(CryptWard.PANEL)!=3*(3-y)+s+1
                        || state.getValue(BlockStateProperties.HORIZONTAL_FACING)!=out)
                    throw new AssertionError("Missing ward panel at "+pos);
            } else if (!state.is(SoulBlocks.WARD_STONE)) throw new AssertionError("Hole in crypt shell at "+pos);
            if (state.getDestroySpeed(level,pos)>=0 || state.getPistonPushReaction()!=PushReaction.IMMOVEABLE)
                throw new AssertionError("Movable ward at "+pos);
        }
    }

    @GameTest public void originalCryptLanding(GameTestHelper h) {
        var level=h.getLevel();
        var gate=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(277);
        var right=net.minecraft.core.Direction.EAST;
        var out=right.getClockWise();
        var box=new BoundingBox(gate).inflatedBy(7,5,7);
        var builder=new RuinBuilder(level,box,gate,0);
        for (int s=-1;s<=1;s++) for (int y=0;y<3;y++)
            level.setBlockAndUpdate(gate.relative(right,s).above(y),SoulBlocks.WARD.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING,out).setValue(CryptWard.PANEL,7-3*y+s));
        for (int side : new int[]{-2,2}) builder.statue(side,0,2,SoulBlocks.RIPPER_STATUE,out);
        var old=EntityTypes.ARMOR_STAND.create(level,EntitySpawnReason.STRUCTURE);
        old.snapTo(gate.relative(right,-2).relative(out,3),right.toYRot(),0);
        old.setShowArms(true);
        old.setNoBasePlate(true);
        old.setItemSlot(EquipmentSlot.HEAD,new ItemStack(
                Items.SKELETON_SKULL));
        for (var item : List.of(Items.LEATHER_CHESTPLATE,
                Items.LEATHER_LEGGINGS,Items.LEATHER_BOOTS)) {
            var stack=new ItemStack(item);
            stack.set(DataComponents.DYED_COLOR,
                    new DyedItemColor(0x392C2B));
            old.setItemSlot(old.getEquipmentSlotForItem(stack),stack);
        }
        level.addFreshEntity(old);
        old.setCustomName(Component.literal("Player exhibit"));
        CryptLanding.upgrade(old);
        h.assertTrue(old.isAlive(),"Removed renamed armor stand");
        old.setCustomName(null);
        level.setBlockAndUpdate(gate.east(2).south(),Blocks.DIAMOND_BLOCK.defaultBlockState());
        CryptLanding.upgrade(old);
        h.assertTrue(old.isRemoved(),"Untouched old vessel survived the upgrade");
        h.assertTrue(level.getBlockState(gate.east(2).south()).is(Blocks.DIAMOND_BLOCK)
                && level.getBlockState(gate.east(2).south(2)).is(SoulBlocks.RIPPER_STATUE),"Overwrote a player's build");
        for (var part : FuneraryStatue.FIGURE) {
            var to=gate.west(2).south().above(part.offset);
            h.assertTrue(level.getBlockState(to)==SoulBlocks.RIPPER_STATUE.facing(out).setValue(FuneraryStatue.PART,part)
                    && level.isEmptyBlock(to.south()),"Old statue did not move intact: "+part);
        }
        h.succeed();
    }

    @GameTest public void crossingCryptWard(GameTestHelper h) {
        var p=SpiritTests.player(h,1.5);
        var level=p.level();
        var plan=new DeepPlan(7,4);
        var link=plan.links.stream().filter(l->l.to().room()==Room.SEALED).findFirst().orElseThrow();
        // Keep the doorway in a ticking chunk even when the batch starts on its edge.
        var center=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(260);
        var origin=center.subtract(link.to().at());
        var box=new BoundingBox(center).inflatedBy(11,10,11);
        new DeepCatacomb(new RuinBuilder(level,box,origin,7),7,4).build();
        checkWard(level,center,link);
        var inward=link.dir();
        var out=inward.getOpposite();
        var gate=center.relative(out,link.to().room().radius).above();
        var stands=level.getEntitiesOfClass(ArmorStand.class,new AABB(gate).inflate(4));
        h.assertTrue(stands.isEmpty(),"Ward supplied a free armor stand");
        for (int side : new int[]{-2,2}) {
            var plinth=gate.relative(out).relative(inward.getClockWise(),side);
            for (var part : FuneraryStatue.FIGURE) {
                var state=level.getBlockState(plinth.above(part.offset));
                h.assertTrue(state==SoulBlocks.RIPPER_STATUE.facing(out).setValue(FuneraryStatue.PART,part)
                        && level.isEmptyBlock(plinth.relative(out).above(part.offset)),"Misplaced statue "+part);
            }
        }
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Regalia.SEAL));
        level.getBlockState(gate).useWithoutItem(level,p,new net.minecraft.world.phys.BlockHitResult(
                Vec3.atCenterOf(gate),out,gate,false));
        h.assertTrue(p.getMainHandItem().is(Regalia.SEAL) && level.getBlockState(gate).is(SoulBlocks.WARD),
                "Ordinary crypt took the Queen's key");
        var start=Vec3.atBottomCenterOf(gate.relative(out));
        var move=Vec3.atLowerCornerOf(inward.getUnitVec3i()).scale(2);
        var end=start.add(move);
        p.snapTo(start);
        p.move(MoverType.SELF,move);
        h.assertTrue(p.position().distanceTo(start)<0.3 && new GlassPhasing(p,inward).path(p)==GlassPhasing.Path.NONE,
                "unassisted player passed the ward");
        p.snapTo(start);
        p.addEffect(new MobEffectInstance(PhaseEffect.EFFECT,200,0));
        p.move(MoverType.SELF,move);
        h.assertTrue(p.position().distanceTo(end)<0.01,"Phasing I could not enter");
        p.removeEffect(PhaseEffect.EFFECT);
        p.move(MoverType.SELF,move.scale(-1));
        h.assertTrue(p.position().distanceTo(start)<0.01,"trapped when phasing expired");
        p.addEffect(new MobEffectInstance(PhaseEffect.EFFECT,200,1));
        p.move(MoverType.SELF,move.scale(0.5));
        p.removeEffect(PhaseEffect.EFFECT);
        p.move(MoverType.SELF,move.scale(0.5));
        h.assertTrue(p.position().distanceTo(end)<0.01,"wedged when phasing expired mid-crossing");
        p.move(MoverType.SELF,move.scale(-1));
        p.move(MoverType.SELF,move);
        h.assertTrue(p.position().distanceTo(start)<0.3,"ward stayed open on return");
        p.snapTo(start.subtract(move));
        h.assertTrue(Spirits.separate(p,false),"could not leave body");
        p.snapTo(start);
        p.move(MoverType.SELF,move);
        h.assertTrue(p.position().distanceTo(start)<0.3 && Phasing.destination(p,inward)==null,
                "unhosted soul bypassed the ward");
        var visitor=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.TRIGGERED);
        visitor.snapTo(start.subtract(move));
        level.addFreshEntity(visitor);
        Spirits.enter(p,visitor);
        h.assertTrue(p.hasAttached(SoulWastes.HOST),"cannot possess a host brought to the crypt");
        p.snapTo(start);
        p.move(MoverType.SELF,move);
        h.assertTrue(p.position().distanceTo(end)<0.01,"possessed vessel could not enter");
        Spirits.exitHost(p);
        p.move(MoverType.SELF,move.scale(-1));
        h.assertTrue(p.position().distanceTo(start)<0.01,"soul trapped after leaving host");
        Spirits.enter(p,Spirits.of(p).body);
        h.succeed();
    }

    @GameTest public void guidesStayOutsideGlass(GameTestHelper h) {
        var p=SpiritTests.player(h,1.5);
        var level=p.level();
        var at=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(304).west(4);
        p.snapTo(Vec3.atBottomCenterOf(at));
        var chest=at.east(10);
        Ruins.chest(level,chest,Ruins.SEALED,52);
        for (int y=0; y<=1; y++) level.setBlockAndUpdate(chest.west(5).above(y),SoulBlocks.GLASS.defaultBlockState());
        var guide=h.spawn(WastesMobs.SOUL,2,2,1);
        guide.setNature(LostSouls.Nature.KIND);
        guide.snapTo(p.position().add(0,1,0));
        guide.guide.bind(chest);
        for (int i=0; i<12; i++) guide.customServerAiStep(level);
        h.assertTrue(guide.blockPosition().equals(chest.west(6)),"guide vanished behind the sealed wall");
        guide.discard();
        h.succeed();
    }
}
