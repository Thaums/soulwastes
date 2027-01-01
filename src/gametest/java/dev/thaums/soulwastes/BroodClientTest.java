package dev.thaums.soulwastes;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

import java.util.Set;

/** Find a fresh catacomb, check both rooms and view the brood from the gallery. */
public class BroodClientTest implements FabricClientGameTest {
    private static void checkEggPulse() {
        var phases=new java.util.HashSet<Float>();
        for (int y=0;y<24;y++) {
            long seed=net.minecraft.util.Mth.getSeed(-19,y,31);
            long start=1000000000L;
            phases.add(PhantasmalEggRenderer.pulse(seed,start,0));
            float low=1,high=0,previous=PhantasmalEggRenderer.pulse(seed,start,0);
            for (int i=0;i<240;i++) {
                float pulse=PhantasmalEggRenderer.pulse(seed,start+i/4,(i%4)*.25f);
                if (!(pulse>=0 && pulse<=1) || Math.abs(pulse-previous)>.04f)
                    throw new AssertionError("Egg pulse snapped at "+i);
                low=Math.min(low,pulse);
                high=Math.max(high,pulse);
                previous=pulse;
            }
            if (low>.01f || high<.99f) throw new AssertionError("Egg never completed a pulse");
        }
        if (phases.size()<12) throw new AssertionError("Eggs pulse in unison");
    }

    private static void checkDissolve() {
        var resources=Minecraft.getInstance().getResourceManager();
        try (var stream=resources.open(QueenFractures.MASK); var mask=NativeImage.read(stream)) {
            if (mask.getWidth()!=256 || mask.getHeight()!=128)
                throw new AssertionError("Dissolve mask must match the Queen's skin");
            // Count holes on the front of the abdomen using the shader's alpha test.
            int holes=0, rays=0;
            for (int tick=0;tick<=QueenEffects.BURST;tick++) {
                int threshold=QueenFractures.tint(tick)>>>24;
                int current=0;
                for (int y=21;y<53;y++) for (int x=21;x<45;x++)
                    if ((mask.getPixel(x,y)>>>24)>threshold) current++;
                int count=QueenFractures.rayCount(QueenEffects.fractureProgress(tick));
                if (current<holes || count<rays || (tick==0 && (current!=0 || count!=0)))
                    throw new AssertionError("Queen dissolve ran backwards or started early");
                if ((tick==1 || tick==QueenEffects.BURST/2) && (current==0 || current==24*32 || count==0))
                    throw new AssertionError("Expected a partially dissolved shell and visible rays at tick "+tick);
                if (tick==1 && (current>=24*32/10 || count>=10))
                    throw new AssertionError("Opening effects obscured the Queen's recoil");
                holes=current;
                rays=count;
            }
            if (holes!=24*32 || rays!=60) throw new AssertionError("Incomplete Queen dissolve");
        } catch (java.io.IOException failure) {
            throw new AssertionError("Unreadable Queen dissolve mask",failure);
        }
    }

