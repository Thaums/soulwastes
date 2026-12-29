package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import static dev.thaums.soulwastes.CatacombPlan.RISE;

import java.util.Set;

/** Generate fresh Nether chunks using the actual biome picker, structure sets and chunk pipeline. */
public class WastesClientTest implements FabricClientGameTest {
    private static void checkGrove(ServerLevel level, BlockPos site) {
        boolean stalk = false, roof = false, deep = false;
        for (var pos : BlockPos.betweenClosed(site.offset(-20,-10,-20),site.offset(20,22,20))) {
            var state = level.getBlockState(pos);
            if (state.is(SoulBlocks.VINE) && state.getValue(SpoulVine.FRUIT)==3) stalk = true;
            if (state.is(SoulBlocks.SANDSTONE)) {
                roof |= level.getBlockState(pos.below()).is(Blocks.AIR);
                if (level.getBlockState(pos.above()).is(Blocks.AIR)) {
                    int depth = 1;
                    while (depth<7 && level.getBlockState(pos.below(depth)).is(SoulBlocks.SANDSTONE)) depth++;
                    if (depth==7) deep = true;
                }
            }
            if (stalk && roof && deep) return;
        }
        throw new AssertionError("Incomplete grove. Stalk=" + stalk + ", roof=" + roof + ", depth=" + deep);
    }

    private static Ruins.Piece locate(ServerLevel level, Ruins.Kind kind, BlockPos start) {
        var key = ResourceKey.create(Registries.STRUCTURE,SoulWastes.id(kind.key()));
        var holder = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(key);
        var pos = level.findNearestMapStructure(HolderSet.direct(holder), start, 80, false);
        if (pos == null) throw new AssertionError("Couldn't locate " + kind);
        var structure = level.structureManager().getStartForStructure(holder.value(), level.getChunkAt(pos));
        if (structure == null) throw new AssertionError("No structure at locate result for " + kind);
        var piece = (Ruins.Piece)structure.getPieces().getFirst();
        var origin = piece.getLocatorPosition();
        if (!level.getBiome(origin).is(SoulTerrain.BIOME) || origin.getX()!=pos.getX() || origin.getZ()!=pos.getZ())
            throw new AssertionError("Entrance doesn't match biome or locate result");
        for (int x : new int[]{-6,6}) for (int z : new int[]{-6,6})
            requireRock(level,origin.offset(x,-4,z));
        return piece;
    }

