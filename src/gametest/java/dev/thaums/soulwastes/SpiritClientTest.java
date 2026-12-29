package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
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
        }
    }
}
