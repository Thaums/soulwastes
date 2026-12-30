package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;

import java.util.Set;

/** Find a fresh catacomb, check both rooms and view the brood from the gallery. */
public class BroodClientTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext ctx) {
        try (var world=ctx.worldBuilder().adjustSettings(s -> s.setGenerateStructures(true)).create()) {
            world.getConnection().waitForChunksDownload();
            var server=world.getServer();
            ctx.getInput().pressKey(o -> o.keyToggleGui);
            var nest=server.computeOnServer(game -> {
                var player=game.getPlayerList().getPlayers().getFirst();
                player.setGameMode(GameType.SPECTATOR);
                var level=game.getLevel(Level.NETHER);
                var key=ResourceKey.create(Registries.STRUCTURE,SoulWastes.id("catacombs"));
                var holder=level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(key);
                var start=level.findClosestBiome3d(b->b.is(SoulTerrain.BIOME),new BlockPos(0,64,0),2400,32,48);
                var pos=level.findNearestMapStructure(HolderSet.direct(holder),start.getFirst(),80,false);
                var structure=level.structureManager().getStartForStructure(holder.value(),level.getChunkAt(pos));
                var piece=(Ruins.Piece)structure.getPieces().getFirst();
                var plan=new DeepPlan(piece.seed,piece.levels);
                var base=piece.getLocatorPosition().above(RuinBuilder.FLOOR-piece.extraDescent()-DeepPlan.top(piece.levels));
                var shaft=base.offset(QueenChamber.landing(plan));
                var center=shaft.offset(QueenChamber.OFFSET,2,0);
                System.out.println("Catacomb "+pos+" shaft "+shaft+" nursery "+center);
                player.teleportTo(level,shaft.getX()+2.5,shaft.getY(),shaft.getZ()+.5,Set.of(),-90,0,true);
                return center;
            });
            world.getConnection().waitForChunksDownload();
            ctx.getInput().lookAt(-90,0);
            ctx.waitTicks(90);
            int queenId=server.computeOnServer(game -> {
                var level=game.getLevel(Level.NETHER);
                var shaft=nest.offset(-QueenChamber.OFFSET,-2,0);
                var regents=level.getEntitiesOfClass(Regent.class,new AABB(shaft).inflate(10,24,10));
                var queens=level.getEntitiesOfClass(RipperQueen.class,new AABB(nest).inflate(6));
                if (regents.size()!=1 || queens.size()!=1 || queens.getFirst().getPassengers().size()!=6)
                    throw new AssertionError("Incorrect shaft or nursery "+regents+" "+queens);
                for (int z=-1;z<=1;z++) for (int y=1;y<=3;y++)
                    if (!level.getBlockState(shaft.offset(9,y,z)).getValue(CryptWard.ROYAL))
                        throw new AssertionError("Missing Queen's seal");
                return queens.getFirst().getId();
            });
            ctx.takeScreenshot("queen_gate");
            server.runOnServer(game -> {
                var p=game.getPlayerList().getPlayers().getFirst();
                var gate=nest.west(QueenChamber.OFFSET-9);
                p.setGameMode(GameType.CREATIVE);
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Regalia.SEAL));
                var hit=new BlockHitResult(Vec3.atCenterOf(gate),Direction.WEST,gate,false);
                p.level().getBlockState(gate).useWithoutItem(p.level(),p,hit);
                p.setGameMode(GameType.SPECTATOR);
                if (!p.level().isEmptyBlock(gate)) throw new AssertionError("Seal failed");
            });
            for (int angle : new int[]{0,30,46,79}) {
                server.runOnServer(game -> {
                    var p=game.getPlayerList().getPlayers().getFirst();
                    double a=Math.toRadians(angle), r=angle==0 ? 5.7 : 5.8;
                    p.teleportTo(nest.getX()+.5-r*Math.cos(a),nest.getY()+(angle==0 ? .12 : 1.5),nest.getZ()+.5-r*Math.sin(a));
                });
                ctx.getInput().lookAt(-90+angle,angle==0 ? 0 : 14);
                ctx.runOnClient(mc->mc.options.fov().set(angle==0 ? 49 : 47));
                ctx.waitFor(mc->mc.level.getEntity(queenId) instanceof RipperQueen q && q.getPassengers().size()==6,180);
                ctx.waitTicks(28);
                ctx.takeScreenshot("brood_"+angle);
            }
            server.runOnServer(game -> {
                var level=game.getLevel(Level.NETHER);
                var queen=(RipperQueen)level.getEntity(queenId);
                queen.hurtServer(level,queen.damageSources().generic(),1);
            });
            ctx.waitTicks(50);
            server.runOnServer(game -> {
                var p=game.getPlayerList().getPlayers().getFirst();
                var area=new AABB(nest).inflate(9);
                var defenders=p.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class,area,LostSouls::brood);
                if (defenders.isEmpty()) throw new AssertionError("No larva took a body");
                var larva=p.level().getEntitiesOfClass(SoulLarva.class,area).getFirst();
                var at=Vec3.atCenterOf(nest).add(3.75,.7,2.5);
                larva.setNoAi(true);
                larva.setDeltaMovement(Vec3.ZERO);
                larva.snapTo(at,90,0);
                larva.setYHeadRot(90);
                larva.setYBodyRot(90);
                p.teleportTo(at.x-2.04,at.y-1.12,at.z+1.28);
            });
            ctx.getInput().lookAt(-122,7);
            ctx.runOnClient(mc->mc.options.fov().set(30));
            ctx.waitTicks(18);
            ctx.takeScreenshot("soul_larva");
        }
    }
}
