package dev.thaums.soulwastes;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

import static dev.thaums.soulwastes.LostSouls.Nature;
import static dev.thaums.soulwastes.SoulWastes.*;

final class LostSoul extends PathfinderMob {
    static final int SCARE = 5, FADE = 6, PASSING = 7;
    static final AttachmentType<Long> SCARED_UNTIL = AttachmentRegistry.createPersistent(id("scared_until"), Codec.LONG);
    private Nature nature;
    private int lived, scare, grace;
    boolean ejected;
    private ServerPlayer victim;
    private Vec3 roam, orbit;
    private BlockPos restingPlace, hidingPlace;
    private int revisit, hideAgain;
    final FlightSteering steering=new FlightSteering();
    final RemainsGuide guide = new RemainsGuide(this);
    private LivingEntity danger, body;

    LostSoul(EntityType<? extends LostSoul> type, Level level) {
        super(type, level);
        setNoGravity(true);
        if (!level.isClientSide()) setNature(Nature.values()[random.nextInt(Nature.values().length)]);
    }

    void setNature(Nature n) {
        nature = n;
        setAttached(WastesMobs.POSE, n.ordinal());
    }

    Nature nature() { return nature; }

    static LostSoul spawn(ServerLevel level, Vec3 pos, Nature nature, boolean permanent) {
        var soul = WastesMobs.SOUL.create(level, EntitySpawnReason.TRIGGERED);
        if (soul == null) return null;
        soul.setNature(nature);
        soul.setPos(pos);
        soul.grace = 100;
        if (permanent) soul.setPersistenceRequired();
        return level.addFreshEntity(soul) ? soul : null;
    }

    @Override public boolean checkSpawnRules(LevelAccessor level, EntitySpawnReason reason) {
        return WastesMobs.aboveFloor(level, blockPosition());
    }

