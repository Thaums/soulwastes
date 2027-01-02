package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import java.lang.reflect.Proxy;

import java.util.*;

import static dev.thaums.soulwastes.DeepPlan.*;

public class MazeTests {
    @GameTest public void queenControlsHerOwnCrypt(GameTestHelper h) {
        var level=h.getLevel();
        var a=new Ruins.Piece(Ruins.Kind.CATACOMBS,new BlockPos(8000,92,8000),315,0,5,CryptLayout.ORIGINAL);
        var b=new Ruins.Piece(Ruins.Kind.CATACOMBS,new BlockPos(8600,92,8000),316,0,3,CryptLayout.ORIGINAL);
        var edge=a.paving().offset(78,20,0);
        h.assertTrue(CatacombSpawns.protectedAt(level,a,edge),"Unloaded Queen left outer floor unguarded");
        h.assertTrue(CatacombSpawns.protectedAt(level,a,a.getLocatorPosition().above()),"Open entrance");
        h.assertFalse(CatacombSpawns.protectedAt(level,a,edge.above(12)),"Blocked surface above maze");
        h.assertFalse(CatacombSpawns.protectedAt(level,a,edge.east(12)),"Blocked beyond walls");
        var queen=h.spawn(WastesMobs.QUEEN,1,2,1);
        queen.bind(a.paving(),QueenChamber.HEIGHT,true);
        queen.kill(level);
        h.assertFalse(CatacombSpawns.protectedAt(level,a,edge),"Queen's death left crypt sealed");
        h.assertTrue(CatacombSpawns.protectedAt(level,b,b.paving().above()),"Released another Queen's crypt");
        h.succeed();
    }

