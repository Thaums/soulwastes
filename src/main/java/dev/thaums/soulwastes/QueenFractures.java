package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

/** Emissive fissures in the animated plates. Each ray grows from a junction in the split. */
final class QueenFractures extends RenderLayer<WastesRenderer.State, EntityModel<WastesRenderer.State>> {
    // Trace the branches in shell pixels. The two side exits meet the next face at the same height.
    private record Split(float delay, float width, int... points) {}
    private static final Split[] SPLITS={
            new Split(0, 1, -2,-3, 1,-6, 0,-9, 4,-12, 3,-16),
            new Split(0, 1, -2,-3, -1,1, 3,4, 1,9, 4,11, 2,16),
            new Split(1, .8f, -2,-3, -6,-2, -7,-5, -10,-5, -12,-7),
            new Split(4, .66f, 1,-6, 5,-4, 7,-7, 10,-6, 12,-7),
            new Split(8, .75f, 3,4, 6,3, 9,7, 12,8),
            new Split(10, .74f, -1,1, -5,5, -9,4, -10,7, -12,8),
            new Split(11, .48f, 0,-9, -4,-11, -5,-14),
            new Split(15, .42f, -6,-2, -9,0, -11,-1),
            new Split(17, .55f, 1,9, -4,10, -6,14, -9,15),
            new Split(19, .4f, 9,7, 8,11, 10,13)
    };

    // Rise from the chin, passing between the two pairs of eyes.
    private static final Split[] MASK={
            new Split(0, 1, 2,16, 4,12, 0,8, 2,3, -2,-1, 1,-5, -1,-12, 2,-16),
            new Split(6, .55f, 0,8, -5,11, -8,8, -12,8),
            new Split(11, .7f, -2,-1, -5,0, -10,-2, -12,-7),
            new Split(11, .6f, 2,3, 5,0, 9,0, 12,-7),
            new Split(16, .55f, 1,-5, 5,-10, 8,-10, 10,-15)
    };

    // Centre and dimensions of the outer boxes in QueenModel, in model pixels.
    private record Plate(String part,float y,float z,float width,float height,float depth,int start,float angle) {}
    private static final Plate SHELL=new Plate("abdomen",15,4,24,32,21,7,4.41f);
    private static final Plate CHEST=new Plate("breast",0,0,11,13,10,19,-.49f);
    private static final Plate MANTLE=new Plate("hump",0,0,19,19,14,28,2.85f);
    private static final Plate HOOD=new Plate("mask",0,0,13,13,14,39,-1.9f);

    QueenFractures(WastesRenderer parent) {
        super(parent);
    }

    @Override public void submit(PoseStack stack, SubmitNodeCollector nodes, int light,
                                 WastesRenderer.State state, float yaw, float pitch) {
        float tick=state.queenDeath;
        if (tick<=SHELL.start || tick>=QueenEffects.BURST || state.isInvisibleToPlayer) return;
        // LivingEntityRenderer has posed this model for the current Queen. Submit the transforms
        // now so the deferred pass never reads a model reused by another entity.
        var root=getParentModel().root();
        var body=root.getChild("body");
        var waist=body.getChild("waist");
        var collar=body.getChild("collar");
        var head=collar.getChild("head");
        stack.pushPose();
        root.translateAndRotate(stack);
        body.translateAndRotate(stack);
        stack.pushPose();
        waist.translateAndRotate(stack);
        plate(stack,nodes,waist,SHELL,tick);
        plate(stack,nodes,waist,CHEST,tick);
        stack.popPose();
        plate(stack,nodes,body,MANTLE,tick);
        collar.translateAndRotate(stack);
        head.translateAndRotate(stack);
        plate(stack,nodes,head,HOOD,tick);
        stack.popPose();
    }

