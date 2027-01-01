package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.core.Direction;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Set;

final class RipperModel extends EntityModel<WastesRenderer.State> implements ArmedModel<WastesRenderer.State> {
    private final ModelPart flight, body, head, back, train, fringe;
    private final Arm left, right;
    final EliteRipperModel regent;
    private final ModelPart crown, bloom, sprouts, brackets, spine, skirt, armGrowth;
    private final ModelPart[] growths, cloak, finery;
    private final ModelPart stole;

    RipperModel() {
        super(make());
        regent = new EliteRipperModel(root);
        flight = root.getChild("flight");
        body = flight.getChild("mantle");
        head = body.getChild("hood");
        back = body.getChild("back");
        train = back.getChild("train");
        fringe = train.getChild("fringe");
        left = new Arm(body.getChild("left"), 1);
        right = new Arm(body.getChild("right"), -1);
        crown = head.getChild("crown");
        sprouts = head.getChild("sprouts");
        brackets = head.getChild("brackets");
        bloom = body.getChild("bloom");
        spine = back.getChild("colony");
        skirt = train.getChild("buds");
        armGrowth = left.forearm.getChild("armGrowth");
        growths = new ModelPart[]{crown, sprouts, brackets, bloom, spine, skirt, armGrowth};
        cloak = new ModelPart[]{head.getChild("robe"),body.getChild("robe"),back.getChild("robe"),
                train.getChild("robe"),fringe.getChild("robe")};
        stole = body.getChild("stole");
        finery = new ModelPart[]{stole,body.getChild("collar"),head.getChild("diadem"),
                left.upper.getChild("sleeve"),right.upper.getChild("sleeve"),
                left.forearm.getChild("cuff"),right.forearm.getChild("cuff")};
    }

    // entityCutout draws both sides of each quad. A zero-thickness box with
    // both faces enabled draws competing textures at exactly the same depth.
    // Model Y increases downward, so DOWN selects the painted cap surface.
    private static final Set<Direction> CAP = Set.of(Direction.DOWN);
    private static final Set<Direction> FRONT = Set.of(Direction.NORTH);
    private static final Set<Direction> SIDE = Set.of(Direction.WEST);

    private static CubeListBuilder patch(int u, int size, int height) {
        return CubeListBuilder.create()
                .texOffs(u,55).addBox(-size/2f,-height,0,size,height,0,FRONT)
                .texOffs(u+2*size,55).addBox(0,-height,-size/2f,0,height,size,SIDE);
    }

    private static void robe(PartDefinition joint, CubeListBuilder fabric) {
        joint.addOrReplaceChild("robe",fabric,PartPose.ZERO);
    }

