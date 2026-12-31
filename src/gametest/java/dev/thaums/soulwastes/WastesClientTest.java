package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.AABB;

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

    private static void checkForBasalt(ServerLevel level, BlockPos floor, int radius, int height) {
        for (var p : BlockPos.betweenClosed(floor.offset(-radius,1,-radius),floor.offset(radius,height,radius)))
            if (level.getBlockState(p).is(Blocks.BASALT))
                throw new AssertionError("Basalt inside ruin at "+p);
    }

    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().adjustSettings(s -> s.setGenerateStructures(true)).create()) {
            world.getConnection().waitForChunksDownload();
            var server = world.getServer();
            record Visit(BlockPos vault, float vaultYaw, BlockPos chapel, BlockPos hall, BlockPos shaft, BlockPos floor, float yaw,
                         Direction growth, BlockPos grotto, Direction breach, BlockPos seal, Direction inward) {}
            var visit = server.computeOnServer(game -> {
                var p = game.getPlayerList().getPlayers().getFirst();
                var level = game.getLevel(Level.NETHER);
                var biome = level.findClosestBiome3d(b -> b.is(SoulTerrain.BIOME), new BlockPos(0,64,0),2400,32,48);
                if (biome == null) throw new AssertionError("Missing Nether climate entry");
                var shrine = locate(level,Ruins.Kind.SHRINE,biome.getFirst()).getLocatorPosition();
                var chamber = locate(level,Ruins.Kind.MAUSOLEUM,biome.getFirst()).getLocatorPosition();
                var catacombs = locate(level,Ruins.Kind.CATACOMBS,biome.getFirst());
                checkForBasalt(level,shrine,2,5);
                checkForBasalt(level,chamber.above(RuinBuilder.FLOOR),4,6);
                checkCover(level,chamber.above(RuinBuilder.FLOOR),CatacombPlan.Room.STAIR,false);
                if (!level.getBlockState(chamber.offset(0,RuinBuilder.FLOOR+1,-5)).is(SoulBlocks.CHEST))
                    throw new AssertionError("Missing mausoleum treasure");
                if (!level.getBlockState(chamber.offset(0,RuinBuilder.FLOOR-3,4)).is(SoulBlocks.CHEST))
                    throw new AssertionError("Missing lower burial chamber");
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
                var plan = catacombs.layout();
                var floor = catacombs.paving();
                for (var l : plan.links) if (l.to().room()==DeepPlan.Room.SEALED || l.to().room()==DeepPlan.Room.COLLAPSED) {
                    var chest=floor.offset(l.to().at()).above();
                    level.getChunkAt(chest);
                    var wall=chest.relative(l.dir().getOpposite(),l.to().room().radius);
                    boolean glazed=l.to().room()==DeepPlan.Room.SEALED;
                    if (!(level.getBlockEntity(chest) instanceof CursedChest.Storage c)
                            || !(glazed ? Ruins.SEALED : Ruins.CRYPT).equals(c.getLootTable())
                            || !level.getBlockState(wall.above()).is(glazed ? SoulBlocks.WARD : Blocks.SOUL_SAND))
                        throw new AssertionError("Broken concealed chamber at "+chest);
                }
                var line = plan.links.stream().filter(DeepPlan.Link::wired).findFirst().orElseThrow();
                var wire = floor.offset(line.wire());
                float yaw = line.dir().toYRot();
                for (var site : plan.sites.values()) {
                    var center = floor.offset(site.at());
                    level.getChunkAt(center);
                    checkForBasalt(level,center,site.room().radius-1,Math.min(4,site.height()));
                    if (site.room()!=DeepPlan.Room.SHAFT || site.at().getY()!=0) continue;
                    for (int x=-7; x<=7; x++) for (int z=-7; z<=7; z++) {
                        requireRock(level,center.offset(x,-1,z));
                        requireRock(level,center.offset(x,22,z));
                    }
                }
                DeepTests.checkRoutes(level,catacombs.getBoundingBox(),floor,plan);
                if (!level.getBlockState(wire).is(Blocks.TRIPWIRE) ||
                        !level.getBlockState(wire).getValue(TripWireBlock.ATTACHED)
                        || level.getBlockState(wire).getValue(TripWireBlock.POWERED))
                    throw new AssertionError("Loose or tripped line at "+wire);
                var hidden = floor.offset(plan.find(DeepPlan.Room.NEST).at()).below();
                level.getChunkAt(hidden);
                if (!(level.getBlockEntity(hidden) instanceof SpawnerBlockEntity spawner)
                        || !(spawner.getSpawner().getOrCreateDisplayEntity(level,hidden) instanceof SpoulGhoul)
                        || !level.getBlockState(hidden.east(2)).is(SoulBlocks.CHEST))
                    throw new AssertionError("Missing natural Ghoul nest");
                var room = plan.find(DeepPlan.Room.VAULT);
                var at = floor.offset(room.at()).above();
                var entrance = room.exits().iterator().next();
                if (level.getBlockState(at).getValue(ChestBlock.FACING)!=entrance)
                    throw new AssertionError("Vault faces away from its entrance");
                var camera = at.relative(entrance,7);
                float vaultYaw = entrance.getOpposite().toYRot();
                p.setGameMode(GameType.SPECTATOR);
                p.teleportTo(level,camera.getX()+0.5,camera.getY(),camera.getZ()+0.5,Set.of(),vaultYaw,2,true);
                var cave=plan.links.stream().filter(l->l.to().room()==DeepPlan.Room.COLLAPSED).findFirst().orElseThrow();
                var crypt=plan.links.stream().filter(l->l.to().room()==DeepPlan.Room.SEALED).findFirst().orElseThrow();
                var door=floor.offset(crypt.to().at()).relative(crypt.dir().getOpposite(),crypt.to().room().radius);
                var nave=plan.links.stream().filter(l->l.type()==DeepPlan.Passage.PROCESSION
                        && (l.from().at().getZ()>0)==((catacombs.seed&1)==0)).findFirst().orElseThrow();
                return new Visit(at,vaultYaw,chamber.above(RuinBuilder.FLOOR),wire,floor.offset(plan.find(DeepPlan.Room.SHAFT).at()),
                        floor.offset(nave.from().at()),yaw,nave.dir(),floor.offset(cave.to().at()),cave.dir(),door,crypt.dir());
            });
            var vault = visit.vault();
            context.waitFor(mc -> mc.level.dimension()==Level.NETHER && mc.level.getBlockState(vault).is(SoulBlocks.CHEST), 480);
            context.getInput().lookAt(visit.vaultYaw(),2);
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
            context.getInput().pressKey(o -> o.keyToggleGui);
            context.waitTicks(8);
            context.takeScreenshot("vault-guards");
            record View(String name,BlockPos at,float yaw,float pitch) {}
            var direction=visit.growth();
            for (var view : new View[]{
                    new View("burial-shaft",visit.shaft().offset(-1,1,-2),-24,-51),
                    new View("spiral-stair",visit.shaft().offset(0,5,1),-135,-16),
                    new View("crypt-ward",visit.seal().relative(visit.inward(),-4).above(),visit.inward().toYRot(),2),
                    new View("processional-hall",visit.floor().relative(direction,8).above(),direction.toYRot(),-10),
                    new View("vault-collapse",visit.floor().relative(direction,37).above(),direction.getOpposite().toYRot(),-7),
                    new View("burial-grotto",visit.grotto().relative(visit.breach(),-3).above(),visit.breach().toYRot(),-5)}) {
                var target=view.at();
                float facing=view.yaw(), angle=view.pitch();
                server.runOnServer(game -> game.getPlayerList().getPlayers().getFirst().teleportTo(
                        game.getLevel(Level.NETHER),target.getX()+0.5,target.getY(),target.getZ()+0.5,Set.of(),facing,angle,true));
                context.waitFor(mc -> mc.player.blockPosition().distSqr(target)<4,480);
                world.getConnection().waitForChunksDownload();
                context.getInput().lookAt(facing,angle);
                context.waitTicks(55);
                context.takeScreenshot(view.name());
            }
            var rim=visit.shaft().offset(2,15,2);
            server.runOnServer(game -> game.getPlayerList().getPlayers().getFirst().teleportTo(
                    game.getLevel(Level.NETHER),rim.getX()+0.5,rim.getY(),rim.getZ()+0.5,Set.of(),142,43,true));
            context.waitFor(mc -> mc.player.blockPosition().distSqr(rim)<4,480);
            world.getConnection().waitForChunksDownload();
            context.getInput().lookAt(142,43);
            context.waitTicks(45);
            context.takeScreenshot("balconies");
            for (boolean chapel : new boolean[]{false,true}) {
                var target = chapel ? visit.chapel().offset(0,1,-4) : visit.hall().relative(
                        Direction.fromYRot(visit.yaw()).getOpposite(),5);
                float yaw = chapel ? 0 : visit.yaw()-12;
                server.runOnServer(game -> game.getPlayerList().getPlayers().getFirst().teleportTo(
                        game.getLevel(Level.NETHER),target.getX()+0.5,target.getY(),target.getZ()+0.5,Set.of(),yaw,4,true));
                context.waitFor(mc -> mc.player.blockPosition().distSqr(target)<4 &&
                        (chapel ? mc.level.getBlockState(visit.chapel().offset(0,1,-5)).is(SoulBlocks.CHEST)
                                : mc.level.getBlockState(visit.hall()).is(Blocks.TRIPWIRE)), 480);
                world.getConnection().waitForChunksDownload();
                context.getInput().lookAt(yaw,4);
                context.waitTicks(chapel ? 90 : 45);
                context.takeScreenshot(chapel ? "mausoleum" : "burial-passage");
                if (!chapel) {
                    var forward=Direction.fromYRot(visit.yaw());
                    var side=forward.getClockWise();
                    var hook=visit.hall().relative(side,2);
                    var bell=visit.hall().relative(side,3).above();
                    context.runOnClient(mc -> {
                        for (var at : new BlockPos[]{hook,bell,visit.hall().relative(side,-3).above()}) {
                            var state=mc.level.getBlockState(at);
                            if (RuinHardware.variant(state)==null || !RuinHardware.mounted(mc.level,at,state))
                                throw new AssertionError("Missing crypt finish at "+at+" for "+state);
                            if (RuinHardware.mounted(mc.level,at.above(2),state))
                                throw new AssertionError("Unrelated block picked up trap finish");
                        }
                    });
                    var close=visit.hall().relative(forward,-2).relative(side);
                    server.runOnServer(game -> game.getPlayerList().getPlayers().getFirst().teleportTo(
                            game.getLevel(Level.NETHER),close.getX()+0.5,close.getY(),close.getZ()+0.5,Set.of(),visit.yaw()+40,15,true));
                    context.waitFor(mc -> mc.player.blockPosition().equals(close),480);
                    context.getInput().lookAt(visit.yaw()+40,15);
                    context.waitTicks(36);
                    context.takeScreenshot("alarm-bell");
                }
            }
            context.getInput().pressKey(o -> o.keyToggleGui);
        }
    }
}
