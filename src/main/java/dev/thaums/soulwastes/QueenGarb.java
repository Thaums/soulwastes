package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Quaternionf;

import java.util.Set;

/** Fit the Queen's own 256x128 fabric, crown and chains to the wearer's joints. */
final class QueenGarb extends RenderLayer<WastesRenderer.State, EntityModel<WastesRenderer.State>> {
    static final String ATLAS="ripper_queen", FITTED="garb/ripper_queen";
    private static final Identifier FITTED_TEXTURE=SoulWastes.id("textures/entity/"+FITTED+".png");
    private static final Identifier TEXTURE=SoulWastes.id("textures/entity/"+ATLAS+".png");
    private static final String[] ARMS={"left","right","leftInner","rightInner"};
    private final ModelPart parts;

    QueenGarb(WastesRenderer renderer, boolean elite) {
        super(renderer);
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        head(root,-4,.35f,elite ? .87f : .79f);
        coat(root,"coat",-.4f,2.4f,elite ? 19 : 12,elite ? 13 : 10,14);
        fabric(root,"stole",0,1,-4.8f,6,14);
        coat(root,"back",0,3.5f,elite ? 14 : 11,elite ? 10.6f : 9,11);
        coat(root,"tail",0,2.5f,elite ? 13 : 10,elite ? 10 : 8,10);
        fabric(root,"train",0,0,0,elite ? 16 : 11.7f,16);
        sleeve(root,"sleeve",0,1,elite ? 7 : 5.5f);
        cuff(root,"cuff",0,elite ? 8 : 7,elite ? 5 : 4);
        chain(root,"loop",0,0,0,0);
        if (elite) {
            cuff(root,"inner",0,6,4);
            chain(root,"shortLoop",0,0,0,1);
        }
        parts=LayerDefinition.create(mesh,256,128).bakeRoot();
    }

    private static PartDefinition joint(PartDefinition root,String name) {
        return root.addOrReplaceChild(name,CubeListBuilder.create(),PartPose.ZERO);
    }

    private static void head(PartDefinition root,float z,float y,float scale) {
        root.addOrReplaceChild("hood",CubeListBuilder.create()
                .texOffs(178,0).addBox(-6.5f,-6.5f,-7,13,13,14),PartPose.ZERO.scaled(scale).translated(0,y,z));
        root.addOrReplaceChild("circlet",CubeListBuilder.create()
                .texOffs(128,0).addBox(-5.5f,-11,-6,11,11,12),
                PartPose.ZERO.scaled(scale*1.27f,.82f,scale*1.25f).translated(0,y-2.96f,z));
    }

    private static void coat(PartDefinition root,String name,float y,float z,float width,float height,float depth) {
        // Back the split front with the plum lining from the Queen's shell.
        root.addOrReplaceChild(name,CubeListBuilder.create()
                .texOffs(23,1).addBox(-9.5f,-9.5f,-6.86f,19,19,0,Set.of(Direction.NORTH))
                .texOffs(142,16).addBox(-9.36f,-9.5f,-7,0,19,14,Set.of(Direction.WEST))
                .texOffs(142,16).addBox(9.36f,-9.5f,-7,0,19,14,Set.of(Direction.WEST))
                .texOffs(128,30).addBox(-9.5f,-9.5f,-7,19,19,14),
                PartPose.ZERO.scaled(width/19,height/19,depth/14).translated(0,y,z));
    }

    private static void fabric(PartDefinition root,String name,float x,float y,float z,float width,float length) {
        root.addOrReplaceChild(name,CubeListBuilder.create()
                .texOffs(128,68).addBox(-9.5f,0,-.5f,19,23,1),
                PartPose.ZERO.scaled(width/19,length/23,.5f).translated(x,y,z));
    }

    private static void sleeve(PartDefinition root,String name,float x,float y,float size) {
        root.addOrReplaceChild(name,CubeListBuilder.create()
                .texOffs(198,30).addBox(-2.5f,-3.5f,-2.5f,5,7,5),
                PartPose.ZERO.scaled(size/5,.86f,size/5).translated(x,y,0));
    }

