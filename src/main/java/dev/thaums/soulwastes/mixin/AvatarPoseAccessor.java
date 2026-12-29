package dev.thaums.soulwastes.mixin;

import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AvatarRenderer.class)
public interface AvatarPoseAccessor {
    @Invoker("getArmPose")
    static ArmPose soulwastes$pose(Avatar avatar, HumanoidArm arm) {
        throw new AssertionError();
    }
}
