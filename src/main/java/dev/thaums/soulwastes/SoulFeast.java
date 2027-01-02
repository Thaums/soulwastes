package dev.thaums.soulwastes;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** A feeding begins on consumption, never when a host is emptied. */
final class SoulFeast {
    static final int DURATION=48;

    static boolean feeds(LivingEntity hunter) {
        var type=hunter.getAttachedOrElse(SoulWastes.HOST,hunter.getType());
        return type==WastesMobs.RIPPER || type==WastesMobs.REGENT;
    }

    static void eaten(LivingEntity hunter, Vec3 center) {
        if (!(hunter.level() instanceof ServerLevel level) || !feeds(hunter)) return;
        level.sendParticles(SoulWastes.ECTOPLASM,center.x,center.y,center.z,
                38,.13,.17,.13,.115);
        hunter.setAttached(WastesMobs.FEEDING,(int)level.getGameTime());
    }

    static void expire(LivingEntity hunter) {
        var start=hunter.getAttached(WastesMobs.FEEDING);
        if (start!=null && (int)hunter.level().getGameTime()-start>=DURATION)
            hunter.removeAttached(WastesMobs.FEEDING);
    }
}
