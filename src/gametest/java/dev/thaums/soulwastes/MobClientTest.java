package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendOp;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.renderer.entity.state.SkeletonRenderState;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class MobClientTest implements FabricClientGameTest {
    static void checkRipperSounds(net.minecraft.client.Minecraft mc) {
        var random = net.minecraft.util.RandomSource.create(42);
        var files = new java.util.HashSet<net.minecraft.resources.Identifier>();
        for (var cue : RipperSounds.Cue.values()) {
            var id = cue.sound.location();
            var event = mc.getSoundManager().getSoundEvent(id);
            if (event == null || event.getSubtitle() == null || event.getSubtitle().getString().startsWith("subtitles."))
                throw new AssertionError("Missing sound or subtitle for " + id);
            int variants = switch (cue) {
                case FRACTURE, MANDIBLE, WHEEZE, RAGE -> 2;
                case HURT -> 4;
                default -> 1;
            };
            if (event.getWeight() != variants) throw new AssertionError("Missing recording for " + id);
            for (int i = 0; i < 32; i++) {
                var sample = event.getSound(random);
                if (cue == RipperSounds.Cue.DEATH && !sample.getPath().equals(SoulWastes.id("sounds/ripper/death_1.ogg")))
                    throw new AssertionError("Unexpected Ripper death recording");
                if (sample.getAttenuationDistance() != cue.range) throw new AssertionError("Wrong range for " + id);
                if (!files.add(sample.getPath())) continue;
                try (var stream = new net.minecraft.client.sounds.JOrbisAudioStream(mc.getResourceManager().open(sample.getPath()))) {
                    if (stream.getFormat().getChannels() != 1 || !stream.readAll().hasRemaining())
                        throw new AssertionError("Expected positional mono audio for " + sample.getPath());
                } catch (java.io.IOException e) {
                    throw new AssertionError("Could not decode " + sample.getPath(), e);
                }
            }
        }
        for (int i = 1; i <= 4; i++)
            if (!files.contains(SoulWastes.id("sounds/ripper/hurt_" + i + ".ogg")))
                throw new AssertionError("Missing Ripper hurt recording " + i);
        if (files.size() != 17) throw new AssertionError("Expected seventeen distinct Ripper sounds");
        var alarm = mc.getSoundManager().getSoundEvent(Regalia.SCREECH.location());
        if (alarm == null || alarm.getSubtitle() == null) throw new AssertionError("Missing Queen alarm");
        var scream = alarm.getSound(random);
        if (scream.getAttenuationDistance() * 2.2f < 156) throw new AssertionError("Queen alarm fades too soon");
        try (var stream = new net.minecraft.client.sounds.JOrbisAudioStream(mc.getResourceManager().open(scream.getPath()))) {
            if (stream.getFormat().getChannels() != 1 || !stream.readAll().hasRemaining())
                throw new AssertionError("Queen alarm must be positional mono audio");
        } catch (java.io.IOException e) {
            throw new AssertionError("Could not decode Queen alarm", e);
        }
    }

    private static void checkNobleBlades(net.minecraft.client.Minecraft mc) {
        var resources=mc.getResourceManager();
        try (var plain=resources.open(SoulWastes.id("textures/entity/ripper.png"));
             var dressed=resources.open(SoulWastes.id("textures/entity/noble_ripper.png"));
             var a=com.mojang.blaze3d.platform.NativeImage.read(plain);
             var b=com.mojang.blaze3d.platform.NativeImage.read(dressed)) {
            // Both nine-pixel faces, including transparent pixels beyond the hook.
            for (int y=73;y<91;y++) for (int x=32;x<50;x++)
                if (a.getPixel(x,y)!=b.getPixel(x,y)) throw new AssertionError("Gold on blade at "+x+","+y);
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    static void checkEyes(net.minecraft.client.Minecraft mc) {
        for (boolean queen : new boolean[]{false, true}) {
            var rest=RipperEyesLayer.texture(queen,Ripper.IDLE);
            var alert=RipperEyesLayer.texture(queen,Ripper.DETECTED);
            var rage=RipperEyesLayer.texture(queen,Ripper.RAGE);
            if (rest.equals(alert)!=queen || rage.equals(alert) || rage.equals(rest)
                    || !rest.equals(RipperEyesLayer.texture(queen,Ripper.STUNNED))
                    || !rest.equals(RipperEyesLayer.texture(queen,Ripper.INSPECT))
                    || !(queen ? rage : alert).equals(RipperEyesLayer.texture(queen,Ripper.WINDUP)))
                throw new AssertionError("Wrong eye state for "+rest);
            for (var mask : java.util.List.of(rest,alert,rage)) {
                try (var stream=mc.getResourceManager().open(mask);
                     var image=com.mojang.blaze3d.platform.NativeImage.read(stream)) {
                    if (image.getWidth()!=(queen ? 256 : 128) || image.getHeight()!=128)
                        throw new AssertionError("Eye mask does not fit model "+mask);
                    int lit=0;
                    for (int y=0;y<128;y++) for (int x=0;x<image.getWidth();x++) {
                        if (image.getPixel(x,y)==0) continue;
                        if (queen ? x<12 || x>=23 || y<108 || y>=119 : x<9 || x>=18 || y<9 || y>=17)
                            throw new AssertionError("Emission outside the face in "+mask);
                        lit++;
                    }
                    if (lit!=(queen ? 14 : mask.equals(rest) ? 1 : mask.equals(alert) ? 11 : 17))
                        throw new AssertionError("Missing or extra highlights on "+mask);
                } catch (java.io.IOException ex) {
                    throw new AssertionError("Could not read "+mask,ex);
                }
            }
        }
    }

    private static void checkShelves(net.minecraft.client.model.geom.ModelPart part, int expected) {
        int[] shelves = {0};
        part.visit(new PoseStack(), (pose, path, index, cube) -> {
            if (cube.minY != cube.maxY) return;
            if (cube.polygons.length != 1 || cube.polygons[0].normal().y() != -1)
                throw new AssertionError("Overlapping or inverted Ripper shelf at " + path);
            shelves[0]++;
        });
        if (shelves[0] != expected) throw new AssertionError("Expected "+expected+" shelves, got "+shelves[0]);
    }

    static void checkRestingSword() {
        var model=new DraugrModel();
        var state=new DraugrRenderer.State();
        state.noble=true;
        state.posture=Draugr.SLUMPED;
        for (var arm : HumanoidArm.values()) {
            state.mainArm=arm;
            boolean right=arm==HumanoidArm.RIGHT;
            var blade=new ItemStack(SoulWastes.CEREMONIAL_SWORD);
            state.rightHandItemStack=right ? blade : ItemStack.EMPTY;
            state.leftHandItemStack=right ? ItemStack.EMPTY : blade;
            model.setupAnim(state);
            var stack=new PoseStack();
            model.translateToHand(state,arm,stack);
            // Approximate the outer cutting edge after the vanilla handheld transform.
            var tip=stack.last().pose().transformPosition(new Vector3f(right ? -1 : 1,11.8f,-14.6f).div(16)).mul(16);
            if (Math.abs(tip.y-24)>1 || tip.z>-18 || tip.z<-24 || Math.abs(tip.x)>5 || (right ? tip.x<0 : tip.x>0))
                throw new AssertionError(arm+" sword must rest inward across the feet at "+tip);
        }
    }

    private static void checkNobleMotion(RipperModel model) {
        var s=new WastesRenderer.State();
        s.robe=Regalia.Robe.NOBLE;
        s.hover=s.rummage=1;
        var root=model.root().getChild("flight");
        var body=root.getChild("mantle");
        var hood=body.getChild("hood");
        for (var gesture:NobleRipper.Sift.values()) for (int lead:new int[]{1,-1}) {
            s.gesture=gesture;
            s.lead=lead;
            for (int tick=0;tick<gesture.length;tick++) {
                s.sift=tick+.5f;
                s.stroke=tick*.105f;
                model.setupAnim(s);
                if (gesture==NobleRipper.Sift.PEER && tick==50) {
                    var stack=new PoseStack();
                    root.translateAndRotate(stack);
                    body.translateAndRotate(stack);
                    hood.translateAndRotate(stack);
                    var face=stack.last().pose().transformPosition(new Vector3f(0,0,-9).div(16)).mul(16);
                    if (!(face.y>16 && face.y<23 && Math.abs(face.z+16)<5))
                        throw new AssertionError("Hood missed the pile "+face);
                }
                for (int side:new int[]{-1,1}) {
                    var arm=body.getChild(side<0 ? "right" : "left");
                    var forearm=arm.getChild("forearm");
                    var cuff=forearm.getChild("cuff");
                    var stack=new PoseStack();
                    for (var joint:java.util.List.of(root,body,arm,forearm,cuff,cuff.getChild("pendant")))
                        joint.translateAndRotate(stack);
                    var down=stack.last().pose().transformDirection(new Vector3f(0,1,0));
                    if (!(down.y>.99f)) throw new AssertionError("Bracelet turned with the hook "+gesture+" "+tick+" "+down);
                    var coin=forearm.getChild("wrist").getChild("blade").getChild("coin");
                    boolean expected=gesture==NobleRipper.Sift.APPRAISE && side==lead && tick>=11 && tick<63;
                    if (coin.visible!=expected) throw new AssertionError("Coin on the wrong claw "+gesture+" "+tick);
                }
            }
        }

        var loop=new NobleJewelry.Loop();
        var p=new Vec3(.22,0,0);
        loop.step(Vec3.ZERO,true);
        loop.step(p,false);
        if (loop.sample(1,0).x>-.1 || loop.sample(0,0).lengthSqr()>0)
            throw new AssertionError("Loop must lag the moving clasp");
        loop.step(p,false);
        if (loop.sample(1,0).distanceTo(loop.sample(0,0))<.01)
            throw new AssertionError("Loop stuck when the wrist stopped");
        for (int i=0;i<60;i++) loop.step(p,false);
        if (loop.sample(1,0).length()>.005) throw new AssertionError("Loop did not settle");
        loop.step(p.add(8,0,0),false);
        if (loop.sample(1,0).lengthSqr()>0) throw new AssertionError("Teleports launched a bracelet");
    }

    // Possessed mannequins can walk off the original sight line. Aim at the
    // current torso on both clicks, below the soul expelled at eye height.
    private static void targetBody(ClientGameTestContext context,int id) {
        context.waitFor(mc->mc.level.getEntity(id)!=null,60);
        var delta=context.computeOnClient(mc -> mc.level.getEntity(id).getBoundingBox().getCenter()
                .subtract(mc.player.getEyePosition()));
        context.getInput().lookAt((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)),
                (float)-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance())));
        context.waitFor(mc -> mc.crosshairPickEntity!=null && mc.crosshairPickEntity.getId()==id
                && SoulWastes.form(mc.crosshairPickEntity)==SoulWastes.BODY,60);
    }

    private static Vector3f hookTip(RipperModel model,String arm) {
        return hookTip(model,"flight",arm,16);
    }

    private static Vector3f hookTip(RipperModel model,String root,String arm,int length) {
        var pose=new PoseStack();
        var part=model.root();
        for (var joint : new String[]{root,"mantle",arm,"forearm","wrist","blade"}) {
            part=part.getChild(joint);
            part.translateAndRotate(pose);
        }
        return pose.last().pose().transformPosition(new Vector3f(0,length,-2).div(16)).mul(16);
    }

    private static void checkClawSweep(net.minecraft.client.multiplayer.ClientLevel level) {
        var r=WastesMobs.RIPPER.create(level,EntitySpawnReason.TRIGGERED);
        var model=new RipperModel();
        var s=new WastesRenderer.State();
        int now=(int)level.getGameTime();
        r.pose(Ripper.WINDUP);
        // Simulate a late observer joining after the lunge has already ended.
        r.setAttached(WastesMobs.ACTION,((now-60)<<4)|Regent.Move.GRASP.ordinal());
        WastesRenderer.flightPose(r,s,0);
        model.setupAnim(s);
        if (s.thrust!=0 || hookTip(model,"left").x<24 || hookTip(model,"right").x>-24)
            throw new AssertionError("Out-of-reach Ripper released its hooks");
        r.setAttached(WastesMobs.ACTION,((now-Ripper.CUT_TICKS)<<4)|Regent.Move.SWEEP.ordinal());
        r.pose(Ripper.IDLE);
        WastesRenderer.flightPose(r,s,0);
        model.setupAnim(s);
        var left=hookTip(model,"left");
        var right=hookTip(model,"right");
        if (left.x>=0 || right.x<=0 || Math.abs(left.y-right.y)<3 || left.z>-24 || right.z>-24)
            throw new AssertionError("Claws must cross in front at different heights "+left+" "+right);
        r.setAttached(WastesMobs.ACTION,((now-14)<<4)|Regent.Move.SWEEP.ordinal());
        WastesRenderer.flightPose(r,s,0);
        if (s.gather!=0 || s.thrust!=0) throw new AssertionError("Claw recovery persisted");
    }

    private static void checkRegentCuts(net.minecraft.client.multiplayer.ClientLevel level) {
        var r=WastesMobs.REGENT.create(level,EntitySpawnReason.TRIGGERED);
        var model=new RipperModel();
        var s=new WastesRenderer.State();
        String[] arms={"left","right","leftInner","rightInner"};
        int now=(int)level.getGameTime();
        r.pose(Ripper.RAGE);
        r.setAttached(WastesMobs.ACTION,(((now+1)&0xffffff)<<4)|Regent.Move.SWEEP.ordinal());
        WastesRenderer.flightPose(r,s,0);
        if (s.gather!=0 || s.thrust!=0) throw new AssertionError("Early action packet skipped the draw");
        for (var move:java.util.List.of(Regent.Move.GRASP,Regent.Move.SWEEP,Regent.Move.FLURRY)) {
            for (int cut=0;cut<move.cuts();cut++) {
                for (boolean held:new boolean[]{true,false}) {
                    // Even a late observer between flurry blows must see
                    // the four claws open until the next release arrives.
                    int age=held ? 90 : move.cutFrame(cut)+Ripper.CUT_TICKS;
                    int released=held ? cut : cut+1;
                    r.setAttached(WastesMobs.ACTION,(released<<28)|(((now-age)&0xffffff)<<4)|move.ordinal());
                    WastesRenderer.flightPose(r,s,0);
                    s.rage=s.pursuit=1;
                    model.setupAnim(s);
                    if (s.thrust!=(held ? 0 : 1)) throw new AssertionError("Wrong Regent beat "+move+" "+cut);
                    var tips=new Vector3f[4];
                    for (int i=0;i<4;i++) {
                        var tip=tips[i]=hookTip(model,"regent",arms[i],i<2 ? 18 : 14);
                        boolean active=!held && (move!=Regent.Move.FLURRY || cut==i);
                        float spread=i%2==0 ? tip.x : -tip.x;
                        if (active ? spread>=0 || tip.z>-22 : spread<21)
                            throw new AssertionError("Wrong claw path "+move+" #"+cut+" "+arms[i]+" "+tip);
                    }
                    if (!held && move!=Regent.Move.FLURRY) {
                        for (int i=0;i<4;i+=2) if (Math.abs(tips[i].y-tips[i+1].y)<3)
                            throw new AssertionError("Claws overlapped "+move+" "+arms[i]);
                        for (int i=0;i<2;i++) if (tips[i].y+4>tips[i+2].y)
                            throw new AssertionError("Lower hooks missed their lane "+move+" "+arms[i]);
                    }
                }
            }
        }
    }

    private static void checkRage(RipperModel model) {
        var flight=new FlightMotion();
        var s=new WastesRenderer.State();
        var body=model.root().getChild("flight").getChild("mantle");
        var left=body.getChild("left");
        var right=body.getChild("right");
        s.hover=1;
        model.setupAnim(s);
        float rest=left.zRot;
        int reversals=0, last=0;
        for (int tick=1;tick<=48;tick++) {
            flight.tick(Vec3.ZERO,0,Ripper.RAGE);
            s.rage=flight.rage(1);
            s.rageAge=flight.rageAge(1);
            model.setupAnim(s);
            if (tick==3 && (left.zRot>-1.8f || right.zRot<1.8f))
                throw new AssertionError("Claws did not flare at the start of rage");
            float difference=left.xRot-right.xRot;
            if (Math.abs(difference)>.95f) {
                int lead=difference>0 ? 1 : -1;
                if (last!=0 && lead!=last) reversals++;
                last=lead;
            }
        }
        if (reversals<6) throw new AssertionError("Rage did not alternate the leading hook");
        for (int i=0;i<8;i++) flight.tick(Vec3.ZERO,0,Ripper.IDLE);
        s.rage=flight.rage(1);
        model.setupAnim(s);
        if (s.rage!=0 || Math.abs(rest-left.zRot)>.001f || Math.abs(body.yRot)>.001f)
            throw new AssertionError("Rage persisted after the chase ended");
        for (int i=0;i<15;i++) flight.tick(Vec3.ZERO,0,Ripper.DETECTED);
        if (flight.rage(1)!=0) throw new AssertionError("Ordinary detection sustained a frenzy");
    }

    private static void checkRegentRage(RipperModel model) {
        var s=new WastesRenderer.State();
        s.elite=s.mantled=true;
        s.robe=Regalia.Robe.MANTLE;
        s.rage=s.hover=1;
        s.pose=Ripper.RAGE;
        var body=model.root().getChild("regent").getChild("mantle");
        var arms=java.util.List.of(body.getChild("left"),body.getChild("right"),
                body.getChild("leftInner"),body.getChild("rightInner"));
        for (int phase=0;phase<3;phase++) {
            s.move=phase==0 ? Regent.Move.ROAR : Regent.Move.REST;
            s.pursuit=phase==1 ? 1 : 0;
            float[] low={10,10,10,10}, high={-10,-10,-10,-10};
            int[] leads=new int[4];
            for (int tick=0;tick<(phase==0 ? 21 : 110);tick++) {
                s.elapsed=s.ageInTicks=tick+(phase==0 ? 6 : 200);
                model.setupAnim(s);
                int lead=0;
                for (int i=0;i<4;i++) {
                    float x=arms.get(i).xRot;
                    if (x<arms.get(lead).xRot) lead=i;
                    low[i]=Math.min(low[i],x);
                    high[i]=Math.max(high[i],x);
                }
                leads[lead]++;
            }
            for (int i=0;i<4;i++) {
                float span=high[i]-low[i];
                if (phase==0 && span<1 || phase==1 && (span<.65f || leads[i]==0)
                        || phase==2 && (span<.15f || span>.4f))
                    throw new AssertionError("Wrong Regent arm travel in phase "+phase+" arm "+i+" span "+span);
            }
        }
        s.pursuit=1;
        s.move=Regent.Move.CARRY;
        s.elapsed=17;
        model.setupAnim(s);
        for (var arm:arms.subList(2,4)) {
            var cradle=RegentCradle.at(s.elapsed);
            if (arm.xRot!=cradle.shoulder() || arm.zRot!=0 || arm.getChild("forearm").xRot!=cradle.elbow())
                throw new AssertionError("Rage loosened the Regent's grip");
        }
        s.move=Regent.Move.STUN;
        model.setupAnim(s);
        float stunned=arms.getFirst().xRot;
        s.ageInTicks+=11;
        model.setupAnim(s);
        if (arms.getFirst().xRot!=stunned) throw new AssertionError("Stunned Regent still flailing");
    }

    static void checkRipperModels() {
        var model = new RipperModel();
        var state = new WastesRenderer.State();
        var hood = model.root().getChild("flight").getChild("mantle").getChild("hood");
        // Both sides of a mushroom are visible with the standard cutout renderer.
        // Each shelf must submit only its painted top, even when viewed from below.
        // The wild Ripper and infested Collector live on separate branches
        // of the same baked model. Count the shelves on each independently.
        checkShelves(model.root().getChild("flight"),4);
        checkShelves(model.root().getChild("regent"),2);
        for (boolean wild : new boolean[]{true, false, true, false}) {
            state.wild = wild;
            model.setupAnim(state);
            if (hood.getChild("crown").visible != wild)
                throw new AssertionError("Wild growths leaked across models");
            var flight=new FlightMotion();
            float normal=hood.xRot;
            for (int i=0;i<8;i++) flight.tick(Vec3.ZERO,0,Ripper.STUNNED);
            state.stun=flight.stun(1);
            model.setupAnim(state);
            if (hood.xRot<normal+.6f) throw new AssertionError("Stunned Ripper did not bow");
            for (int i=0;i<8;i++) flight.tick(Vec3.ZERO,0,Ripper.IDLE);
            state.stun=flight.stun(1);
            model.setupAnim(state);
            if (Math.abs(hood.xRot-normal)>.001f) throw new AssertionError("Stun leaked into idle pose");
            var texture = SoulWastes.id("textures/entity/" + (wild ? "wild_ripper" : "ripper") + ".png");
            if (model.renderType(texture) != RenderTypes.entityCutout(texture))
                throw new AssertionError("Ripper bypassed the standard entity renderer");
        }
        // The same renderer draws equipped bodies, bare spirits and both guard types.
        var body = model.root().getChild("flight").getChild("mantle");
        var back = body.getChild("back");
        var train = back.getChild("train");
        for (var outfit : java.util.List.of(Regalia.Robe.RIPPER,Regalia.Robe.NONE,Regalia.Robe.NOBLE,
                Regalia.Robe.RIPPER,Regalia.Robe.NONE)) {
            state.robe = outfit;
            model.setupAnim(state);
            boolean noble = outfit == Regalia.Robe.NOBLE;
            for (var joint : java.util.List.of(hood,body,back,train,train.getChild("fringe"))) {
                if (joint.isEmpty() || !joint.visible || joint.getChild("robe").visible != (outfit != Regalia.Robe.NONE))
                    throw new AssertionError("Ripper lost its body or kept the wrong cloak in "+outfit);
            }
            if (body.getChild("stole").visible!=noble || hood.getChild("diadem").visible!=noble
                    || body.getChild("right").getChild("sleeve").visible!=noble
                    || body.getChild("left").getChild("forearm").getChild("cuff").visible!=noble)
                throw new AssertionError("Statue regalia leaked between poses");
        }
        state.robe=Regalia.Robe.NOBLE;
        state.hover=1;
        state.rummage=1;
        for (int tick:new int[]{12,37}) {
            state.sift=tick;
            model.setupAnim(state);
            var working=body.getChild(tick==12 ? "right" : "left");
            var resting=body.getChild(tick==12 ? "left" : "right");
            if (working.xRot>=resting.xRot-.35f || working.getChild("forearm").xRot<=resting.getChild("forearm").xRot+.65f)
                throw new AssertionError("Ripper did not alternate claws at coin contact "+tick);
        }
        checkNobleMotion(model);
        checkRage(model);
        checkRegentRage(model);
        state.rummage=state.sift=state.hover=0;
        model.setupAnim(state);
        if (Math.abs(body.zRot)>.001f) throw new AssertionError("Rummaging leaked into flight");
        // Reuse one model across outfit changes, just as the renderer does.
        state.elite=true;
        state.mantled=true;
        var goods=model.root().getChild("regent").getChild("mantle").getChild("belt1");
        var bundle=goods.getChild("strap").getChild("bundle");
        for (var robe:new Regalia.Robe[]{Regalia.Robe.TRAVELLER,Regalia.Robe.TATTERED,Regalia.Robe.TRAVELLER}) {
            state.robe=robe;
            model.setupAnim(state);
            boolean pouch=robe==Regalia.Robe.TRAVELLER;
            if (!goods.visible || bundle.getChild("pouch").visible!=pouch || bundle.getChild("folds").visible!=pouch
                    || bundle.getChild("cork").visible==pouch)
                throw new AssertionError("Collector kit leaked between robes");
        }
        state.robe=Regalia.Robe.MANTLE;
        model.setupAnim(state);
        if (goods.visible) throw new AssertionError("Collector accessories left on the mantle");
    }

    private static void checkLostSoulForms() {
        var model = new LostSoulModel();
        var texture = SoulWastes.id("textures/entity/lost_soul_neutral.png");
        if (model.renderType(texture) != LostSoulRenderType.TEXTURED.apply(texture))
            throw new AssertionError("Lost Soul model bypassed its additive render type");
        var target = LostSoulRenderType.pipeline(null).getColorTargetStates().getFirst();
        var color = target.blendFunction().orElseThrow().color();
        if (color.sourceFactor() != BlendFactor.SRC_ALPHA || color.destFactor() != BlendFactor.ONE
                || color.op() != BlendOp.ADD)
            throw new AssertionError("Lost Soul glow must respect the fringe alpha mask");
        if (!LostSoulRenderType.pipeline(OitStage.TRANSMITTANCE).getShaderDefines().flags().contains("OIT_ADDITIVE"))
            throw new AssertionError("Lost Soul occludes its surroundings with improved transparency");

        var soul = model.root().getChild("soul");
        var head = soul.getChild("head");
        var scream = soul.getChild("scream");
        var fringe = soul.getChild("fringe");
        var state = new WastesRenderer.State();
        // The renderer reuses one model across souls, including after a scare.
        for (int pose : new int[]{0, LostSoul.FADE, LostSoul.SCARE, LostSoul.PASSING, LostSoul.SCARE, 0}) {
            state.pose = pose;
            state.ageInTicks += 11;
            model.setupAnim(state);
            if (scream.visible != (pose == LostSoul.SCARE) || head.visible == scream.visible)
                throw new AssertionError("Wrong Lost Soul face in pose " + pose);
            var face = scream.visible ? scream : head;
            if (!fringe.visible || fringe.xRot < 0.4f || fringe.xRot > 0.7f)
                throw new AssertionError("Lost Soul fringe stopped trailing the head");
            int[] count = {0};
            face.visit(new PoseStack(), (stack, path, index, cube) -> count[0]++);
            fringe.visit(new PoseStack(), (stack, path, index, cube) -> count[0]++);
            if (count[0] != 2)
                throw new AssertionError("Expected a head and a single translucent fringe");
        }
    }

    private static void checkGhoulCrawl() {
        var model = new SpoulGhoulModel();
        var lower = model.root().getChild("body").getChild("lower");
        var state = new WastesRenderer.State();
        state.walkAnimationSpeed = 0.26f;
        for (int tick = 0; tick < 64; tick++) {
            state.ageInTicks = tick;
            state.walkAnimationPos = tick * state.walkAnimationSpeed;
            state.trailingYaw = (float)Math.sin(tick * 0.1) * 0.5f;
            model.setupAnim(state);
            if (lower.xRot >= 0) throw new AssertionError("Ghoul's lower torso tilted up");
            // Check the actual mesh after the waist and shoulder transforms.
            var stack = new PoseStack();
            model.root().getChild("body").translateAndRotate(stack);
            lower.visit(stack, (pose, path, index, cube) -> {
                if (!path.isEmpty()) return; // Ignore the fungi on the spine.
                for (float x : new float[]{cube.minX, cube.maxX}) {
                    var corner = new Vector3f(x, cube.maxY, cube.maxZ).div(16);
                    float y = pose.pose().transformPosition(corner).y * 16;
                    if (!(Math.abs(y - 24) < 0.01f))
                        throw new AssertionError("Ghoul's rear edge left the floor at y=" + y);
                }
            });
        }
    }

    static void checkGhoulBurial() {
        var model = new SpoulGhoulModel();
        var body = model.root().getChild("body");
        var head = body.getChild("head");
        var left = body.getChild("left");
        var right = body.getChild("right");
        var state = new WastesRenderer.State();
        state.depth = SpoulGhoul.SAND_DEPTH;
        state.burial = 1;
        model.setupAnim(state);
        if (!body.skipDraw || !head.skipDraw || left.visible || right.visible || body.getChild("lower").visible)
            throw new AssertionError("Buried Ghoul showed through the side of a ledge");
        var stack = new PoseStack();
        body.translateAndRotate(stack);
        head.translateAndRotate(stack);
        head.getChild("crown").translateAndRotate(stack);
        var tip = stack.last().pose().transformPosition(new Vector3f(0,-5,0).div(16)).mul(16);
        if (!(tip.y < 22 && tip.y > 17))
            throw new AssertionError("Crown outside the exposed hitbox at " + tip);
        state.burial = 0.75f;
        state.emerging = 1;
        model.setupAnim(state);
        if (!(left.xRot < right.xRot && head.getChild("jaw").xRot > 0.4f))
            throw new AssertionError("Ghoul didn't lead with one arm and open its mouth");
        model.setupAnim(new WastesRenderer.State());
        if (body.skipDraw || head.skipDraw || !left.visible || !right.visible || !body.getChild("lower").visible)
            throw new AssertionError("Burial state leaked to a crawling Ghoul");
    }

    @Override public void runTest(ClientGameTestContext context) {
        context.runOnClient(mc -> {
            checkLostSoulForms();
            checkGhoulCrawl();
            checkGhoulBurial();
            checkRipperModels();
            checkEyes(mc);
            checkNobleBlades(mc);
            checkRipperSounds(mc);
        });
        net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave save;
        java.util.UUID pet;
        try (var world = context.worldBuilder().create()) {
            save = world.getWorldSave();
            world.getConnection().waitForChunksDownload();
            context.runOnClient(mc -> {
                DraugrAnimationChecks.check();
                checkRestingSword();
                checkClawSweep(mc.level);
                checkRegentCuts(mc.level);
            });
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
            int bodyId=world.getServer().computeOnServer(game -> {
                var p = game.getPlayerList().getPlayers().getFirst();
                if (!(p.level().getEntity(pet) instanceof LostSoul soul) || !soul.isPersistenceRequired()
                        || soul.nature() != LostSouls.Nature.KIND) throw new AssertionError("Lost pet soul on reload");
                p.removeEffect(PhaseEffect.EFFECT);
                if (!Spirits.separate(p, false)) throw new AssertionError("Couldn't separate");
                var body = Spirits.of(p).body;
                LostSouls.invade(soul, body);
                p.teleportTo(body.getX(), body.getY() + 0.2, body.getZ() + 2.5);
                return body.getId();
            });
            world.getConnection().waitForClientboundEntityUpdates(net.minecraft.world.entity.EntityTypes.MANNEQUIN);
            var input = context.getInput();
            targetBody(context,bodyId);
            input.pressKey(o -> o.keyAttack);
            context.waitTicks(5);
            world.getServer().runOnServer(game -> {
                var p = game.getPlayerList().getPlayers().getFirst();
                if (LostSouls.occupied(Spirits.of(p).body)) throw new AssertionError("Owner couldn't expel invader");
            });
            targetBody(context,bodyId);
            input.pressKey(o -> o.keyUse);
            context.waitFor(mc -> !SoulWastes.ghost(mc.player) && mc.player.getMainHandItem().is(Items.GLASS_BOTTLE), 60);

            var shells=world.getServer().computeOnServer(game -> {
                var p=game.getPlayerList().getPlayers().getFirst();
                var level=p.level();
                var ids=new java.util.ArrayList<java.util.UUID>();
                for (var type:java.util.List.of(WastesMobs.RIPPER,WastesMobs.REGENT)) {
                    var r=type.create(level,EntitySpawnReason.TRIGGERED);
                    r.snapTo(p.position().add(ids.isEmpty() ? -2 : 2,.3,-5),0,0);
                    r.setPersistenceRequired();
                    level.addFreshEntity(r);
                    r.pose(Ripper.RAGE);
                    LooseSouls.empty(r);
                    ids.add(r.getUUID());
                    var spirit=type.create(level,EntitySpawnReason.TRIGGERED);
                    spirit.setAttached(SoulWastes.FORM,SoulWastes.LOOSE);
                    spirit.snapTo(r.position().add(0,4,0));
                    spirit.setNoAi(true);
                    spirit.setPersistenceRequired();
                    r.copySpiritAppearance(spirit);
                    level.addFreshEntity(spirit);
                    ids.add(spirit.getUUID());
                }
                return ids;
            });
            context.waitTicks(Ripper.STUN_TICKS+20);
            context.runOnClient(mc->checkShells(mc,shells));

            // Exercise the actual server-to-client item use and aggression flags.
            var archers=world.getServer().computeOnServer(game -> {
                var p=game.getPlayerList().getPlayers().getFirst();
                var level=p.level();
                var base=p.blockPosition().above(16);
                for (var pos:BlockPos.betweenClosed(base.offset(-2,-1,-1),base.offset(2,-1,7)))
                    level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
                p.teleportTo(base.getX()+.5,base.getY(),base.getZ()+.5);
                var skeleton=EntityTypes.SKELETON.create(level,EntitySpawnReason.TRIGGERED);
                skeleton.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.BOW));
                skeleton.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.IRON_HELMET));
                var draugr=WastesMobs.DRAUGR.create(level,EntitySpawnReason.TRIGGERED);
                draugr.armWeapon(1);
                DraugrTests.equipSet(draugr);
                for (var archer:java.util.List.of(skeleton,draugr)) {
                    archer.snapTo(base.offset(archer==skeleton ? -1 : 1,0,6),180,0);
                    LooseSouls.empty(archer);
                    level.addFreshEntity(archer);
                    var larva=WastesMobs.LARVA.create(level,EntitySpawnReason.TRIGGERED);
                    larva.enemy=p;
                    LostSouls.invade(larva,archer,null);
                }
                return java.util.List.of(skeleton.getUUID(),draugr.getUUID());
            });
            context.waitFor(mc -> {
                var skeleton=mc.level.getEntity(archers.getFirst());
                var draugr=mc.level.getEntity(archers.getLast());
                if (skeleton==null || draugr==null) return false;
                var dispatcher=mc.getEntityRenderDispatcher();
                var bow=(SkeletonRenderState)dispatcher.extractEntity(skeleton,1);
                var crossbow=(DraugrRenderer.State)dispatcher.extractEntity(draugr,1);
                return bow.getArmPose(bow.mainArm)==ArmPose.BOW_AND_ARROW
                        && crossbow.getArmPose(crossbow.mainArm)==ArmPose.CROSSBOW_CHARGE
                        && crossbow.ticksUsingItem>.2f*crossbow.maxCrossbowChargeDuration;
            },80);
            world.getServer().runOnServer(game -> {
                var level=game.getPlayerList().getPlayers().getFirst().level();
                for (var id:archers) LostSouls.release((net.minecraft.world.entity.LivingEntity)level.getEntity(id));
            });
            context.waitFor(mc -> {
                var dispatcher=mc.getEntityRenderDispatcher();
                var bow=(SkeletonRenderState)dispatcher.extractEntity(mc.level.getEntity(archers.getFirst()),1);
                var crossbow=(DraugrRenderer.State)dispatcher.extractEntity(mc.level.getEntity(archers.getLast()),1);
                return bow.getArmPose(bow.mainArm)!=ArmPose.BOW_AND_ARROW
                        && crossbow.getArmPose(crossbow.mainArm)==ArmPose.EMPTY && crossbow.posture==Draugr.SLUMPED;
            },40);
        }
    }

    static void checkShells(net.minecraft.client.Minecraft mc,java.util.List<java.util.UUID> shells) {
        var model=new RipperModel();
        var dispatcher=mc.getEntityRenderDispatcher();
        for (int i=0;i<shells.size();i++) {
            if (!(mc.level.getEntity(shells.get(i)) instanceof Ripper r)) throw new AssertionError("Missing body or spirit");
            var state=(WastesRenderer.State)SpiritRenderer.appearance(r,1,dispatcher.extractEntity(r,1));
            var renderer=(WastesRenderer)dispatcher.getRenderer(r);
            var type=renderer.getRenderType(state,true,false,false);
            var texture=renderer.getTextureLocation(state);
            if (i%2==1) {
                if (!state.looseRipper || state.isInvisible || state.mantled || type!=LostSoulRenderType.TEXTURED.apply(texture)
                        || state.lightCoords!=net.minecraft.util.LightCoordsUtil.FULL_BRIGHT)
                    throw new AssertionError("Wrong rendering on ejected spirit");
            } else {
                if (state.pose!=Ripper.STUNNED || state.rage!=0 || state.stun<.99f ||
                        !state.mantled || state.looseRipper || type!=RenderTypes.entityCutout(texture))
                    throw new AssertionError("Incorrect vacant appearance");
                model.setupAnim(state);
                var hood=model.root().getChild(state.elite ? "regent" : "flight").getChild("mantle").getChild("hood");
                if (hood.xRot<.46f) throw new AssertionError("Vacant body lifted its head");
            }
        }
    }
}
