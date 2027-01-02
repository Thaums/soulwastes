package dev.thaums.soulwastes;

import dev.thaums.soulwastes.mixin.MusicVolume;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.Musics;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/** Keep the interrupted song running on its own channel. No changes to the
 * user's volume settings, biome volume or unrelated sounds on the music bus. */
public final class WardMusic {
    private static final int TICKS=40;
    private SoundInstance background, boss;
    private float original;
    private int progress, retry;

    public static boolean inside(Player player) {
        var ward=player.getAttached(SoulWastes.NEARBY_WARD);
        return player.isAlive() && ward!=null && ward.contains(player.blockPosition());
    }

    public SoundInstance current() { return boss!=null ? boss : background; }

    private static SimpleSoundInstance silent(Identifier song) {
        // Music may start silently. Set the gain before the audio thread sees it.
        return new SimpleSoundInstance(song,SoundSource.MUSIC,0,1,
                SoundInstance.createUnseededRandom(),false,0,SoundInstance.Attenuation.NONE,0,0,0,true);
    }

    public boolean tick(SoundManager sounds,SoundInstance playing,boolean inside) {
        if (!inside) retry=0;
        if (retry>0) { retry--; return false; }
        if (boss==null) {
            if (!inside || playing!=null && !(playing instanceof MusicVolume)) return false;
            var track=Musics.END_BOSS.sound().value().location();
            if (playing!=null && playing.getIdentifier().equals(track)) return false;
            background=playing!=null && sounds.isActive(playing) ? playing : null;
            original=background==null ? 1 : ((MusicVolume)background).soulwastes$gain();
            boss=silent(track);
            if (sounds.play(boss)==SoundEngine.PlayResult.NOT_STARTED) {
                background=boss=null;
                retry=100;
                return false;
            }
        } else if (!sounds.isActive(boss)) {
            if (inside) {
                boss=silent(boss.getIdentifier());
                if (sounds.play(boss)!=SoundEngine.PlayResult.NOT_STARTED) {
                    ((MusicVolume)boss).soulwastes$gain((float)Math.sin(Math.PI*.5*progress/TICKS));
                    sounds.refreshCategoryVolume(SoundSource.MUSIC);
                    return true;
                }
                retry=100;
            }
            progress=0;
            inside=false;
        }

        int old=progress;
        progress=Math.clamp(progress+(inside ? 1 : -1),0,TICKS);
        if (progress==old && inside) return true;
        // A long visit can outlast the previous track. In that case bring
        // back its music event, still starting at zero, on the way out.
        if (!inside && background!=null && !sounds.isActive(background)) {
            background=silent(background.getIdentifier());
            if (sounds.play(background)==SoundEngine.PlayResult.NOT_STARTED) background=null;
        }
        double angle=Math.PI*.5*progress/TICKS;
        if (background!=null) ((MusicVolume)background).soulwastes$gain(
                progress==TICKS ? 0 : original*(float)Math.cos(angle));
        ((MusicVolume)boss).soulwastes$gain((float)Math.sin(angle));
        sounds.refreshCategoryVolume(SoundSource.MUSIC);
        if (progress==0) {
            sounds.stop(boss);
            boss=null;
        }
        return true;
    }

    public void reset(SoundManager sounds) {
        if (boss!=null) {
            sounds.stop(boss);
            if (background!=null) sounds.stop(background);
        }
        boss=background=null;
        progress=retry=0;
    }
}
