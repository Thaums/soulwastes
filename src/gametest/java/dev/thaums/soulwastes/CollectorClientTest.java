package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.Set;

/** Exercise both real structure sets, including dimension selection and the cave mouth. */
public class CollectorClientTest implements FabricClientGameTest {
    private static CollectorLair.Piece locate(ServerLevel level, String name) {
        var key = ResourceKey.create(Registries.STRUCTURE,SoulWastes.id(name));
        var holder = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(key);
        var pos = level.findNearestMapStructure(HolderSet.direct(holder),BlockPos.ZERO,64,false);
        if (pos==null) throw new AssertionError("Missing lair "+name);
        var structure = level.structureManager().getStartForStructure(holder.value(),level.getChunkAt(pos));
        var piece = (CollectorLair.Piece)structure.getPieces().getFirst();
        var base=piece.getLocatorPosition();
        System.out.println(name+" at "+base+" facing "+piece.face);
        for (int i=2;i<=CollectorLair.MOUTH;i++) for(int y=1;y<=3;y++) {
            var walk = base.relative(piece.face,i).above(y);
            if (!level.getBlockState(walk).isAir()) throw new AssertionError("Blocked den at "+walk);
        }
        // The adjoining cave can have a one-block step or non-solid plants.
        var outside=base.relative(piece.face,CollectorLair.MOUTH+1);
        for (int y=2;y<=3;y++) {
            var clearance=outside.above(y);
            if (!level.getBlockState(clearance).getCollisionShape(level,clearance).isEmpty() || !level.getFluidState(clearance).isEmpty())
                throw new AssertionError("No headroom outside den at "+clearance);
        }
        for (var block:BlockPos.betweenClosed(base.offset(-6,1,-4),base.offset(6,5,4)))
            if (!level.getFluidState(block).isEmpty()) throw new AssertionError("Leak at "+block);
        if (!piece.infested && !level.getBlockState(base.relative(piece.face.getOpposite(),5).above()).is(Blocks.OBSIDIAN))
            throw new AssertionError("Missing broken portal");
        return piece;
    }

    @Override public void runTest(ClientGameTestContext ctx) {
        try (var world=ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> { s.setSeed("1"); s.setGenerateStructures(true); }).create()) {
            world.getConnection().waitForChunksDownload();
            var server=world.getServer();
            ctx.getInput().pressKey(o -> o.keyToggleGui);
            for (boolean infested : new boolean[]{false,true}) {
                String name = infested ? "infested_collector" : "collector";
                var den=server.computeOnServer(game -> {
                    var player=game.getPlayerList().getPlayers().getFirst();
                    player.setGameMode(GameType.SPECTATOR);
                    var level=game.getLevel(infested ? Level.NETHER : Level.OVERWORLD);
                    var piece=locate(level,name+"_lair");
                    if (infested!=piece.infested) throw new AssertionError("Wrong dimension");
                    var camera=piece.getLocatorPosition().relative(piece.face,6).above(2);
                    player.teleportTo(level,camera.getX()+.5,camera.getY(),camera.getZ()+.5,Set.of(),
                            piece.face.getOpposite().toYRot(),0,true);
                    return piece;
                });
                world.getConnection().waitForChunksDownload();
                ctx.getInput().lookAt(den.face.getOpposite().toYRot(),0);
                ctx.runOnClient(mc->mc.options.fov().set(72));
                ctx.waitTicks(110);
                var id=server.computeOnServer(game -> {
                    var level=game.getPlayerList().getPlayers().getFirst().level();
                    var traders=level.getEntitiesOfClass(Collector.class,new AABB(den.getLocatorPosition()).inflate(9));
                    if (traders.size()!=1 || traders.getFirst().infested()!=infested)
                        throw new AssertionError("Wrong residents of "+name+": "+traders);
                    return traders.getFirst().getId();
                });
                ctx.waitFor(mc->mc.level.getEntity(id) instanceof Collector c &&
                        Regalia.Robe.worn(c)==(infested ? Regalia.Robe.TATTERED : Regalia.Robe.TRAVELLER),100);
                ctx.waitTicks(25);
                ctx.takeScreenshot(name+"_lair");
                ctx.runOnClient(mc->mc.options.fov().set(36));
                ctx.waitTicks(24);
                ctx.takeScreenshot(name);
                var spot=den.getLocatorPosition().relative(den.face,4).relative(den.face.getClockWise(),4);
                server.runOnServer(game -> {
                    var p=game.getPlayerList().getPlayers().getFirst();
                    p.teleportTo(spot.getX()+.5,spot.getY()+2.65,spot.getZ()+.5);
                });
                ctx.getInput().lookAt(den.face.getOpposite().toYRot()+39,5);
                ctx.runOnClient(mc -> mc.options.fov().set(43));
                ctx.waitTicks(25);
                ctx.takeScreenshot(name+"_side");
                server.runOnServer(game -> {
                    var p=game.getPlayerList().getPlayers().getFirst();
                    var trader=(Collector)p.level().getEntity(id);
                    var at=den.getLocatorPosition().relative(den.face,2);
                    p.teleportTo(at.getX()+.5,at.getY()+1,at.getZ()+.5);
                    p.setGameMode(GameType.CREATIVE);
                    trader.mobInteract(p,net.minecraft.world.InteractionHand.MAIN_HAND);
                });
                ctx.getInput().pressKey(o -> o.keyToggleGui);
                ctx.waitForScreen(net.minecraft.client.gui.screens.inventory.MerchantScreen.class);
                ctx.waitTicks(6);
                ctx.takeScreenshot(name+"_offers");
                ctx.runOnClient(mc -> mc.player.closeContainer());
                ctx.waitTicks(5);
                ctx.getInput().pressKey(o -> o.keyToggleGui);
            }
        }
    }
}
