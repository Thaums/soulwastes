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
        return piece;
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
                int nest = 0;
                while (plan.room(nest)!=CatacombPlan.Room.NEST) nest++;
                var hidden = catacombs.getLocatorPosition().offset(CatacombPlan.x(nest),RuinBuilder.FLOOR-1,CatacombPlan.z(nest));
                level.getChunkAt(hidden);
                if (!(level.getBlockEntity(hidden) instanceof SpawnerBlockEntity spawner)
                        || !(spawner.getSpawner().getOrCreateDisplayEntity(level,hidden) instanceof SpoulGhoul)
                        || !level.getBlockState(hidden.east(2)).is(SoulBlocks.CHEST))
                    throw new AssertionError("Missing natural Ghoul nest");
                int cell=0;
                while (plan.room(cell)!=CatacombPlan.Room.VAULT) cell++;
                var at = catacombs.getLocatorPosition().offset(CatacombPlan.x(cell),RuinBuilder.FLOOR+1,CatacombPlan.z(cell));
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
                        || level.getEntitiesOfClass(Ripper.class,new net.minecraft.world.phys.AABB(vault).inflate(5)).size()!=2)
                    throw new AssertionError("Missing guard or unpowered vault");
            });
            context.takeScreenshot("vault-guards");
        }
    }
}