    private static void cuff(PartDefinition root,String name,float x,float y,float size) {
        root.addOrReplaceChild(name,CubeListBuilder.create()
                .texOffs(198,30).addBox(-2.5f,-3.5f,-2.5f,5,7,5),
                PartPose.ZERO.scaled(size/5,.46f,size/5).translated(x,y,0));
    }

    private static void chain(PartDefinition root,String name,float x,float y,float z,int row) {
        root.addOrReplaceChild(name,CubeListBuilder.create()
                .texOffs(198+19*row,48).addBox(-3.5f,-2.25f,-1,7,14-2*row,2),
                PartPose.ZERO.scaled(.62f).translated(x,y,z));
    }

    // The fitted nets preserve square pixels on both humanoid skeletons.
    // Keep the Queen's own atlas and arm attachments for the flying hosts.
    private static void fittedHead(PartDefinition head,float y,float z) {
        head.addOrReplaceChild("hood",CubeListBuilder.create()
                .texOffs(0,0).addBox(-5,-5,-5.5f,10,10,11),PartPose.offset(0,y,z));
        head.addOrReplaceChild("circlet",CubeListBuilder.create()
                .texOffs(50,0).addBox(-5.5f,-12,-6,11,9,12),PartPose.offset(0,y,z));
    }

    private static void draugrGarb(PartDefinition root) {
        fittedHead(root,-3,-2);
        root.addOrReplaceChild("coat",CubeListBuilder.create()
                .texOffs(0,96).addBox(-6,-4.5f,-4,12,9,8),PartPose.offset(0,-3.7f,0));
        root.addOrReplaceChild("stole",CubeListBuilder.create()
                .texOffs(42,96).addBox(-3,0,-.5f,6,14,1),PartPose.offset(0,-3,-4.6f));
        root.addOrReplaceChild("train",CubeListBuilder.create()
                .texOffs(0,50).addBox(-6,0,-.5f,12,21,1),PartPose.offset(0,0,.83f));
        root.addOrReplaceChild("sleeve",CubeListBuilder.create()
                .texOffs(60,96).addBox(-2.5f,-3,-2.5f,5,6,5),PartPose.offset(0,1,0));
        root.addOrReplaceChild("cuff",CubeListBuilder.create()
                .texOffs(82,96).addBox(-2,-1.5f,-2,4,3,4),PartPose.offset(0,13,0));
        root.addOrReplaceChild("loop",CubeListBuilder.create()
                .texOffs(100,96).addBox(-2,-1.5f,-.5f,4,9,1),PartPose.ZERO);
    }

    static MeshDefinition humanoid(boolean crown) {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        var head=joint(root,"head");
        fittedHead(head,-3.45f,0);
        head.clearChild(crown ? "hood" : "circlet");
        if (crown) return mesh;
        var body=joint(root,"body");
        body.addOrReplaceChild("coat",CubeListBuilder.create()
                .texOffs(0,26).addBox(-5,-1,-3,10,13,6),PartPose.ZERO);
        body.addOrReplaceChild("cloak",CubeListBuilder.create()
                .texOffs(0,50).addBox(-6,0,-.5f,12,21,1),PartPose.offset(0,0,3.55f));
        body.addOrReplaceChild("apron",CubeListBuilder.create()
                .texOffs(30,50).addBox(-3,0,-.5f,6,12,1),PartPose.offset(0,6,-3.55f));
        for (int side : new int[]{-1,1}) {
            var arm=joint(root,side>0 ? "left_arm" : "right_arm");
            arm.addOrReplaceChild("sleeve",CubeListBuilder.create()
                    .texOffs(50,50).addBox(-3,-3,-3,6,6,6),PartPose.offset(side,.2f,0));
            arm.addOrReplaceChild("cuff",CubeListBuilder.create()
                    .texOffs(76,50).addBox(-2.5f,-1.5f,-2.5f,5,3,5),PartPose.offset(side,7.4f,0));
            arm.addOrReplaceChild("loop",CubeListBuilder.create()
                    .texOffs(98,50).addBox(-2,-1.5f,-.5f,4,8,1),PartPose.offset(side*2,8,-2.2f));
        }
        return mesh;
    }

