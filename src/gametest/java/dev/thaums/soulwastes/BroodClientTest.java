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
        var collar=body.getChild("collar");
        var head=collar.getChild("head");
        var waist=body.getChild("waist");
        var abdomen=waist.getChild("abdomen");
        var flight=new FlightMotion();
        var pos=Vec3.ZERO;
        float heading=155;
        float left=0, right=0, trail=0;
        for (int tick=0;tick<200;tick++) {
            if (tick>60 && tick<=130) heading+=tick<100 ? 5 : -6;
            double speed=tick<10 ? 0 : tick<130 ? .1 : -.1;
            pos=pos.add(new Vec3(0,tick<65 ? 0 : .075*Math.sin(.13*tick),speed)
                    .yRot(-heading*net.minecraft.util.Mth.DEG_TO_RAD));
            flight.tickQueen(pos,heading,tick>=135 && tick<175 ? Ripper.WINDUP : Ripper.IDLE);
            for (float delta : new float[]{.35f,1}) {
                state.queenPose=QueenPose.sample(flight,delta);
                state.stroke=flight.stroke(delta);
                state.speed=flight.speed(delta);
                state.windup=flight.windup(delta);
                model.setupAnim(state);
                var shell=new PoseStack();
                body.translateAndRotate(shell);
                waist.translateAndRotate(shell);
                abdomen.translateAndRotate(shell);
                var matrix=shell.last().pose();
                var direction=matrix.transformDirection(new Vector3f(0,1,0));
                if (tick==0 && direction.z>-.45f)
                    throw new AssertionError("Abdomen should hang forward at rest");
                if (tick>25 && tick<60) {
                    left=Math.min(left,direction.x);
                    right=Math.max(right,direction.x);
                    trail=Math.max(trail,direction.z);
                }
                // Check rider centres and grip axes against the actual animated
                // model at fractional ticks, including turns through +/-180.
                var inverse=new org.joml.Matrix4f(matrix).invert();
                float yaw=flight.heading(delta);
                var seats=new Vector3f[RipperQueen.CLUTCH];
                int leftSeats=0, rightSeats=0, backSeats=0;
                for (int i=0;i<seats.length;i++) {
                    var seat=state.queenPose.seat(i,yaw).yRot(yaw*net.minecraft.util.Mth.DEG_TO_RAD);
                    var local=inverse.transformPosition(new Vector3f((float)seat.x,21f/16-(float)seat.y,-(float)seat.z)).mul(16);
                    var grip=inverse.transformDirection(state.queenPose.grip(i).transform(new Vector3f(0,1,0)));
                    if (local.y<4 || local.y>24) throw new AssertionError("Larva off end of shell");
                    if (Math.abs(local.z-17.25f)<.01f && Math.abs(local.x)<8.5f && grip.z<-.95f) backSeats++;
                    else if (Math.abs(local.z-4)<7.5f && Math.abs(Math.abs(local.x)-14.75f)<.01f
                            && Math.signum(local.x)*grip.x<-.95f) {
                        if (local.x>0) leftSeats++;
                        else rightSeats++;
                    } else throw new AssertionError("Larva missed shell or turned outward at "+local);
                    for (int j=0;j<i;j++) {
                        if (local.distance(seats[j])<7) throw new AssertionError("Overlapping brood anchors");
                    }
                    seats[i]=local;
                }
                if (leftSeats!=6 || rightSeats!=6 || backSeats!=6)
                    throw new AssertionError("Brood unevenly distributed across the shell");
                var hump=new PoseStack();
                body.getChild("hump").translateAndRotate(hump);
                var toHump=hump.last().pose().invert();
                for (int i=0;i<2;i++) {
                    if (collar.getChild("arm"+i).xScale<=body.getChild("arm"+(i+2)).xScale ||
                            body.getChild("arm"+(i+2)).xScale<=waist.getChild("arm"+(i+4)).xScale)
                        throw new AssertionError("Claws must decrease in size from top to bottom");
                    int side=i==0 ? 1 : -1;
                    var middle=new PoseStack();
                    body.getChild("arm"+(i+2)).translateAndRotate(middle);
                    var socket=toHump.transformPosition(middle.last().pose().transformPosition(new Vector3f())).mul(16);
                    if (socket.distance(side*8.5f,3,-1.5f)>.01f)
                        throw new AssertionError("Middle arm missed painted socket at "+socket);
                    var pincer=new PoseStack();
                    head.getChild("mandible"+side).translateAndRotate(pincer);
                    var tip=pincer.last().pose().transformPosition(new Vector3f(-side*3,7,0).div(16)).mul(16);
                    if (tip.x*side<=0 || tip.x*side>=3)
                        throw new AssertionError("Mandibles crossed or turned outward at "+tip);
                }
            }
        }
        if (left>-.15f || right<.15f || trail<.3f)
            throw new AssertionError("Queen failed to swim through a straight pass");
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
                if (regents.size()!=1 || queens.size()!=1 || queens.getFirst().getPassengers().size()!=RipperQueen.CLUTCH)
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
            for (int angle : new int[]{0,-46,-82,32,115,165}) {
                server.runOnServer(game -> {
                    var p=game.getPlayerList().getPlayers().getFirst();
                    double a=Math.toRadians(angle), r=6.45;
                    p.teleportTo(nest.getX()+.5-r*Math.cos(a),nest.getY()+3.15,nest.getZ()+.5-r*Math.sin(a));
                });
                ctx.getInput().lookAt(-90+angle,6);
                ctx.runOnClient(mc->mc.options.fov().set(48));
                ctx.waitFor(mc->mc.level.getEntity(queenId) instanceof RipperQueen q && q.getPassengers().size()==RipperQueen.CLUTCH,180);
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
