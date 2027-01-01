package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

final class QueenEffects {
    static final int SLUMP=36, FLARE=54, BURST=110, END=BURST+5;
    static final float BURST_HEIGHT=3;

    static float fractureProgress(float age) {
        if (age<=0) return 0;
        // The mask tops out at 233/255. Open the first cracks and four rays
        // on impact, then let the light build faster as the struggle subsides.
        float t=Math.min(age/BURST,1);
        return .125f+t*(.175f+.7f*t);
    }

    // Draw in the mural's plane, wherever on the nine panels the seal was used.
    static void unseal(ServerLevel level, BlockPos center, Direction out) {
        var c=Vec3.atCenterOf(center);
        var across=out.getCounterClockWise();
        for (int i=0;i<48;i++) {
            double angle=i*Math.PI/24;
            double u=Math.cos(angle), v=Math.sin(angle);
            double x=u*across.getStepX(), z=u*across.getStepZ();
            level.sendParticles(i%3==0 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.END_ROD,
                    c.x+x*1.32,c.y+v*1.32,c.z+z*1.32,0,x*.045,v*.045,z*.045,1);
            if (i%4==0) level.sendParticles(ParticleTypes.SOUL,c.x+x,c.y+v,c.z+z,0,
                    -.05*x,.09,-.05*z,1);
        }
        level.sendParticles(ParticleTypes.ENCHANT,c.x,c.y,c.z,54,1.35,1.35,1.35,.7);
        level.sendParticles(ParticleTypes.GLOW,c.x,c.y,c.z,26,.56,.6,.56,.15);
        level.playSound(null,center,Regalia.COMMAND,SoundSource.BLOCKS,1,.65f);
        level.playSound(null,center,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,1.4f,.65f);
    }

    static void death(RipperQueen queen, int age) {
        var level=queen.level();
        if (level instanceof ServerLevel server) {
            if (age==1 || age==FLARE || age==82)
                queen.playSound(SoundEvents.SCULK_CATALYST_BLOOM,1.2f,age==1 ? .78f : .46f+age*.009f);
            if (age==BURST) {
                queen.playSound(SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(),2,.66f);
                queen.playSound(SoundEvents.SOUL_ESCAPE.value(),1.8f,1.24f);
                server.sendParticles(ParticleTypes.SOUL,queen.getX(),queen.getY()+BURST_HEIGHT,queen.getZ(),32,.36,.36,.36,.26);
                server.sendParticles(ParticleTypes.END_ROD,queen.getX(),queen.getY()+BURST_HEIGHT,queen.getZ(),65,.18,.18,.18,.24);
            }
            return;
        }
        // Generate the moving strands locally, without streaming per-particle packets.
        double x=queen.getX(), y=queen.getY(), z=queen.getZ();
        if (age>0 && age<BURST) {
            // tickDeath starts at one. Emit every strand on the first tick.
            int elapsed=age-1;
            double t=elapsed/(double)(BURST-1);
            double radius=(1.35+Math.sin(Math.PI*t))*(1-t*t*t);
            for (int i=0;i<3;i++) {
                double a=i*Math.PI*2/3+t*(7+8*t);
                double dx=radius*Math.cos(a), dz=radius*Math.sin(a);
                double h=.5+2.5*t+Math.sin(a*1.8)*.6*(1-t);
                if (elapsed%2==0) level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,x+dx,y+h,z+dz,-.025*dx,.03,-.025*dz);
                if (elapsed%5==0) level.addParticle(ParticleTypes.END_ROD,x+dx,y+h,z+dz,-.035*dz,.064,.035*dx);
            }
            if (elapsed%2==0) level.addParticle(ParticleTypes.SOUL,x,y+BURST_HEIGHT,z,
                    .12*Math.cos(age),.14,.12*Math.sin(age));
        } else if (age==BURST) {
            for (int i=0;i<48;i++) {
                double a=i*Math.PI/24;
                level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,x,y+BURST_HEIGHT,z,.42*Math.cos(a),.015,.42*Math.sin(a));
            }
        }
    }
}
