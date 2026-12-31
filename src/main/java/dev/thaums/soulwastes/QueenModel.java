package dev.thaums.soulwastes;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

import java.util.Set;

/** The Blockbench hover pose is the bind pose. Separate hinges let the three
 * thorax pieces flex without changing the angles of the painted plates. */
final class QueenModel extends EntityModel<WastesRenderer.State> {
    private static final float ARM_BASE=-.273298f;
    private record Arm(float lateral,float height,float depth,float size,float spread,float yaw,float pitch,
                       float elbow,float bladePitch,float bladeRoll,float phase,float extension) {}
    // Mounts local to the collar, shoulder hump and waist respectively.
    private static final Arm[] PAIRS={
            new Arm(5.5f,-.277668f,-.155508f,1.14f,.76f,.28f,-.57f,-.65f,.25f,.16f,0,.64f),
            // Centre of the painted side socket (±8.5, 3, -1.5) in hump space,
            // transformed into body space so the shoulder tilt stays unchanged.
            new Arm(8.5f,2.126262f,1.941749f,.86f,.95f,.46f,-.16f,-1.1f,-.24f,-.62f,1.4f,.48f),
            new Arm(5.5f,4.959353f,-1.641305f,.69f,1.20f,.17f,.32f,-1.22f,-.06f,-.42f,3.1f,.12f)
    };
    private final ModelPart body, collar, head, waist, abdomen;
    private final ModelPart[] arms=new ModelPart[6];

    QueenModel() {
        super(make());
        body=root.getChild("body");
        collar=body.getChild("collar");
        head=collar.getChild("head");
        waist=body.getChild("waist");
        abdomen=waist.getChild("abdomen");
        for (int i=0;i<arms.length;i++)
            arms[i]=(i<2 ? collar : i<4 ? body : waist).getChild("arm"+i);
    }

    private static ModelPart make() {
        var mesh=new MeshDefinition();
        var body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create(),PartPose.offset(0,QueenPose.Y,QueenPose.Z));
        body.addOrReplaceChild("hump",CubeListBuilder.create().texOffs(64,54).addBox(-8.5f,-8.5f,-6,17,17,12),
                PartPose.offsetAndRotation(0,QueenPose.HUMP_Y,QueenPose.HUMP_Z,QueenPose.HUMP_PITCH,0,0));
        var collar=body.addOrReplaceChild("collar",CubeListBuilder.create(),PartPose.offset(0,-2,-5));
        collar.addOrReplaceChild("neck",CubeListBuilder.create().texOffs(64,84).addBox(-5.5f,-3.5f,-5,11,7,10),
                PartPose.offsetAndRotation(0,-.756119f,-1.779157f,1.515665f,0,0));
        var head=collar.addOrReplaceChild("head",CubeListBuilder.create(),PartPose.offset(0,0,-5));
        head.addOrReplaceChild("mask",CubeListBuilder.create().texOffs(0,96).addBox(-5.5f,-5.5f,-6,11,11,12),
                PartPose.offsetAndRotation(0,-.657098f,-3.988605f,.33027f,0,0));
        head.addOrReplaceChild("mandible1",CubeListBuilder.create()
                .texOffs(48,96).addBox(-3.5f,0,0,7,9,0,Set.of(Direction.NORTH)),
                PartPose.offsetAndRotation(2.914515f,3.577617f,-8.384578f,-.77127f,.258637f,-.35927f));
        head.addOrReplaceChild("mandible-1",CubeListBuilder.create()
                .texOffs(48,108).addBox(-3.5f,0,0,7,9,0,Set.of(Direction.NORTH)),
                PartPose.offsetAndRotation(-3.001679f,3.814553f,-8.11049f,-.78477f,-.25401f,.349228f));
        var waist=body.addOrReplaceChild("waist",CubeListBuilder.create(),PartPose.offset(0,QueenPose.WAIST_Y,QueenPose.WAIST_Z));
        waist.addOrReplaceChild("breast",CubeListBuilder.create().texOffs(64,104).addBox(-5.5f,-6.5f,-5,11,13,10),
                PartPose.offsetAndRotation(0,5.386616f,-.165338f,-.011499f,0,0));
        waist.addOrReplaceChild("abdomen",CubeListBuilder.create().texOffs(0,0).addBox(-12,-1,-6.5f,24,32,21),
                PartPose.offsetAndRotation(0,QueenPose.HIP_Y,QueenPose.HIP_Z,QueenPose.REST,0,0));
        for (int i=0;i<6;i++) {
            var pair=PAIRS[i/2];
            int sign=i%2==0 ? 1 : -1;
            var mount=i<2 ? collar : i<4 ? body : waist;
            var upper=mount.addOrReplaceChild("arm"+i,CubeListBuilder.create()
                    .texOffs(0,64).addBox(-1,-1,-1,2,12,2),
                    PartPose.offset(sign*pair.lateral,pair.height,pair.depth));
            var elbow=upper.addOrReplaceChild("elbow",CubeListBuilder.create()
                    .texOffs(14,64).addBox(-1.5f,-1.5f,-1.5f,3,11,3),PartPose.offset(0,10.5f,0));
            elbow.addOrReplaceChild("talon",CubeListBuilder.create()
                    .texOffs(32,64).addBox(0,-.5f,-5,0,18,9),PartPose.offset(0,9.5f,0));
        }
        return LayerDefinition.create(mesh,128,128).bakeRoot();
    }

    private static void bend(ModelPart part,QueenPose.Bend bend) {
        part.xRot=bend.pitch();
        part.yRot=bend.yaw();
        part.zRot=bend.roll();
    }

    @Override public void setupAnim(WastesRenderer.State state) {
        super.setupAnim(state);
        float t=state.stroke, reach=state.windup;
        var pose=state.queenPose;
        body.y+=pose.lift();
        body.z+=pose.shift();
        bend(body,pose.shoulders());
        bend(collar,pose.collar());
        bend(head,pose.head());
        bend(waist,pose.waist());
        bend(abdomen,pose.shell());
        for (int side : new int[]{-1,1}) {
            var fang=head.getChild("mandible"+side);
            float open=.5f*Mth.sin(t+side*.2f)-.5f*Mth.sin(side*.2f);
            fang.xRot+=.07f*open+.18f*reach;
            fang.yRot-=side*.13f*reach;
            fang.zRot-=side*(.06f*open+.13f*reach);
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
            // Preserve the original shoulder tilt around the entire arm chain.
            var base=new Quaternionf().rotationX(ARM_BASE).rotateZYX(arm.zRot,arm.yRot,arm.xRot);
            arm.xRot=arm.yRot=arm.zRot=0;
            arm.rotateBy(base);
        }
    }
}