    private static ModelPart make() {
        var mesh = new MeshDefinition();
        EliteRipperModel.define(mesh.getRoot());
        var flight = mesh.getRoot().addOrReplaceChild("flight", CubeListBuilder.create(), PartPose.offset(0,-8,0));
        var body = flight.addOrReplaceChild("mantle", CubeListBuilder.create()
                .texOffs(0,94).addBox(-5,-5,-3,10,8,12,new CubeDeformation(-.19f)), PartPose.ZERO);
        robe(body,CubeListBuilder.create().texOffs(80,0).addBox(-5,-5,-3,10,8,12));
        // The cutout hood is half a pixel proud of the face. Both layers turn together.
        var hood = body.addOrReplaceChild("hood", CubeListBuilder.create()
                .texOffs(0,0).addBox(-4.5f,-4,-8.5f,9,8,9)
                .texOffs(0,18).addBox(-4.5f,4,-8.5f,9,2,0,FRONT), PartPose.offset(0,0,-2.8f));
        robe(hood,CubeListBuilder.create().texOffs(38,0).addBox(-5,-4.5f,-9,10,11,10));

        // Keep the overlapping sections on the existing spine and drape the torn hem around the last joint.
        var back = body.addOrReplaceChild("back", CubeListBuilder.create()
                .texOffs(44,94).addBox(-4.5f,-4.5f,-2,9,7,10,new CubeDeformation(-.19f)),
                PartPose.offset(0,0,RipperSpine.SHOULDERS));
        robe(back,CubeListBuilder.create().texOffs(0,23).addBox(-4.5f,-4.5f,-2,9,7,10));
        var train = back.addOrReplaceChild("train", CubeListBuilder.create()
                .texOffs(84,94).addBox(-3.5f,-3,-2,7,6,9), PartPose.offset(0,0,RipperSpine.BACK));
        robe(train,CubeListBuilder.create().texOffs(40,23).addBox(-5,-5,-2,10,10,9));
        var fringe = train.addOrReplaceChild("fringe", CubeListBuilder.create()
                .texOffs(0,115).addBox(-2,-2,-2,4,4,7), PartPose.offset(0,0,RipperSpine.TRAIN));
        robe(fringe,CubeListBuilder.create().texOffs(0,42).addBox(-5,-5,-3,10,10,12,
                new CubeDeformation(-.02f,-.02f,0)));

        // Ceremonial pieces share the animated joints with the plain cloak.
        hood.addOrReplaceChild("diadem",CubeListBuilder.create()
                .texOffs(80,22).addBox(-5.5f,-6,-9.5f,11,4,11),PartPose.ZERO);
        body.addOrReplaceChild("collar",CubeListBuilder.create()
                .texOffs(66,70).addBox(-7,-5.8f,-3.75f,14,7,10),PartPose.ZERO);
        body.addOrReplaceChild("stole",CubeListBuilder.create()
                .texOffs(48,70).addBox(-3,0,0,6,17,0,FRONT),PartPose.offset(0,1.5f,-3.45f));

        hood.addOrReplaceChild("crown",patch(52,7,7),
                PartPose.offsetAndRotation(-2.7f,-4.15f,-5.2f,-0.10f,0.29f,-0.18f));
        hood.addOrReplaceChild("sprouts",patch(102,5,4),
                PartPose.offsetAndRotation(0.65f,-4.25f,-4.4f,-0.25f,-0.59f,0.18f));
        hood.addOrReplaceChild("brackets",CubeListBuilder.create()
                .texOffs(54,44).addBox(-3.55f,0,-2.5f,5,0,5,CAP)
                .texOffs(73,44).addBox(-2.25f,1.85f,-0.4f,3,0,4,CAP)
                .texOffs(88,44).addBox(-0.38f,0,-2,0,5,4,SIDE),
                PartPose.offsetAndRotation(-4.94f,-2.8f,-5.85f,0.06f,0.03f,-0.08f));
        body.addOrReplaceChild("bloom",patch(80,5,5)
                .texOffs(54,44).addBox(-0.25f,1,-1.5f,5,0,5,CAP),
                PartPose.offsetAndRotation(3.45f,-4.68f,2.4f,-0.42f,-0.28f,0.24f));
        back.addOrReplaceChild("colony",patch(52,7,7),
                PartPose.offsetAndRotation(-1.45f,-4.05f,3.9f,-0.09f,-0.61f,-0.13f));
        train.addOrReplaceChild("buds",patch(102,5,4)
                .texOffs(73,44).addBox(-2.55f,-0.35f,-2,3,0,4,CAP),
                PartPose.offsetAndRotation(-3.2f,-4.65f,2.45f,0.35f,0.21f,-0.42f));

        for (int side : new int[]{-1, 1}) {
            var arm = body.addOrReplaceChild(side == 1 ? "left" : "right", CubeListBuilder.create()
                    .texOffs(0,64).addBox(-1,-1,-1,2,12,2), PartPose.offset(5.75f*side,0,-1.8f));
            var forearm = arm.addOrReplaceChild("forearm", CubeListBuilder.create()
                    .texOffs(14,64).addBox(-1.5f,-1.5f,-1.5f,3,11,3), PartPose.offset(0,10.5f,0));
            arm.addOrReplaceChild("sleeve",CubeListBuilder.create()
                    .texOffs(24,113).addBox(-2.5f,-2,-2.5f,5,5,5,new CubeDeformation(.45f)),PartPose.ZERO);
            forearm.addOrReplaceChild("cuff",CubeListBuilder.create()
                    .texOffs(46,113).addBox(-2,5,-2,4,3,4),PartPose.ZERO);
            var wrist = forearm.addOrReplaceChild("wrist", CubeListBuilder.create(), PartPose.offset(0,9.5f,0));
            if (side==1) forearm.addOrReplaceChild("armGrowth",patch(102,5,4),
                    PartPose.offsetAndRotation(0.5f,2,-1.32f,1.43f,0.35f,0.16f));
            // The hook is the alpha mask of a single plane, with mirrored UVs on the reverse.
            wrist.addOrReplaceChild("blade", CubeListBuilder.create()
                    .texOffs(32,64).addBox(0,-0.5f,-5,0,18,9), PartPose.ZERO);
        }
        return LayerDefinition.create(mesh,128,128).bakeRoot();
    }

