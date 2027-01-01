package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/** Cosmetic swings use the same client clock as the arms, once per tick even
 * when off camera. Committed attacks have their own server-side sound. */
final class ClawSwish {
    private static final AttachmentType<Integer> NEXT=AttachmentRegistry.create(SoulWastes.id("client_next_swish"));

    static void tick(ClientLevel level) {
        var listener=Minecraft.getInstance().getCameraEntity();
        if (listener==null) return;
        float range=SoundEvents.PLAYER_ATTACK_SWEEP.getRange(1.0f);
        for (var r:level.getEntitiesOfClass(Ripper.class,listener.getBoundingBox().inflate(range),
                mob->mob.getAttachedOrElse(WastesMobs.POSE,Ripper.IDLE)==Ripper.RAGE)) {
            if (!r.isAlive() || r.isSilent() || r.isNoAi() || SoulWastes.incorporeal(r)
                    || r.distanceToSqr(listener)>range*range || r.tickCount<r.getAttachedOrElse(NEXT,0)) continue;
            int seed=r.getUUID().hashCode();
            float pitch, volume;
            if (r instanceof Regent q) {
                var move=Regent.Move.ALL[q.getAttachedOrElse(WastesMobs.ACTION,0)&15];
                float age=q.tickCount+(seed & 255);
                float force=move==Regent.Move.ROAR ? 1 : move==Regent.Move.REST && q.isAggressive()
                        ? q.pursuitWeight(1)*EliteRipperModel.chaseFury(age) : 0;
                if (force<.48f) continue;
                boolean outer=cuts(age,false,1) || cuts(age,false,-1);
                if (!outer && !cuts(age,true,1) && !cuts(age,true,-1)) continue;
                pitch=outer ? RipperSounds.REGENT_UPPER_PITCH : RipperSounds.REGENT_LOWER_PITCH;
                volume=.45f*force;
            } else if (r.getType()==WastesMobs.RIPPER) {
                float age=r.flight.rageAge(1);
                if (age<4 || !cuts(age,seed,true) && !cuts(age,seed,false)) continue;
                pitch=1.0f;
                volume=.34f;
            } else continue;
            // Treat nearly simultaneous cuts as one gust.
            r.setAttached(NEXT,r.tickCount+4);
            level.playLocalSound(r,SoundEvents.PLAYER_ATTACK_SWEEP,SoundSource.HOSTILE,volume,pitch);
        }
    }

    // The arm reaches forward on the rising half of its sine. Start the
    // sample just before the fastest part so the transient lands on it.
    private static boolean cuts(float age,boolean inner,int side) {
        return Math.sin(EliteRipperModel.beat(age,inner,side))<0
                && Math.sin(EliteRipperModel.beat(age+1,inner,side))>=0;
    }

    private static boolean cuts(float age,int seed,boolean left) {
        float offset=(seed & 255)*.02454f;
        float lead=(seed & 256)==0 ? 1 : -1;
        return Math.sin(RipperModel.armBeat(age,offset,RipperModel.beat(age,offset),lead,left))<0
                && Math.sin(RipperModel.armBeat(age+1,offset,RipperModel.beat(age+1,offset),lead,left))>=0;
    }

    static void pilot(Player p,Ripper body) {
        var swing=p.getCurrentSwing();
        if (swing==null || p.isSilent() || p.isSpectator() || p.hasAttached(WastesMobs.ACTION)
                || !p.getItemInHand(swing.hand()).isEmpty() || p.getSwingAnimation(0)!=0
                || p.getSwingAnimation(1)<=0) return;
        p.level().playLocalSound(p,SoundEvents.PLAYER_ATTACK_SWEEP,SoundSource.PLAYERS,.48f,
                body instanceof Regent ? RipperSounds.REGENT_UPPER_PITCH : 1.0f);
    }
}
