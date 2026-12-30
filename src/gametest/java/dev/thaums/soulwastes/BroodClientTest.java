package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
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
import org.joml.Vector3f;

import java.util.Set;

/** Find a fresh catacomb, check both rooms and view the brood from the gallery. */
public class BroodClientTest implements FabricClientGameTest {
    private static void checkQueenModel() {
        var model=new QueenModel();
        var state=new WastesRenderer.State();
        var body=model.root().getChild("body");
        var flight=new FlightMotion();
        for (int tick=0;tick<100;tick++) {
            double t=tick*.08;
            flight.tickQueen(new Vec3(Math.cos(t),Math.sin(t),Math.sin(t)),tick*4,
                    tick>=50 && tick<85 ? Ripper.WINDUP : Ripper.IDLE);
            state.queenPose=QueenPose.sample(flight,1);
            state.stroke=flight.stroke(1);
            state.speed=flight.speed(1);
            state.windup=flight.windup(1);
            model.setupAnim(state);
            var shell=new PoseStack();
            body.translateAndRotate(shell);
            body.getChild("abdomen").translateAndRotate(shell);
            var matrix=shell.last().pose();
            if (matrix.transformDirection(new Vector3f(0,1,0)).z>=0)
                throw new AssertionError("Abdomen swung behind the Queen");
            // Check actual passenger centres in the rendered shell's local frame.
            var inverse=new org.joml.Matrix4f(matrix).invert();
            for (int i=0;i<RipperQueen.CLUTCH;i++) {
                var seat=state.queenPose.seat(i,0);
                var local=inverse.transformPosition(new Vector3f((float)seat.x,21f/16-(float)seat.y,-(float)seat.z)).mul(16);
                if (Math.abs(local.x)<12 || Math.abs(local.x)>16 || local.y<0 || local.y>31 || Math.abs(local.z)>10.5)
                    throw new AssertionError("Larva missed the shell at "+local);
            }
            for (int i=0;i<2;i++) {
                if (body.getChild("arm"+i).xScale<=body.getChild("arm"+(i+2)).xScale ||
                        body.getChild("arm"+(i+2)).xScale<=body.getChild("arm"+(i+4)).xScale)
                    throw new AssertionError("Claws must decrease in size from top to bottom");
                int side=i==0 ? 1 : -1;
                var pincer=new PoseStack();
                body.getChild("head").getChild("mandible"+side).translateAndRotate(pincer);
                var tip=pincer.last().pose().transformPosition(new Vector3f(-side*3.5f,7,0).div(16)).mul(16);
                if (tip.x*side<=0 || tip.x*side>=4.1f)
                    throw new AssertionError("Mandibles crossed or turned outward");
            }
        }
    }

    @Override public void runTest(ClientGameTestContext ctx) {
        ctx.runOnClient(mc->checkQueenModel());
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
                var queens=level.getEntitiesOfClass(RipperQueen.class,new AABB(nest).inflate(11));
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
                var queen=(RipperQueen)p.level().getEntity(queenId);
                if (queen.distanceToSqr(Vec3.atBottomCenterOf(nest))<2) throw new AssertionError("Queen failed to leave her perch");
                queen.setNoAi(true);
                queen.setDeltaMovement(Vec3.ZERO);
                queen.snapTo(Vec3.atBottomCenterOf(nest).add(0,2,0),90,0);
                queen.setYBodyRot(90);
                queen.setYHeadRot(90);
                if (!p.level().isEmptyBlock(gate)) throw new AssertionError("Seal failed");
            });
            for (int angle : new int[]{0,-46,-82,32,115}) {
                server.runOnServer(game -> {
                    var p=game.getPlayerList().getPlayers().getFirst();
                    double a=Math.toRadians(angle), r=5.85;
                    p.teleportTo(nest.getX()+.5-r*Math.cos(a),nest.getY()+2.85,nest.getZ()+.5-r*Math.sin(a));
                });
                ctx.getInput().lookAt(-90+angle,4);
                ctx.runOnClient(mc->mc.options.fov().set(47));
                ctx.waitFor(mc->mc.level.getEntity(queenId) instanceof RipperQueen q && q.getPassengers().size()==6,180);
                ctx.waitTicks(28);
                ctx.takeScreenshot("brood_"+angle);
            }
            server.runOnServer(game -> {
                var level=game.getLevel(Level.NETHER);
                var queen=(RipperQueen)level.getEntity(queenId);
                queen.setNoAi(false);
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