    private record Group(Nature nature) implements SpawnGroupData {}

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                                  EntitySpawnReason reason, SpawnGroupData data) {
        super.finalizeSpawn(level, difficulty, reason, data);
        if (data instanceof Group group && group.nature == Nature.TEASING) setNature(group.nature);
        return data != null ? data : new Group(nature);
    }

    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isInWall() { return false; }

    @Override public boolean onClimbable() { return false; }
    @Override protected void checkFallDamage(boolean grounded, BlockState surface, BlockPos pos) {
        // Downward flight still accumulates fall distance with gravity disabled.
        resetFallDistance();
    }

    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("SoulNature", nature.ordinal());
        out.putInt("Lived", lived);
        guide.save(out);
    }

    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        setNature(Nature.values()[Math.clamp(in.getIntOr("SoulNature", 1), 0, Nature.values().length - 1)]);
        lived = in.getIntOr("Lived", 0);
        guide.load(in);
        setInvisible(false);
        setNoGravity(true);
    }

    private void scan(ServerLevel level, ServerPlayer nearby) {
        danger = level.getEntitiesOfClass(Ripper.class, getBoundingBox().inflate(10),
                        r -> r.isAlive() && (!(r instanceof Collector c) || c.infested()))
                .stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if (danger == null && nearby != null && (nature == Nature.TIMID ||
                (nearby.isHolding(SCYTHE) || nearby.isHolding(Regalia.SCYTHE)))) danger = nearby;
        body = null;
        if (grace == 0 && danger == null) {
            body = level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(8),
                    e -> (form(e) == BODY || e instanceof Draugr || e.hasAttached(EMPTY)) && HostControl.vacant(e)
                            && hasLineOfSight(e)).stream()
                    .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        }
        if (nature == Nature.TEASING && nearby == null) {
            var group = level.getEntitiesOfClass(LostSoul.class, getBoundingBox().inflate(6),
                    e -> e.nature == Nature.TEASING);
            if (group.size() > 1) orbit = group.stream().map(Entity::position).reduce(Vec3.ZERO, Vec3::add).scale(1.0 / group.size());
            else orbit = null;
        }
    }

    private boolean spook(ServerLevel level, ServerPlayer player) {
        if (scare == 0) {
            if (player == null || distanceToSqr(player) > 16 ||
                    player.getAttachedOrElse(SCARED_UNTIL, 0L) > level.getGameTime() || !hasLineOfSight(player)) return false;
            player.setAttached(SCARED_UNTIL, level.getGameTime() + 6000);
            victim = player;
            scare = 35;
            setAttached(WastesMobs.POSE, FADE);
        }
        if (--scare == 0 || !victim.isAlive() || victim.level() != level || distanceToSqr(victim) > 144) {
            victim = null;
            scare = 0;
            setInvisible(false);
            setNature(nature);
            return false;
        }
        if (scare == 28) setInvisible(true);
        if (scare <= 14) {
            if (scare == 14) {
                setInvisible(false);
                setAttached(WastesMobs.POSE, SCARE);
                playSound(SoundEvents.ENDERMAN_SCREAM, 0.65f, 1.5f);
            }
            Vec3 jump = victim.getEyePosition().add(victim.getLookAngle().scale(0.88)).add(0, -0.46, 0);
            if (level.noCollision(this, getBoundingBox().move(jump.subtract(position())))) setPos(jump);
            WastesMobs.face(this, victim.position().subtract(position()));
        }
        setDeltaMovement(Vec3.ZERO);
        return true;
    }

    @Override protected void customServerAiStep(ServerLevel level) {
        if (++lived >= 12000 && !isPersistenceRequired() && !hasCustomName()) { discard(); return; }
        if (grace > 0) grace--;
        var nearby = level.players().stream().filter(p -> !p.isSpectator() && p.isAlive() && distanceToSqr(p) < 81)
                .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if (nature == Nature.KIND && guide.moving()) { guide.tick(level, nearby); return; }
        if (lived % 5 == 1) scan(level, nearby);
        if (nature == Nature.ANGRY && (scare > 0 || danger == null && body == null) && spook(level, nearby)) return;
        boolean fleeing = danger != null && danger.isAlive() && danger.level() == level;
        noPhysics = fleeing || noPhysics && !level.noCollision(this, getBoundingBox());
        if (fleeing) {
            if (nature==Nature.TIMID) {
                if (lived>=hideAgain) {
                    hideAgain=lived+30;
                    hidingPlace=Graves.find(level,this,true);
                }
                if (hidingPlace!=null && Graves.remains(level,hidingPlace)
                        && hidingPlace.distToCenterSqr(danger.position())>2.25) {
                    WastesMobs.fly(this,Graves.hover(level,hidingPlace),0.22);
                    return;
                }
            }
            WastesMobs.fly(this, position().add(position().subtract(danger.getEyePosition()).normalize().add(0, 0.18, 0)), 0.26);
            if (nature == Nature.TIMID && lived % 50 == 1) playSound(SoundEvents.ALLAY_HURT, 0.5f, 0.65f);
            return;
        }
        if (body != null && HostControl.vacant(body)) {
            if (distanceToSqr(body) < 2.25 && hasLineOfSight(body)) {
                LostSouls.invade(this, body);
                return;
            }
            WastesMobs.fly(this, body.position().add(0, 0.6, 0), 0.21);
            return;
        }
        if (nature == Nature.KIND && guide.tick(level, nearby)) return;
        if (nature == Nature.TEASING && (nearby != null || orbit != null)) {
            double t = level.getGameTime() * 0.108 + getId() * 2.4;
            var center = nearby == null ? orbit : nearby.getEyePosition().add(0, -0.4, 0);
            WastesMobs.fly(this, center.add(1.45 * Math.cos(t), 0.23 * Math.sin(t * 2), 1.45 * Math.sin(t)), 0.31);
            WastesMobs.face(this, center.subtract(position()));
            if ((lived + getId()) % 48 == 1) playSound(SoundEvents.ALLAY_AMBIENT_WITH_ITEM, 0.5f, 1.65f);
            return;
        }
        if (lived>=revisit) {
            revisit=lived+70+random.nextInt(40);
            if (restingPlace==null || !Graves.remains(level,restingPlace)
                    || restingPlace.distToCenterSqr(position())>100)
                restingPlace=Graves.find(level,this,false);
        }
        if (restingPlace!=null && Graves.remains(level,restingPlace) && (lived+getId())%240<160) {
            var goal=Graves.hover(level,restingPlace);
            WastesMobs.fly(this,goal.add(0,0.065*Math.sin(lived*0.1),0),0.09);
            return;
        }
        if (roam == null || lived % 50 == 0 || horizontalCollision || verticalCollision)
            roam = FlightSteering.wander(this,4,2);
        WastesMobs.fly(this, roam, 0.067);
    }
}
