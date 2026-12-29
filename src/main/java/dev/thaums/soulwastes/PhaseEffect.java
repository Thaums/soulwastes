package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.equipment.*;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.*;

import static dev.thaums.soulwastes.SoulWastes.*;

public final class PhaseEffect extends MobEffect {
    static final Holder<MobEffect> EFFECT = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, id("phasing"),
            new PhaseEffect().addAttributeModifier(Attributes.ATTACK_DAMAGE, id("faint_strike"), -0.20,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
                    .addAttributeModifier(Attributes.ARMOR, id("faint_armor"), -0.25,
                            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    static final Item PASTE = item("soul_paste", new Item.Properties().durability(256)
            .component(DataComponents.EQUIPPABLE, coating(0)), Item::new);
    private static final AttachmentType<Steps> STEPS = AttachmentRegistry.create(id("paste_steps"));

    private PhaseEffect() { super(MobEffectCategory.NEUTRAL, 0x96bacc); }

    static void register() {
        brew("phasing", 3600, 0);
        brew("long_phasing", 9600, 0);
        brew("strong_phasing", 1800, 1);
    }

    private static void brew(String name, int duration, int level) {
        Registry.register(BuiltInRegistries.POTION, id(name), new Potion("phasing",
                new MobEffectInstance(EFFECT, duration, level)));
    }

    public static int tier(Entity entity) {
        if (!(entity instanceof LivingEntity living)) return 0;
        var effect = living.getEffect(EFFECT);
        return effect == null ? 0 : effect.getAmplifier() > 0 ? 2 : 1;
    }

    public static double visibility(Entity entity) { return 1 - tier(entity) * 0.23; }

    public static boolean protectedFeet(LivingEntity entity) {
        return entity.getItemBySlot(EquipmentSlot.FEET).is(PASTE);
    }

    private static Equippable coating(int stage) {
        return Equippable.builder(EquipmentSlot.FEET).setDamageOnHurt(false)
                .setAsset(ResourceKey.create(EquipmentAssets.ROOT_ID, id("soul_paste_" + stage))).build();
    }

    private record Steps(Vec3 pos, double fraction) {}

    // Count metres on foot. Ignore riding, flight, teleports and time standing still.
    static void wear(ServerPlayer p) {
        if (!protectedFeet(p) || !p.onGround() || p.isPassenger() || p.isCreative() || p.isSpectator() || ghost(p)) {
            if (p.hasAttached(STEPS)) p.removeAttached(STEPS);
            return;
        }
        var last = p.getAttached(STEPS);
        if (last == null) {
            p.setAttached(STEPS, new Steps(p.position(), 0));
            return;
        }
        double moved = last.pos.subtract(p.position()).horizontalDistance();
        if (moved == 0) return;
        double distance = last.fraction + (moved < 2 ? moved : 0);
        p.setAttached(STEPS, new Steps(p.position(), distance % 1));
        if (distance < 1) return;
        var paste = p.getItemBySlot(EquipmentSlot.FEET);
        int stage = paste.getDamageValue() / 64;
        paste.hurtAndBreak((int)distance, p, EquipmentSlot.FEET);
        if (!paste.isEmpty() && paste.getDamageValue() / 64 != stage)
            paste.set(DataComponents.EQUIPPABLE, coating(paste.getDamageValue() / 64));
    }

    static final class Glass extends TransparentBlock {
        Glass(Properties properties) { super(properties); }

        @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            if (context instanceof EntityCollisionContext e && tier(e.getEntity()) > 0) return Shapes.empty();
            return super.getCollisionShape(state, level, pos, context);
        }
    }
}