    private static float sin(float angle) { return (float)Math.sin(angle); }

    @Override public void translateToHand(WastesRenderer.State state, HumanoidArm arm, PoseStack stack) {
        var torso = state.elite ? regent.flight : flight;
        var mantle = torso.getChild("mantle");
        var upper = mantle.getChild(arm == HumanoidArm.RIGHT ? "right" : "left");
        var lower = upper.getChild("forearm");
        torso.translateAndRotate(stack);
        mantle.translateAndRotate(stack);
        upper.translateAndRotate(stack);
        lower.translateAndRotate(stack);
        var wrist = lower.getChild("wrist");
        wrist.translateAndRotate(stack);
        // Follow the painted hook, including its animated twist. The
        // Regent's broader, splayed claw needs the grip one pixel lower
        // to center the handle after the item's third-person transform.
        var blade = wrist.getChild("blade");
        var grip = new Quaternionf().rotationZYX(blade.zRot,blade.yRot,blade.xRot)
                .transform(new Vector3f(0,state.elite ? 10.2f : 8.5f,state.elite ? -3.5f : -2.5f));
        stack.translate(grip.x/16,grip.y/16,grip.z/16);
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        stack.rotateDegrees(Axis.ZP,side*(state.elite ? -52 : -24));
        stack.rotateDegrees(Axis.YP,side*44);
        stack.rotateDegrees(Axis.XP,-26);
        // Undo the humanoid elbow-to-palm offset applied by ItemInHandLayer.
        stack.translate(side/16f,-10/16f,2/16f);
    }

    static float swing(WastesRenderer.State state, int side) {
        if (state.currentSwing == null || state.swingAnimation <= 0) return 0;
        var arm = state.currentSwing.hand().asArm(state.mainArm);
        if ((side == 1) != (arm == HumanoidArm.LEFT)) return 0;
        return sin((float)Math.sqrt(state.swingAnimation)*(float)Math.PI);
    }

    @Override public void setupAnim(WastesRenderer.State state) {
        super.setupAnim(state);
        flight.visible = !state.elite;
        regent.flight.visible = state.elite;
        if (state.elite) { regent.animate(state); return; }
        float t = state.stroke;
        float speed = state.speed;
        float rest = state.hover;
        flight.y += sin(t) * (0.4f + 0.75f * rest) - 0.9f * rest;
        flight.xRot = state.pitch;
        body.zRot = state.bank;
        body.xRot = 0.36f * rest + sin(t + 1.2f) * (0.028f + 0.05f * speed);
        head.y += 1.15f * rest;
        head.z -= 0.7f * rest;
        head.xRot = state.hoodPitch - body.xRot * 0.7f + 0.09f * rest - 0.12f * state.windup;
        head.yRot = state.hoodYaw + 0.12f * rest * sin(t);

        // The idle drape unfurls in flight, leaving room for the joints to bend on dives.
        float wave = 0.07f + speed * 0.11f;
        back.xRot = state.backPitch - 0.88f * rest + wave * sin(t - 0.45f);
        train.xRot = state.trainPitch - 0.14f - 0.74f * rest + wave * sin(t - 1.35f);
        fringe.xRot = state.fringePitch - 0.14f - 0.32f * rest + 1.3f * wave * sin(t - 2.35f);
        back.yRot = state.backYaw;
        train.yRot = state.trainYaw;
        fringe.yRot = state.fringeYaw + 0.06f * sin(t - 2.8f);
        left.animate(state);
        right.animate(state);
        boolean noble = state.robe == Regalia.Robe.NOBLE;
        boolean clothed = noble || state.robe == Regalia.Robe.RIPPER;
        for (var part : cloak) part.visible = clothed;
        for (var part : finery) part.visible = noble;
        if (noble) {
            head.y -= .7f;
            head.xRot -= .09f;
            stole.xRot = -.16f - .38f*rest + .06f*sin(t-.4f);
        }
        for (var part : growths) part.visible = state.wild;
        // Keep fungi rooted in the narrower carapace after removing the cloth.
        if (state.wild && !clothed) {
            brackets.x += .5f;
            crown.y += .45f;
            sprouts.y += .45f;
            bloom.y += .25f;
            skirt.y += 1.95f;
            skirt.x += .8f;
        }
        if (state.wild) feral(state,head,body,back,crown,sprouts,bloom,spine,left.upper,right.upper);
        if (state.rummage>0) rummage(state);
        // Let the head and claws droop while the mantle rocks back to rest.
        flight.y += state.stun*1.3f;
        head.xRot += state.stun*.78f;
        body.zRot += state.stun*.19f*sin(t*1.8f);
    }

