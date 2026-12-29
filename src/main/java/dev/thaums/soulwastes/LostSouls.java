package dev.thaums.soulwastes;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.*;

import static dev.thaums.soulwastes.SoulWastes.*;

final class LostSouls {
    enum Nature { KIND, NEUTRAL, ANGRY, TIMID, TEASING }
    static final Map<Nature, Item> bottles = new EnumMap<>(Nature.class);
    private static final Map<LivingEntity, LostSouls> souls = new HashMap<>();
    final Nature nature;
    final LivingEntity host;
    final boolean free;
    int age;
    float health = 12;
    LivingEntity threat;
    Vec3 heading = Vec3.ZERO;

    static void register() {
        for (Nature n : Nature.values()) {
            String name = "bottled_" + n.name().toLowerCase(Locale.ROOT) + "_soul";
            bottles.put(n, item(name, new Item.Properties().stacksTo(16).craftRemainder(Items.GLASS_BOTTLE), settings -> new Item(settings) {
                @Override public InteractionResult useOn(net.minecraft.world.item.context.UseOnContext ctx) {
                    var state = ctx.getClickedBlockState();
                    var pos = ctx.getClickedPos();
                    if (!state.is(net.minecraft.world.level.block.Blocks.SOUL_SAND) && !state.is(SoulBlocks.SHROOM))
                        return InteractionResult.PASS;
                    if (ctx.getLevel() instanceof ServerLevel level && ctx.getPlayer() instanceof ServerPlayer p) {
                        if (!p.mayUseItemAt(pos, ctx.getClickedFace(), ctx.getItemInHand())) return InteractionResult.FAIL;
                        boolean success = state.is(SoulBlocks.SHROOM) ? SoulBlocks.SHROOM.grow(level, pos)
                                : level.setBlockAndUpdate(pos, SoulBlocks.SAND.defaultBlockState());
                        if (!success) {
                            p.sendOverlayMessage(Component.translatable("soulwastes.shroom_space"));
                            return InteractionResult.FAIL;
                        }
                        level.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL, pos.getX() + 0.5,
                                pos.getY() + 1, pos.getZ() + 0.5, 12, 0.35, 0.5, 0.35, 0.02);
                        exchange(p, ctx.getHand(), Items.GLASS_BOTTLE);
                    }
                    return InteractionResult.SUCCESS;
                }

                @Override public InteractionResult use(Level level, Player p, InteractionHand hand) {
                    if (p instanceof ServerPlayer sp) {
                        var soul = EntityTypes.ALLAY.create(level, EntitySpawnReason.TRIGGERED);
                        if (soul == null) return InteractionResult.FAIL;
                        soul.setPos(p.getEyePosition().add(p.getLookAngle()));
                        soul.setNoGravity(true);
                        soul.setAttached(FORM, LOOSE);
                        soul.setCustomName(Component.translatable("item.soulwastes." + name));
                        if (!level.addFreshEntity(soul)) return InteractionResult.FAIL;
                        new LostSouls(n, soul, true);
                        exchange(sp, hand, Items.GLASS_BOTTLE);
                    }
                    return InteractionResult.SUCCESS;
                }
            }));
        }
    }

    private LostSouls(Nature nature, LivingEntity host, boolean free) {
        this.nature = nature;
        this.host = host;
        this.free = free;
        if (!free) HostControl.remember(host);
        if (host instanceof Mob m) { m.setNoAi(true); m.setTarget(null); }
        host.setSilent(false);
        souls.put(host, this);
        Spirits.burst(host);
    }

    static boolean interact(Player p, InteractionHand hand, Entity target) {
        if (!(target instanceof LivingEntity e)) return false;
        var stack = p.getItemInHand(hand);
        if (stack.getItem() == Items.GLASS_BOTTLE && form(e) == LOOSE) {
            LostSouls soul = souls.get(e);
            if (p instanceof ServerPlayer sp && soul != null && soul.free) {
                exchange(sp, hand, bottles.get(soul.nature));
                slay(e);
            }
            return true;
        }
        for (var entry : bottles.entrySet()) {
            if (stack.getItem() != entry.getValue()) continue;
            if (p instanceof ServerPlayer sp && HostControl.available(e) && !Spirits.occupied(e)) {
                ServerPlayer owner = Spirits.owner(e);
                if (owner != null && !sp.canHarmPlayer(owner)) return true;
                new LostSouls(entry.getKey(), e, false);
                exchange(sp, hand, Items.GLASS_BOTTLE);
            }
            return true;
        }
        return false;
    }

    private static void exchange(ServerPlayer p, InteractionHand hand, Item replacement) {
        if (p.isCreative()) return;
        var stack = p.getItemInHand(hand);
        stack.shrink(1);
        var result = new ItemStack(replacement);
        if (stack.isEmpty()) p.setItemInHand(hand, result);
        else if (!p.getInventory().add(result)) Possessions.spill(p, result, p.position());
    }

    static boolean occupied(LivingEntity e) { return souls.containsKey(e); }
    static boolean absorb(LivingEntity entity, DamageSource source, float amount) {
        var s = souls.get(entity);
        if (s == null) return false;
        ServerPlayer owner = Spirits.owner(entity);
        if (source.getEntity() instanceof ServerPlayer attacker && owner != null && !attacker.canHarmPlayer(owner)) return true;
        if (source.getEntity() instanceof LivingEntity attacker) s.threat = attacker;
        s.health -= amount;
        if (s.health <= 0) release(entity);
        return true;
    }

    static void release(LivingEntity e) {
        var s = souls.remove(e);
        if (s == null) return;
        if (s.free) e.discard();
        else {
            HostControl.recover(e);
            Spirits.burst(e);
        }
    }

    static void slay(LivingEntity entity) { release(entity); }
    static void stop() { for (var e : List.copyOf(souls.keySet())) release(e); }
    static void tick() {
        for (var soul : List.copyOf(souls.values())) soul.step();
    }

    private void step() {
        if (!host.isAlive()) { release(host); return; }
        if (++age % 5 != 0) return;
        var level = (ServerLevel)host.level();
        if (free && age > 1200) { release(host); return; }
        if (threat != null && (!threat.isAlive() || threat.distanceToSqr(host) > 144)) threat = null;
        LivingEntity nearest = level.getEntitiesOfClass(LivingEntity.class, host.getBoundingBox().inflate(10), e ->
                e != host && e.isAlive() && !ghost(e) && !e.isSpectator() && !(e instanceof Player p && p.isCreative())
                && (free ? HostControl.available(e) && !Spirits.occupied(e) && !e.typeHolder().is(EntityTypeTags.UNDEAD)
                         : host.hasLineOfSight(e))).stream().min(Comparator.comparingDouble(host::distanceToSqr)).orElse(null);
        var goal = nature == Nature.NEUTRAL && !free ? threat : nearest;
        if (goal == null || !free && nature == Nature.KIND) {
            if (age % 40 == 5) heading = new Vec3(host.getRandom().nextDouble() - 0.5, 0,
                    host.getRandom().nextDouble() - 0.5).normalize().scale(0.14);
        } else {
            var diff = goal.position().subtract(host.position());
            if (free && diff.lengthSqr() <= 2.25) {
                release(host);
                new LostSouls(nature, goal, false);
                return;
            }
            heading = free ? diff.normalize().scale(0.23) :
                    diff.horizontal().normalize().scale(nature == Nature.TIMID ? -0.35 : 0.28);
            if (!free && nature == Nature.TEASING && age % 40 == 0)
                host.playSound(net.minecraft.sounds.SoundEvents.ALLAY_AMBIENT_WITH_ITEM, 1, 1.3f);
            if (!free && (nature == Nature.ANGRY || nature == Nature.NEUTRAL)
                    && diff.lengthSqr() <= 4 && age % 20 == 0) {
                ServerPlayer owner = Spirits.owner(host);
                if (!(goal instanceof ServerPlayer victim) || owner == null || owner.canHarmPlayer(victim))
                    goal.hurtServer(level, host.damageSources().mobAttack(host), host.getMainHandItem().isEmpty() ? 3 : 6);
            }
        }
        double dy = free ? heading.y : host.horizontalCollision && host.onGround() ? 0.42 : host.getDeltaMovement().y;
        host.setDeltaMovement(heading.x, dy, heading.z);
        host.setYRot((float)Math.toDegrees(Math.atan2(-heading.x, heading.z)));
        host.setYHeadRot(host.getYRot());
    }
}