    @GameTest public void submergedQueenWard(GameTestHelper h) {
        var level=h.getLevel();
        var ctx=StructurePieceSerializationContext.fromLevel(level);
        RuinSite.Rock solid=(radius,low,high)->true;
        int sea=32;
        h.assertTrue(RuinSite.depth(2,64,30,0,solid,solid)==null,"Hoard would cut through bedrock");
        // Clip to the uppermost courses. Simulate a lava ocean everywhere
        // outside the rock supporting the surface stair, including the shaft.
        for (int surface : new int[]{64,65}) for (int seed=0;seed<3;seed++) {
            var entrance=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(surface);
            var axes=CryptLayout.choose(seed,ChunkPos.containing(entrance));
            var depth=RuinSite.depth(seed,surface,sea,0,solid,solid);
            h.assertTrue(depth!=null && depth.levels()==3+seed && depth.extra()%2==0,"Bad switchback depth");
            var original=new Ruins.Piece(Ruins.Kind.CATACOMBS,entrance,seed,depth.extra(),depth.levels(),axes);
            var piece=(Ruins.Piece)Ruins.PIECE.load(ctx,original.createTag(ctx));
            var base=piece.paving();
            h.assertTrue(base.equals(original.paving()) && piece.getBoundingBox().minY()>0,"Unsafe or shifted hoard");
            var blocks=new HashMap<BlockPos,BlockState>();
            var ocean=(WorldGenLevel)Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[]{WorldGenLevel.class},(proxy,method,args)->{
                        if (method.getName().equals("getBlockState")) {
                            var p=(BlockPos)args[0];
                            return blocks.getOrDefault(p,(p.getY()<sea ? Blocks.LAVA : Blocks.AIR).defaultBlockState());
                        }
                        if (method.getName().equals("setBlock")) {
                            var p=(BlockPos)args[0];
                            if (p.getY()>=sea-1 && (Math.abs(p.getX()-entrance.getX())>8 || Math.abs(p.getZ()-entrance.getZ())>8))
                                throw new AssertionError("Exposed roof or fill at "+p+" for "+surface);
                            blocks.put(p.immutable(),(BlockState)args[1]);
                            return true;
                        }
                        return method.invoke(level,args);
                    });
            int r=CryptMaze.RADIUS;
            var clip=new BoundingBox(base.getX()-r,base.getY()+22,base.getZ()-r,base.getX()+r,sea+1,base.getZ()+r);
            piece.postProcess(ocean,level.structureManager(),level.getChunkSource().getGenerator(),
                    net.minecraft.util.RandomSource.create(42),clip,ChunkPos.containing(entrance),entrance);
            for (var v:QueenWing.Vault.SANCTUM) {
                var roof=base.offset(v.x,22,v.z);
                for (var p:BlockPos.betweenClosed(roof.offset(-11,0,-11),roof.offset(11,0,11))) {
                    if (blocks.get(p)!=SoulBlocks.WARD_STONE.defaultBlockState())
                        throw new AssertionError("Broken royal seal at "+p);
                    if (blocks.containsKey(p.atY(sea-2))) throw new AssertionError("Shallow ward at "+p);
                }
            }
            var cap=base.offset(axes.throne()).above(GrandShaft.ROOF);
            h.assertTrue(blocks.get(cap)==SoulBlocks.CHISELED.defaultBlockState(),"Missing Regent shaft roof");
        }
        h.succeed();
    }

    @GameTest public void surroundingCrypts(GameTestHelper h) {
        var layouts=new HashSet<Integer>();
        var pairs=new HashSet<Integer>();
        for (int seed=0;seed<180;seed++) {
            int n=3+seed%3;
            var axes=CryptLayout.choose(seed,new ChunkPos(63-seed,-51+2*seed));
            pairs.add(4*axes.entrance().get2DDataValue()+axes.shaft().get2DDataValue());
            var plan=new DeepPlan(seed,n,axes);
            h.assertTrue(plan.find(Room.STAIR).at().equals(axes.stairs().above(top(n)))
                    && plan.find(Room.GRAND).at().equals(axes.throne()),"Wrong side for "+axes);
            var vaults=plan.sites.values().stream().filter(s->s.room()==Room.VAULT).toList();
            h.assertTrue(vaults.size()>=3 && vaults.size()<=5 && vaults.stream().allMatch(s->s.exits().size()==1),"Open treasury "+seed);
            h.assertTrue(plan.circuits.size()==6 && plan.maze.scouts.size()==4*n && plan.maze.sentries.size()>=8*n,"Missing guards or hosts "+seed);
            var occupied=new HashSet<BlockPos>();
            var watch=new HashSet<Integer>();
            for (var post : plan.maze.sentries) {
                var p=post.at();
                h.assertTrue(occupied.add(p) && !plan.maze.scouts.contains(p.above()),"Shared body position "+p);
                watch.add(p.getY()*4+CryptMaze.wing(p));
            }
            h.assertTrue(watch.size()==4*n,"Wing without graves "+seed);
            var neighbours=new HashMap<BlockPos,List<BlockPos>>();
            for (var l : plan.links) {
                var a=l.from().at();
                var b=l.to().at();
                neighbours.computeIfAbsent(a,k->new ArrayList<>()).add(b);
                neighbours.computeIfAbsent(b,k->new ArrayList<>()).add(a);
            }
            var reached=new HashSet<BlockPos>();
            var queue=new ArrayDeque<BlockPos>();
            queue.add(plan.find(Room.STAIR).at());
            while (!queue.isEmpty()) {
                var p=queue.removeFirst();
                if (!reached.add(p)) continue;
                queue.addAll(neighbours.get(p));
                var room=plan.sites.get(p).room();
                if (room==Room.SHAFT || room==Room.GRAND) for (int y : plan.decks) queue.add(p.atY(y));
            }
            h.assertTrue(reached.size()==plan.sites.size(),"Detached gallery "+seed);
            var lanes=new HashSet<BlockPos>();
            for (var route : plan.circuits) {
                h.assertTrue(route.getFirst().equals(route.getLast()),"Open circuit");
                for (int i=1;i<route.size();i++) {
                    var a=route.get(i-1);
                    var b=route.get(i);
                    int length=a.distManhattan(b);
                    for (var p : BlockPos.betweenClosed(a,b)) if (!p.equals(b))
                        h.assertTrue(lanes.add(p.immutable()) && p.distManhattan(a)<length,"Overlapping patrol "+seed);
                }
            }
            layouts.add(neighbours.hashCode());
        }
        h.assertTrue(pairs.size()==16,"Entrance and Regent sides are coupled");
        h.assertTrue(layouts.size()==180,"Repeated floor plans");
        h.succeed();
    }

    private WorldGenLevel recording(ServerLevel level,List<Entity> spawns) {
        // Record spawns at the worldgen boundary. The level's entity index
        // only covers tracking chunks, smaller than this structure. Forward
        // block placement and collision queries to the actual server world.
        return (WorldGenLevel)Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{WorldGenLevel.class},(proxy,method,args)->{
                    if (method.getName().equals("addFreshEntity") && args[0] instanceof Entity e)
                        return spawns.add(e);
                    return method.invoke(level,args);
                });
    }

    @GameTest public void royalApproaches(GameTestHelper h) {
        var level=h.getLevel();
        var ctx=StructurePieceSerializationContext.fromLevel(level);
        var base=ChunkPos.containing(h.absolutePos(BlockPos.ZERO).east(208)).getMiddleBlockPosition(250);
        var legacy=new Ruins.Piece(Ruins.Kind.CATACOMBS,base.offset(CryptLayout.ORIGINAL.stairs()).above(40),
                13,12,3,CryptLayout.ORIGINAL).createTag(ctx);
        legacy.remove("EntranceSide");
        legacy.remove("RegentSide");
        legacy.remove("EntranceFlank");
        var old=(Ruins.Piece)Ruins.PIECE.load(ctx,legacy);
        h.assertTrue(old.axes.equals(CryptLayout.ORIGINAL) && old.paving().equals(base),"Moved an existing catacomb");

        var player=SpiritTests.player(h,1.5);
        int seed=0;
        for (var entranceSide : Direction.Plane.HORIZONTAL) for (var shaft : Direction.Plane.HORIZONTAL) {
            var axes=new CryptLayout(entranceSide,seed%2==0 ? 32 : -32,shaft);
            int n=3+seed%3;
            var stair=base.offset(axes.stairs()).above(top(n));
            var entrance=stair.above(28);
            var original=new Ruins.Piece(Ruins.Kind.CATACOMBS,entrance,seed++,12,n,axes);
            var piece=(Ruins.Piece)Ruins.PIECE.load(ctx,original.createTag(ctx));
            var spawns=new ArrayList<Entity>();
            var region=recording(level,spawns);
            var descent=new BoundingBox(stair).inflatedBy(8,1,8).encapsulate(entrance.above(7));
            var throne=base.offset(axes.throne());
            var gate=base.offset(axes.gate(piece.layout().decks[1]));
            // Generate only the stairwell and shaft. Split the shaft across
            // the mural to exercise clipping in both world axes.
            var lo=throne.offset(-12,-3,-12);
            var hi=throne.offset(12,23,12);
            boolean splitX=shaft.getAxis()==Direction.Axis.Z;
            var first=BoundingBox.fromCorners(lo,splitX ? new BlockPos(gate.getX(),hi.getY(),hi.getZ())
                    : new BlockPos(hi.getX(),hi.getY(),gate.getZ()));
            var second=BoundingBox.fromCorners(splitX ? new BlockPos(gate.getX()+1,lo.getY(),lo.getZ())
                    : new BlockPos(lo.getX(),lo.getY(),gate.getZ()+1),hi);
            for (var clip : List.of(descent,second,first))
                piece.postProcess(region,level.structureManager(),level.getChunkSource().getGenerator(),
                        net.minecraft.util.RandomSource.create(42),clip,ChunkPos.containing(entrance),entrance);
            h.assertTrue(piece.axes.equals(axes) && piece.paving().equals(base) && piece.getLocatorPosition().equals(entrance)
                    && DeepTests.walk(level,entrance.north(4).above(),descent).contains(stair.offset(3,1,-6)),
                    "Blocked or misplaced stairs "+axes);
            var bosses=spawns.stream().filter(Regent.class::isInstance).map(Regent.class::cast).toList();
            h.assertTrue(bosses.size()==1 && bosses.getFirst().throne.equals(throne)
                    && bosses.getFirst().shaftTurn.rotate(Direction.WEST)==shaft,"Misplaced Regent "+axes);
            var across=shaft.getCounterClockWise();
            for (int i=-1;i<=1;i++) for (int y=-1;y<=1;y++) {
                var state=level.getBlockState(gate.relative(across,i).above(y));
                h.assertTrue(state.is(SoulBlocks.WARD) && state.getValue(CryptWard.ROYAL)
                        && state.getValue(BlockStateProperties.HORIZONTAL_FACING)==shaft
                        && state.getValue(CryptWard.PANEL)==(1-y)*3+i+1,"Misaligned royal seal "+axes);
            }
            var corner=gate.relative(across,seed%2==0 ? 1 : -1).above((seed&2)==0 ? 1 : -1);
            player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Regalia.SEAL));
            level.getBlockState(corner).useWithoutItem(level,player,
                    new BlockHitResult(Vec3.atCenterOf(corner),shaft,corner,false));
            h.assertTrue(player.getMainHandItem().isEmpty(),"Seal survived opening "+axes);
            for (int i=-1;i<=1;i++) for (int y=-1;y<=1;y++)
                h.assertTrue(level.isEmptyBlock(gate.relative(across,i).above(y)),"Partially opened seal "+axes);
        }
        h.succeed();
    }

    @GameTest public void royalMaze(GameTestHelper h) {
        // Keep the full footprint clear of the other arena tests.
        var center=ChunkPos.containing(h.absolutePos(BlockPos.ZERO).west(208));
        checkMaze(h,center.getMiddleBlockPosition(270),23,5,new CryptLayout(Direction.NORTH,32,Direction.NORTH));
        h.succeed();
    }

    private void checkMaze(GameTestHelper h,BlockPos base,long seed,int n,CryptLayout axes) {
        var level=h.getLevel();
        var ctx=StructurePieceSerializationContext.fromLevel(level);
        var entrance=base.offset(axes.stairs()).above(28+top(n));
        var original=new Ruins.Piece(Ruins.Kind.CATACOMBS,entrance,seed,12,n,axes);
        var piece=(Ruins.Piece)Ruins.PIECE.load(ctx,original.createTag(ctx));
        var plan=piece.layout();
        var box=piece.getBoundingBox();
        h.assertTrue(piece.axes.equals(axes) && piece.getLocatorPosition().equals(entrance) && piece.paving().equals(base)
                && box.getCenter().atY(base.getY()).equals(base),"Shifted entrance or sanctum");
        var spawns=new ArrayList<Entity>();
        var region=recording(level,spawns);
        piece.postProcess(region,level.structureManager(),level.getChunkSource().getGenerator(),
                net.minecraft.util.RandomSource.create(42),box,ChunkPos.containing(entrance),entrance);
        var queens=spawns.stream().filter(RipperQueen.class::isInstance).toList();
        h.assertTrue(queens.size()==1 && queens.getFirst().blockPosition().equals(base.above(2)),"Queen outside heart");
        var queen=(RipperQueen)queens.getFirst();
        var inward=axes.shaft().getOpposite();
        var across=inward.getClockWise();
        var gate=base.offset(axes.landing(plan.decks[1])).relative(inward,9).above(2);
        var regents=spawns.stream().filter(Regent.class::isInstance).map(Regent.class::cast).toList();
        h.assertTrue(regents.size()==1 && regents.getFirst().throne.equals(base.offset(axes.throne()))
                && regents.getFirst().shaftTurn.rotate(Direction.EAST)==inward,"Misplaced Regent");
        for (int z=-1;z<=1;z++) for (int y=-1;y<=1;y++) {
            var state=level.getBlockState(gate.relative(across,z).above(y));
            h.assertTrue(state.is(SoulBlocks.WARD) && state.getValue(CryptWard.ROYAL)
                    && state.getValue(BlockStateProperties.HORIZONTAL_FACING)==axes.shaft()
                    && state.getValue(CryptWard.PANEL)==(1-y)*3+z+1,"Misaligned royal seal");
        }
        var inside=new HashSet<BlockPos>();
        var open=new ArrayDeque<BlockPos>();
        open.add(queen.blockPosition());
        while (!open.isEmpty()) {
            var p=open.removeFirst();
            var rel=p.subtract(base);
            if (Math.max(Math.abs(rel.getX()),Math.abs(rel.getZ()))>40 || rel.getY()<-4 || rel.getY()>21)
                h.fail("Gap in royal lining "+rel);
            for (var d : net.minecraft.core.Direction.values()) {
                var q=p.relative(d);
                if (inside.add(q) && !CryptWard.protectedBlock(level.getBlockState(q))) open.add(q);
            }
        }
        int loose=0;
        int high=top(n), below=plan.decks[n-2];
        for (var site:plan.sites.values()) {
            if (site.at().getY()!=high) continue;
            for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++) {
                var tile=base.offset(site.at()).offset(dx,0,dz);
                if (!level.getBlockState(tile).is(SoulBlocks.CRUMBLING)) continue;
                loose++;
                for (int offset=1;offset<high-below;offset++)
                    h.assertTrue(level.getBlockState(tile.below(offset)).isAir(),"Obstructed drop at "+tile);
                var landing=tile.below(high-below);
                h.assertTrue(level.getBlockState(landing).isCollisionShapeFullBlock(level,landing),"Missing landing "+landing);
            }
        }
        h.assertTrue(loose>=10,"Too few crumbling tiles "+loose);
        for (var v : QueenWing.Vault.SANCTUM) {
            var center=base.offset(v.x,0,v.z);
            var nobles=spawns.stream().filter(e->e instanceof Ripper r && r.noble!=null
                    && r.blockPosition().distSqr(center)<100).map(Ripper.class::cast).toList();
            h.assertTrue(nobles.size()==1,"Expected one Noble Ripper in "+v);
            var noble=nobles.getFirst();
            noble.customServerAiStep(level);
            h.assertTrue(noble.getAttachedOrElse(WastesMobs.POSE,-1)==Ripper.RUMMAGE
                    && Regalia.Robe.worn(noble)==Regalia.Robe.NOBLE && level.noCollision(noble,noble.getBoundingBox()),
                    "No clear gold to rummage through in "+v);
            int guards=0,marksmen=0,skulls=0,crowns=0;
            for (var e:spawns) if (e instanceof Draugr d && d.blockPosition().distManhattan(center)<24
                    && Math.abs(d.getX()-center.getX())<9 && Math.abs(d.getZ()-center.getZ())<9) {
                var at=d.blockPosition();
                h.assertTrue(d.posture()==Draugr.SLUMPED && !level.getBlockState(at).is(SoulBlocks.EGG)
                        && level.getBlockState(at.below()).isCollisionShapeFullBlock(level,at.below()),"Bad post at "+at);
                h.assertTrue(d.noble(),"Ordinary Draugr in the ward");
                for (var slot:net.minecraft.world.entity.EquipmentSlot.values())
                    if (slot.isArmor()) h.assertTrue(d.getItemBySlot(slot).isEmpty(),"Armored noble");
                if (d.crowned()) crowns++;
                if (!d.marksman()) {
                    h.assertTrue(at.getY()<=center.getY()+3 && d.getMainHandItem().is(SoulWastes.CEREMONIAL_SWORD),"Bad noble weapon");
                    var face=Direction.fromYRot(d.getYRot());
                    var front=at.relative(face);
                    h.assertTrue(level.getBlockState(front.below()).is(SoulBlocks.COINS) && level.isEmptyBlock(front),
                            "Missing space for resting sword at "+front);
                    guards++;
                } else if (at.getY()>=center.getY()+6 && (d.getMainHandItem().is(net.minecraft.world.item.Items.BOW)
                        || d.getMainHandItem().is(net.minecraft.world.item.Items.CROSSBOW))) marksmen++;
            }
            h.assertTrue(crowns==2,"Expected two crowns in "+v);
            h.assertTrue(guards==8 && marksmen==3,"Ward hosts in "+v+" "+guards+" / "+marksmen);
            int low=3,peak=-2,thin=5,thick=0;
            for (int x=-7;x<=7;x++) for (int z=-7;z<=7;z++) {
                if (Math.abs(x)+Math.abs(z)>12) continue;
                var tile=center.offset(x,-5,z);
                h.assertTrue(level.getBlockState(tile).is(SoulBlocks.WARD_STONE),"Unlined hoard "+tile);
                int bones=0,gold=0;
                while (level.getBlockState(tile.above(1+bones)).is(SoulBlocks.BONE_PILE)) bones++;
                while (level.getBlockState(tile.above(1+bones+gold)).is(SoulBlocks.COINS)) gold++;
                h.assertTrue(bones>=2 && gold>=2,"Thin layer in "+v+" "+tile+" "+bones+"/"+gold);
                thin=Math.min(thin,bones);
                thick=Math.max(thick,bones);
                low=Math.min(low,bones+gold-5);
                peak=Math.max(peak,bones+gold-5);
            }
            h.assertTrue(low<0 && peak>0 && thin<thick,"Flat hoard in "+v);
            int eggs=0,goldRippers=0,goldRegents=0,humanRippers=0,humanRegents=0,queenStatues=0;
            for (var pos : BlockPos.betweenClosed(center.offset(-10,0,-10),center.offset(10,21,10))) {
                var state=level.getBlockState(pos);
                if (state.is(SoulBlocks.GOLDEN_SKULL)) skulls++;
                if (state.getBlock() instanceof FuneraryStatue && state.getValue(FuneraryStatue.PART)==FuneraryStatue.Part.PLINTH) {
                    if (state.is(SoulBlocks.GOLDEN_RIPPER_STATUE)) goldRippers++;
                    else if (state.is(SoulBlocks.GOLDEN_REGENT_STATUE)) goldRegents++;
                    else if (state.is(SoulBlocks.GOLDEN_HUMAN_RIPPER_STATUE)) humanRippers++;
                    else if (state.is(SoulBlocks.GOLDEN_HUMAN_REGENT_STATUE)) humanRegents++;
                    else if (state.is(SoulBlocks.GOLDEN_HUMAN_QUEEN_STATUE)) queenStatues++;
                    else h.assertTrue(state.is(SoulBlocks.DRAUGR_STATUE),"Unexpected stone figure in the ward at "+pos);
                }
                if (!state.is(SoulBlocks.EGG)) continue;
                h.assertTrue(state.canSurvive(level,pos),"Unsupported clutch in "+v+" at "+pos.subtract(center));
                eggs++;
            }
            h.assertTrue(skulls>0,"Missing golden skulls "+v);
            if (v==QueenWing.Vault.HEART) {
                h.assertTrue(goldRippers>0 && goldRegents==8 && queenStatues==8,"Missing guardians or upper Queen portraits");
            } else {
                h.assertTrue(goldRippers==0 && goldRegents==0 && queenStatues==0,"Inner guardians in "+v);
                if (v==QueenWing.Vault.NE || v==QueenWing.Vault.WEST)
                    h.assertTrue(humanRippers>0 && humanRegents>0,"Missing human court in "+v);
            }
            h.assertTrue(eggs>=65,"Bare vault "+v);
            for (var exit : v.exits()) {
                var start=v.lane(queen.position(),exit);
                var end=exit.lane(queen.position(),v);
                var flight=queen.getBoundingBox().move(start.subtract(queen.position())).expandTowards(end.subtract(start));
                h.assertTrue(RipperSteering.clear(level,queen,flight),"Blocked arch "+v+" to "+exit);
            }
        }
        // Check the finished rooms after the passage, decay and trap passes.
        for (var room : List.of(Room.CRYPT,Room.VAULT)) {
            int weathered=0;
            for (var site : plan.sites.values()) if (site.room()==room) {
                var center=base.offset(site.at());
                int r=room.radius-1;
                for (var p : BlockPos.betweenClosed(center.offset(-r,1,-r),center.offset(r,4,r)))
                    if (level.getBlockState(p).is(SoulBlocks.SKULL)) weathered++;
            }
            h.assertTrue(weathered>0,"Missing weathered skulls in "+room);
        }
        for (var s : plan.sites.values()) if (s.room()==Room.VAULT) {
            var p=base.offset(s.at()).above();
            h.assertTrue(spawns.stream().filter(e->e.getType()==WastesMobs.RIPPER && e.blockPosition().distSqr(p)<=25
                            && !((Ripper)e).patrolling()).count()==2
                    && level.getBlockState(p).getValue(net.minecraft.world.level.block.ChestBlock.FACING)==s.exits().iterator().next(),
                    "Missing sentinels or backwards vault at "+p);
        }
        var bodies=spawns.stream().filter(Draugr.class::isInstance).toList();
        for (var post : plan.maze.sentries)
            h.assertTrue(bodies.stream().anyMatch(d->d.blockPosition().equals(base.offset(post.at()))),"Missing body "+post.at());
        for (var d : bodies) h.assertTrue(level.noCollision(d,d.getBoundingBox()),"Buried body "+d.blockPosition().subtract(base));
        h.assertTrue(bodies.size()==12+plan.maze.sentries.size()+11*QueenWing.Vault.SANCTUM.length,"Wrong number of Draugr");
        h.assertTrue(spawns.stream().filter(SoulLarva.class::isInstance).count()==8+4*n,"Missing roaming larvae");
        h.assertTrue(spawns.stream().filter(e->e.getType()==WastesMobs.RIPPER && ((Ripper)e).patrolling()).count()==6,"Missing patrol");
        DeepTests.checkRoutes(level,box,base,plan);
        RegentTests.checkPairs(level,box);
        var player=SpiritTests.player(h,1.5);
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Regalia.SEAL));
        var corner=gate.relative(across).above();
        level.getBlockState(corner).useWithoutItem(level,player,
                new BlockHitResult(Vec3.atCenterOf(corner),axes.shaft(),corner,false));
        for (int z=-1;z<=1;z++) for (int y=-1;y<=1;y++)
            h.assertTrue(level.isEmptyBlock(gate.relative(across,z).above(y)),"Partially opened seal");
        h.assertTrue(gate.equals(queen.royalGate),"Queen bound to wrong gate");
        var group=new RipperAlarm.Group(base,queen.royalGate);
        for (var e : spawns) if (e.getType()==WastesMobs.RIPPER && ((Ripper)e).patrolling()) {
            var r=(Ripper)e;
            var start=r.blockPosition().subtract(base);
            var alarm=new RipperAlarm(queen.blockPosition(),RipperAlarm.Kind.BROOD,r,group);
            for (int i=0;i<RipperAlarm.Kind.BROOD.travel && !alarm.arrived() && alarm.tick(level,r);i++) r.move(MoverType.SELF,r.getDeltaMovement());
            h.assertTrue(alarm.arrived(),"Patrol from "+start+" could not reach the Queen, stopped at "+r.blockPosition().subtract(base));
        }
    }
}