    // A reach, two rakes through the loose coins and a pause to inspect
    // the second claw. Weight is independent of phase so interruptions blend out.
    private void rummage(WastesRenderer.State state) {
        float weight=ease(state.rummage);
        float t=state.sift;
        float first=ease(t/11)-ease((t-13)/10);
        float second=ease((t-24)/11)-ease((t-38)/9);
        float inspect=ease((t-40)/10)-ease((t-53)/10);
        float dip=first+second;
        float lean=first-second;
        flight.y+=weight*(1.5f+1.8f*dip-1.3f*inspect-1.1f*sin(state.stroke));
        body.xRot+=weight*(-.02f+.13f*dip-.14f*inspect);
        body.zRot-=weight*.115f*lean;
        head.xRot+=weight*(.30f+.10f*dip-.14f*inspect);
        head.yRot+=weight*(.26f*lean-.2f*inspect);
        head.zRot+=weight*(.15f*inspect-.08f*lean);
        back.xRot+=weight*(.13f+.12f*dip);
        train.yRot+=weight*.13f*sin(state.stroke-.6f);
        stole.xRot-=weight*(.28f+.13f*dip-.14f*inspect);
        right.rake(weight,t,0,state.stroke);
        left.rake(weight,t-25,inspect,state.stroke);
    }

    private static float ease(float t) {
        float f = Math.clamp(t,0f,1f);
        return f*f*(3-2*f);
    }

    // A fast catch, a held stare, then a slower release. Independent timing
    // per individual with occasional paired jerks. No random numbers per frame.
    private static float catchAt(float tick) {
        return ease(tick/1.65f) - 0.28f*ease((tick-1.65f)/1.9f)
                - 0.72f*ease((tick-6.2f)/6.8f);
    }

    static void feral(WastesRenderer.State state, ModelPart head, ModelPart body, ModelPart back,
                      ModelPart crown, ModelPart sprouts, ModelPart bloom, ModelPart spine,
                      ModelPart left, ModelPart right) {
        float age = state.ageInTicks + (state.motionSeed & 255);
        int beat = (int)(age/48);
        int mix = (beat * 0x9e3779b9) ^ state.motionSeed;
        mix = (mix ^ (mix >>> 16)) * 0x45d9f3b;
        float t = age - beat*48 - 4 - ((mix>>>9)&15);
        float side = mix<0 ? -1 : 1;
        float strength = (1-state.stun) * (0.72f + 0.28f * state.hover) * (1-state.windup) * (1-0.86f*state.rage);
        float second = (mix & 4)==0 ? 0.68f : 0;
        float jerk = strength * (catchAt(t) - second*catchAt(t-10));
        float recoil = strength * (catchAt(t-2.2f) - second*catchAt(t-12.2f));
        float twitch = jerk - recoil;
        float weight = strength * (0.35f + 0.65f*state.hover);
        float drift = sin(age*0.082f) * sin(age*0.13f);

        head.zRot += weight*(-0.16f+0.10f*drift) + side*(0.29f*jerk + 0.08f*twitch);
        head.yRot += side*0.40f*jerk + weight*0.10f*sin(age*0.115f);
        head.xRot += 0.10f*weight - 0.17f*twitch + 0.07f*jerk;
        head.z -= 0.66f*jerk;
        body.zRot += 0.05f*weight*drift + side*0.066f*recoil;
        back.yRot -= side*0.08f*recoil;
        crown.zRot -= side*0.12f*twitch;
        sprouts.zRot -= side*0.06f*twitch;
        bloom.xRot += 0.05f*sin(state.stroke-0.65f);
        spine.xRot += 0.08f*sin(state.stroke-1.3f);
        // The colonised arm curls in. The opposite blade hangs a little low.
        left.xRot -= 0.15f*weight + 0.14f*recoil;
        left.getChild("forearm").xRot -= 0.14f*weight;
        left.getChild("forearm").getChild("wrist").xRot += 0.18f*weight + 0.24f*twitch;
        right.xRot += 0.09f*weight;
        right.getChild("forearm").getChild("wrist").xRot += 0.14f*drift*weight - 0.14f*recoil;
    }

