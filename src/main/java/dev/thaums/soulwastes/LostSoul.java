package dev.thaums.soulwastes;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

import static dev.thaums.soulwastes.LostSouls.Nature;
import static dev.thaums.soulwastes.SoulWastes.*;

final class LostSoul extends PathfinderMob {
    static final int SCARE = 5, FADE = 6;
    static final AttachmentType<Long> SCARED_UNTIL = AttachmentRegistry.createPersistent(id("scared_until"), Codec.LONG);
    private Nature nature;
    private int lived, scare, grace;
    private ServerPlayer victim;
    private Vec3 roam, guide, orbit;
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

    static boolean spawn(ServerLevel level, Vec3 pos, Nature nature, boolean permanent) {
        var soul = WastesMobs.SOUL.create(level, EntitySpawnReason.TRIGGERED);
        if (soul == null) return false;
        soul.setNature(nature);
        soul.setPos(pos);
        soul.grace = 100;
        if (permanent) soul.setPersistenceRequired();
        return level.addFreshEntity(soul);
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

    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("SoulNature", nature.ordinal());
        out.putInt("Lived", lived);
    }

    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        setNature(Nature.values()[Math.clamp(in.getIntOr("SoulNature", 1), 0, Nature.values().length - 1)]);
        lived = in.getIntOr("Lived", 0);
        setInvisible(false);
        setNoGravity(true);
    }

    // Search already-loaded chunks only, including ordinary player-buried chests.
    private Vec3 treasure(ServerLevel level) {
        double best = 32 * 32;
        Vec3 found = null;
        var here = chunkPosition();
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            var chunk = level.getChunkSource().getChunkNow(here.x() + dx, here.z() + dz);
            if (chunk == null) continue;
            for (var pos : chunk.getBlockEntities().keySet()) {
                double d = pos.distToCenterSqr(position());
                if (d >= best) continue;
                var state = level.getBlockState(pos);
                if (state.is(SoulBlocks.CHEST) || state.is(Blocks.CHEST) && level.getBlockState(pos.above()).isSolid()) {
                    best = d;
                    var top = pos.above();
                    while (!level.isEmptyBlock(top) && top.getY() < pos.getY() + 5) top = top.above();
                    found = Vec3.atCenterOf(top);
                }
            }
        }
        return found;
    }

    private void scan(ServerLevel level, ServerPlayer nearby) {
        danger = level.getEntitiesOfClass(Ripper.class, getBoundingBox().inflate(10), Entity::isAlive)
                .stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if (danger == null && nearby != null && (nature == Nature.TIMID ||
                nearby.isHolding(SCYTHE))) danger = nearby;
        body = null;
        if (grace == 0 && danger == null) {
            body = level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(8),
                    e -> (form(e) == BODY || e.hasAttached(EMPTY)) && HostControl.available(e)
                            && !Spirits.occupied(e) && hasLineOfSight(e)).stream()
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
        if (lived % 5 == 1) scan(level, nearby);
        if (nature == Nature.ANGRY && (scare > 0 || danger == null && body == null) && spook(level, nearby)) return;
        boolean fleeing = danger != null && danger.isAlive() && danger.level() == level;
        noPhysics = fleeing || noPhysics && !level.noCollision(this, getBoundingBox());
        if (fleeing) {
            WastesMobs.fly(this, position().add(position().subtract(danger.getEyePosition()).normalize().add(0, 0.18, 0)), 0.26);
            if (nature == Nature.TIMID && lived % 50 == 1) playSound(SoundEvents.ALLAY_HURT, 0.5f, 0.65f);
            return;
        }
        if (body != null && body.isAlive() && !Spirits.occupied(body) && HostControl.available(body)) {
            if (distanceToSqr(body) < 2.25 && hasLineOfSight(body)) {
                LostSouls.invade(this, body);
                return;
            }
            WastesMobs.fly(this, body.position().add(0, 0.6, 0), 0.21);
            return;
        }
        if (nearby != null && nature == Nature.KIND) {
            if (lived % 60 == 1) guide = treasure(level);
            if (guide != null) {
                WastesMobs.fly(this, guide, distanceToSqr(nearby) < 49 ? 0.13 : 0.025);
                WastesMobs.face(this, nearby.position().subtract(position()));
                return;
            }
        }
        if (nature == Nature.TEASING && (nearby != null || orbit != null)) {
            double t = level.getGameTime() * 0.108 + getId() * 2.4;
            var center = nearby == null ? orbit : nearby.getEyePosition().add(0, -0.4, 0);
            WastesMobs.fly(this, center.add(1.45 * Math.cos(t), 0.23 * Math.sin(t * 2), 1.45 * Math.sin(t)), 0.31);
            WastesMobs.face(this, center.subtract(position()));
            if ((lived + getId()) % 48 == 1) playSound(SoundEvents.ALLAY_AMBIENT_WITH_ITEM, 0.5f, 1.65f);
            return;
        }
        if (roam == null || lived % 50 == 0 || horizontalCollision || verticalCollision)
            roam = position().add(random.nextInt(9) - 4, random.nextInt(5) - 2, random.nextInt(9) - 4);
        WastesMobs.fly(this, roam, 0.067);
    }
}
