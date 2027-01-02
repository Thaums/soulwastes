package dev.thaums.soulwastes;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.*;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.*;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;

import static dev.thaums.soulwastes.SoulWastes.*;

final class WastesMobs {
    static final AttachmentType<BlockPos> TOMB = AttachmentRegistry.create(id("resting_place"),
            b -> b.persistent(BlockPos.CODEC).syncWith(BlockPos.STREAM_CODEC, AttachmentSyncPredicate.all()));
    static final AttachmentType<Integer> BEARER = synced("regent_bearer");
    static final AttachmentType<Integer> SWAT = synced("regent_swat");
    static final AttachmentType<Integer> FEEDING = synced("spirit_meal");
    static final AttachmentType<Integer> ACTION = synced("regent_action");
    static final AttachmentType<Integer> BROOD_SLOT = AttachmentRegistry.create(id("brood_slot"),
            b -> b.persistent(Codec.INT).syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all()));
    static final AttachmentType<Integer> POSE = synced("mob_pose");
    static final EntityType<Draugr> DRAUGR = type("draugr", Draugr::new, MobCategory.CREATURE, .7f, 2.1f);
    static final EntityType<SpoulGhoul> GHOUL = type("spoul_ghoul", SpoulGhoul::new, MobCategory.MONSTER, 0.85f, 0.93f);
    static final EntityType<LostSoul> SOUL = type("lost_soul", LostSoul::new, MobCategory.AMBIENT, 0.55f, 0.72f);
    static final EntityType<Ripper> RIPPER = type("ripper", Ripper::new, MobCategory.MONSTER, 1.9f, 2.5f);
    static final EntityType<Regent> REGENT = type("regent", Regent::new, MobCategory.MONSTER, 1.94f, 2.5f);
    static final EntityType<Collector> COLLECTOR = type("collector", Collector::new, MobCategory.CREATURE, 1.94f, 2.5f);
    static final EntityType<Collector> INFESTED_COLLECTOR = type("infested_collector", Collector::new, MobCategory.CREATURE, 1.94f, 2.5f);
    static final EntityType<RipperQueen> QUEEN = type("ripper_queen", RipperQueen::new, MobCategory.MONSTER, 3.2f, 4f);
    static final EntityType<SoulLarva> LARVA = type("soul_larva", SoulLarva::new, MobCategory.AMBIENT, .42f, .38f);
    static final AttachmentType<Integer> SIFT = synced("noble_sift");
    static final AttachmentType<Integer> LAYING = synced("queen_laying");
    static final EntityType<FlyingEgg> FLYING_EGG = flyingEgg();
    static final Item CLAW = item("ripper_claw", new Item.Properties(), Item::new);

    private static EntityType<FlyingEgg> flyingEgg() {
        var key=ResourceKey.create(Registries.ENTITY_TYPE,id("flying_phantasmal_egg"));
        return Registry.register(BuiltInRegistries.ENTITY_TYPE,key,
                EntityType.Builder.<FlyingEgg>of(FlyingEgg::new,MobCategory.MISC)
                        .sized(.5f,.625f).noSummon().noSave().fireImmune().clientTrackingRange(6).updateInterval(2).build(key));
    }

    private static <T extends Mob> EntityType<T> type(String name, EntityType.EntityFactory<T> factory,
                                                      MobCategory category, float width, float height) {
        var key = ResourceKey.create(Registries.ENTITY_TYPE, id(name));
        var type = Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.of(factory, category)
                .sized(width, height).eyeHeight(height * 0.75f).fireImmune().updateInterval(2).build(key));
        var egg = item(name + "_spawn_egg", new Item.Properties().spawns(type), SpawnEggItem::new);
        CreativeModeTabEvents.modifyOutputEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB,
                Identifier.withDefaultNamespace("spawn_eggs"))).register(output -> output.accept(egg));
        return type;
    }

    static void register() {
        RipperSounds.register();
        FabricDefaultAttributeRegistry.register(DRAUGR, Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 28).add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.MOVEMENT_SPEED, Draugr.PACE)
                .add(Attributes.KNOCKBACK_RESISTANCE,.3));
        for (var type : java.util.List.of(COLLECTOR, INFESTED_COLLECTOR))
            FabricDefaultAttributeRegistry.register(type, Monster.createMonsterAttributes()
                    .add(Attributes.MAX_HEALTH, 80).add(Attributes.ARMOR, 6).add(Attributes.ATTACK_DAMAGE, 5)
                    .add(Attributes.MOVEMENT_SPEED, .28).add(Attributes.KNOCKBACK_RESISTANCE, .65));
        FabricDefaultAttributeRegistry.register(QUEEN, Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH,96).add(Attributes.ARMOR,4).add(Attributes.KNOCKBACK_RESISTANCE,1));
        FabricDefaultAttributeRegistry.register(LARVA, Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,5).add(Attributes.MOVEMENT_SPEED,.2));
        FabricDefaultAttributeRegistry.register(REGENT, Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH,120).add(Attributes.ARMOR,10).add(Attributes.ATTACK_DAMAGE,8)
                .add(Attributes.MOVEMENT_SPEED,0.3).add(Attributes.KNOCKBACK_RESISTANCE,0.8));
        FabricDefaultAttributeRegistry.register(GHOUL, Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 18).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.ATTACK_DAMAGE, 3));
        FabricDefaultAttributeRegistry.register(SOUL, Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 4).add(Attributes.MOVEMENT_SPEED, 0.2));
        FabricDefaultAttributeRegistry.register(RIPPER, Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 48).add(Attributes.ATTACK_DAMAGE, 5).add(Attributes.MOVEMENT_SPEED, 0.28));
    }

    static boolean aboveFloor(LevelAccessor level, BlockPos pos) {
        for (int i = 1; i <= 8; i++) {
            var state = level.getBlockState(pos.below(i));
            if (!state.getFluidState().isEmpty()) return false;
            if (state.isSolid()) return true;
        }
        return false;
    }

    static boolean prey(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative();
    }

    static void face(Mob mob, Vec3 direction) {
        if (direction.horizontalDistanceSqr() < 1e-6) return;
        float angle = (float)Math.toDegrees(Math.atan2(-direction.x, direction.z));
        mob.setYRot(angle);
        mob.setYBodyRot(angle);
        mob.setYHeadRot(angle);
    }

    // AI pilots drive hosts directly, bypassing their own movement goals.
    static double walkY(LivingEntity host) {
        if (host.horizontalCollision && host.onGround() && !host.isNoGravity() && !(host instanceof SpoulGhoul))
            return .42;
        return host.getDeltaMovement().y;
    }

    static void fly(LostSoul soul, Vec3 destination, double speed) {
        soul.steering.fly(soul,destination,speed);
    }
}
