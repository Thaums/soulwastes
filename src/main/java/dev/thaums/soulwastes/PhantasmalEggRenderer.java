package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

public final class PhantasmalEggRenderer implements BlockEntityRenderer<PhantasmalEgg.Sac,PhantasmalEggRenderer.State> {
    private static final Identifier TEXTURE=SoulWastes.id("textures/block/phantasmal_egg.png");
    private final ModelPart model=bake();

    public static final class State extends BlockEntityRenderState {
        Direction normal;
        EggPose pose;
    }

    private static ModelPart bake() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        root.addOrReplaceChild("sac",CubeListBuilder.create().texOffs(0,0).addBox(-4,-3,-4,8,10,8),PartPose.ZERO);
        // The soul pipeline draws both sides. A second coplanar face would
        // double the brightness of the thin threads.
        for (int i=0;i<2;i++) root.addOrReplaceChild("web"+i,CubeListBuilder.create()
                .texOffs(0,20+i*11).addBox(-10,-2,0,20,10,0,Set.of(Direction.NORTH)),
                PartPose.rotation(0,(i==0 ? 1 : -1)*(float)Math.PI/4,0));
        return LayerDefinition.create(mesh,64,64).bakeRoot();
    }

    @Override public State createRenderState() { return new State(); }

    @Override public void extractRenderState(PhantasmalEgg.Sac egg,State state,float delta,
                                             Vec3 camera,ModelFeatureRenderer.CrumblingOverlay cracks) {
        BlockEntityRenderer.super.extractRenderState(egg,state,delta,camera,cracks);
        state.normal=egg.getBlockState().getValue(BlockStateProperties.FACING);
        state.pose=EggPose.at(egg.getBlockPos(),state.normal);
    }

    @Override public void submit(State state,PoseStack stack,SubmitNodeCollector nodes,CameraRenderState camera) {
        stack.pushPose();
        var pose=state.pose;
        var base=pose.anchor();
        stack.translate(base.x,base.y,base.z);
        stack.rotate(state.normal.getRotation());
        stack.rotate(Axis.YP.rotation(pose.angle()));
        stack.scale(pose.scale(),pose.scale(),pose.scale());
        stack.translate(0,.5,0);
        stack.rotateDegrees(Axis.XP,180);
        nodes.submitModelPart(model,stack,LostSoulRenderType.TEXTURED.apply(TEXTURE),
                LightCoordsUtil.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,null,0x91b7bdd6);
        stack.popPose();
    }
}
