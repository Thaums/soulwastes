package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.WorldGenLevel;
import java.lang.reflect.Proxy;

import java.util.*;

import static dev.thaums.soulwastes.DeepPlan.*;

public class MazeTests {
    @GameTest public void surroundingCrypts(GameTestHelper h) {
        var layouts=new HashSet<Integer>();
        for (int seed=0;seed<180;seed++) {
            int n=3+seed%3;
            var plan=new DeepPlan(seed,n,true);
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
            queue.add(new BlockPos(0,top(n),-CryptMaze.INNER));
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
        h.assertTrue(layouts.size()==180,"Repeated floor plans");
        h.succeed();
    }

    @GameTest public void royalMaze(GameTestHelper h) {
        var level=h.getLevel();
        // Keep the full footprint clear of the other arena tests.
        var center=ChunkPos.containing(h.absolutePos(BlockPos.ZERO).west(208));
        checkMaze(h,center.getMiddleBlockPosition(270),23,5);
        h.succeed();
    }

    private void checkMaze(GameTestHelper h,BlockPos base,long seed,int n) {
        var level=h.getLevel();
        var ctx=StructurePieceSerializationContext.fromLevel(level);
        var entrance=base.north(CryptMaze.INNER).above(28+top(n));
        var original=new Ruins.Piece(Ruins.Kind.CATACOMBS,entrance,seed,12,n,true);
        var piece=(Ruins.Piece)Ruins.PIECE.load(ctx,original.createTag(ctx));
        var plan=piece.layout();
        var box=piece.getBoundingBox();
        h.assertTrue(piece.central && piece.getLocatorPosition().equals(entrance) && piece.paving().equals(base)
                && box.getCenter().atY(base.getY()).equals(base),"Shifted entrance or sanctum");
        // Record spawns at the worldgen boundary. The level's entity index
        // only covers tracking chunks, smaller than this structure. Forward
        // block placement and collision queries to the actual server world.
        var spawns=new ArrayList<Entity>();
        var region=(WorldGenLevel)Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{WorldGenLevel.class},(proxy,method,args)->{
                    if (method.getName().equals("addFreshEntity") && args[0] instanceof Entity e)
                        return spawns.add(e);
                    return method.invoke(level,args);
                });
        piece.postProcess(region,level.structureManager(),level.getChunkSource().getGenerator(),
                net.minecraft.util.RandomSource.create(42),box,ChunkPos.containing(entrance),entrance);
        var queens=spawns.stream().filter(RipperQueen.class::isInstance).toList();
        h.assertTrue(queens.size()==1 && queens.getFirst().blockPosition().equals(base.above(2)),"Queen outside heart");
        var queen=(RipperQueen)queens.getFirst();
        var gate=base.offset(-CryptMaze.INNER+9,plan.decks[1]+2,plan.decks[1]-6);
        h.assertTrue(level.getBlockState(gate).getValue(CryptWard.ROYAL)
                && spawns.stream().filter(Regent.class::isInstance).count()==1,"Missing Regent or royal seal");
        var inside=new HashSet<BlockPos>();
        var open=new ArrayDeque<BlockPos>();
        open.add(queen.blockPosition());
        while (!open.isEmpty()) {
            var p=open.removeFirst();
            var rel=p.subtract(base);
            if (Math.max(Math.abs(rel.getX()),Math.abs(rel.getZ()))>40 || rel.getY()<0 || rel.getY()>21)
                h.fail("Gap in royal lining "+rel);
            for (var d : net.minecraft.core.Direction.values()) {
                var q=p.relative(d);
                if (inside.add(q) && !CryptWard.protectedBlock(level.getBlockState(q))) open.add(q);
            }
        }
        for (var v : QueenWing.Vault.SANCTUM) {
            var center=base.offset(v.x,0,v.z);
            int eggs=0;
            for (var pos : BlockPos.betweenClosed(center.offset(-10,0,-10),center.offset(10,21,10))) {
                var state=level.getBlockState(pos);
                if (!state.is(SoulBlocks.EGG)) continue;
                h.assertTrue(state.canSurvive(level,pos),"Unsupported clutch in "+v+" at "+pos.subtract(center));
                eggs++;
            }
            h.assertTrue(eggs>=65,"Bare vault "+v);
            for (var exit : v.exits()) {
                var start=v.lane(queen.position(),exit);
                var end=exit.lane(queen.position(),v);
                var flight=queen.getBoundingBox().move(start.subtract(queen.position())).expandTowards(end.subtract(start));
                h.assertTrue(RipperSteering.clear(level,queen,flight),"Blocked arch "+v+" to "+exit);
            }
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
        h.assertTrue(bodies.size()==12+plan.maze.sentries.size(),"Wrong number of Draugr");
        h.assertTrue(spawns.stream().filter(SoulLarva.class::isInstance).count()==8+4*n,"Missing roaming larvae");
        h.assertTrue(spawns.stream().filter(e->e.getType()==WastesMobs.RIPPER && ((Ripper)e).patrolling()).count()==6,"Missing patrol");
        DeepTests.checkRoutes(level,box,base,plan);
        RegentTests.checkPairs(level,box);
        for (int z=-1;z<=1;z++) for (int y=-1;y<=1;y++) level.removeBlock(gate.offset(0,y,z),false);
        var group=new RipperAlarm.Group();
        for (var e : spawns) if (e.getType()==WastesMobs.RIPPER && ((Ripper)e).patrolling()) {
            var r=(Ripper)e;
            var start=r.blockPosition().subtract(base);
            var alarm=new RipperAlarm(queen.blockPosition(),RipperAlarm.Kind.BROOD,r,group);
            for (int i=0;i<3000 && !alarm.arrived() && alarm.tick(level,r);i++) r.move(MoverType.SELF,r.getDeltaMovement());
            h.assertTrue(alarm.arrived(),"Patrol from "+start+" could not reach the Queen, stopped at "+r.blockPosition().subtract(base));
        }
    }
}