    private static void plate(PoseStack stack, SubmitNodeCollector nodes, ModelPart parent, Plate plate, float tick) {
        if (tick<=plate.start) return;
        stack.pushPose();
        parent.getChild(plate.part).translateAndRotate(stack);
        stack.scale(1/16f,1/16f,1/16f);
        stack.translate(0,plate.y,plate.z);
        for (int side=0;side<4;side++) {
            float age=tick-plate.start-(side==0 ? 0 : side==2 ? 12 : 7);
            if (age<=0) continue;
            boolean flank=side%2!=0;
            stack.pushPose();
            stack.rotateDegrees(Axis.YP,90*side);
            stack.translate(0,0,-.5f*(flank ? plate.width : plate.depth)-.045f);
            stack.scale((flank ? plate.depth : plate.width)/24,plate.height/32,1);
            float angle=plate.angle+side*1.89f;
            boolean mask=plate==HOOD && side==0;
            int mirror=(plate==CHEST ^ flank) ? -1 : 1;
            nodes.order(2).submitCustomGeometry(stack,RenderTypes.dragonRays(),
                    (pose,out)->new Face(pose,out).draw(tick,age,angle,mirror,mask));
            stack.popPose();
        }
        stack.popPose();
    }

    private static float ease(float age,float duration) {
        float t=Math.clamp(age/duration,0,1);
        return t*t*(3-2*t);
    }

    private record Face(PoseStack.Pose pose,VertexConsumer out) {
        void draw(float tick,float age,float angle,int mirror,boolean mask) {
            float surge=ease(tick-54,QueenEffects.BURST-54);
            float width=(.19f+.21f*ease(age,27)+.36f*surge)*(1+.08f*Mth.sin(.52f*tick));
            for (var split:mask ? MASK : SPLITS) {
                float progress=(age-split.delay)/2.7f;
                int[] path=split.points;
                for (int i=2;i<path.length && progress>0;i+=2,progress--) {
                    float x=mirror*path[i-2], y=path[i-1], t=Math.min(progress,1);
                    float dx=(mirror*path[i]-x)*t, dy=(path[i+1]-y)*t;
                    float scale=width*split.width/Mth.sqrt(dx*dx+dy*dy);
                    float nx=-dy*scale, ny=dx*scale;
                    strip(x,y,dx,dy,nx*3,ny*3,0,0x4622aaff);
                    strip(x,y,dx,dy,nx,ny,-.04f,0xffadffff);
                }
            }
            if (mask) {
                beam(1,-5,age-18,angle,104,surge);
                return;
            }
            beam(-2*mirror,-3,age-16,angle,90,surge);
            beam(3*mirror,4,age-23,angle+2.31f,82,surge);
            beam(mirror,-6,age-29,angle-1.34f,112,surge);
            beam(-5*mirror,5,age-36,angle-2.84f,87,surge);
            beam(mirror,9,age-42,angle+.91f,101,surge);
            beam(5*mirror,-4,age-47,angle-.63f,114,surge);
            beam(-6*mirror,-2,age-52,angle+1.58f,122,surge);
        }

        private void strip(float x,float y,float dx,float dy,float u,float v,float z,int color) {
            float x1=x+dx,y1=y+dy;
            point(x+u,y+v,z,color);
            point(x1+u,y1+v,z,color);
            point(x1-u,y1-v,z,color);
            point(x+u,y+v,z,color);
            point(x1-u,y1-v,z,color);
            point(x-u,y-v,z,color);
        }

        private void beam(float x,float y,float age,float angle,float size,float surge) {
            if (age<=0) return;
            float reach=ease(age,16);
            float length=size*reach*(.47f+.53f*surge);
            float a=angle+.15f*Mth.sin(.11f*age+angle);
            float dx=length*Mth.cos(a), dy=length*Mth.sin(a);
            float z=-length*(.33f+.16f*Mth.cos(angle*3));
            float width=.085f+.12f*surge;
            // The additive pipeline writes depth. Raise the luminous core off the wider
            // blue falloff so the layers never compete for the same depth samples.
            fan(x,y,dx,dy,z,width,.09f,(int)(reach*162)<<24|0x228bff);
            fan(x,y,dx,dy,z,width*.48f,.16f,(int)(reach*197)<<24|0x77f6ff);
            fan(x,y,dx,dy,z,width*.15f,.23f,(int)(reach*216)<<24|0xfaffff);
        }

        private void fan(float x,float y,float dx,float dy,float z,float width,float offset,int color) {
            point(x,y,-offset,color);
            point(x+dx-dy*width,y+dy+dx*width,z-offset,color&0xffffff);
            point(x+dx+dy*width,y+dy-dx*width,z-offset,color&0xffffff);
        }

        private void point(float x,float y,float z,int color) {
            out.addVertex(pose,x,y,z).setColor(color);
        }
    }
}