    static void checkQueenRegalia(Minecraft mc) {
        // Reuse one state to catch a crown or hood leaking onto the next mob.
        var state=new WastesRenderer.State();
        var draugr=new DraugrRenderer.State();
        for (var type : java.util.List.of(WastesMobs.RIPPER,WastesMobs.REGENT,WastesMobs.DRAUGR)) {
            var wearer=type.create(mc.level,EntitySpawnReason.COMMAND);
            if (wearer==null) throw new AssertionError("Could not create "+type);
            state.elite=wearer instanceof Regent;
            for (int mask : new int[]{3,1,2,6,0}) {
                boolean crown=(mask&1)!=0, mantle=(mask&2)!=0, helmet=(mask&4)!=0;
                wearer.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,crown ? new ItemStack(Regalia.QUEEN_CROWN)
                        : helmet ? new ItemStack(Draugr.HELMET) : ItemStack.EMPTY);
                wearer.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST,mantle ? new ItemStack(Regalia.QUEEN_MANTLE) : ItemStack.EMPTY);
                if (wearer instanceof Draugr) {
                    draugr.dress(wearer);
                    if (draugr.queenCrown!=crown || draugr.queenMantle!=mantle || draugr.queenHood!=(mantle && !helmet))
                        throw new AssertionError("Wrong Draugr outfit for equipment mask "+mask);
                    continue;
                }
                state.dress(wearer);
                if (state.queenCrown!=crown || state.queenMantle!=mantle || state.queenHood!=(mantle && !helmet))
                    throw new AssertionError("Wrong royal outfit on "+type+" for equipment mask "+mask);
            }
        }
    }

    static void checkQueenDeath() {
        checkDissolve();
        var model=new QueenModel();
        var state=new WastesRenderer.State();
        state.queenPose=QueenPose.sample(new FlightMotion(),1,QueenLaying.Motion.sample(false,0));
        var body=model.root().getChild("body");
        var crown=body.getChild("collar").getChild("head").getChild("crown");
        var mounted=crown.storePose();
        model.setupAnim(state);
        var rest=body.storePose();
        // Include the last fractional frame before the burst and a second, living Queen.
        for (float tick : new float[]{5,13,23,31,42,54,69,QueenEffects.BURST-.01f,QueenEffects.BURST,0}) {
            state.queenDeath=tick;
            model.setupAnim(state);
            if (body.visible!=(tick<QueenEffects.BURST) || body.xScale!=1 || body.yScale!=1 || body.zScale!=1)
                throw new AssertionError("Queen must stay full size until the burst at "+tick);
            if (!mounted.equals(crown.storePose()))
                throw new AssertionError("Crown moved off the Queen's head at "+tick);
            if ((tick==13 && body.x<6) || (tick==23 && body.x>-6) || (tick==31 && body.x<3))
                throw new AssertionError("Queen lost a direction change at "+tick);
            if ((tick==5 && body.y>rest.y()-5) || (tick==42 && body.y<rest.y()+4)
                    || (tick==54 && body.y>rest.y()-10))
                throw new AssertionError("Missing recoil, slump or final rise at "+tick);
            if (tick==0 && !rest.equals(body.storePose()))
                throw new AssertionError("Death pose carried over to another Queen");
        }
    }

    private static void checkQueenModel() {
        var model=new QueenModel();
        var state=new WastesRenderer.State();
        var body=model.root().getChild("body");
        var collar=body.getChild("collar");
        var head=collar.getChild("head");
        var waist=body.getChild("waist");
        var abdomen=waist.getChild("abdomen");
        var layer=abdomen.getChild("egglayer");
        if (layer.y!=36 || layer.z!=4 || Math.abs(layer.xRot+Math.PI/6)>.001
                || !collar.getChild("neck").hasChild("neck_hood"))
            throw new AssertionError("Missing or misplaced Queen additions");
        var flight=new FlightMotion();
        var patches=BroodPatch.scatter(new java.util.UUID(246,718));
        if (!java.util.Arrays.equals(patches,BroodPatch.scatter(new java.util.UUID(246,718)))
                || java.util.Arrays.equals(patches,BroodPatch.scatter(new java.util.UUID(246,719))))
            throw new AssertionError("Layout must be stable and specific to the Queen");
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
                var laying=QueenLaying.Motion.sample(true,tick-77+delta);
                state.queenPose=QueenPose.sample(flight,delta,laying);
                state.stroke=flight.stroke(delta);
                state.speed=flight.speed(delta);
                state.windup=flight.windup(delta);
                model.setupAnim(state);
                var shell=new PoseStack();
                body.translateAndRotate(shell);
                waist.translateAndRotate(shell);
                abdomen.translateAndRotate(shell);
                var matrix=shell.last().pose();
                shell.pushPose();
                layer.translateAndRotate(shell);
                var outlet=shell.last().pose().transformPosition(new Vector3f(0,7,-4).div(16));
                var offset=state.queenPose.eggOffset(flight.heading(delta))
                        .yRot(flight.heading(delta)*net.minecraft.util.Mth.DEG_TO_RAD);
                if (outlet.distance((float)offset.x,1.5f-(float)offset.y,-(float)offset.z)>.001f)
                    throw new AssertionError("Projectile missed animated outlet at "+tick);
                shell.popPose();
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
                var toShell=new org.joml.Matrix4f(matrix).invert();
                var plate=new PoseStack();
                body.translateAndRotate(plate);
                body.getChild("hump").translateAndRotate(plate);
                var toPlate=plate.last().pose().invert();
                float yaw=flight.heading(delta);
                int thorax=0;
                for (var patch : patches) {
                    if (patch.thorax()) thorax++;
                    var inverse=patch.thorax() ? toPlate : toShell;
                    var frame=state.queenPose.grip(patch,yaw,tick,delta);
                    var seat=frame.offset().yRot(yaw*net.minecraft.util.Mth.DEG_TO_RAD);
                    var local=inverse.transformPosition(new Vector3f((float)seat.x,21f/16-(float)seat.y,-(float)seat.z)).mul(16);
                    var grip=inverse.transformDirection(frame.rotation().transform(new Vector3f(0,1,0)));
                    if (!patch.thorax()) local.sub(0,15,4);
                    float w=patch.thorax() ? 9.5f : 12, d=patch.thorax() ? 7 : 10.5f;
                    boolean side=Math.abs(patch.face())==1;
                    float normal=side ? patch.face()*local.x : (patch.face()==0 ? local.z : -local.z);
                    if (Math.abs(normal-(side ? w : d)-2.75f)>.01f
                            || Math.abs(local.y)>(patch.thorax() ? 8.5f : 16)
                            || (side ? Math.abs(local.z)>d : Math.abs(local.x)>w)
                            || (side ? patch.face()*grip.x : (patch.face()==0 ? grip.z : -grip.z))>-.99f)
                        throw new AssertionError("Claws missed "+patch+" at "+local);
                }
                if (thorax!=3 || patches.length!=18) throw new AssertionError("Wrong brood distribution");
                for (int i=0;i<6;i++) {
                    var loop=new PoseStack();
                    body.translateAndRotate(loop);
                    var mount=i<2 ? collar : i<4 ? body : waist;
                    if (mount!=body) mount.translateAndRotate(loop);
                    var arm=mount.getChild("arm"+i);
                    var elbow=arm.getChild("elbow");
                    arm.translateAndRotate(loop);
                    elbow.translateAndRotate(loop);
                    elbow.getChild("pendant").translateAndRotate(loop);
                    var drop=loop.last().pose().transformDirection(new Vector3f(0,1,0)).normalize();
                    if (!(drop.y>.92f)) throw new AssertionError("Jewellery tilted with arm "+i+": "+drop);
                }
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
        var pose=state.queenPose;
        for (var patch : patches) {
            var start=pose.grip(patch,0,0,1);
            double travel=0;
            for (int t=0;t<patch.period();t++) {
                var frame=pose.grip(patch,0,t,1);
                travel=Math.max(travel,frame.offset().distanceTo(start.offset()));
                if (frame.offset().distanceTo(pose.grip(patch,0,t+1,1).offset())>.025)
                    throw new AssertionError("Crawl snapped across ticks");
            }
            if (travel<.04) throw new AssertionError("Stationary larva");
        }
        if (left>-.15f || right<.15f || trail<.3f)
            throw new AssertionError("Queen failed to swim through a straight pass");
    }

    private static void checkLarvaMotion() {
        // A reversal must trace an arc even along the vertical axis.
        for (var direction : new Vec3[]{new Vec3(.21,0,0),new Vec3(0,.21,0)}) {
            var motion=direction;
            for (int i=0;i<32;i++) {
                var next=SoulLarva.bend(motion,direction.reverse(),.16);
                if (next.length()<.025 || motion.normalize().dot(next.normalize())<Math.cos(.161))
                    throw new AssertionError("Larva snapped through a turn at "+i);
                motion=next;
            }
            if (motion.dot(direction)>-.04) throw new AssertionError("Larva failed to complete U-turn");
        }
        var state=new WastesRenderer.State();
        var model=new LarvaModel();
        var head=model.root().getChild("larva");
        var mid=head.getChild("middle");
        var tail=mid.getChild("tail");
        float swing=0,lag=0;
        state.speed=.8f;
        for (int i=0;i<100;i++) {
            float last=tail.yRot;
            state.ageInTicks=i*.5f;
            state.stroke=state.ageInTicks*.23f%net.minecraft.util.Mth.TWO_PI;
            model.setupAnim(state);
            if (i>0 && Math.abs(tail.yRot-last)>.14f) throw new AssertionError("Tail snapped at "+i);
            swing=Math.max(swing,Math.abs(tail.yRot));
            lag=Math.max(lag,Math.abs(mid.yRot-tail.yRot));
        }
        if (swing<.43f || lag<.4f) throw new AssertionError("Body wave too small or in lockstep");
    }

    @Override public void runTest(ClientGameTestContext ctx) {
        ctx.runOnClient(mc->{ checkQueenModel(); checkQueenDeath(); checkEggPulse(); checkLarvaMotion(); });
        try (var world=ctx.worldBuilder().adjustSettings(s -> s.setGenerateStructures(true)).create()) {
            world.getConnection().waitForChunksDownload();
            ctx.runOnClient(BroodClientTest::checkQueenRegalia);
            var server=world.getServer();
            ctx.getInput().pressKey(o -> o.keyToggleGui);
            record Visit(BlockPos shaft,BlockPos nest,Direction inward) {}
            var visit=server.computeOnServer(game -> {
                var player=game.getPlayerList().getPlayers().getFirst();
                player.setGameMode(GameType.SPECTATOR);
                var level=game.getLevel(Level.NETHER);
                var key=ResourceKey.create(Registries.STRUCTURE,SoulWastes.id("catacombs"));
                var holder=level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(key);
                var start=level.findClosestBiome3d(b->b.is(SoulTerrain.BIOME),new BlockPos(0,64,0),2400,32,48);
                var pos=level.findNearestMapStructure(HolderSet.direct(holder),start.getFirst(),80,false);
                var structure=level.structureManager().getStartForStructure(holder.value(),level.getChunkAt(pos));
                var piece=(Ruins.Piece)structure.getPieces().getFirst();
                var plan=piece.layout();
                var base=piece.paving();
                var shaft=piece.axes!=null ? base.offset(piece.axes.landing(plan.decks[1])) : base.offset(QueenChamber.landing(plan));
                var inward=piece.axes==null ? Direction.EAST : piece.axes.shaft().getOpposite();
                var center=piece.axes!=null ? base.above(2) : shaft.offset(QueenChamber.OFFSET,2,0);
                System.out.println("Catacomb "+pos+" shaft "+shaft+" nursery "+center);
                var view=shaft.relative(inward,2);
                player.teleportTo(level,view.getX()+.5,view.getY(),view.getZ()+.5,Set.of(),inward.toYRot(),0,true);
                return new Visit(shaft,center,inward);
            });
            var nest=visit.nest();
            var outer=nest.relative(visit.inward().getOpposite(),CryptMaze.OUTER);
            world.getConnection().waitForChunksDownload();
            ctx.getInput().lookAt(visit.inward().toYRot(),0);
            ctx.waitTicks(90);
            int queenId=server.computeOnServer(game -> {
                var level=game.getLevel(Level.NETHER);
                var shaft=visit.shaft();
                // Use a vanilla type with no terrain rules to isolate the spawn filter.
                level.getChunkAt(outer);
                for (var at:java.util.List.of(nest,shaft.above(),outer)) {
                    if (SpawnPlacements.checkSpawnRules(EntityTypes.ARMOR_STAND,level,EntitySpawnReason.NATURAL,at,level.getRandom())
                            || SpawnPlacements.checkSpawnRules(WastesMobs.RIPPER,level,EntitySpawnReason.NATURAL,at,level.getRandom())
                            || !SpawnPlacements.checkSpawnRules(EntityTypes.ARMOR_STAND,level,EntitySpawnReason.STRUCTURE,at,level.getRandom()))
                        throw new AssertionError("Wrong spawn rules at "+at);
                }
                var regents=level.getEntitiesOfClass(Regent.class,new AABB(shaft).inflate(10,24,10));
                var queens=level.getEntitiesOfClass(RipperQueen.class,new AABB(nest).inflate(11));
                if (regents.size()!=1 || queens.size()!=1 || queens.getFirst().getPassengers().size()!=RipperQueen.CLUTCH)
                    throw new AssertionError("Incorrect shaft or nursery "+regents+" "+queens);
                for (int z=-1;z<=1;z++) for (int y=1;y<=3;y++)
                    if (!level.getBlockState(shaft.relative(visit.inward(),9).relative(visit.inward().getClockWise(),z).above(y)).getValue(CryptWard.ROYAL))
                        throw new AssertionError("Missing Queen's seal");
                return queens.getFirst().getId();
            });
            ctx.runOnClient(mc->{
                if (WardMusic.inside(mc.player)) throw new AssertionError("Music before the gate");
            });
            ctx.takeScreenshot("queen_gate");
            server.runOnServer(game -> {
                var p=game.getPlayerList().getPlayers().getFirst();
                var gate=visit.shaft().relative(visit.inward(),9).above(2);
                p.setGameMode(GameType.CREATIVE);
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Regalia.SEAL));
                var hit=new BlockHitResult(Vec3.atCenterOf(gate),visit.inward().getOpposite(),gate,false);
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
            ctx.runOnClient(mc->{
                if (!WardMusic.inside(mc.player)) throw new AssertionError("No living Queen music");
            });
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
                if (larva.isPassenger()) larva.launch();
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
            server.runOnServer(game -> {
                var level=game.getLevel(Level.NETHER);
                level.getEntity(queenId).kill(level);
                for (var at:java.util.List.of(nest,outer)) {
                    level.getChunkAt(at);
                    if (!SpawnPlacements.checkSpawnRules(EntityTypes.ARMOR_STAND,level,EntitySpawnReason.NATURAL,at,level.getRandom()))
                        throw new AssertionError("Queen's death did not release "+at);
                }
            });
            ctx.waitFor(mc->!WardMusic.inside(mc.player),60);
        }
    }
}
