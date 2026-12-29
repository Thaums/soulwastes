package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;

public class BlockClientTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksDownload();
            var server = world.getServer();
            var origin = server.computeOnServer(game -> {
                var p = game.getPlayerList().getPlayers().getFirst();
                p.setGameMode(GameType.SURVIVAL);
                var level = p.level();
                var base = p.blockPosition().above(2);
                for (var pos : BlockPos.betweenClosed(base.offset(-10,-1,-8), base.offset(10,-1,12)))
                    level.setBlockAndUpdate(pos, SoulBlocks.SANDSTONE.defaultBlockState());
                p.teleportTo(base.getX()+0.5, base.getY(), base.getZ()-4.5);
                var root = base.offset(-4,0,4);
                level.setBlockAndUpdate(root.below(), Blocks.SOUL_SAND.defaultBlockState());
                if (!SpoulShroom.giant(level, root, RandomSource.create(53), false)) throw new AssertionError("Giant blocked");
                level.setBlockAndUpdate(base.offset(-3,0,1), SoulBlocks.SHROOM.defaultBlockState());
                SoulBlocks.SHROOM.plant(level, base.offset(-5,0,1), true);
                var chest = SoulBlocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
                level.setBlockAndUpdate(base.offset(-2,0,2), chest.setValue(ChestBlock.TYPE, ChestType.LEFT));
                level.setBlockAndUpdate(base.offset(-1,0,2), chest.setValue(ChestBlock.TYPE, ChestType.RIGHT));
                level.setBlockAndUpdate(base.offset(2,0,2), chest);
                level.setBlockAndUpdate(base.offset(2,-1,2), Blocks.REDSTONE_BLOCK.defaultBlockState());
                for (int i=0; i<6; i++) level.setBlockAndUpdate(base.offset(i-3,-1,0),
                        SoulBlocks.SAND.defaultBlockState().setValue(PossessedSand.CHARGE, i));
                for (int x=-2; x<=2; x++) for (int y=0; y<=3; y++)
                    level.setBlockAndUpdate(base.offset(x,y,5), (y==3 ? SoulBlocks.SMOOTH : Math.abs(x)==2 ?
                            (y==1 ? SoulBlocks.CHISELED : SoulBlocks.CUT) : SoulBlocks.GLASS).defaultBlockState());
                for (int x : new int[]{0,4}) {
                    var mob = EntityTypes.COW.create(level, EntitySpawnReason.TRIGGERED);
                    mob.setNoAi(true);
                    mob.snapTo(base.offset(x,0,7),180,0);
                    level.addFreshEntity(mob);
                }
                return base;
            });
            var input = context.getInput();
            context.waitFor(mc -> mc.player.getZ() < origin.getZ()-4);
            input.lookAt(8, -4);
            context.waitFor(mc -> mc.level.getBlockState(origin.south(5)).is(SoulBlocks.GLASS));
            context.waitTicks(22);
            context.runOnClient(mc -> {
                var camera = mc.player.getEyePosition();
                if (!SoulSight.obscured(mc.level, camera, Vec3.atCenterOf(origin.south(7)))
                        || SoulSight.obscured(mc.level, camera, Vec3.atCenterOf(origin.offset(4,0,7))))
                    throw new AssertionError("Incorrect sight through Soul Glass");
            });
            context.takeScreenshot("soul-blocks");
            input.lookAt(2, 10);
            context.waitTicks(4);
            context.takeScreenshot("glass-window");
            server.runOnServer(game -> {
                var p = game.getPlayerList().getPlayers().getFirst();
                p.teleportTo(origin.getX()+0.5,origin.getY(),origin.getZ()+4.45);
            });
            context.waitTicks(5);
            input.lookAt(0,0);
            input.holdKey(o -> o.keyUp);
            context.waitFor(mc -> mc.player.getZ() > origin.getZ()+6.29, 80);
            input.releaseKey(o -> o.keyUp);
            server.runOnServer(game -> {
                var p = game.getPlayerList().getPlayers().getFirst();
                p.teleportTo(origin.getX()+0.5,origin.getY(),origin.getZ()+4.45);
                for (int y=0; y<3; y++) p.level().setBlockAndUpdate(origin.offset(0,y,6), SoulBlocks.GLASS.defaultBlockState());
            });
            context.waitTicks(6);
            input.lookAt(0,0);
            input.holdKey(o -> o.keyUp);
            context.waitTicks(26);
            context.runOnClient(mc -> {
                if (mc.player.getZ() > origin.getZ()+5.45) throw new AssertionError("Passed through thick glass");
            });
            input.releaseKey(o -> o.keyUp);
            context.waitFor(mc -> mc.player.getZ() < origin.getZ()+3.9, 40);
        }
    }
}
