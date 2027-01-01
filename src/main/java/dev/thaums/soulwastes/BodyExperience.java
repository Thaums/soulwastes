package dev.thaums.soulwastes;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.protocol.game.ClientboundSetExperiencePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

import static dev.thaums.soulwastes.SoulWastes.BODY_XP;

// The occupied body uses the player's vanilla fields. Enchanting and /xp can
// change level and progress independently of totalExperience, so keep all three.
record BodyExperience(int level, float progress, int total) {
    static final BodyExperience EMPTY = new BodyExperience(0, 0, 0);
    static final Codec<BodyExperience> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("level").forGetter(BodyExperience::level),
            Codec.FLOAT.fieldOf("progress").forGetter(BodyExperience::progress),
            Codec.INT.fieldOf("total").forGetter(BodyExperience::total)
    ).apply(i, BodyExperience::new));

    static BodyExperience take(ServerPlayer p) {
        var xp = new BodyExperience(p.experienceLevel, p.experienceProgress, p.totalExperience);
        EMPTY.apply(p);
        return xp;
    }

    void apply(ServerPlayer p) {
        if (p.experienceLevel == level && p.experienceProgress == progress && p.totalExperience == total) return;
        p.experienceLevel = level;
        p.experienceProgress = progress;
        p.totalExperience = total;
        // Vanilla's packet cache only compares totals, which may be identical.
        p.connection.send(new ClientboundSetExperiencePacket(progress, total, level));
    }

    static void store(ServerPlayer p, LivingEntity body) {
        var xp = take(p);
        if (xp.equals(EMPTY)) body.removeAttached(BODY_XP);
        else {
            body.setAttached(BODY_XP, xp);
            if (body instanceof Mob mob) mob.setPersistenceRequired();
        }
    }

    static void load(ServerPlayer p, LivingEntity body) {
        var xp = body.removeAttached(BODY_XP);
        (xp == null ? EMPTY : xp).apply(p);
    }

    void onDeath(ServerPlayer p, ServerLevel world, Vec3 point) {
        if (p.level().getGameRules().get(GameRules.KEEP_INVENTORY)) apply(p);
        else drop(world, point);
    }

    void drop(ServerLevel world, Vec3 point) {
        // Match the player death reward at the body's position. The free
        // spirit has zero levels, so vanilla cannot pay it a second time.
        if (level > 0) ExperienceOrb.award(world, point, (int)Math.min(100, 7L * level));
    }
}
