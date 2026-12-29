package dev.thaums.soulwastes;

import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.world.phys.Vec3;

public final class CursedChestRenderer extends ChestRenderer<CursedChest.Storage> {
    public CursedChestRenderer(BlockEntityRendererProvider.Context context) { super(context); }

    public static final class State extends ChestRenderState {
        private boolean locked;
        public SpriteId texture() {
            String suffix = switch (type) {
                case SINGLE -> "";
                case LEFT -> "_left";
                case RIGHT -> "_right";
            };
            return Sheets.CHEST_MAPPER.apply(SoulWastes.id((locked ? "cursed_locked" : "cursed") + suffix));
        }
    }

    @Override public ChestRenderState createRenderState() { return new State(); }

    @Override public void extractRenderState(CursedChest.Storage chest, ChestRenderState state, float partial,
                                             Vec3 camera, ModelFeatureRenderer.CrumblingOverlay cracks) {
        super.extractRenderState(chest, state, partial, camera, cracks);
        ((State) state).locked = chest.hasLevel() && CursedChest.locked(chest.getLevel(), chest.getBlockPos(), chest.getBlockState());
    }
}
