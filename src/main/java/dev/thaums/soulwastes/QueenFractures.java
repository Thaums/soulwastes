package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Random;

/** One clock drives the Queen's cutout, the light inside her and the final burst. */
final class QueenFractures extends RenderLayer<WastesRenderer.State,EntityModel<WastesRenderer.State>> {
    static final Identifier MASK=SoulWastes.id("textures/entity/ripper_queen_dissolve.png");
    private static final int CYAN_END=0x0000eaff;
    private static final Ray[] RAYS=makeRays();

    QueenFractures(WastesRenderer parent) {
        super(parent);
    }

    static float progress(float tick) {
        return Math.clamp(tick/QueenEffects.BURST,0,1);
    }

    static RenderType dissolve(Identifier skin) {
        return RenderTypes.entityCutoutDissolve(skin,MASK);
    }

    static int tint(float tick) {
        // The shader discards a texel once the vertex alpha falls below its mask alpha.
        return ARGB.white(1-progress(tick));
    }

    @Override public void submit(PoseStack stack, SubmitNodeCollector nodes, int light,
                                 WastesRenderer.State state, float yaw, float pitch) {
        float t=progress(state.queenDeath);
        if (t<=0 || t>=1 || state.isInvisibleToPlayer) return;
        stack.pushPose();
        // EntityModel's origin is 1.5 blocks above the feet, with Y pointing down.
        // This puts the common apex at the same height as the soul explosion.
        stack.translate(0,-1.5f,0);
        nodes.order(2).submitCustomGeometry(stack,RenderTypes.dragonRays(),
                (pose,out)->rays(pose,out,t));
        stack.popPose();
    }

    private record Ray(float yaw,float pitch,float roll,float speed,float length,float width) {}

    private static Ray[] makeRays() {
        // Fixed directions at birth, so adding another ray never rearranges the existing ones.
        var random=new Random(0x51a7c0deL);
        var rays=new Ray[60];
        for (int i=0;i<rays.length;i++) {
            float yaw=random.nextFloat()*2*Mth.PI;
            float pitch=(float)Math.asin(2*random.nextFloat()-1);
            float roll=random.nextFloat()*2*Mth.PI;
            float speed=(random.nextBoolean() ? -1 : 1)*(1.35f+random.nextFloat()*2.6f);
            float length=2.1f+random.nextFloat()*4.5f;
            rays[i]=new Ray(yaw,pitch,roll,speed,length,.26f+random.nextFloat()*.41f);
        }
        return rays;
    }

    static int rayCount(float t) {
        return (int)(RAYS.length*t*(1+t)*.5f);
    }

    private static void rays(PoseStack.Pose pose,VertexConsumer out,float t) {
        int count=rayCount(t);
        float flare=Math.clamp((t-.8f)*5,0,1);
        int white=ARGB.white(1-flare);
        var rotation=new Quaternionf();
        var a=new Vector3f();
        var b=new Vector3f();
        var c=new Vector3f();
        for (int i=0;i<count;i++) {
            Ray r=RAYS[i];
            rotation.rotationYXZ(r.yaw,r.pitch,r.roll).rotateY(r.speed*t);
            float d=r.length+2.3f*flare;
            float w=r.width+.42f*flare;
            // A triangular cross-section gives each shaft volume from every viewing angle.
            a.set(0,w,d).rotate(rotation);
            b.set(-.8660254f*w,-.5f*w,d).rotate(rotation);
            c.set(.8660254f*w,-.5f*w,d).rotate(rotation);
            triangle(pose,out,white,b,a);
            triangle(pose,out,white,c,b);
            triangle(pose,out,white,a,c);
        }
    }

    private static void triangle(PoseStack.Pose pose,VertexConsumer out,int white,Vector3f a,Vector3f b) {
        out.addVertex(pose,0,0,0).setColor(white);
        out.addVertex(pose,a).setColor(CYAN_END);
        out.addVertex(pose,b).setColor(CYAN_END);
    }
}