    static ModelPart wrist(boolean inner,boolean elite) {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        cuff(root,"cuff",0,inner ? 6 : elite ? 8 : 7,elite && !inner ? 5 : 4);
        chain(root,"loop",0,0,0,inner ? 1 : 0);
        return LayerDefinition.create(mesh,256,128).bakeRoot();
    }

    static void wrist(ModelPart trim,ModelPart arm,PoseStack stack,SubmitNodeCollector nodes,int light,
                      int side,float roll,float pitch) {
        stack.pushPose();
        arm.translateAndRotate(stack);
        var band=trim.getChild("cuff");
        draw(band,stack,nodes,light);
        stack.translate(side*.10f,band.y/16,0);
        stack.rotate(new Quaternionf().rotationX(-pitch*Mth.DEG_TO_RAD).rotateZ(-roll*Mth.DEG_TO_RAD)
                .rotateX(Mth.PI).rotateY(side*.45f));
        draw(trim.getChild("loop"),stack,nodes,light);
        stack.popPose();
    }

    private static void draw(ModelPart part,PoseStack pose,SubmitNodeCollector nodes,int light) {
        nodes.submitModelPart(part,pose,RenderTypes.entityCutout(TEXTURE),light,OverlayTexture.NO_OVERLAY,null);
    }

    private void draw(String part,PoseStack pose,SubmitNodeCollector nodes,int light) {
        nodes.submitModelPart(parts.getChild(part),pose,RenderTypes.entityCutout(TEXTURE),
                light,OverlayTexture.NO_OVERLAY,null);
    }

    @Override public void submit(PoseStack pose,SubmitNodeCollector nodes,int light,
                                 WastesRenderer.State state,float yaw,float pitch) {
        if ((!state.queenCrown && !state.queenMantle) || state.isInvisibleToPlayer || state.looseRipper) return;
        // Entity submissions are deferred. Pose the parent now and capture each
        // attachment's matrix, leaving the baked clothing immutable between mobs.
        var parent=getParentModel();
        parent.setupAnim(state);
        pose.pushPose();
        var base=parent.root().getChild(state.elite ? "regent" : "flight");
        base.translateAndRotate(pose);
        var body=base.getChild("mantle");
        body.translateAndRotate(pose);
        pose.pushPose();
        body.getChild("hood").translateAndRotate(pose);
        if (state.queenHood) draw("hood",pose,nodes,light);
        if (state.queenCrown) draw("circlet",pose,nodes,light);
        pose.popPose();
        if (state.queenMantle) {
            draw("coat",pose,nodes,light);
            draw("stole",pose,nodes,light);
            pose.pushPose();
            var back=body.getChild("back");
            var tail=back.getChild("train");
            back.translateAndRotate(pose);
            draw("back",pose,nodes,light);
            tail.translateAndRotate(pose);
            draw("tail",pose,nodes,light);
            tail.getChild("fringe").translateAndRotate(pose);
            pose.translate(0,-.22f,-.15f);
            pose.rotate(com.mojang.math.Axis.XP.rotation(Mth.HALF_PI+.08f*Mth.sin(state.stroke)));
            draw("train",pose,nodes,light);
            pose.popPose();
            for (int i=0;i<(state.elite ? 4 : 2);i++) {
                var arm=body.getChild(ARMS[i]);
                pose.pushPose();
                arm.translateAndRotate(pose);
                if (i<2) draw("sleeve",pose,nodes,light);
                var rotation=new Quaternionf().rotationZYX(base.zRot,base.yRot,base.xRot);
                rotation.rotateZYX(body.zRot,body.yRot,body.xRot).rotateZYX(arm.zRot,arm.yRot,arm.xRot);
                var elbow=arm.getChild("forearm");
                elbow.translateAndRotate(pose);
                rotation.rotateZYX(elbow.zRot,elbow.yRot,elbow.xRot);
                cuffs(parts,TEXTURE,pose,nodes,light,rotation,state.ageInTicks,i);
                pose.popPose();
            }
        }
        pose.popPose();
    }

