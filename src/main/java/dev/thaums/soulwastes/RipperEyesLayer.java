package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;

/** The vanilla spider eye pass, with the mask selected per submitted mob.
 * The five adult skins share a face layout, even when the wearer changes robes. */
final class RipperEyesLayer extends RenderLayer<WastesRenderer.State, EntityModel<WastesRenderer.State>> {
    private static final Identifier REST = mask("ripper_eyes");
    private static final Identifier ALERT = mask("ripper_eyes_alert");
    private static final Identifier RAGE = mask("ripper_eyes_rage");
    private static final Identifier QUEEN = mask("ripper_queen_eyes");
    private static final Identifier EXTRACTION = mask("ripper_queen_eyes_rage");
    private final boolean queen;

    RipperEyesLayer(WastesRenderer parent, boolean queen) {
        super(parent);
        this.queen = queen;
    }

    private static Identifier mask(String name) {
        return SoulWastes.id("textures/entity/" + name + ".png");
    }

    static Identifier texture(boolean queen, int pose) {
        if (queen) return pose == Ripper.WINDUP || pose == Ripper.RAGE ? EXTRACTION : QUEEN;
        return switch (pose) {
            case Ripper.RAGE -> RAGE;
            case Ripper.DETECTED, Ripper.WINDUP -> ALERT;
            default -> REST;
        };
    }

    @Override public void submit(PoseStack stack, SubmitNodeCollector nodes, int light,
                                 WastesRenderer.State state, float yaw, float pitch) {
        // Possession and phasing can hide the host from the local player.
        if (state.isInvisibleToPlayer || state.looseRipper) return;
        var eyes=texture(queen,state.pose);
        if (queen && state.queenDeath>0) {
            // Erase the glowing eyes with the same pixels as the face beneath them.
            nodes.order(1).submitModel(getParentModel(),state,stack,QueenFractures.dissolve(eyes),
                    LightCoordsUtil.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,QueenFractures.tint(state.queenDeath),
                    null,state.outlineColor);
            return;
        }
        nodes.order(1).submitModel(getParentModel(), state, stack, RenderTypes.eyes(eyes),
                light, OverlayTexture.NO_OVERLAY, state.outlineColor);
    }
}
