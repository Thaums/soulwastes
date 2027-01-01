package dev.thaums.soulwastes;

import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.phys.AABB;

/** Keep the vanilla humanoid render state and hand layers for both kinds of possession. */
final class DraugrRenderer extends HumanoidMobRenderer<Draugr,DraugrRenderer.State,DraugrModel> {
    static final class State extends HumanoidRenderState {
        int posture;
        boolean noble, marksman, crowned;
        boolean helmet, cuirass, belt, boots;
        boolean queenCrown, queenMantle, queenHood;

        void dress(LivingEntity wearer) {
            var head=wearer.getItemBySlot(EquipmentSlot.HEAD);
            var chest=wearer.getItemBySlot(EquipmentSlot.CHEST);
            helmet=head.is(Draugr.HELMET);
            cuirass=chest.is(Draugr.CHEST);
            belt=wearer.getItemBySlot(EquipmentSlot.LEGS).is(Draugr.LEGS);
            boots=wearer.getItemBySlot(EquipmentSlot.FEET).is(Draugr.BOOTS);
            queenCrown=head.is(Regalia.QUEEN_CROWN);
            queenMantle=chest.is(Regalia.QUEEN_MANTLE);
            queenHood=queenMantle && (head.isEmpty() || queenCrown);
        }
    }

    DraugrRenderer(EntityRendererProvider.Context context) {
        super(context,new DraugrModel(),.45f);
        addLayer(new QueenGarb.DraugrLayer(this));
    }

    @Override public State createRenderState() { return new State(); }

    @Override public Identifier getTextureLocation(State state) {
        return SoulWastes.id(state.noble ? "textures/entity/noble_draugr.png" : "textures/entity/draugr.png");
    }

    @Override protected AABB getBoundingBoxForCulling(Draugr mob,float delta) {
        return super.getBoundingBoxForCulling(mob,delta).inflate(.6);
    }

    @Override protected ArmPose getArmPose(Draugr mob,HumanoidArm arm) {
        if (mob.posture()!=Draugr.ACTIVE) return ArmPose.EMPTY;
        var stack=mob.getItemHeldByArm(arm);
        var pose=super.getArmPose(mob,arm);
        if (stack.isEmpty() || pose!=ArmPose.EMPTY) return pose;
        if (mob.isUsingItem() && mob.getUsedItemHand().asArm(mob.getMainArm())==arm) {
            return switch (stack.getUseAnimation()) {
                case BOW -> ArmPose.BOW_AND_ARROW;
                case CROSSBOW -> ArmPose.CROSSBOW_CHARGE;
                case BLOCK -> ArmPose.BLOCK;
                case TRIDENT -> ArmPose.THROW_TRIDENT;
                case SPEAR -> ArmPose.SPEAR;
                case SPYGLASS -> ArmPose.SPYGLASS;
                case TOOT_HORN -> ArmPose.TOOT_HORN;
                case BRUSH -> ArmPose.BRUSH;
                default -> ArmPose.ITEM;
            };
        }
        return !mob.isSwinging() && CrossbowItem.isCharged(stack) ? ArmPose.CROSSBOW_HOLD : ArmPose.ITEM;
    }

    @Override public void extractRenderState(Draugr mob,State state,float delta) {
        super.extractRenderState(mob,state,delta);
        state.noble=mob.noble();
        state.marksman=mob.marksman();
        state.crowned=mob.crowned();
        state.posture=mob.posture();
        state.dress(mob);
        if (state.posture!=Draugr.ACTIVE) {
            state.bodyRot=mob.getYRot();
            if (!state.noble || state.posture!=Draugr.SLUMPED) {
                state.leftHandItemState.clear();
                state.rightHandItemState.clear();
            }
        }
    }
}