    private static void cuffs(ModelPart parts,Identifier texture,PoseStack pose,SubmitNodeCollector nodes,
                              int light,Quaternionf rotation,float age,int i) {
        int side=i%2==0 ? 1 : -1;
        var band=parts.getChild(i<2 ? "cuff" : "inner");
        var material=RenderTypes.entityCutout(texture);
        nodes.submitModelPart(band,pose,material,light,OverlayTexture.NO_OVERLAY,null);
        pose.translate(side*.115f,band.y/16,-.10f);
        pose.rotate(rotation.conjugate().rotateZ(.15f*Mth.sin(age*.16f+i)).rotateY(-side*.67f));
        pose.translate(0,0,-.05f);
        nodes.submitModelPart(parts.getChild(i<2 ? "loop" : "shortLoop"),pose,material,light,OverlayTexture.NO_OVERLAY,null);
    }

    /** Capture each vanilla joint separately so aiming and attacking never rotate the sleeves twice. */
    static final class DraugrLayer extends RenderLayer<DraugrRenderer.State,DraugrModel> {
        private final ModelPart parts;

        DraugrLayer(DraugrRenderer renderer) {
            super(renderer);
            var mesh=new MeshDefinition();
            draugrGarb(mesh.getRoot());
            parts=LayerDefinition.create(mesh,128,128).bakeRoot();
        }

        private void draw(String part,PoseStack pose,SubmitNodeCollector nodes,int light) {
            nodes.submitModelPart(parts.getChild(part),pose,RenderTypes.entityCutout(FITTED_TEXTURE),
                    light,OverlayTexture.NO_OVERLAY,null);
        }

        @Override public void submit(PoseStack pose,SubmitNodeCollector nodes,int light,
                                     DraugrRenderer.State state,float yaw,float pitch) {
            if ((!state.queenCrown && !state.queenMantle) || state.isInvisibleToPlayer) return;
            var model=getParentModel();
            model.setupAnim(state);
            pose.pushPose();
            var root=model.root();
            root.translateAndRotate(pose);
            pose.pushPose();
            model.head.translateAndRotate(pose);
            if (state.queenHood) draw("hood",pose,nodes,light);
            if (state.queenCrown) draw("circlet",pose,nodes,light);
            pose.popPose();
            if (state.queenMantle) {
                pose.pushPose();
                model.translateToChest(pose);
                draw("coat",pose,nodes,light);
                draw("stole",pose,nodes,light);
                model.body.getChild("abdomen").getChild("thorax").getChild("pall").translateAndRotate(pose);
                draw("train",pose,nodes,light);
                pose.popPose();
                for (int i=0;i<2;i++) {
                    var side=i==0 ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
                    var arm=model.getArm(side);
                    pose.pushPose();
                    model.translateToShoulder(side,pose);
                    draw("sleeve",pose,nodes,light);
                    var limb=arm.getChild("limb");
                    var forearm=limb.getChild("forearm");
                    forearm.translateAndRotate(pose);
                    pose.translate(0,-DraugrAim.BONE/16,0);
                    var rotation=DraugrAim.rotation(root).mul(DraugrAim.rotation(arm))
                            .mul(DraugrAim.rotation(limb)).mul(DraugrAim.rotation(forearm));
                    cuffs(parts,FITTED_TEXTURE,pose,nodes,light,rotation,state.ageInTicks,i);
                    pose.popPose();
                }
            }
            pose.popPose();
        }
    }
}