    private static void requireRock(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.isSolid()) return;
        // A hidden Nether spring can replace one block after the ruins generate.
        // Accept it only if it is sealed on every face.
        if (state.is(Blocks.LAVA)) {
            for (var side : Direction.values()) {
                if (!level.getBlockState(pos.relative(side)).isSolid())
                    throw new AssertionError("Open lava against ruin at "+pos);
            }
            return;
        }
        throw new AssertionError("Exposed ruin at "+pos+" ("+state+")");
    }

    private static void checkCover(ServerLevel level, BlockPos floor, CatacombPlan.Room room, boolean gallery) {
        int radius = RuinBuilder.radius(room);
        int below = room==CatacombPlan.Room.VAULT ? -5 : -4;
        int above = gallery ? 10 : room==CatacombPlan.Room.HALL ? 7 : 9;
        for (int x=-radius; x<=radius; x++) for (int z=-radius; z<=radius; z++) {
            requireRock(level,floor.offset(x,below,z));
            if (room!=CatacombPlan.Room.STAIR || Math.abs(x)>6 || Math.abs(z)>6)
                requireRock(level,floor.offset(x,above,z));
        }
    }

    // Exercise the old two-point save format against actual structure metadata.
    // Run movement with collisions so a blocked arch or a clipped tomb fails the test.
    private static void checkPatrol(ServerLevel level, CatacombPlan plan, int cell, BlockPos floor) {
        var post = floor.offset(CatacombPlan.x(cell),1,CatacombPlan.z(cell));
        var expected = plan.route(cell,post);
        var data = TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        data.store("Post",BlockPos.CODEC,post);
        data.store("Turn",BlockPos.CODEC,post.relative(plan.exits(cell).iterator().next(),13));
        var patrol = GuardPatrol.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data.buildResult()));
        var wild = WastesMobs.RIPPER.create(level,EntitySpawnReason.NATURAL);
        for (var pos : new BlockPos[]{post,post.above(RISE)}) {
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
                    throw new AssertionError("Wrong route after upgrading guard at "+post);
            }
            var motion = guard.getDeltaMovement();
            guard.move(MoverType.SELF,motion);
            if (guard.getDeltaMovement().horizontalDistanceSqr()+1e-9 < motion.horizontalDistanceSqr())
                throw new AssertionError("Patrol slowed at "+guard.position());
            upstairs |= guard.getY() >= post.getY()+RISE-0.1;
            descended |= upstairs && guard.getY()<post.getY()+0.1;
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

    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().adjustSettings(s -> s.setGenerateStructures(true)).create()) {
            world.getConnection().waitForChunksDownload();
            var server = world.getServer();
            var vault = server.computeOnServer(game -> {
                var p = game.getPlayerList().getPlayers().getFirst();
                var level = game.getLevel(Level.NETHER);
                var biome = level.findClosestBiome3d(b -> b.is(SoulTerrain.BIOME), new BlockPos(0,64,0),2400,32,48);
                if (biome == null) throw new AssertionError("Missing Nether climate entry");
                var shrine = locate(level,Ruins.Kind.SHRINE,biome.getFirst()).getLocatorPosition();
                var chamber = locate(level,Ruins.Kind.MAUSOLEUM,biome.getFirst()).getLocatorPosition();
                var catacombs = locate(level,Ruins.Kind.CATACOMBS,biome.getFirst());
                checkCover(level,chamber.above(RuinBuilder.FLOOR),CatacombPlan.Room.STAIR,false);
                if (!level.getBlockState(chamber.offset(0,RuinBuilder.FLOOR+1,-5)).is(SoulBlocks.CHEST))
                    throw new AssertionError("Missing mausoleum treasure");
                boolean sand = false, stone = false, shroom = false, remains = false;
                for (var q : BlockPos.betweenClosed(shrine.offset(-10,-4,-10),shrine.offset(10,11,10))) {
                    var state = level.getBlockState(q);
                    sand |= state.is(Blocks.SOUL_SAND);
                    stone |= state.is(SoulBlocks.SANDSTONE);
                    shroom |= state.is(SoulBlocks.CAP) || state.is(SoulBlocks.SHROOM);
                    if (state.is(SoulBlocks.CHEST) && level.getBlockEntity(q) instanceof CursedChest.Storage c)
                        remains |= Ruins.REMAINS.equals(c.getLootTable()) && level.getBlockState(q.above()).is(Blocks.SOUL_SAND);
                }
                if (!sand || !stone || !shroom || !remains) throw new AssertionError("Incomplete shrine surroundings");
                checkGrove(level,shrine);
                var plan = new CatacombPlan(catacombs.seed);
                var floor = catacombs.getLocatorPosition().above(RuinBuilder.FLOOR-catacombs.extraDescent());
                for (int room=0; room<CatacombPlan.CELLS; room++) {
                    var center = floor.offset(CatacombPlan.x(room),0,CatacombPlan.z(room));
                    checkCover(level,center,plan.room(room),!plan.upperExits(room).isEmpty());
                    if (plan.room(room)==CatacombPlan.Room.SHAFT) {
                        for (int y=1; y<=RISE; y++) for (int side : new int[]{1,-1}) {
                            var ladder = center.offset(side*4,y,side*3);
                            if (!level.getBlockState(ladder).is(Blocks.LADDER) || !level.getBlockState(ladder).canSurvive(level,ladder))
                                throw new AssertionError("Broken shaft ladder at "+ladder);
                        }
                    }
                }
                for (int post : plan.patrols) checkPatrol(level,plan,post,floor);
                int nest = 0;
                while (plan.room(nest)!=CatacombPlan.Room.NEST) nest++;
                var hidden = floor.offset(CatacombPlan.x(nest),-1,CatacombPlan.z(nest));
                level.getChunkAt(hidden);
                if (!(level.getBlockEntity(hidden) instanceof SpawnerBlockEntity spawner)
                        || !(spawner.getSpawner().getOrCreateDisplayEntity(level,hidden) instanceof SpoulGhoul)
                        || !level.getBlockState(hidden.east(2)).is(SoulBlocks.CHEST))
                    throw new AssertionError("Missing natural Ghoul nest");
                int cell=0;
                while (plan.room(cell)!=CatacombPlan.Room.VAULT) cell++;
                var at = floor.offset(CatacombPlan.x(cell),1,CatacombPlan.z(cell));
                p.setGameMode(GameType.SPECTATOR);
                p.teleportTo(level,at.getX()+0.5,at.getY(),at.getZ()-4.5,Set.of(),0,2,true);
                return at;
            });
            context.waitFor(mc -> mc.level.dimension()==Level.NETHER && mc.level.getBlockState(vault).is(SoulBlocks.CHEST), 480);
            context.getInput().lookAt(0,2);
            context.waitTicks(24);
            server.runOnServer(game -> {
                var level = game.getLevel(Level.NETHER);
                if (!CursedChest.locked(level,vault,level.getBlockState(vault))
                        || level.getEntitiesOfClass(Ripper.class,new AABB(vault).inflate(5)).size()!=2)
                    throw new AssertionError("Missing guard or unpowered vault");
            });
            context.runOnClient(mc -> {
                var renderer = mc.getEntityRenderDispatcher();
                var guard = mc.level.getEntitiesOfClass(Ripper.class,new AABB(vault).inflate(5)).getFirst();
                if (!Ripper.GUARD_NAME.equals(guard.getCustomName())) throw new AssertionError("Lost guard identity");
                // Force the vanilla label path even without the crosshair on the mob.
                guard.setCustomNameVisible(true);
                if (renderer.extractEntity(guard,1).nameTag!=null) throw new AssertionError("Visible guard label");
                guard.setCustomName(net.minecraft.network.chat.Component.literal("Keeper"));
                if (renderer.extractEntity(guard,1).nameTag==null) throw new AssertionError("Hidden player name tag");
                guard.setCustomName(Ripper.GUARD_NAME);
                guard.setCustomNameVisible(false);
            });
            context.takeScreenshot("vault-guards");
        }
    }
}
