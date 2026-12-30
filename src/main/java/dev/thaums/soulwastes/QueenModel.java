package dev.thaums.soulwastes;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

import org.joml.Quaternionf;

import java.util.Set;

/** Three solid masses. The shell's overlapping plates are painted on the atlas. */
final class QueenModel extends EntityModel<WastesRenderer.State> {
    // Upper scythes lead, middle arms fan out and the small lower pair fold back.
    private record Arm(float height,float depth,float size,float spread,float yaw,float pitch,
                       float elbow,float bladePitch,float bladeRoll,float phase,float extension) {}
    private static final Arm[] PAIRS={
            new Arm(-4.5f,-3.5f,1.14f,.76f,.28f,-.57f,-.65f,.25f,.16f,0,.64f),
            new Arm(-1.8f,-1,.86f,.95f,.46f,-.16f,-1.1f,-.24f,-.62f,1.4f,.48f),
            new Arm(1.25f,2.8f,.69f,1.20f,.17f,.32f,-1.22f,-.06f,-.42f,3.1f,.12f)
    };
    private final ModelPart body, head, abdomen;
    private final ModelPart[] arms=new ModelPart[6];

    QueenModel() {
        super(make());
        body=root.getChild("body");
        head=body.getChild("head");
        abdomen=body.getChild("abdomen");
        for (int i=0;i<arms.length;i++) arms[i]=body.getChild("arm"+i);
    }

    private static ModelPart make() {
        var mesh=new MeshDefinition();
        var body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(64,96).addBox(-5.5f,-6,-5,11,13,10),PartPose.offset(0,QueenPose.Y,QueenPose.Z));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,96).addBox(-5,-9,-6,10,10,10),PartPose.offset(0,-5.75f,-3.2f));
        for (int side : new int[]{-1,1})
            head.addOrReplaceChild("mandible"+side,CubeListBuilder.create()
                    .texOffs(side>0 ? 64 : 80,64).addBox(side>0 ? -4 : -3,0,0,7,9,0,Set.of(Direction.NORTH)),
                    PartPose.offset(side*4.1f,-1.65f,-5.85f));
        body.addOrReplaceChild("abdomen",CubeListBuilder.create()
                .texOffs(0,0).addBox(-12,-1,-10.5f,24,32,21),PartPose.offset(0,QueenPose.HIP_Y,QueenPose.HIP_Z));
        for (int i=0;i<6;i++) {
            var pair=PAIRS[i/2];
            int sign=i%2==0 ? 1 : -1;
            var upper=body.addOrReplaceChild("arm"+i,CubeListBuilder.create()
                    .texOffs(0,64).addBox(-1,-1,-1,2,12,2),
                    PartPose.offset(sign*5.5f,pair.height,pair.depth));
            var elbow=upper.addOrReplaceChild("elbow",CubeListBuilder.create()
                    .texOffs(14,64).addBox(-1.5f,-1.5f,-1.5f,3,11,3),PartPose.offset(0,10.5f,0));
            elbow.addOrReplaceChild("talon",CubeListBuilder.create()
                    .texOffs(32,64).addBox(0,-.5f,-5,0,18,9),PartPose.offset(0,9.5f,0));
        }
        return LayerDefinition.create(mesh,128,128).bakeRoot();
    }

    @Override public void setupAnim(WastesRenderer.State state) {
        super.setupAnim(state);
        float t=state.stroke, reach=state.windup;
        var pose=state.queenPose;
        body.y+=pose.lift();
        body.xRot=pose.lean();
        body.zRot=pose.bank();
        abdomen.xRot=pose.hang();
        abdomen.yRot=pose.sway();
        head.xRot=.37f+.23f*state.pitch+state.hoodPitch+.05f*Mth.sin(t-.6f)-.17f*reach;
        head.yRot=state.hoodYaw+.12f*Mth.sin(t*.48f)*(1-reach);
        head.zRot=-.55f*pose.bank();
        for (int side : new int[]{-1,1}) {
            var fang=head.getChild("mandible"+side);
            // Mirror the bite across the muzzle. The free ends curl towards
            // the midline even while the bases spread for the soul rip.
            float open=.5f+.5f*Mth.sin(t*1.3f+side*.2f);
            fang.xRot=-.85f+.07f*open+.18f*reach;
            fang.yRot=-side*(.035f+.22f*reach);
            fang.zRot=-side*(.045f+.07f*open+.23f*reach);
        }
        for (int i=0;i<arms.length;i++) {
            int side=i%2==0 ? 1 : -1;
            var pair=PAIRS[i/2];
            // The smaller hooks stay outside the shell during the windup.
            float extend=reach*pair.extension;
            float phase=t-pair.phase+side*.65f;
            float wave=Mth.sin(phase), fold=Mth.sin(phase-.9f);
            var arm=arms[i];
            arm.xScale=arm.yScale=arm.zScale=pair.size;
            arm.zRot=-side*(pair.spread+.065f*fold+.12f*extend);
            arm.yRot=-side*(pair.yaw+.09f*wave-.13f*extend);
            arm.xRot=pair.pitch+side*.095f+(.12f+.19f*state.speed)*wave-.45f*extend;
            var elbow=arm.getChild("elbow");
            elbow.xRot=pair.elbow+.15f*fold+.27f*extend;
            var talon=elbow.getChild("talon");
            // Keep each blade's angle independent of the splay of its elbow.
            var hook=new Quaternionf().rotationZYX(arm.zRot,arm.yRot,arm.xRot+elbow.xRot).conjugate();
            hook.rotateZYX(side*(pair.bladeRoll+.08f*fold),side*(.51f+.12f*wave),
                    pair.bladePitch-.87f*extend+.12f*fold);
            talon.rotateBy(hook);
        }
    }
}
