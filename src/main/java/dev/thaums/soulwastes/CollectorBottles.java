package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;

/** Miniature, purely visual souls attached to the animated bottles on the Tattered Robe. */
final class CollectorBottles extends RenderLayer<WastesRenderer.State,EntityModel<WastesRenderer.State>> {
    private static final Identifier GLASS=SoulWastes.id("textures/entity/tattered_ripper.png");
    private static final Identifier[] FACES={face("timid"),face("neutral"),face("angry"),face("teasing"),face("kind")};
    private static final ModelPart BOTTLE=glass();
    private static final ModelPart SOUL=new LostSoulModel().root().getChild("soul");
    private final RipperModel ripper;

    CollectorBottles(WastesRenderer parent,RipperModel ripper) {
        super(parent);
        this.ripper=ripper;
    }

    private static Identifier face(String name) {
        return SoulWastes.id("textures/entity/lost_soul_"+name+".png");
    }

    private static ModelPart glass() {
        var mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("glass",CollectorKit.container(),PartPose.ZERO);
        return LayerDefinition.create(mesh,128,128).bakeRoot().getChild("glass");
    }

    @Override public void submit(PoseStack stack,SubmitNodeCollector nodes,int light,
                                 WastesRenderer.State state,float yaw,float pitch) {
        if (state.robe!=Regalia.Robe.TATTERED || state.isInvisibleToPlayer || state.looseRipper) return;
        ripper.setupAnim(state);
        for (int i=0;i<CollectorKit.BOTTLES;i++) {
            stack.pushPose();
            ripper.regent.translateToBottle(stack,i);
            draw(stack,nodes,light,state.ageInTicks,i+(state.motionSeed&255));
            stack.popPose();
        }
    }

    static void draw(PoseStack stack,SubmitNodeCollector nodes,int light,float age,int index) {
        // Center the head and compress just the trailing strands to fit the six-pixel cavity.
        float phase=age*(.087f+.01f*Math.floorMod(index,4))+2.4f*index;
        var glow=LostSoulRenderType.TEXTURED.apply(FACES[Math.floorMod(index,FACES.length)]);
        int full=LightCoordsUtil.FULL_BRIGHT,overlay=OverlayTexture.NO_OVERLAY;
        stack.pushPose();
        stack.translate(0,(9.67f+.37f*(float)Math.sin(phase))/16,0);
        stack.rotateDegrees(Axis.YP,29*(float)Math.sin(phase*.6f));
        stack.rotateDegrees(Axis.ZP,6*(float)Math.cos(phase*.8f));
        stack.scale(.45f,.365f,.45f);
        nodes.order(1).submitModelPart(SOUL.getChild("head"),stack,glow,full,overlay,null,0xffbddfff);
        stack.scale(1,.42f,1);
        stack.rotateDegrees(Axis.ZP,12*(float)Math.sin(phase-1));
        nodes.order(1).submitModelPart(SOUL.getChild("fringe"),stack,glow,full,overlay,null,0xffa9d4ff);
        stack.popPose();
        nodes.order(2).submitModelPart(BOTTLE,stack,RenderTypes.entityTranslucent(GLASS),light,overlay,null);
    }
}
