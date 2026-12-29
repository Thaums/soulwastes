package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public class MobClientTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave save;
        java.util.UUID pet;
        try (var world = context.worldBuilder().create()) {
            save = world.getWorldSave();
            world.getConnection().waitForChunksDownload();
            var server = world.getServer();
            var origin = server.computeOnServer(game -> {
                var p = game.getPlayerList().getPlayers().getFirst();
                p.setGameMode(GameType.SURVIVAL);
                var level = p.level();
                var base = p.blockPosition().above(7);
                for (var pos : BlockPos.betweenClosed(base.offset(-4, -1, -3), base.offset(4, -1, 10)))
                    level.setBlockAndUpdate(pos, SoulBlocks.SANDSTONE.defaultBlockState());
                p.teleportTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE));
                var soul = WastesMobs.SOUL.create(level, EntitySpawnReason.TRIGGERED);
                soul.setNature(LostSouls.Nature.KIND);
                soul.setNoAi(true);
                soul.snapTo(Vec3.atBottomCenterOf(base.south(2)).add(0, 1.3, 0), 180, 0);
                level.addFreshEntity(soul);
                for (var type : java.util.List.of(WastesMobs.GHOUL, WastesMobs.RIPPER)) {
                    var mob = type.create(level, EntitySpawnReason.TRIGGERED);
                    mob.setNoAi(true);
                    mob.snapTo(base.offset(type == WastesMobs.GHOUL ? 2 : -2, 0, 4), 180, 0);
                    level.addFreshEntity(mob);
                }
                return base;
            });
            world.getConnection().waitForClientboundEntityUpdates(WastesMobs.SOUL);
            var input = context.getInput();
            input.lookAt(0, 0);
            context.waitFor(mc -> mc.crosshairPickEntity instanceof LostSoul, 80);
            context.takeScreenshot("soul-capture");
            input.pressKey(o -> o.keyUse);
            context.waitFor(mc -> mc.player.getMainHandItem().is(LostSouls.bottles.get(LostSouls.Nature.KIND)), 60);
            server.runOnServer(game -> {
                var p = game.getPlayerList().getPlayers().getFirst();
                for (int y = 0; y < 3; y++) {
                    p.level().setBlockAndUpdate(origin.offset(0, y, 2), SoulBlocks.GLASS.defaultBlockState());
                    p.level().setBlockAndUpdate(origin.offset(0, y, 4), Blocks.STONE.defaultBlockState());
                }
                p.addEffect(new MobEffectInstance(PhaseEffect.EFFECT, 600, 1));
            });
            context.waitFor(mc -> PhaseEffect.tier(mc.player) == 2);
            input.holdKey(o -> o.keyUp);
            context.waitFor(mc -> mc.player.getZ() > origin.getZ() + 5.29, 100);
            input.releaseKey(o -> o.keyUp);
            context.waitTicks(8);
            input.pressKey(o -> o.keyUse);
            context.waitFor(mc -> mc.player.getMainHandItem().is(Items.GLASS_BOTTLE), 60);
            pet = server.computeOnServer(game -> {
                var p = game.getPlayerList().getPlayers().getFirst();
                return p.level().getEntitiesOfClass(LostSoul.class, p.getBoundingBox().inflate(5),
                        e -> e.isPersistenceRequired() && e.nature() == LostSouls.Nature.KIND).getFirst().getUUID();
            });
        }
        try (var world = save.open()) {
            world.getConnection().waitForChunksDownload();
            world.getConnection().waitForClientboundEntityUpdates(WastesMobs.SOUL);
            world.getServer().runOnServer(game -> {
                var p = game.getPlayerList().getPlayers().getFirst();
                if (!(p.level().getEntity(pet) instanceof LostSoul soul) || !soul.isPersistenceRequired()
                        || soul.nature() != LostSouls.Nature.KIND) throw new AssertionError("Lost pet soul on reload");
                p.removeEffect(PhaseEffect.EFFECT);
                if (!Spirits.separate(p, false)) throw new AssertionError("Couldn't separate");
                var body = Spirits.of(p).body;
                LostSouls.invade(soul, body);
                p.teleportTo(body.getX(), body.getY() + 0.2, body.getZ() + 2.5);
            });
            world.getConnection().waitForClientboundEntityUpdates(net.minecraft.world.entity.EntityTypes.MANNEQUIN);
            var input = context.getInput();
            input.lookAt(180, 15);
            context.waitFor(mc -> mc.crosshairPickEntity != null
                    && SoulWastes.form(mc.crosshairPickEntity) == SoulWastes.BODY, 60);
            input.pressKey(o -> o.keyAttack);
            context.waitTicks(5);
            world.getServer().runOnServer(game -> {
                var p = game.getPlayerList().getPlayers().getFirst();
                if (LostSouls.occupied(Spirits.of(p).body)) throw new AssertionError("Owner couldn't expel invader");
            });
            input.pressKey(o -> o.keyUse);
            context.waitFor(mc -> !SoulWastes.ghost(mc.player) && mc.player.getMainHandItem().is(Items.GLASS_BOTTLE), 60);
        }
    }
}
