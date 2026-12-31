package dev.thaums.soulwastes;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.*;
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
    private static final AttachmentType<String> INHABITANT = AttachmentRegistry.createPersistent(id("inhabitant"), Codec.STRING);
    final boolean pet;
    // A zero UUID denotes an independent hall larva in the existing larva save format.
    private static final UUID HALL=new UUID(0,0);
    private final UUID mother;
    private final MaggotPilot pilot;
    private static final String BROOD="larva:";
    int age;
    private int lastTravelTick;
    private float health = 12;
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
                        return InteractionResult.SUCCESS.heldItemTransformedTo(p.getItemInHand(ctx.getHand()));
                    }
                    return InteractionResult.SUCCESS;
                }

                @Override public InteractionResult use(Level level, Player p, InteractionHand hand) {
                    if (p instanceof ServerPlayer sp) {
                        if (!LostSoul.spawn(sp.level(), p.getEyePosition().add(p.getLookAngle()), n, true))
                            return InteractionResult.FAIL;
                        exchange(sp, hand, Items.GLASS_BOTTLE);
                        // ItemStack.use otherwise writes the spent stack back over the bottle.
                        return InteractionResult.SUCCESS.heldItemTransformedTo(sp.getItemInHand(hand));
                    }
                    return InteractionResult.SUCCESS;
                }
            }));
        }
    }

    private LostSouls(Nature nature, LivingEntity host, boolean pet) {
        this(nature,host,pet,null);
    }

    private LostSouls(Nature nature, LivingEntity host, boolean pet, UUID mother) {
        this.mother=mother;
        this.pilot=mother==null ? null : new MaggotPilot(host);
        if (host instanceof Draugr d) d.posture(Draugr.ACTIVE);
        this.nature = nature;
        this.host = host;
        this.lastTravelTick=host.tickCount;
        this.pet = pet;
        if (host instanceof SpoulGhoul ghoul) ghoul.onPossessed();
        if (!host.hasAttached(FLAGS)) HostControl.remember(host);
        if (form(host) != BODY) host.setAttached(INHABITANT, mother==null ? nature.name() : BROOD+mother);
        if (host instanceof Mob m) { m.setNoAi(true); m.setTarget(null); }
        host.setSilent(false);
        souls.put(host, this);
        Spirits.burst(host);
    }

    static boolean interact(Player p, InteractionHand hand, Entity target) {
        if (!(target instanceof LivingEntity e)) return false;
        var stack = p.getItemInHand(hand);
        if (stack.getItem() == Items.GLASS_BOTTLE && e instanceof LostSoul soul && soul.isAlive()) {
            if (p instanceof ServerPlayer sp) {
                if (soul.nature() == Nature.KIND && soul.guide.blocksCapture(sp)) return true;
                var bottle = bottles.get(soul.nature());
                if (p.isCreative()) sp.getInventory().add(new ItemStack(bottle));
                else exchange(sp, hand, bottle);
                Spirits.burst(soul);
                soul.discard();
            }
            return true;
        }
        for (var entry : bottles.entrySet()) {
            if (stack.getItem() != entry.getValue()) continue;
            if (p instanceof ServerPlayer sp && HostControl.vacant(e)) {
                ServerPlayer owner = Spirits.owner(e);
                if (owner != null && !sp.canHarmPlayer(owner)) return true;
                new LostSouls(entry.getKey(), e, true);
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

    // Unloading removes the live controller. Its saved claim lasts until release.
    // Player mannequins have only a live controller, never a saved inhabitant.
    static boolean occupied(LivingEntity e) {
        return souls.containsKey(e) || e.hasAttached(INHABITANT);
    }

    static void punch(ServerPlayer spirit, LivingEntity host) {
        if (!ghost(spirit) || !occupied(host) || !host.isAlive() || spirit.level()!=host.level()
                || spirit.distanceToSqr(host)>25 || !spirit.hasLineOfSight(host)) return;
        var owner=Spirits.owner(host);
        if (owner==null || owner==spirit || spirit.canHarmPlayer(owner)) release(host);
    }

    static boolean absorb(LivingEntity entity, DamageSource source, float amount) {
        var s = souls.get(entity);
        if (s == null) return false;
        ServerPlayer owner = Spirits.owner(entity);
        if (source.getEntity() instanceof ServerPlayer attacker && owner != null && !attacker.canHarmPlayer(owner)) return true;
        if (source.getEntity() instanceof LivingEntity attacker && attacker!=entity) s.threat = attacker;
        // A larva drives the physical host. Let vanilla apply armor, damage
        // immunity and death (or forward hits on a mannequin to its owner).
        // Only Lost Souls absorb blows with their own health.
        if (s.pilot != null) return false;
        s.health -= amount;
        if (s.health <= 0) release(entity);
        return true;
    }

    static void invade(LostSoul soul, LivingEntity host) {
        if (!soul.isAlive() || soul.level()!=host.level() || !HostControl.vacant(host)) return;
        new LostSouls(soul.nature(), host, soul.isPersistenceRequired());
        soul.discard();
    }

    static boolean brood(LivingEntity e) {
        var soul=souls.get(e);
        return soul!=null && soul.mother!=null;
    }

    static void invade(SoulLarva larva,LivingEntity host,UUID mother) {
        // Revalidate before changing host AI, equipment or the incumbent.
        if (!larva.isAlive() || larva.level()!=host.level() || !SoulLarva.vessel(host)) return;
        var s=new LostSouls(Nature.NEUTRAL,host,false,mother==null ? HALL : mother);
        s.threat=larva.enemy;
        larva.discard();
    }

    static void restore(LivingEntity e) {
        String saved = e.getAttached(INHABITANT);
        if (saved == null || souls.containsKey(e) || Spirits.physical(e)!=e) return;
        if (saved.startsWith(BROOD)) {
            try {
                new LostSouls(Nature.NEUTRAL,e,false,UUID.fromString(saved.substring(BROOD.length())));
            } catch (IllegalArgumentException invalid) {
                e.removeAttached(INHABITANT);
                HostControl.recover(e);
            }
            return;
        }
        for (var n : Nature.values()) {
            if (saved.equals(n.name())) {
                new LostSouls(n, e, true);
                return;
            }
        }
        // An unrecognized saved nature cannot reserve the host forever.
        e.removeAttached(INHABITANT);
        HostControl.recover(e);
    }

    private static LostSouls detach(LivingEntity e) {
        var s = souls.remove(e);
        if (s == null) return null;
        e.removeAttached(INHABITANT);
        if (s.pilot!=null) s.pilot.stop();
        if (e instanceof Draugr d && d.isAlive()) d.rest();
        HostControl.recover(e);
        Spirits.burst(e);
        return s;
    }

    static void consume(LivingEntity e) { detach(e); }

    static void release(LivingEntity e) {
        var s = detach(e);
        if (s==null || !(e.level() instanceof ServerLevel level)) return;
        if (s.mother!=null) SoulLarva.escape(level,e,s.mother.equals(HALL) ? null : s.mother,s.threat);
        else if (e.isAlive()) LostSoul.spawn(level,e.getEyePosition(),s.nature,s.pet);
    }

    static void unload(LivingEntity e) {
        var s = souls.remove(e);
        if (s != null && s.pilot != null) s.pilot.cancelAttack();
    }
    static void stop() { souls.clear(); }
    static void tick() {
        for (var soul : List.copyOf(souls.values())) soul.step();
    }

    private void step() {
        if (!host.isAlive()) { release(host); return; }
        // NoAI suspends vanilla travel as well as the host's goals. Simulate
        // the previous steering command only when the host itself ticked.
        // Mannequins already travel in LivingEntity.aiStep. Frozen mobs and
        // bodies outside the ticking distance must stay where they were.
        if (host.tickCount!=lastTravelTick) {
            lastTravelTick=host.tickCount;
            if (host instanceof Mob mob && mob.isNoAi() && !mob.isPassenger()) mob.travel(Vec3.ZERO);
        }
        age++;
        var level = (ServerLevel)host.level();
        if (pilot!=null) {
            if (!HALL.equals(mother)) {
                if (!(level.getEntity(mother) instanceof RipperQueen queen) || !queen.threatened()
                        || queen.distanceToSqr(host)>24*24) {
                    release(host);
                    return;
                }
                threat=queen.intruder();
            }
            threat=pilot.tick(level,threat,HALL.equals(mother));
            return;
        }
        if (age%5!=0) return;
        if (threat != null && (!threat.isAlive() || threat.distanceToSqr(host) > 144)) threat = null;
        LivingEntity goal = nature == Nature.NEUTRAL ? threat : level.getEntitiesOfClass(LivingEntity.class, host.getBoundingBox().inflate(10), e ->
                e != host && e.isAlive() && !ghost(e) && !e.isSpectator() && !(e instanceof Player p && p.isCreative())
                && !(e instanceof LostSoul) && host.hasLineOfSight(e)).stream().min(Comparator.comparingDouble(host::distanceToSqr)).orElse(null);
        if (goal == null || nature == Nature.KIND) {
            if (age % 40 == 5) heading = new Vec3(host.getRandom().nextDouble() - 0.5, 0,
                    host.getRandom().nextDouble() - 0.5).normalize().scale(0.14);
        } else {
            var diff = goal.position().subtract(host.position());
            double pace = host instanceof Draugr ? Draugr.PACE : nature == Nature.TIMID ? .35 : .28;
            heading = diff.horizontal().normalize().scale(nature == Nature.TIMID ? -pace : pace);
            if (nature == Nature.TEASING && age % 40 == 0)
                host.playSound(net.minecraft.sounds.SoundEvents.ALLAY_AMBIENT_WITH_ITEM, 1, 1.3f);
            if ((nature == Nature.ANGRY || nature == Nature.NEUTRAL)
                    && diff.lengthSqr() <= 4 && age % 20 == 0) {
                ServerPlayer owner = Spirits.owner(host);
                if (!(goal instanceof ServerPlayer victim) || owner == null || owner.canHarmPlayer(victim)) {
                    if (host instanceof Draugr) MaggotPilot.strike(level,host,goal);
                    else goal.hurtServer(level,host.damageSources().mobAttack(host),host.getMainHandItem().isEmpty() ? 3 : 6);
                }
            }
        }
        double dy = host.horizontalCollision && host.onGround() ? 0.42 : host.getDeltaMovement().y;
        host.setDeltaMovement(heading.x, dy, heading.z);
        host.setYRot((float)Math.toDegrees(Math.atan2(-heading.x, heading.z)));
        host.setYHeadRot(host.getYRot());
    }
}
