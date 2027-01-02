package dev.thaums.soulwastes;

import com.mojang.serialization.Codec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

import java.util.function.Function;

public final class SoulWastes implements ModInitializer {
    static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath("soulwastes", name);
    }

    // Synced state also tells the client which interactions to predict.
    public static final int NORMAL = 0, FREE = 1, MOB = 2, ZOMBIE = 3, VILLAGER = 4,
            BORROWED = 5, AFTERLIFE = 6, LOOSE = 7, BODY = 8, EQUIPPED = 9;
    static final SimpleParticleType ECTOPLASM = Registry.register(BuiltInRegistries.PARTICLE_TYPE,
            id("ectoplasm"), FabricParticleTypes.simple());
    static final AttachmentType<QueenWard> NEARBY_WARD = AttachmentRegistry.create(id("nearby_ward"),
            b -> b.syncWith(QueenWard.CODEC, AttachmentSyncPredicate.targetOnly()));
    static final AttachmentType<Integer> FORM = synced("form");
    public static final AttachmentType<EntityType<?>> HOST = AttachmentRegistry.create(id("host_type"),
            b -> b.syncWith(EntityType.STREAM_CODEC, AttachmentSyncPredicate.all()));
    public static final AttachmentType<CompoundTag> LOOK = AttachmentRegistry.create(id("appearance"),
            b -> b.syncWith(ByteBufCodecs.COMPOUND_TAG, AttachmentSyncPredicate.all()));
    public static final AttachmentType<ResolvableProfile> PROFILE = AttachmentRegistry.create(id("borrowed_skin"),
            b -> b.syncWith(ResolvableProfile.STREAM_CODEC, AttachmentSyncPredicate.all()));
    public static final AttachmentType<Integer> AMMO = synced("native_ammo");
    static final AttachmentType<CompoundTag> STOWED = AttachmentRegistry.createPersistent(id("stowed"), CompoundTag.CODEC);
    static final AttachmentType<String> ORIGIN = AttachmentRegistry.createPersistent(id("origin"), Codec.STRING);
    static final AttachmentType<Integer> REMAINING = AttachmentRegistry.createPersistent(id("remaining"), Codec.INT);
    static final AttachmentType<BodyExperience> BODY_XP =
            AttachmentRegistry.createPersistent(id("body_xp"), BodyExperience.CODEC);
    static final AttachmentType<Integer> SELECTED = AttachmentRegistry.createPersistent(id("selected"), Codec.INT);
    static final AttachmentType<ItemContainerContents> CARGO =
            AttachmentRegistry.createPersistent(id("cargo"), ItemContainerContents.CODEC);
    static final AttachmentType<Integer> METER = synced("preservation");
    static final AttachmentType<Integer> FLASH = synced("damage_flash");
    public static final AttachmentType<Boolean> EMPTY = AttachmentRegistry.createPersistent(id("empty"), Codec.BOOL);
    // Persistent codecs must be available before the very first entity is read.
    static final AttachmentType<ItemContainerContents> PACK =
            AttachmentRegistry.createPersistent(id("pack"), ItemContainerContents.CODEC);
    static final AttachmentType<Integer> FLAGS = AttachmentRegistry.createPersistent(id("prior_flags"), Codec.INT);
    static final TicketType ANCHOR = Registry.register(BuiltInRegistries.TICKET_TYPE, id("body"),
            new TicketType(60, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION));

    static AttachmentType<Integer> synced(String name) {
        return AttachmentRegistry.create(id(name), b -> b.syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all()));
    }

    public static int form(Entity entity) {
        return entity.getAttachedOrElse(FORM, NORMAL);
    }

    public static boolean occupied(LivingEntity entity) { return !entity.level().isClientSide() && Spirits.occupied(entity); }

    public static boolean shieldStand(LivingEntity entity, DamageSource source, float amount) {
        return occupied(entity) && !Spirits.damage(entity, source, amount);
    }

    public static boolean ghost(Entity e) {
        int f = form(e);
        return f == FREE || f == AFTERLIFE || f == LOOSE;
    }

    static boolean spectralMob(Entity entity) {
        return entity instanceof LostSoul || entity instanceof SoulLarva;
    }

    // Physical contact only. Keep targeting, soul attacks and possession separate.
    public static boolean incorporeal(Entity e) {
        return spectralMob(e) || e instanceof LivingEntity body && (ghost(e) || Spirits.carried(body));
    }

    public static boolean undeadHost(Player p) {
        var host = p.getAttached(HOST);
        return host != null && host.builtInRegistryHolder().is(EntityTypeTags.UNDEAD);
    }

    public static boolean usesHostGear(Player p) {
        int f = form(p);
        return f == ZOMBIE || f == EQUIPPED || f == VILLAGER;
    }

    public static boolean hands(Player p) {
        return form(p) == NORMAL || form(p) == BORROWED || usesHostGear(p);
    }

    public static boolean claws(Player p) {
        var host = p.getAttached(HOST);
        return host == WastesMobs.RIPPER || host == WastesMobs.REGENT
                || host == WastesMobs.COLLECTOR || host == WastesMobs.INFESTED_COLLECTOR;
    }

    public static boolean useAbility(Player p) {
        if (form(p) == MOB) return true;
        if (form(p) != EQUIPPED || !p.getMainHandItem().isEmpty() || !p.getOffhandItem().isEmpty()) return false;
        var type = p.getAttached(HOST);
        return type == WastesMobs.REGENT || type == EntityTypes.EVOKER || type == EntityTypes.BLAZE || type == EntityTypes.GHAST;
    }

    static Item item(String name, Item.Properties properties, Function<Item.Properties, Item> factory) {
        var key = ResourceKey.create(Registries.ITEM, id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
    }

    static final Item FRUIT = item("spoul_fruit", new Item.Properties().food(
            new FoodProperties.Builder().nutrition(3).saturationModifier(0.3f).alwaysEdible().build()),
            properties -> new BlockItem(SoulBlocks.FRUIT, properties) {
                @Override public InteractionResult useOn(net.minecraft.world.item.context.UseOnContext ctx) {
                    return ctx.isSecondaryUseActive() ? super.useOn(ctx) : InteractionResult.PASS;
                }

                @Override
                public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
                    ItemStack result = super.finishUsingItem(stack, level, user);
                    // Wait for vanilla to write the consumed stack back into the hand.
                    if (user instanceof ServerPlayer p && form(p) == NORMAL) Spirits.queue(p);
                    return result;
                }
            });
    static final Item CEREMONIAL_SWORD = item("ceremonial_gold_sword", new Item.Properties()
            .sword(ToolMaterial.GOLD,3,-2.4f), Item::new);
    static final Item SCYTHE = item("soul_scythe", new Item.Properties()
            .sword(ToolMaterial.STONE, 3, -2.4f).durability(384), SoulScythe::new);
    static final Item AMULET = item("amulet_of_preservation", new Item.Properties()
            .stacksTo(1).equippable(EquipmentSlot.HEAD), Item::new);
    static final Item CASING = item("soul_casing", new Item.Properties().stacksTo(1).fireResistant(), Possessions.Casing::new);

    @Override
    public void onInitialize() {
        // Register the overworld attachment before any save data is loaded.
        BodyStore.register();
        CatacombSpawns.register();
        SoulBlocks.register();
        LostSouls.register();
        WastesMobs.register();
        Draugr.register();
        Regalia.register();
        CreativeModeTabEvents.modifyOutputEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB,
                Identifier.withDefaultNamespace("combat"))).register(output -> {
            output.accept(Draugr.HELMET);
            output.accept(Draugr.CHEST);
            output.accept(Draugr.LEGS);
            output.accept(Draugr.BOOTS);
        });
        PhaseEffect.register();
        HostAction.register();
        CreativeModeTabEvents.modifyOutputEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB,
                Identifier.withDefaultNamespace("tools_and_utilities"))).register(output -> {
            output.accept(FRUIT);
            output.accept(WastesMobs.CLAW);
            output.accept(PhaseEffect.PASTE);
            output.accept(SCYTHE);
            output.accept(CEREMONIAL_SWORD);
            output.accept(Regalia.CLAW);
            output.accept(Regalia.RIPPER_CLOAK);
            output.accept(Regalia.NOBLE_CLOAK);
            output.accept(Regalia.MANTLE);
            output.accept(Regalia.QUEEN_CROWN);
            output.accept(Regalia.QUEEN_MANTLE);
            output.accept(Regalia.TRAVELLER);
            output.accept(Regalia.TATTERED);
            output.accept(Regalia.SEAL);
            output.accept(Regalia.SCYTHE);
            output.accept(AMULET);
            for (var bottle : LostSouls.bottles.values()) output.accept(bottle);
        });
        // The Queen can be several rooms beyond the client's entity tracking range.
        var queens=new java.util.HashSet<RipperQueen>();
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Spirits.tick();
            for (var p : server.getPlayerList().getPlayers()) {
                // Send the shape once on approach. The client can test both the
                // listener and individual particle positions without tracking the boss.
                QueenWard ward=null;
                for (var q : queens) {
                    if (q.level()!=p.level() || !q.isAlive() || q.ward()==null) continue;
                    if (q.ward().nearby(p.blockPosition())) {
                        ward=q.ward();
                        if (ward.contains(p.blockPosition())) break;
                    }
                }
                if (!java.util.Objects.equals(ward,p.getAttached(NEARBY_WARD))) {
                    if (ward!=null) p.setAttached(NEARBY_WARD,ward);
                    else p.removeAttached(NEARBY_WARD);
                }
                SoulFeast.expire(p);
                PhaseEffect.wear(p);
                SpoulGhoul.checkGrip(p);
                PossessedSand.tick(p);
                GlassPhasing.tick(p);
            }
            LooseSouls.tick();
            LostSouls.tick();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            queens.clear();
            Spirits.stop();
            LooseSouls.stop();
            LostSouls.stop();
        });
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof RipperQueen q) queens.add(q);
            if (entity instanceof LivingEntity e) {
                LostSouls.restore(e);
                HostControl.recover(e);
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (entity instanceof RipperQueen q) queens.remove(q);
            if (entity instanceof LivingEntity e) LostSouls.unload(e);
        });
        ServerPlayerEvents.LEAVE.register(Spirits::disconnect);
        ServerPlayerEvents.JOIN.register(Spirits::recover);
        ServerPlayerEvents.AFTER_RESPAWN.register(Spirits::respawn);
        ServerLivingEntityEvents.AFTER_DEATH.register((e, source) -> {
            LostSouls.release(e);
            Possessions.dropCargo(e);
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(Spirits::damage);
        ServerLivingEntityEvents.ALLOW_DEATH.register(Spirits::allowDeath);
        AttackBlockCallback.EVENT.register((p, level, hand, pos, side) ->
                hands(p) ? InteractionResult.PASS : InteractionResult.FAIL);
        // A player can change form while a block is already being mined.
        PlayerBlockBreakEvents.BEFORE.register((level, p, pos, state, blockEntity) -> hands(p));
        AttackEntityCallback.EVENT.register((p, level, hand, target, hit) -> {
            // Let vanilla handle spirit-to-spirit melee, including reach,
            // attack strength, swing animation and damage cooldowns.
            if (!ghost(p) || spectralMob(target)) return InteractionResult.PASS;
            if (target instanceof LivingEntity body) {
                // Occupancy is server-only. Forward the swing even for an ordinary-looking mob.
                if (p instanceof ServerPlayer sp) LostSouls.punch(sp,body);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.FAIL;
        });
        UseEntityCallback.EVENT.register((p, level, hand, target, hit) -> {
            if (form(p) == FREE) {
                if (p instanceof ServerPlayer sp && target instanceof LivingEntity body) Spirits.enter(sp, body);
                return InteractionResult.SUCCESS;
            }
            if (hands(p) && p.getItemInHand(hand).is(Regalia.SEAL) && target instanceof Ripper r && !(r instanceof Regent || r instanceof RipperQueen)) {
                if (p instanceof ServerPlayer sp) Regalia.pacify(sp,r,hand);
                return InteractionResult.SUCCESS;
            }
            // Filled bottles are payment here. Leave them for the trade screen.
            if (target instanceof Collector trader && !HostControl.available(trader) && hands(p)
                    && form(target) == NORMAL) return InteractionResult.PASS;
            if (hands(p) && LostSouls.interact(p, hand, target)) return InteractionResult.SUCCESS;
            if (form(target) == BODY || form(target) == LOOSE) return InteractionResult.FAIL;
            return hands(p) ? InteractionResult.PASS : use(p);
        });
        UseBlockCallback.EVENT.register((p, level, hand, hit) -> hands(p) ? InteractionResult.PASS : use(p));
        UseItemCallback.EVENT.register((p, level, hand) -> use(p));
    }

    private static InteractionResult use(Player player) {
        // The Regent's shortcut is an air click, handled by HostInputMixin.
        // A pass from a block or item must not trigger a sweep.
        if (claws(player) || hands(player) && !useAbility(player)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p) Spirits.ability(p);
        return InteractionResult.SUCCESS;
    }
}