    private static final class Arm {
        final ModelPart upper, forearm, wrist, blade;
        final int side;

        Arm(ModelPart upper, int side) {
            this.upper = upper;
            this.side = side;
            forearm = upper.getChild("forearm");
            wrist = forearm.getChild("wrist");
            blade = wrist.getChild("blade");
        }

        void rake(float weight,float t,float inspect,float stroke) {
            stroke+=side*.32f;
            float reach=ease(t/8)-ease((t-10)/9);
            float scoop=ease((t-6)/6)-ease((t-15)/8);
            float lift=ease((t-15)/6)-ease((t-21)/9);
            float draw=ease((t-10)/8)-ease((t-20)/9);
            // Reduce flight sway during contact so both hooks skim the surface
            // one block ahead of the body, even at the top of the hover cycle.
            upper.xRot+=weight*(-.31f-.56f*reach-.23f*lift-.05f*inspect-.07f*sin(stroke));
            upper.zRot+=weight*side*(.145f-.04f*reach+.06f*draw+.02f*inspect);
            forearm.xRot+=weight*(.06f+.68f*reach+.32f*scoop-.28f*lift-.36f*inspect-.045f*sin(stroke-.75f));
            wrist.xRot+=weight*(-.07f-.42f*reach-.22f*scoop+.14f*draw-.23f*inspect-.08f*sin(stroke-1.5f));
            blade.zRot+=weight*side*(-.08f+.05f*reach+.17f*draw-.1f*inspect);
            blade.yRot+=weight*side*(.6f*reach-.37f*draw-.66f*inspect);
        }

        void animate(WastesRenderer.State state) {
            float t = state.stroke + side * 0.32f;
            float draw = state.windup;
            float slash = side * state.rage * sin(state.ageInTicks * (float)Math.PI / 12);
            upper.zRot = -side * (0.395f + 0.13f * state.hover + 0.37f * draw + 0.09f * slash) - state.bank * 0.3f;
            upper.xRot = 0.32f - 0.19f * state.hover + 0.1f * sin(t) + 0.32f * state.speed - 0.78f * draw + 0.46f * slash;
            forearm.xRot = -1.78f - 0.19f * state.hover - 0.25f * draw - 0.16f * state.speed + 0.07f * sin(t - 0.75f);
            wrist.xRot = 1.42f + 0.12f * sin(t - 1.5f) - 0.42f * draw + 0.23f * slash;
            float hit = swing(state,side);
            if (state.move == Regent.Move.GRASP) hit += Math.max(0,1-Math.abs(state.elapsed-24)/7);
            upper.xRot -= .76f*hit;
            upper.zRot += side*.32f*hit;
            forearm.xRot += .51f*hit;
            wrist.xRot -= .45f*hit;
            upper.zRot *= 1 - 0.78f * state.stun;
            forearm.xRot += 0.87f * state.stun;
            wrist.xRot -= 0.72f * state.stun;
            blade.zRot = side * (0.36f + 0.4f * draw + 0.14f * slash);
            blade.yRot = -side * (0.29f + 0.06f * sin(t - 1.9f));
        }
    }
}
