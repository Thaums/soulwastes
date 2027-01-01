package dev.thaums.soulwastes;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class SpoulGhoulModel extends EntityModel<WastesRenderer.State> {
    private static final float ARM_LENGTH = 19; // One pixel of the arm sits behind the shoulder pivot.
    private static final float SAND_SURFACE = 2; // Soul sand renders two pixels above its collision box.
    private static final float REAR_LENGTH = 7; // One pixel overlaps the chest at the hinge.
    private static final float HALF_HEIGHT = 2.5f;
    private static final float CORNER_RADIUS = (float)Math.hypot(REAR_LENGTH, HALF_HEIGHT);
    private static final float CORNER_ANGLE = (float)Math.atan2(HALF_HEIGHT, REAR_LENGTH);
    private final ModelPart body, lower, head, jaw, left, right, embrace;

    SpoulGhoulModel() {
        super(make());
        body = root.getChild("body");
        lower = body.getChild("lower");
        head = body.getChild("head");
        jaw = head.getChild("jaw");
        left = body.getChild("left");
        right = body.getChild("right");
        embrace=body.getChild("embrace");
    }

    private static ModelPart make() {
        var mesh = new MeshDefinition();
        var body = mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0,24).addBox(-4,-2.5f,-3.75f,8,5,8)
                .texOffs(44,38).addBox(3.6f,0.85f,1.25f,3,0,4),
                PartPose.offset(0,18.6f,0));
        var lower = body.addOrReplaceChild("lower", CubeListBuilder.create()
                .texOffs(32,24).addBox(-3.5f,-HALF_HEIGHT,-1,7,5,REAR_LENGTH+1),
                PartPose.offsetAndRotation(0,0.25f,3.35f,-0.42f,0,0));
        // The tooth row on each jaw is cut out. Keep the roof and floor of the mouth
        // on the solid parts so the gaps between the teeth stay open from both sides.
        var head = body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0,0).addBox(-4,-6,-6,8,6,8)
                .texOffs(32,0).addBox(-4,0,-6,8,1,8)
                .texOffs(32,10).addBox(-3.5f,0,-1.5f,7,3,2)
                .texOffs(10,38).addBox(1,-4.1f,-7.5f,4,0,3)
                .texOffs(28,38).addBox(-5.25f,-3.45f,-7.25f,3,0,2),
                PartPose.offset(0,-2.2f,-3.5f));
        head.addOrReplaceChild("jaw", CubeListBuilder.create()
                .texOffs(0,15).addBox(-3.5f,1,-7,7,1,7)
                .texOffs(30,15).addBox(-3.5f,0,-7,7,1,7), PartPose.offset(0,0.3f,1));

        // Crossed sprites grow out of the skull and the remains behind the shoulders.
        growth(head, "crown", -1.85f,-5.9f,-2.8f, -0.32f,0.08f);
        growth(body, "back", 1.25f,-2.15f,2.3f, 0.52f,-0.14f);
        lower.addOrReplaceChild("sprout", CubeListBuilder.create()
                .texOffs(36,43).addBox(-2.5f,-4,0,5,4,0)
                .texOffs(48,43).addBox(0,-4,-2.5f,0,4,5),
                PartPose.offsetAndRotation(0.55f,-2.1f,1.9f,-0.2f,0.3f,0.28f));
        // Use the same strip of arm texture on either side of the elbow.
        var embrace=body.addOrReplaceChild("embrace",CubeListBuilder.create(),PartPose.ZERO);
        for (int side : new int[]{-1,1}) {
            body.addOrReplaceChild(side == 1 ? "left" : "right", CubeListBuilder.create()
                    .texOffs(0,38).addBox(-1,-1,-1,2,ARM_LENGTH+1,2),
                    PartPose.offset(4.8f*side,0,0));
            String name=side==1 ? "left" : "right";
            embrace.addOrReplaceChild(name,CubeListBuilder.create().texOffs(0,38)
                    .addBox(-1,-1,-1,2,10,2),PartPose.offset(4.8f*side,0,0));
            embrace.addOrReplaceChild(name+"Forearm",CubeListBuilder.create().texOffs(0,47)
                    .addBox(-1,-.6f,-1,2,10.6f,2),PartPose.ZERO);
        }
        return LayerDefinition.create(mesh,64,64).bakeRoot();
    }

    private static void growth(PartDefinition parent, String name, float x, float y, float z, float yaw, float tilt) {
        parent.addOrReplaceChild(name, CubeListBuilder.create()
                .texOffs(12,43).addBox(-2.5f,-5,0,5,5,0)
                .texOffs(24,43).addBox(0,-5,-2.5f,0,5,5),
                PartPose.offsetAndRotation(x,y,z,0,yaw,tilt));
    }

    @Override public void setupAnim(WastesRenderer.State state) {
        super.setupAnim(state);
        // Long limbs would stick out of the side of a one-block ledge.
        boolean hidden = state.burial >= 1;
        body.skipDraw = head.skipDraw = hidden;
        lower.visible = left.visible = right.visible = jaw.visible = !hidden;
        body.getChild("back").visible = !hidden;
        float sand = Math.min(1, state.depth / SpoulGhoul.SAND_DEPTH);
        float reach = state.reach * state.reach * (3 - 2 * state.reach);
        float sway = Mth.sin(state.ageInTicks * 0.135f + state.swayPhase);
        float cycle = state.walkAnimationPos * 0.72f;
        float stride = Math.min(1, state.walkAnimationSpeed * 3.7f) * (1 - reach);
        float pull = Mth.sin(cycle);
        float lift = Mth.cos(cycle);
        float bite = state.bite * reach;

        // Let the shoulders heave while the rear edge slides along the floor.
        body.y += 0.16f * sway - 1.5f * reach - 0.45f * stride * lift * lift;
        body.x += 0.72f * stride * pull;
        float surge = stride * Mth.sin(2 * cycle);
        body.z += 0.6f * surge - 1.4f * reach - 0.65f * bite;
        float drop = 24 - body.y - lower.y;
        lower.xRot = CORNER_ANGLE - (float)Math.asin(Math.clamp(drop / CORNER_RADIUS, 0, 1));
        lower.yRot = state.trailingYaw - 0.13f * stride * pull;
        lower.z -= 0.5f * surge;
        // Submerge both halves together without straightening the hinge during a dive.
        body.y += state.depth - SAND_SURFACE * sand;
        head.y -= sand;
        head.yRot = Math.clamp(state.yRot,-48,48) * Mth.DEG_TO_RAD - 0.09f * stride * pull;
        head.zRot = (0.17f + 0.38f * sand) * sway + 0.13f * stride * pull - 0.32f * reach;
        head.xRot = Math.clamp(state.xRot,-22,12) * Mth.DEG_TO_RAD
                - 0.14f * sand - 0.21f * reach + 0.17f * bite + 0.04f * sway;
        jaw.xRot = 0.40f + 0.055f * sway + 0.05f * stride * lift + 0.17f * reach - 0.51f * bite;
        arm(left, 1, stride, pull, lift, sand, reach, bite);
        arm(right, -1, stride, pull, lift, sand, reach, bite);
        embrace.visible=false;
        if (state.climb>0) climb(state.climb);
        if (state.clinging && reach>0) cling(reach,bite,sway);
        if (state.slump > 0) slump(smooth(state.slump));
        if (state.burial > 0) burrow(state.burial,state.emerging);
    }

    private static float smooth(float t) { return t*t*(3-2*t); }

    private void climb(float frame) {
        float plant=smooth(Math.clamp(frame/GhoulClimb.PLANT,0,1));
        float lift=smooth(Math.clamp((frame-GhoulClimb.PLANT)/(GhoulClimb.LIFT-GhoulClimb.PLANT),0,1));
        float crest=smooth(Math.clamp((frame-GhoulClimb.LIFT)/(GhoulClimb.END-GhoulClimb.LIFT),0,1));
        float weight=plant*(1-crest);
        // The chest leads. The rear stays below the lip until the box
        // advances across it, then unfolds onto the new floor.
        body.xRot=-weight*(.96f-.64f*lift);
        body.y-=weight*(1.1f+2.1f*lift);
        body.z+=weight*(1.2f-2.5f*lift);
        lower.xRot=Mth.lerp(weight,lower.xRot,-.13f-.68f*lift);
        lower.yRot*=1-weight;
        head.xRot=Mth.lerp(weight,head.xRot,-body.xRot*.68f);
        head.zRot*=1-weight;
        // The client interpolates the physical movement one tick behind
        // the pose. Follow the lip until the shoulders cross it.
        float height=smooth(Math.clamp((frame-GhoulClimb.PLANT-1)/(GhoulClimb.LIFT-GhoulClimb.PLANT),0,1));
        float drop=22.6f-body.y-16*(1-height);
        left.visible=right.visible=false;
        embrace.visible=true;
        embrace.xRot=-body.xRot;
        brace("left",left,1,drop,smooth(Math.clamp(frame/5,0,1))*(1-crest));
        brace("right",right,-1,drop,smooth(Math.clamp((frame-.8f)/5,0,1))*(1-crest));
    }

    private void brace(String name,ModelPart arm,int side,float drop,float t) {
        // Solve a nine-pixel upper arm and a ten-pixel forearm to a hand
        // on the shelf. Bend up and out so the elbow clears the corner.
        var hand=new Vec3(side*3,drop,-11.5-body.z);
        double length=Math.min(18.99,hand.length());
        var axis=hand.normalize();
        var bend=new Vec3(side*.65,-1,0);
        var outward=bend.subtract(axis.scale(bend.dot(axis))).normalize();
        double along=(length*length+9*9-10*10)/(2*length);
        var elbow=axis.scale(along).add(outward.scale(Math.sqrt(81-along*along)));
        var upper=embrace.getChild(name);
        var fore=embrace.getChild(name+"Forearm");
        aim(upper,arm,elbow,t);
        aim(fore,arm,hand.subtract(elbow),t);
        connect(upper,fore);
    }

    private static void aim(ModelPart segment,ModelPart free,Vec3 to,float t) {
        segment.xRot=Mth.lerp(t,free.xRot,-Mth.HALF_PI+(float)Math.atan2(to.y,to.horizontalDistance()));
        segment.yRot=Mth.lerp(t,free.yRot,(float)Math.atan2(-to.x,-to.z));
    }

    private static void connect(ModelPart upper,ModelPart fore) {
        float z=9*Mth.sin(upper.xRot);
        fore.x=upper.x+z*Mth.sin(upper.yRot);
        fore.y=9*Mth.cos(upper.xRot);
        fore.z=z*Mth.cos(upper.yRot);
    }

    private void cling(float t,float bite,float sway) {
        body.xRot=-t*(.92f+.06f*sway);
        body.y=Mth.lerp(t,body.y,17.6f+.35f*sway);
        body.z=Mth.lerp(t,body.z,1.15f-.6f*bite);
        lower.xRot=Mth.lerp(t,lower.xRot,-.47f+.08f*sway);
        lower.yRot*=1-t;
        head.yRot*=1-t;
        head.xRot=Mth.lerp(t,head.xRot,.79f+.14f*bite);
        head.zRot=Mth.lerp(t,head.zRot,-.24f+.07f*sway);
        // The upper arms spread past the ribs. Both forearms hook back
        // in behind the waist, tightening with each bite.
        left.visible=right.visible=false;
        embrace.visible=true;
        embrace.xRot=-body.xRot;
        wrap("left",1,t,bite);
        wrap("right",-1,t,bite);
    }

    private void wrap(String name,int side,float t,float bite) {
        var upper=embrace.getChild(name);
        var fore=embrace.getChild(name+"Forearm");
        float spread=.34f+.52f*(1-t);
        float slope=Mth.lerp(t,.24f,-.12f*side-.08f);
        upper.xRot=-Mth.HALF_PI+slope;
        upper.yRot=-side*spread;
        connect(upper,fore);
        fore.xRot=-Mth.HALF_PI+.09f*side+.05f;
        fore.yRot=side*Mth.lerp(t,-.08f,.59f+.08f*bite);
    }

    private void slump(float weight) {
        body.y = Mth.lerp(weight,body.y,21.6f);
        body.zRot = 0.20f * weight;
        lower.xRot = Mth.lerp(weight,lower.xRot,-0.08f);
        head.xRot = Mth.lerp(weight,head.xRot,0.52f);
        head.zRot = Mth.lerp(weight,head.zRot,-0.45f);
        head.yRot *= 1-weight;
        jaw.xRot = Mth.lerp(weight,jaw.xRot,0.09f);
        left.xRot = Mth.lerp(weight,left.xRot,-1.5f);
        right.xRot = Mth.lerp(weight,right.xRot,-1.5f);
        left.yRot = Mth.lerp(weight,left.yRot,-0.88f);
        right.yRot = Mth.lerp(weight,right.yRot,0.48f);
    }

    private void burrow(float t, float up) {
        float down = smooth(t);
        float stroke = Mth.sin(t*Mth.PI);
        float rake = Mth.sin(t*4*Mth.PI);
        // Fold the hips under, then draw the skull back until only its fungi
        // breach the surface. The upward stroke lifts the chin and opens the jaw.
        body.y = Mth.lerp(down,body.y,31.2f) + stroke * Mth.lerp(up,0.62f*rake,-1.35f);
        body.z = Mth.lerp(down,body.z,5.6f) - up * stroke;
        body.zRot = stroke * Mth.lerp(up,0.12f*rake,-0.16f);
        lower.xRot = Mth.lerp(down,lower.xRot,-0.14f) - 0.32f*stroke;
        head.y = Mth.lerp(down,head.y,-2.2f);
        head.yRot *= 1-down;
        head.xRot = Mth.lerp(down,head.xRot,0.12f) + stroke * Mth.lerp(up,0.35f,-0.34f);
        head.zRot = head.zRot*(1-down) + stroke * Mth.lerp(up,-0.13f*rake,0.24f);
        jaw.xRot = Mth.lerp(down,jaw.xRot,0.06f) + stroke * Mth.lerp(up,-0.1f,0.44f);
        digArm(left,1,t,up,stroke,rake);
        digArm(right,-1,t,up,stroke,rake);
    }

    private void digArm(ModelPart arm, int side, float t, float up, float stroke, float rake) {
        // Alternate long scoops on the way down. On the way up one arm breaks
        // through first, then both brace on the sand and lever the chest up.
        float scoop = side * rake;
        float lead = Math.clamp((1-t)*5 - (side == 1 ? 0 : 0.8f),0,1);
        float plant = Math.clamp((21-body.y)/ARM_LENGTH,-1,1);
        float brace = -Mth.HALF_PI + (float)Math.asin(plant) - 0.24f*stroke*lead;
        float tuck = smooth(Math.clamp((t-0.48f)*3,0,1));
        float dig = Mth.lerp(tuck,-Mth.HALF_PI + (float)Math.asin(plant)
                + stroke*(0.06f+0.26f*scoop),-1.43f);
        arm.xRot = Mth.lerp(up,dig,Mth.lerp(smooth(lead),-1.43f,brace));
        arm.yRot = Mth.lerp(smooth(t),arm.yRot,-side*0.28f)
                - side * stroke * Mth.lerp(up,0.38f+0.52f*scoop,0.44f+0.2f*side);
    }

    private void arm(ModelPart arm, int side, float stride, float pull, float lift, float sand, float reach, float bite) {
        // Each arm is straight. Lift only on recovery and solve its pitch for ground
        // contact during the pull. Keep the tips above the sand until the dive starts.
        float recovery = Math.max(0, side * lift);
        float clearance = 3.4f * stride * recovery * recovery;
        float drop = Math.max(0, 23 - SAND_SURFACE * sand - body.y) - clearance;
        float spread = 0.15f + 0.42f * sand + stride * (0.24f - 0.24f * side * pull);
        arm.xRot = -Mth.HALF_PI + Mth.lerp(reach, (float)Math.asin(drop / ARM_LENGTH), -0.26f + 0.09f * bite);
        arm.yRot = -side * (Mth.lerp(reach, spread, 0.03f) + 1.15f * reach * (1 - reach));
    }
}
