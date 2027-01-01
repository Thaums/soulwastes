package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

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
    private final ModelPart body, collar, head, waist, abdomen, train;
    private final ModelPart[] arms=new ModelPart[6];

    QueenModel() {
        super(make());
        body=root.getChild("body");
        train=body.getChild("train");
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
        body.addOrReplaceChild("hump",CubeListBuilder.create()
                        .texOffs(64,54).addBox(-8.5f,-8.5f,-6,17,17,12)
                        .texOffs(128,30).addBox(-9.5f,-9.5f,-7,19,19,14),
                PartPose.offsetAndRotation(0,QueenPose.HUMP_Y,QueenPose.HUMP_Z,QueenPose.HUMP_PITCH,0,0));
        body.addOrReplaceChild("train",CubeListBuilder.create().texOffs(128,68).addBox(-9.5f,0,-.5f,19,23,1),
                PartPose.offset(0,-.7f,11.3f));
        var collar=body.addOrReplaceChild("collar",CubeListBuilder.create(),PartPose.offset(0,-2,-5));
        var neck=collar.addOrReplaceChild("neck",CubeListBuilder.create().texOffs(64,84).addBox(-5.5f,-3.5f,-5,11,7,10),
                PartPose.offsetAndRotation(0,-.756119f,-1.779157f,1.515665f,0,0));
        neck.addOrReplaceChild("neck_hood",CubeListBuilder.create().addBox(-5.8f,-4.5f,-6,11.6f,9,12),PartPose.ZERO);
        var head=collar.addOrReplaceChild("head",CubeListBuilder.create(),PartPose.offset(0,0,-5));
        head.addOrReplaceChild("mask",CubeListBuilder.create()
                        .texOffs(0,96).addBox(-5.5f,-5.5f,-6,11,11,12)
                        .texOffs(178,0).addBox(-6.5f,-6.5f,-7,13,13,14),
                PartPose.offsetAndRotation(0,-.657098f,-3.988605f,.33027f,0,0));
        head.addOrReplaceChild("crown",CubeListBuilder.create().texOffs(128,0).addBox(-5.5f,-5.5f,-6,11,11,12),
                PartPose.offsetAndRotation(0,-11.0626f,-7.55588f,.33027f,0,0));
        head.addOrReplaceChild("mandible1",CubeListBuilder.create()
                .texOffs(48,96).addBox(-3.5f,0,0,7,9,0,Set.of(Direction.NORTH)),
                PartPose.offsetAndRotation(2.914515f,3.577617f,-8.384578f,-.77127f,.258637f,-.35927f));
        head.addOrReplaceChild("mandible-1",CubeListBuilder.create()
                .texOffs(48,108).addBox(-3.5f,0,0,7,9,0,Set.of(Direction.NORTH)),
                PartPose.offsetAndRotation(-3.001679f,3.814553f,-8.11049f,-.78477f,-.25401f,.349228f));
        var waist=body.addOrReplaceChild("waist",CubeListBuilder.create(),PartPose.offset(0,QueenPose.WAIST_Y,QueenPose.WAIST_Z));
        waist.addOrReplaceChild("breast",CubeListBuilder.create().texOffs(64,104).addBox(-5.5f,-6.5f,-5,11,13,10),
                PartPose.offsetAndRotation(0,5.386616f,-.165338f,-.011499f,0,0));
        var abdomen=waist.addOrReplaceChild("abdomen",CubeListBuilder.create().texOffs(0,0).addBox(-12,-1,-6.5f,24,32,21),
                PartPose.offsetAndRotation(0,QueenPose.HIP_Y,QueenPose.HIP_Z,QueenPose.REST,0,0));
        abdomen.addOrReplaceChild("egglayer",CubeListBuilder.create().addBox(-4,-5,-8,8,9,8),
                PartPose.offsetAndRotation(0,QueenPose.TIP_Y,QueenPose.TIP_Z,QueenPose.TIP_PITCH,0,0));
        for (int i=0;i<6;i++) {
            var pair=PAIRS[i/2];
            int sign=i%2==0 ? 1 : -1;
            var mount=i<2 ? collar : i<4 ? body : waist;
            var arm=CubeListBuilder.create().texOffs(0,64).addBox(-1,-1,-1,2,12,2);
            // The top sleeves moved five model pixels toward the elbows, after scaling.
            if (i<2) arm.texOffs(198,30).addBox(-2.5f,-2.5f+5/pair.size,-2.5f,5,7,5);
            var upper=mount.addOrReplaceChild("arm"+i,arm,PartPose.offset(sign*pair.lateral,pair.height,pair.depth));
            var elbow=upper.addOrReplaceChild("elbow",CubeListBuilder.create()
                    .texOffs(14,64).addBox(-1.5f,-1.5f,-1.5f,3,11,3),PartPose.offset(0,10.5f,0));
            // One cutout cuboid per chain. Each lower pair wears a shorter loop.
            int row=i/2;
            elbow.addOrReplaceChild("pendant",CubeListBuilder.create().texOffs(198+row*19,48)
                    .addBox(-3.5f,-2.25f,-1,7,14-row*2,2),PartPose.offset(0,4.5f,0));
            elbow.addOrReplaceChild("talon",CubeListBuilder.create()
                    .texOffs(32,64).addBox(0,-.5f,-5,0,18,9),PartPose.offset(0,9.5f,0));
        }
        var root=LayerDefinition.create(mesh,256,128).bakeRoot();
        var thorax=root.getChild("body");
        // Both new pieces reuse individual faces of the original atlas. Keep
        // these in Blockbench order (north, east, south, west, up, down).
        mapFaces(thorax.getChild("collar").getChild("neck").getChild("neck_hood"),
                new UV(123,94,134,101), new UV(232,14,242,21), new UV(179,44,190,51),
                new UV(232,21,242,28), new UV(123,105,112,95), new UV(123,95,112,105));
        mapFaces(thorax.getChild("waist").getChild("abdomen").getChild("egglayer"),
                new UV(74,31,82,40), new UV(8,43,16,52), new UV(74,22,82,31),
                new UV(50,43,58,52), new UV(71,32,63,24), new UV(82,40,74,48));
        return root;
    }

    private record UV(int u,int v,int endU,int endV) {}

    private static void mapFaces(ModelPart part,UV north,UV east,UV south,UV west,UV up,UV down) {
        // Minecraft's model X and Y axes are reversed relative to Blockbench.
        part.visit(new PoseStack(),(pose,path,index,cube)->{
            for (int i=0;i<cube.polygons.length;i++) {
                var face=cube.polygons[i];
                var n=face.normal();
                var dir=Direction.getApproximateNearest(n.x(),n.y(),n.z());
                UV uv=switch (dir) {
                    case NORTH -> north;
                    case WEST -> east;
                    case SOUTH -> south;
                    case EAST -> west;
                    case DOWN -> up;
                    case UP -> down;
                };
                boolean cap=dir.getAxis()==Direction.Axis.Y;
                cube.polygons[i]=new ModelPart.Polygon(face.vertices(),
                        cap ? uv.endU : uv.u, cap ? uv.endV : uv.v,
                        cap ? uv.u : uv.endU, cap ? uv.v : uv.endV,256,128,false,dir);
            }
        });
    }

    private static void bend(ModelPart part,QueenPose.Bend bend) {
        part.xRot=bend.pitch();
        part.yRot=bend.yaw();
        part.zRot=bend.roll();
    }

    @Override public void setupAnim(WastesRenderer.State state) {
        super.setupAnim(state);
        body.visible=state.queenDeath<QueenEffects.BURST;
        float t=state.stroke, reach=state.windup;
        var pose=state.queenPose;
        body.y+=pose.lift();
        body.z+=pose.shift();
        bend(body,pose.shoulders());
        bend(collar,pose.collar());
        bend(head,pose.head());
        bend(waist,pose.waist());
        bend(abdomen,pose.shell());
        var tip=abdomen.getChild("egglayer");
        tip.xRot=pose.tipPitch();
        tip.xScale=tip.zScale=pose.tipWidth();
        float brace=pose.laying().rear()+pose.laying().heave();
        // Lift the split hem clear of the abdomen as it swings back in flight.
        train.xRot=.26f+.34f*pose.laying().rear()+Math.max(0,pose.waist().pitch())+.18f*state.speed+.075f*Mth.sin(t);
        train.zRot=.34f*pose.waist().roll()-.15f*pose.shell().yaw();
        for (int side : new int[]{-1,1}) {
            var fang=head.getChild("mandible"+side);
            float open=.5f*Mth.sin(t+side*.2f)-.5f*Mth.sin(side*.2f);
            fang.xRot+=.07f*open+.18f*reach;
            fang.yRot-=side*.13f*reach;
            fang.zRot-=side*(.06f*open+.13f*reach);
        }
        float death=state.queenDeath;
        if (death>0) struggle(death);
        for (int i=0;i<arms.length;i++) {
            int side=i%2==0 ? 1 : -1;
            var pair=PAIRS[i/2];
            // The smaller hooks stay outside the shell during the windup.
            float extend=reach*pair.extension;
            float phase=t-pair.phase+side*.65f;
            float wave=Mth.sin(phase), fold=Mth.sin(phase-.9f);
            var arm=arms[i];
            arm.xScale=arm.yScale=arm.zScale=pair.size;
            arm.zRot=-side*(pair.spread+.065f*fold+.12f*extend+.29f*brace);
            arm.yRot=-side*(pair.yaw+.09f*wave-.13f*extend);
            arm.xRot=pair.pitch+side*.095f+(.12f+.19f*state.speed)*wave-.45f*extend;
            var elbow=arm.getChild("elbow");
            elbow.xRot=pair.elbow+.15f*fold+.27f*extend;
            float local=death-i*1.1f;
            if (death>0) flail(arm,elbow,i/2,side,local);
            var talon=elbow.getChild("talon");
            // Keep each blade's angle independent of the splay of its elbow.
            var hook=new Quaternionf().rotationZYX(arm.zRot,arm.yRot,arm.xRot+elbow.xRot).conjugate();
            float roll=side*(pair.bladeRoll+.08f*fold);
            if (death>0) {
                float fan=ease(local-2,45,QueenEffects.FLARE);
                roll+=.54f*sway(local-3)+side*(.78f*slump(local)-(1.89f-.71f*(i/2))*fan);
            }
            hook.rotateZYX(roll,side*(.51f+.12f*wave),pair.bladePitch-.87f*extend+.12f*fold);
            talon.rotateBy(hook);
            // Preserve the original shoulder tilt around the entire arm chain.
            var base=new Quaternionf().rotationX(ARM_BASE).rotateZYX(arm.zRot,arm.yRot,arm.xRot);
            arm.xRot=arm.yRot=arm.zRot=0;
            arm.rotateBy(base);

            // Face the loop along the horizontal forearm, cancelling the bank
            // and elbow pitch so its free end swings about the bracelet.
            var joint=new Quaternionf().rotationZYX(body.zRot,body.yRot,body.xRot);
            if (i<2) joint.rotateZYX(collar.zRot,collar.yRot,collar.xRot);
            if (i>=4) joint.rotateZYX(waist.zRot,waist.yRot,waist.xRot);
            joint.mul(base).rotateX(elbow.xRot);
            var axis=joint.transform(0,1,0,new Vector3f());
            float yaw=(float)Math.atan2(-axis.x,-axis.z);
            joint.conjugate().rotateZYX(-side*(.11f+.09f*wave),yaw,.10f*fold+.20f*state.speed);
            if (death>0) joint.rotateZ(.44f*sway(local-4));
            elbow.getChild("pendant").rotateBy(joint);
        }
    }

    private static float ease(float tick, float start, float end) {
        float t=Math.clamp((tick-start)/(end-start),0,1);
        return t*t*(3-2*t);
    }

    // Broad changes of direction with a shorter, weaker last swing. Sample
    // different times along the spine so the shell has to catch up to the head.
    private static float sway(float t) {
        return ease(t,4,13)-2*ease(t,13,23)+1.68f*ease(t,23,31)
                -.86f*ease(t,31,40)+.18f*ease(t,45,QueenEffects.FLARE);
    }

    private static float recoil(float t) {
        return ease(t,0,5)-ease(t,6,15)+.68f*(ease(t,15,21)-ease(t,22,30));
    }

    private static float slump(float t) {
        return ease(t,31,40)-ease(t,45,53);
    }

    private static float rise(float t) {
        return ease(t,45,QueenEffects.FLARE)-.23f*ease(t,QueenEffects.FLARE,62)+.23f*ease(t,67,QueenEffects.BURST);
    }

    // The body and the ray layer are submitted separately. Derive both from
    // the same fractional tick without reading last frame's mutable model.
    record Struggle(float lean,float kick,float fold,float rear) {
        static Struggle at(float tick) {
            return new Struggle(sway(tick),recoil(tick),slump(tick),rise(tick));
        }
        float x() { return 9*lean; }
        float y() { return -9*kick+7*fold-13*rear; }
        float z() { return 4*kick-5*fold+2*rear; }
    }

    private void struggle(float tick) {
        var motion=Struggle.at(tick);
        float lean=motion.lean(), lead=sway(tick+1.5f), drag=sway(tick-3);
        float kick=motion.kick(), fold=motion.fold(), rear=motion.rear();
        float shiver=ease(tick,1,5)*(1-ease(tick,33,40))+.55f*rear;
        // Keep the last, slower roll centred over the source of the rays.
        float roll=.22f*(ease(tick,52,62)-2*ease(tick,62,76)+ease(tick,76,93));
        body.x+=motion.x();
        body.y+=motion.y();
        body.z+=motion.z();
        body.xRot+=-.29f*kick+.46f*fold-.34f*rear;
        body.zRot+=roll+.56f*lean+.055f*Mth.sin(1.37f*tick)*shiver;
        body.yRot-=.31f*lead+1.3f*roll;
        collar.zRot+=.21f*lead;
        collar.xRot+=-.18f*kick+.24f*fold-.18f*rear;
        head.xRot+=-.34f*kick+.21f*fold-.24f*rear+.065f*Mth.sin(1.11f*tick)*shiver;
        head.yRot-=.42f*lead;
        head.zRot+=.26f*(lead-drag);
        for (int side : new int[]{-1,1})
            head.getChild("mandible"+side).zRot-=side*(.38f*kick+.19f*lean*lean+.43f*rear);
        waist.zRot+=.34f*drag-.56f*lean-.65f*roll;
        waist.xRot+=.28f*kick-.25f*fold+.36f*rear;
        abdomen.zRot+=.30f*sway(tick-6)-.34f*drag;
        abdomen.xRot+=.24f*slump(tick-3)+.39f*rise(tick-4);
        train.xRot+=.56f*rear+.33f*kick;
        train.zRot-=.35f*drag;
    }

    // The top claws go up first. The smaller pairs fan out below them, then
    // the blades and hanging loops swing through the change in direction.
    private static void flail(ModelPart arm,ModelPart elbow,int row,int side,float t) {
        float fan=ease(t,45,QueenEffects.FLARE);
        float reach=recoil(t)+fan;
        float fold=slump(t);
        float swing=sway(t-1);
        arm.zRot-=side*((1.36f-.62f*row)*reach+(.34f-.33f*row)*fan-.63f*fold)+.62f*swing;
        arm.xRot+=(.48f-.29f*row)*reach+.33f*fold-.45f*side*swing;
        elbow.xRot+=(.48f+.16f*row)*reach+.18f*fan-.55f*fold+.41f*side*sway(t-3);
    }
}
