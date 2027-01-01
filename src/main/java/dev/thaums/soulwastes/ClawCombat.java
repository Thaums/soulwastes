package dev.thaums.soulwastes;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.ClipContext;

/** One windup per possessed body. The client only asks to start an attack. */
final class ClawCombat {
    private static final double REACH = 3.25;
    private static final Identifier MELEE = SoulWastes.id("possession");
    private LivingEntity victim;
    private int remaining;

    // Keep the Ripper's unarmed damage without multiplying a held weapon's damage.
    void melee(ServerPlayer p, LivingEntity host) {
        var attack = p.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attack == null) return;
        if (!p.getMainHandItem().isEmpty()) attack.removeModifier(MELEE);
        else if (attack.getModifier(MELEE) == null)
            attack.addOrUpdateTransientModifier(new AttributeModifier(MELEE, host.getAttributeBaseValue(Attributes.ATTACK_DAMAGE)-1,
                    AttributeModifier.Operation.ADD_VALUE));
    }

    static void begin(ServerPlayer p) {
        var s = Spirits.of(p);
        if (s == null || s.host == null || s.host.claws == null || s.abilityDelay > 0
                || !p.isAlive() || p.isSpectator()) return;
        // Use the current aim, even when the player turned this tick. Clip
        // the ray to the first block before picking the nearest living target.
        var eye = p.getEyePosition();
        var ray = p.getLookAngle().scale(REACH);
        var end = p.level().clipIncludingBorder(new ClipContext(eye,eye.add(ray),ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,p)).getLocation();
        var target = ProjectileUtil.getEntityHitResult(p.level(),p,eye,end,
                p.getBoundingBox().expandTowards(ray).inflate(1),
                e -> e instanceof LivingEntity && e.isPickable() && !e.isSpectator(), 0);
        if (target == null || !(target.getEntity() instanceof LivingEntity e) || !canRip(p,e)) {
            p.sendOverlayMessage(Component.translatable("soulwastes.no_soul"));
            return;
        }
        var combat = s.host.claws;
        combat.victim = e;
        combat.animate(p, Regent.Move.GRASP);
        s.abilityDelay = Ripper.RIP_TICKS + Ripper.RIP_RECOVERY;
        p.playSound(RipperSounds.Cue.NOTICE.sound,1,.85f * (s.host.target instanceof Ripper r ? r.callPitch() : 1));
    }

    private static boolean canRip(ServerPlayer p, LivingEntity e) {
        if (p == e || !p.isAlive() || p.isSpectator() || !e.isAlive() || e.isInvulnerable()
                || p.level() != e.level() || !Ripper.hasSoul(e) || !p.hasLineOfSight(e)
                || e.getBoundingBox().distanceToSqr(p.getEyePosition()) > REACH*REACH) return false;
        if (e instanceof ServerPlayer && SoulWastes.ghost(e)) return false;
        var player = e instanceof ServerPlayer other ? other : Spirits.owner(e);
        return player == null || (p != player && p.level().getGameRules().get(GameRules.PVP)
                && WastesMobs.prey(player) && p.canHarmPlayer(player));
    }

    void sweep(ServerPlayer p) {
        // The existing sweep deals damage on use. Skip the AI windup.
        animate(p, Regent.Move.SWEEP);
        RipperSounds.swish(p,RipperSounds.REGENT_UPPER_PITCH);
    }

    private void animate(ServerPlayer p, Regent.Move move) {
        int skip = move == Regent.Move.SWEEP ? 18 : 0;
        remaining = move.duration - skip;
        int start = ((int)p.level().getGameTime() - skip) & 0xffffff;
        p.setAttached(WastesMobs.ACTION,(start << 4) | move.ordinal());
    }

    void tick(ServerPlayer p, LivingEntity host) {
        melee(p,host);
        if (remaining == 0) return;
        if (--remaining == 0) p.removeAttached(WastesMobs.ACTION);
        if (victim!=null && Regent.Move.GRASP.swingsAt(Regent.Move.GRASP.duration-remaining))
            RipperSounds.swish(p,host instanceof Regent ? RipperSounds.REGENT_LOWER_PITCH : 1.0f);
        if (victim == null || remaining != Regent.Move.GRASP.duration - Ripper.RIP_TICKS) return;
        var e = victim;
        victim = null;
        // Retain the original target. A dodge, cover or change of PvP rules
        // during the windup must not redirect the strike to another entity.
        if (!canRip(p,e) || p.getLookAngle().dot(e.getBoundingBox().getCenter().subtract(p.getEyePosition())) < 0) {
            p.sendOverlayMessage(Component.translatable("soulwastes.rip_missed"));
            return;
        }
        if (e instanceof ServerPlayer other) {
            var away = other.position().subtract(p.position());
            if (!Spirits.tearOut(other)) return;
            Phasing.launch(other,away);
        } else if (Ripper.consumeSoul(e)) {
            p.heal(4);
        } else return;
        p.playSound(RipperSounds.Cue.STRIKE.sound,1,host instanceof Regent ? .72f : 1);
    }
}
