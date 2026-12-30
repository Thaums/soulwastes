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
                .texOffs(64,96).addBox(-8,-8,-7,16,17,14),PartPose.offset(0,QueenPose.Y,QueenPose.Z));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,96).addBox(-7.5f,-13,-9,15,14,14),PartPose.offset(0,-7.5f,-1));
        for (int side : new int[]{-1,1})
            head.addOrReplaceChild("mandible"+side,CubeListBuilder.create()
                    .texOffs(64,64).addBox(0,0,-10,0,10,11,Set.of(Direction.WEST)),PartPose.offset(side*4,-3,-8));
        body.addOrReplaceChild("abdomen",CubeListBuilder.create()
                .texOffs(0,0).addBox(-13,-1,-12,26,36,24),PartPose.offset(0,QueenPose.HIP_Y,QueenPose.HIP_Z));
        for (int i=0;i<6;i++) {
            int row=i/2, sign=i%2==0 ? 1 : -1;
            var upper=body.addOrReplaceChild("arm"+i,CubeListBuilder.create()
                    .texOffs(0,64).addBox(-1,-1,-1,2,12,2),
                    PartPose.offset(sign*8,-4+row*5,-5+row*.5f));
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
        head.xRot=.17f+.26f*state.pitch+state.hoodPitch+.05f*Mth.sin(t-.6f)-.17f*reach;
        head.yRot=state.hoodYaw+.12f*Mth.sin(t*.48f)*(1-reach);
        head.zRot=-.55f*pose.bank();
        for (int side : new int[]{-1,1}) {
            var fang=head.getChild("mandible"+side);
            fang.xRot=-.29f+.06f*Mth.sin(t*1.7f)+.27f*reach;
            fang.yRot=side*(.22f+.08f*Mth.sin(t*1.3f)-.64f*reach);
            fang.zRot=side*.07f;
        }
        for (int i=0;i<arms.length;i++) {
            int row=i/2, side=i%2==0 ? 1 : -1;
            float wave=Mth.sin(t-row*.75f+side*.25f);
            var arm=arms[i];
            arm.xScale=arm.yScale=arm.zScale=1.04f-row*.085f;
            arm.zRot=-side*(.60f-.065f*row+.08f*wave+.17f*reach);
            arm.yRot=-side*(.31f-.05f*row+.08f*wave);
            arm.xRot=-.24f-row*.05f+(.08f+.19f*state.speed)*wave-.61f*reach;
            var elbow=arm.getChild("elbow");
            elbow.xRot=-1.13f+.11f*wave+.24f*reach;
            var talon=elbow.getChild("talon");
            // Keep the hooks folded under each wrist as the upper arm splays.
            var hook=new Quaternionf().rotationZYX(arm.zRot,arm.yRot,arm.xRot+elbow.xRot).conjugate();
            hook.rotateZYX(side*(.08f-.08f*row),side*(.48f+.08f*wave),
                    .67f+.38f*row-.98f*reach+.12f*wave);
            talon.rotateBy(hook);
        }
    }
}
