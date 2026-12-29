package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.GameType;

public class SpiritClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            var connection = world.getConnection();
            connection.waitForChunksDownload();
            world.getServer().runOnServer(server -> {
                var p = server.getPlayerList().getPlayers().getFirst();
                p.setGameMode(GameType.SURVIVAL);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SoulWastes.FRUIT, 2));
            });
            context.waitFor(mc -> mc.player.getMainHandItem().getItem() == SoulWastes.FRUIT);
            context.getInput().holdKeyFor(o -> o.keyUse, 40);
            context.waitFor(mc -> SoulWastes.form(mc.player) == SoulWastes.FREE && mc.player.getAbilities().flying);
            connection.waitForClientboundEntityUpdates(EntityTypes.MANNEQUIN);
            world.getServer().runOnServer(server -> {
                var p = server.getPlayerList().getPlayers().getFirst();
                var body = Spirits.of(p).body;
                p.teleportTo(body.getX(), body.getY() + 0.2, body.getZ() - 2.5);
            });
            context.waitTicks(5);
            context.getInput().lookAt(0, 15);
            context.waitTicks(5);
            context.takeScreenshot("spirit-form");
            context.getInput().pressKey(o -> o.keyUse);
            context.waitFor(mc -> SoulWastes.form(mc.player) == SoulWastes.NORMAL &&
                    !mc.player.getAbilities().mayfly && mc.player.getMainHandItem().getCount() == 1, 100);
            testZombie(context, world);
        }
    }

    private void testZombie(ClientGameTestContext context, TestSingleplayerContext world) {
        var server = world.getServer();
        var feet = server.computeOnServer(game -> {
            var p = game.getPlayerList().getPlayers().getFirst();
            var level = p.level();
            var pos = p.blockPosition().above(6);
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos.west(2).below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos.above(4), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos.south(2).above(), Blocks.STONE.defaultBlockState());
            var zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.TRIGGERED);
            zombie.snapTo(pos, 0, 0);
            zombie.setNoAi(true);
            zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_PICKAXE));
            level.addFreshEntity(zombie);
            p.teleportTo(pos.getX() - 1.5, pos.getY(), pos.getZ() + 0.5);
            Spirits.separate(p, false);
            return pos;
        });
        context.waitFor(mc -> SoulWastes.form(mc.player) == SoulWastes.FREE);
        world.getConnection().waitForClientboundEntityUpdates(EntityTypes.ZOMBIE);
        var input = context.getInput();
        input.lookAt(feet.above());
        context.waitTicks(5);
        input.pressKey(o -> o.keyUse);
        context.waitFor(mc -> SoulWastes.form(mc.player) == SoulWastes.ZOMBIE
                && mc.player.getMainHandItem().getItem() == Items.IRON_PICKAXE, 100);
        context.runOnClient(mc -> {
            var p = mc.player;
            var host = mc.level.getEntity(p.getAttachedOrElse(SoulWastes.HOST, -1));
            var renderer = mc.getEntityRenderDispatcher();
            if (!renderer.extractEntity(host, 1).isInvisible)
                throw new AssertionError("Zombie in the way of first-person view");
            // Change the view and extract in one frame, before any packet can arrive.
            for (var camera : new CameraType[]{CameraType.THIRD_PERSON_BACK, CameraType.THIRD_PERSON_FRONT}) {
                mc.options.setCameraType(camera);
                p.setYRot(camera.isMirrored() ? -178 : 125);
                p.setXRot(camera.isMirrored() ? -30 : 47);
                var pose = (ZombieRenderState)renderer.extractEntity(host, 1);
                if (pose.getMainHandItemStack().getItem() != Items.IRON_PICKAXE)
                    throw new AssertionError("Pickaxe is missing from the zombie's hand");
                if (pose.isInvisible || Math.abs(Mth.wrapDegrees(pose.bodyRot + pose.yRot - p.getYRot())) > 0.01f
                        || Math.abs(pose.xRot - p.getXRot()) > 0.01f)
                    throw new AssertionError("Host did not track the current camera");
            }
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        var stone = feet.south(2).above();
        input.lookAt(stone);
        context.waitTicks(5);
        input.holdKey(o -> o.keyAttack);
        context.waitFor(mc -> {
            var host = mc.level.getEntity(mc.player.getAttachedOrElse(SoulWastes.HOST, -1));
            var pose = (ZombieRenderState)mc.getEntityRenderDispatcher().extractEntity(host, 1);
            return pose.swingAnimation > 0 && pose.swingAnimation == mc.player.getSwingAnimation(1);
        }, 15);
        context.takeScreenshot("possessed-zombie");
        context.waitTicks(20);
        input.releaseKey(o -> o.keyAttack);
        server.waitFor(game -> game.getPlayerList().getPlayers().getFirst().level().getBlockState(stone).isAir(), 60);
        context.waitFor(mc -> mc.level.getBlockState(stone).isAir() && mc.player.getMainHandItem().getDamageValue() == 1);
        context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        input.holdKey(o -> o.keyShift);
        context.waitTicks(3);
        input.pressKey(o -> o.keyUse);
        context.waitFor(mc -> SoulWastes.form(mc.player) == SoulWastes.FREE, 60);
        input.releaseKey(o -> o.keyShift);
    }
}
