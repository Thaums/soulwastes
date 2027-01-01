package dev.thaums.soulwastes;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

// A body has its own key per separation, independent of either account. An
// absent pack means an invader holds the gear and XP in their vanilla save.
// A missing XP field identifies a pre-alpha.105 save.
record BodyStore(ResourceKey<Level> dimension, Vec3 point, float yaw, int slot,
                 Optional<ItemContainerContents> pack, Optional<BodyExperience> experience) {
    private static final Codec<BodyStore> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(BodyStore::dimension),
            Vec3.CODEC.fieldOf("point").forGetter(BodyStore::point),
            Codec.FLOAT.fieldOf("yaw").forGetter(BodyStore::yaw),
            Codec.intRange(0, 8).fieldOf("slot").forGetter(BodyStore::slot),
            ItemContainerContents.CODEC.optionalFieldOf("pack").forGetter(BodyStore::pack),
            BodyExperience.CODEC.optionalFieldOf("experience").forGetter(BodyStore::experience)
    ).apply(i, BodyStore::new));

    private static final AttachmentType<Map<String, BodyStore>> BODIES = AttachmentRegistry.createPersistent(
            SoulWastes.id("bodies"), Codec.unboundedMap(Codec.STRING, CODEC));

    static void register() { /* initialize BODIES during mod startup */ }

    static BodyStore at(Entity e, int slot, ItemContainerContents pack, BodyExperience xp) {
        return new BodyStore(e.level().dimension(), e.position(), e.getYRot(), slot, Optional.ofNullable(pack), Optional.of(xp));
    }

    BodyStore update(Entity e, ItemContainerContents items) {
        return new BodyStore(e.level().dimension(), e.position(), e.getYRot(), slot, Optional.of(items), experience);
    }

    BodyStore withExperience(BodyExperience xp) {
        return new BodyStore(dimension, point, yaw, slot, pack, Optional.of(xp));
    }

    static BodyStore get(ServerPlayer p, String key) {
        return p.level().getServer().overworld().getAttachedOrElse(BODIES, Map.of()).get(key);
    }

    static void put(ServerPlayer p, String key, BodyStore state) {
        var world = p.level().getServer().overworld();
        var bodies = new HashMap<>(world.getAttachedOrElse(BODIES, Map.of()));
        if (state == null) bodies.remove(key);
        else bodies.put(key, state);
        world.setAttached(BODIES, Map.copyOf(bodies));
    }
}
