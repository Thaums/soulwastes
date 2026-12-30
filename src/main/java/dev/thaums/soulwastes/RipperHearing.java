package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.gameevent.*;
import net.minecraft.world.phys.Vec3;

/** Listen to server game events. Store only the last audible location, never
 * the entity that made the noise. An arrow landing can lure a guard away. */
final class RipperHearing implements GameEventListener {
    static final int RANGE = 16;
    private final Ripper mob;
    private final PositionSource ears;
    private Vec3 last;
    private long lastTick;
    private double attention;

    RipperHearing(Ripper mob) {
        this.mob = mob;
        ears = new EntityPositionSource(mob, 1.25f);
    }

    @Override public PositionSource getListenerSource() { return ears; }
    @Override public int getListenerRadius() { return mob instanceof Regent ? 26 : RANGE; }

    @Override public boolean handleGameEvent(ServerLevel level, Holder<GameEvent> event,
                                               GameEvent.Context context, Vec3 pos) {
        var source = context.sourceEntity();
        if (!mob.listening() || source instanceof Ripper || source instanceof LostSoul) return false;
        double volume = volume(event,source);
        if (volume==0) return false;
        if (mob instanceof Regent) volume*=1.55;
        if (source instanceof LivingEntity stepper && stepper.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(Regalia.MANTLE)
                && (event.is(GameEvent.STEP) || event.is(GameEvent.SWIM) || event.is(GameEvent.FLAP) || event.is(GameEvent.HIT_GROUND)))
            volume*=0.18;
        // Shots report the shooter at launch and the projectile at impact.
        // Ignore both before they can add to or redirect an existing trail.
        var actor = source instanceof Projectile shot ? shot.getOwner() : source;
        if (actor instanceof LivingEntity living && !Ripper.hasSoul(living)) return false;

        // Footfalls close together build suspicion. A single quiet step
        // fades, and noise in another part of the room starts a new trail.
        long now = level.getGameTime();
        if (last==null || last.distanceToSqr(pos)>36) attention = 0;
        else attention = Math.max(0,attention-(now-lastTick)*0.01);
        lastTick = now;
        last = pos;
        double distance = mob.position().distanceTo(pos);
        attention += volume * (1 - 0.5*Math.min(1,distance/getListenerRadius()));
        if (attention>=1) {
            attention = 0;
            mob.hearNoise(level,BlockPos.containing(pos));
        }
        return true;
    }

    private static double volume(Holder<GameEvent> event, Entity source) {
        if (event.is(GameEvent.STEP) || event.is(GameEvent.SWIM) || event.is(GameEvent.FLAP)) {
            if (source==null || source.isSilent() || SoulWastes.ghost(source)) return 0;
            if (source.isSteppingCarefully()) return 0.22;
            return source.isSprinting() ? 2 : 0.85;
        }
        if (event.is(GameEvent.EAT) || event.is(GameEvent.DRINK) || event.is(GameEvent.EQUIP)
                || event.is(GameEvent.BLOCK_OPEN) || event.is(GameEvent.BLOCK_CLOSE)) return 1.6;
        if (event.is(GameEvent.BLOCK_DESTROY) || event.is(GameEvent.BLOCK_PLACE)
                || event.is(GameEvent.CONTAINER_OPEN) || event.is(GameEvent.CONTAINER_CLOSE)
                || event.is(GameEvent.PROJECTILE_SHOOT) || event.is(GameEvent.PROJECTILE_LAND)
                || event.is(GameEvent.ENTITY_DAMAGE) || event.is(GameEvent.ENTITY_DIE)
                || event.is(GameEvent.EXPLODE) || event.is(GameEvent.HIT_GROUND)
                || event.is(GameEvent.SPLASH) || event.is(GameEvent.ELYTRA_GLIDE)
                || event.is(GameEvent.INSTRUMENT_PLAY) || event.is(GameEvent.NOTE_BLOCK_PLAY)) return 2;
        return 0;
    }
}
