package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;

/** Only the sac is airborne. The web and film spread on contact with stone. */
final class FlyingEggRenderer extends EntityRenderer<FlyingEgg,EntityRenderState> {
    private final ModelPart sac=PhantasmalEggRenderer.bake().getChild("sac");

    FlyingEggRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override public EntityRenderState createRenderState() { return new EntityRenderState(); }

    @Override public void submit(EntityRenderState state,PoseStack stack,SubmitNodeCollector nodes,CameraRenderState camera) {
        stack.pushPose();
        stack.translate(0,FlyingEgg.HALF_HEIGHT,0);
        stack.rotateDegrees(Axis.YP,state.ageInTicks*5);
        stack.rotateDegrees(Axis.XP,180+state.ageInTicks*9);
        stack.translate(0,-2/16f,0);
        nodes.submitModelPart(sac,stack,LostSoulRenderType.TEXTURED.apply(PhantasmalEggRenderer.TEXTURE),
                LightCoordsUtil.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,null,0xa0b7bdd6);
        stack.popPose();
        super.submit(state,stack,nodes,camera);
    }
}
