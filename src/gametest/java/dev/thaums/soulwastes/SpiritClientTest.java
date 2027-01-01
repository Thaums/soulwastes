package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.CameraType;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.renderer.entity.state.IllagerRenderState;
import net.minecraft.client.renderer.entity.state.SkeletonRenderState;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.illager.AbstractIllager.IllagerArmPose;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.GameType;

public class SpiritClientTest implements FabricClientGameTest {
    private void testSpiritMelee(ClientGameTestContext ctx,TestSingleplayerContext world) {
        var server=world.getServer();
        var input=ctx.getInput();
        server.runOnServer(game->{
            var player=game.getPlayerList().getPlayers().getFirst();
            player.teleportTo(player.getX(),player.getY()+8,player.getZ());
        });
        input.lookAt(0,0);
        ctx.waitTicks(8);
        for (var type:java.util.List.of(WastesMobs.SOUL,WastesMobs.LARVA)) {
            int id=server.computeOnServer(game->{
                var p=game.getPlayerList().getPlayers().getFirst();
                var mob=type.create(p.level(),EntitySpawnReason.TRIGGERED);
                mob.setNoAi(true);
                mob.snapTo(p.getEyePosition().add(0,-mob.getBbHeight()/2,2));
                p.level().addFreshEntity(mob);
                return mob.getId();
            });
            ctx.waitFor(mc->mc.crosshairPickEntity!=null && mc.crosshairPickEntity.getId()==id,40);
            input.pressKey(o->o.keyAttack);
            server.waitFor(game->game.getPlayerList().getPlayers().getFirst().level().getEntity(id)
                    instanceof net.minecraft.world.entity.LivingEntity e && e.getHealth()<e.getMaxHealth(),40);
            server.runOnServer(game->game.getPlayerList().getPlayers().getFirst().level().getEntity(id).discard());
            ctx.waitTicks(8);
        }
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        TestWorldSave save;
        try (var world = context.worldBuilder().create()) {
            save = world.getWorldSave();
            var connection = world.getConnection();
            connection.waitForChunksDownload();
            world.getServer().runOnServer(server -> {
                var p = server.getPlayerList().getPlayers().getFirst();
                p.setGameMode(GameType.SURVIVAL);
                p.setExperienceLevels(17);
                p.setExperiencePoints(4);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SoulWastes.FRUIT, 2));
            });
            context.waitFor(mc -> mc.player.getMainHandItem().getItem() == SoulWastes.FRUIT && mc.player.experienceLevel == 17);
            context.getInput().holdKey(o -> o.keyUse);
            context.waitFor(mc -> SoulWastes.form(mc.player) == SoulWastes.FREE && mc.player.getAbilities().flying
                    && mc.player.experienceLevel == 0 && mc.player.experienceProgress == 0, 100);
            context.getInput().releaseKey(o -> o.keyUse);
            connection.waitForClientboundEntityUpdates(EntityTypes.MANNEQUIN);
            testSpiritMelee(context,world);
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
                    !mc.player.getAbilities().mayfly && mc.player.getMainHandItem().getCount() == 1
                    && mc.player.experienceLevel == 17 && mc.player.experienceProgress > 0, 100);
            testZombie(context, world);
            testRangedMob(context, world, false);
            testRangedMob(context, world, true);
            world.getServer().runOnServer(game -> {
                var p = game.getPlayerList().getPlayers().getFirst();
                p.getInventory().setItem(35, new ItemStack(Items.OBSIDIAN, 23));
                p.giveExperiencePoints(55);
            });
            context.waitFor(mc -> mc.player.experienceLevel == 5, 80);
        }
        try (var world = save.open()) {
            world.getConnection().waitForChunksDownload();
            context.waitFor(mc -> SoulWastes.form(mc.player) == SoulWastes.EQUIPPED
                    && mc.player.getMainHandItem().is(Items.CROSSBOW)
                    && mc.player.getInventory().getItem(35).getCount() == 23 && mc.player.experienceLevel == 5, 120);
            context.getInput().pressKey(SoulClient.LEAVE);
            context.waitFor(mc -> SoulWastes.form(mc.player) == SoulWastes.FREE && mc.player.getInventory().isEmpty()
                    && mc.player.experienceLevel == 0, 80);
            world.getServer().runOnServer(game -> {
                var p = game.getPlayerList().getPlayers().getFirst();
                var body = Spirits.of(p).body;
                if (body == null) throw new AssertionError("Missing original body after save");
                p.snapTo(body.position());
                Spirits.enter(p, body);
                if (!p.getMainHandItem().is(SoulWastes.FRUIT) || !p.getInventory().getItem(35).isEmpty())
                    throw new AssertionError("Body inventories mixed after reload");
            });
            context.waitFor(mc -> mc.player.experienceLevel == 17 && mc.player.experienceProgress > 0, 80);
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
        server.runOnServer(game -> game.getPlayerList().getPlayers().getFirst().igniteForSeconds(5));
        context.waitFor(mc -> mc.player.isOnFire() && mc.level.getEntitiesOfClass(
                net.minecraft.world.entity.monster.zombie.Zombie.class, mc.player.getBoundingBox().inflate(2)).isEmpty(), 60);
        context.takeScreenshot("first-person-fire");
        context.runOnClient(mc -> {
            var p = mc.player;
            var renderer = mc.getEntityRenderDispatcher();
            // Change the view and extract in one frame, before any packet can arrive.
            for (var camera : new CameraType[]{CameraType.THIRD_PERSON_BACK, CameraType.THIRD_PERSON_FRONT}) {
                mc.options.setCameraType(camera);
                p.setYRot(camera.isMirrored() ? -178 : 125);
                p.setXRot(camera.isMirrored() ? -30 : 47);
                var pose = (ZombieRenderState)SpiritRenderer.appearance(p, 1, renderer.extractEntity(p, 1));
                if (pose.getMainHandItemStack().getItem() != Items.IRON_PICKAXE)
                    throw new AssertionError("Pickaxe is missing from the zombie's hand");
                if (pose.isInvisible || !pose.displayFireAnimation || Math.abs(Mth.wrapDegrees(pose.bodyRot + pose.yRot - p.getYRot())) > 0.01f
                        || Math.abs(pose.xRot - p.getXRot()) > 0.01f)
                    throw new AssertionError("Host did not track the current camera");
            }
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        server.runOnServer(game -> game.getPlayerList().getPlayers().getFirst().clearFire());
        var stone = feet.south(2).above();
        input.lookAt(stone);
        context.waitTicks(5);
        input.holdKey(o -> o.keyAttack);
        context.waitFor(mc -> {
            var pose = (ZombieRenderState)SpiritRenderer.appearance(mc.player, 1, mc.getEntityRenderDispatcher().extractEntity(mc.player, 1));
            return pose.swingAnimation > 0 && pose.swingAnimation == mc.player.getSwingAnimation(1);
        }, 15);
        context.takeScreenshot("possessed-zombie");
        context.waitTicks(20);
        input.releaseKey(o -> o.keyAttack);
        server.waitFor(game -> game.getPlayerList().getPlayers().getFirst().level().getBlockState(stone).isAir(), 60);
        context.waitFor(mc -> mc.level.getBlockState(stone).isAir() && mc.player.getMainHandItem().getDamageValue() == 1);
        context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        input.pressKey(o -> o.keyInventory);
        context.waitFor(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen, 40);
        context.takeScreenshot("possessed-inventory");
        input.pressKey(o -> o.keyInventory);
        context.waitFor(mc -> mc.gui.screen() == null, 40);
        input.pressKey(SoulClient.LEAVE);
        context.waitFor(mc -> SoulWastes.form(mc.player) == SoulWastes.FREE, 60);
    }

    private void testRangedMob(ClientGameTestContext context, TestSingleplayerContext world, boolean crossbow) {
        var server = world.getServer();
        var type = crossbow ? EntityTypes.PILLAGER : EntityTypes.SKELETON;
        var weapon = crossbow ? Items.CROSSBOW : Items.BOW;
        var feet = server.computeOnServer(game -> {
            var p = game.getPlayerList().getPlayers().getFirst();
            var level = p.level();
            var pos = p.blockPosition().east(4);
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos.above(4), Blocks.STONE.defaultBlockState());
            var mob = type.create(level, EntitySpawnReason.TRIGGERED);
            mob.snapTo(pos, 0, 0);
            mob.setNoAi(true);
            if (crossbow) mob.setAttached(SoulWastes.EMPTY, true);
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon));
            mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            level.addFreshEntity(mob);
            p.teleportTo(pos.getX() - 1.5, pos.getY() + 0.3, pos.getZ() + 0.5);
            return pos;
        });
        var input = context.getInput();
        world.getConnection().waitForClientboundEntityUpdates(type);
        context.waitTicks(6);
        input.lookAt(feet.above());
        context.waitTicks(3);
        input.pressKey(o -> o.keyUse);
        context.waitFor(mc -> SoulWastes.form(mc.player) == SoulWastes.EQUIPPED
                && mc.player.getInventory().getSelectedItem().is(weapon)
                && mc.player.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), 80);
        input.lookAt(0, 0);
        context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        input.holdKey(o -> o.keyUse);
        context.waitFor(mc -> mc.player.getTicksUsingItem() >= (crossbow ? 12 : 20), 50);
        context.runOnClient(mc -> {
            var p = mc.player;
            var pose = SpiritRenderer.appearance(mc.player, 1, mc.getEntityRenderDispatcher().extractEntity(mc.player, 1));
            if (crossbow) {
                var pillager = (IllagerRenderState)pose;
                if (!pillager.getMainHandItemStack().is(Items.CROSSBOW)
                        || pillager.armPose != IllagerArmPose.CROSSBOW_CHARGE)
                    throw new AssertionError("Pillager did not raise the crossbow");
            } else {
                var skeleton = (SkeletonRenderState)pose;
                if (!skeleton.getMainHandItemStack().is(Items.BOW) || !skeleton.headEquipment.is(Items.IRON_HELMET)
                        || skeleton.getArmPose(p.getMainArm()) != ArmPose.BOW_AND_ARROW)
                    throw new AssertionError("Equipped skeleton did not draw the bow");
            }
        });
        context.takeScreenshot(crossbow ? "pillager-crossbow" : "skeleton-bow");
        if (crossbow) context.waitFor(mc -> CrossbowItem.isCharged(mc.player.getMainHandItem()), 40);
        input.releaseKey(o -> o.keyUse);
        if (crossbow) {
            context.waitTicks(6);
            input.pressKey(o -> o.keyUse);
        }
        server.waitFor(game -> {
            var p = game.getPlayerList().getPlayers().getFirst();
            return !p.level().getEntitiesOfClass(AbstractArrow.class, p.getBoundingBox().inflate(50),
                    arrow -> arrow.getOwner() == p && Math.abs(arrow.getX() - p.getX()) < 1
                            && arrow.distanceToSqr(p) > 9
                            && arrow.pickup == AbstractArrow.Pickup.CREATIVE_ONLY).isEmpty();
        }, 30);
        context.waitFor(mc -> mc.player.getMainHandItem().getDamageValue() == 1, 50);
        context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        if (crossbow) return;
        input.pressKey(SoulClient.LEAVE);
        context.waitFor(mc -> SoulWastes.form(mc.player) == SoulWastes.FREE && mc.player.getInventory().isEmpty(), 60);
    }
}
