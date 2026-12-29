package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import java.util.*;

import static dev.thaums.soulwastes.DeepPlan.*;

public class DeepTests {
    @GameTest public void storeysAndConnections(GameTestHelper h) {
        var ctx=StructurePieceSerializationContext.fromLevel(h.getLevel());
        for (int i=0; i<300; i++) {
            int levels=RuinSite.levels(i,64,(r,low,high)->true);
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
            int extra=64+RuinBuilder.FLOOR-RuinSite.base(64)-top(levels);
            var piece=new Ruins.Piece(Ruins.Kind.CATACOMBS,entrance,i,extra,levels);
            var copy=(Ruins.Piece)Ruins.PIECE.load(ctx,piece.createTag(ctx));
            h.assertTrue(copy.levels==levels && copy.extraDescent()==extra && copy.getLocatorPosition().equals(entrance)
                    && new DeepPlan(copy.seed,copy.levels).links.equals(plan.links),"changed on reload");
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
        for (int n=3; n<=5; n++) {
            var center=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(-54+(n-3)*25);
            var plan=new DeepPlan(n,n);
            var origin=center.offset(-plan.west,0,0);
            var box=new BoundingBox(center).inflatedBy(7,0,7).encapsulate(center.above(22));
            new DeepCatacomb(new RuinBuilder(level,box,origin,n),n,n).build();
            var seen=walk(level,center.east(5).above(),box);
            for (int y : plan.decks) for (var side : Direction.Plane.HORIZONTAL)
                h.assertTrue(seen.contains(center.relative(side,5).above(y+1)),"blocked staircase in "+n+" floors at "+y);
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
        var start=floor.above(top(plan.decks.length)+1).offset(3,0,-6);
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
                        if (state.is(SoulBlocks.RUBBLE)) fallen++;
                        if (Math.abs(x)<=1 && y<=3 && !clear(level,pos))
                            throw new AssertionError("Blocked processional aisle at "+pos);
                        if ((state.is(SoulBlocks.ROOTS) || state.is(SoulBlocks.SHROOM)
                                || state.is(SoulBlocks.VINE) || state.is(SoulBlocks.RUBBLE)) && !state.canSurvive(level,pos))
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
            if ((state.is(SoulBlocks.SHROOM) || state.is(SoulBlocks.ROOTS) || state.is(SoulBlocks.VINE)
                    || state.is(SoulBlocks.RUBBLE)) && !state.canSurvive(level,pos))
                throw new AssertionError("Unattached growth at "+pos);
        }
    }

    @GameTest public void splitGrotto(GameTestHelper h) {
        var level=h.getLevel();
        var base=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(160).north(96);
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
            checkRoutes(level,piece.getBoundingBox(),base,new DeepPlan(n,n));
        }
        h.succeed();
    }

    @GameTest public void mausoleumVariants(GameTestHelper h) {
        var level=h.getLevel();
        for (int seed=0; seed<5; seed++) {
            var entrance=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(210).west(56+seed*20);
            var box=new BoundingBox(entrance).inflatedBy(8,21,8);
            new RuinBuilder(level,box,entrance,seed).build(Ruins.Kind.MAUSOLEUM,0,false,true,1);
            var center=entrance.below(16);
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
