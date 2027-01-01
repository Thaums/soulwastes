package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public class GhoulClientTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext ctx) {
        try (var world=ctx.worldBuilder().create()) {
            var server=world.getServer();
            world.getConnection().waitForChunksDownload();
            var start=server.computeOnServer(game -> {
                var p=game.getPlayerList().getPlayers().getFirst();
                p.setGameMode(GameType.SURVIVAL);
                var at=p.blockPosition().above(40);
                for (int x=-3;x<=3;x++) for (int z=-4;z<=14;z++)
                    p.level().setBlockAndUpdate(at.offset(x,z<3 ? -1 : 0,z),Blocks.STONE.defaultBlockState());
                var pos=Vec3.atBottomCenterOf(at);
                p.teleportTo(pos.x,pos.y,pos.z-2);
                return pos;
            });
            ctx.waitTicks(12);
            server.runOnServer(game -> {
                var p=game.getPlayerList().getPlayers().getFirst();
                var g=WastesMobs.GHOUL.create(p.level(),EntitySpawnReason.TRIGGERED);
                g.snapTo(start,0,0);
                p.level().addFreshEntity(g);
                Spirits.separate(p,false);
                Spirits.enter(p,g);
            });
            ctx.waitFor(mc->GhoulClimb.possessed(mc.player),60);
            var input=ctx.getInput();
            input.lookAt(0,0);
            ctx.waitTicks(10);
            input.holdKey(o->o.keyJump);
            ctx.waitTicks(5);
            input.releaseKey(o->o.keyJump);
            ctx.runOnClient(mc->{
                if (Math.abs(mc.player.getY()-start.y)>.01) throw new AssertionError("Possessed ghoul jumped");
            });
            input.holdKey(o->o.keyUp);
            ctx.waitFor(mc->GhoulClimb.pilotFrame(mc.player)>=GhoulClimb.PLANT,60);
            ctx.waitFor(mc->mc.player.getZ()>start.z+3 && mc.player.onGround(),60);
            input.releaseKey(o->o.keyUp);
            ctx.waitTicks(6);
            server.runOnServer(game -> {
                var p=game.getPlayerList().getPlayers().getFirst();
                if (!GhoulClimb.possessed(p) || Math.abs(p.getY()-start.y-1)>.01)
                    throw new AssertionError("Server did not accept the crawl over the step");
            });
        }
    }
}
