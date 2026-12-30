package dev.thaums.soulwastes;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;

/** Long scythes at the front, two successively shorter pairs along the
 * thorax. The abdomen stays level with the passenger attachment points. */
final class QueenModel extends EntityModel<WastesRenderer.State> {
    private final ModelPart body, head, jaw, abdomen, tail;
    private final ModelPart[] arms=new ModelPart[6];

    QueenModel() {
        super(make());
        body=root.getChild("body");
        head=body.getChild("head");
        jaw=head.getChild("jaw");
        abdomen=body.getChild("abdomen");
        tail=abdomen.getChild("tail");
        for (int i=0;i<arms.length;i++) arms[i]=body.getChild("arm"+i);
    }

    private static ModelPart make() {
        var mesh=new MeshDefinition();
        var body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(128,0).addBox(-9,-8,-19,18,15,21),PartPose.offset(0,-8,0));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,96).addBox(-7.5f,-6,-13,15,13,13)
                .texOffs(64,96).addBox(-8.5f,-7,-14,17,17,15),PartPose.offset(0,-3,-17));
        head.addOrReplaceChild("jaw",CubeListBuilder.create()
                .texOffs(0,128).addBox(-5.5f,0,-10,11,4,10),PartPose.offset(0,5,-2));
        for (int sign : new int[]{-1,1}) {
            head.addOrReplaceChild("crest"+sign,CubeListBuilder.create()
                    .texOffs(46,128).addBox(-1.5f,-6,-2,3,7,5)
                    .texOffs(64,128).addBox(-1,-9,0,2,5,3),
                    PartPose.offsetAndRotation(sign*6,-5,-8,-.46f,0,sign*.34f));
        }
        var abdomen=body.addOrReplaceChild("abdomen",CubeListBuilder.create()
                .texOffs(128,38).addBox(-12,-10,-5,24,20,11)
                .texOffs(128,72).addBox(-14,-11,5,28,23,13)
                .texOffs(128,110).addBox(-12,-9,17,24,20,10),PartPose.offset(0,4,2));
        abdomen.addOrReplaceChild("tail",CubeListBuilder.create()
                .texOffs(128,142).addBox(-9,-7,-2,18,15,9)
                .texOffs(186,142).addBox(-6,-4,6,12,10,6),PartPose.offset(0,2,26));
        for (int i=0;i<6;i++) {
            int row=i/2, sign=i%2==0 ? 1 : -1;
            var upper=body.addOrReplaceChild("arm"+i,CubeListBuilder.create()
                    .texOffs(0,64).addBox(-1,-1,-1,2,12,2)
                    .texOffs(78,128).addBox(-2,-2,-2,4,4,4),
                    PartPose.offset(sign*(9+row*2.5f),row*1.5f,-15+row*11));
            var elbow=upper.addOrReplaceChild("elbow",CubeListBuilder.create()
                    .texOffs(14,64).addBox(-1.5f,-1.5f,-1.5f,3,11,3),PartPose.offset(0,10.5f,0));
            elbow.addOrReplaceChild("talon",CubeListBuilder.create()
                    .texOffs(32,64).addBox(0,-.5f,-5,0,18,9),PartPose.offset(0,9.5f,0));
        }
        return LayerDefinition.create(mesh,256,256).bakeRoot();
    }

    private static float sin(float a) { return (float)Math.sin(a); }

    @Override public void setupAnim(WastesRenderer.State state) {
        super.setupAnim(state);
        float t=state.ageInTicks*.105f, reach=state.windup;
        body.y+=.55f*sin(t);
        head.xRot=.09f+.06f*sin(t-.6f)-.32f*reach;
        head.yRot=.14f*sin(t*.48f)*(1-reach);
        jaw.xRot=.1f+.08f*sin(t*1.7f)+.55f*reach;
        abdomen.xRot=.055f+.025f*sin(t-.9f);
        tail.xRot=.21f+.09f*sin(t-1.8f);
        for (int i=0;i<arms.length;i++) {
            int row=i/2, side=i%2==0 ? 1 : -1;
            float wave=sin(t-row*.85f+side*.28f);
            var arm=arms[i];
            float scale=1.22f-row*.15f;
            arm.xScale=arm.yScale=arm.zScale=scale;
            arm.zRot=-side*(.27f+row*.39f+.06f*wave+.2f*reach);
            arm.xRot=.26f+row*.37f+.12f*wave-.75f*reach;
            var elbow=arm.getChild("elbow");
            elbow.xRot=-1.74f+.09f*wave-.25f*reach;
            var talon=elbow.getChild("talon");
            talon.xRot=-arm.xRot-elbow.xRot+.15f-.4f*reach;
            talon.zRot=-arm.zRot+side*(.31f-.34f*row+.09f*wave);
            talon.yRot=side*(.63f+.09f*wave);
        }
    }
}
