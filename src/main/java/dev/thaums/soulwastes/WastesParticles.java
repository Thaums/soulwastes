package dev.thaums.soulwastes;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;

public final class WastesParticles {
    // Return true only when the Ward replaces the whole biome particle list.
    public static boolean sample(ClientLevel level,BlockPos pos,RandomSource random) {
        var player=Minecraft.getInstance().player;
        var ward=player==null ? null : player.getAttached(SoulWastes.NEARBY_WARD);
        if (ward!=null && ward.contains(pos)) {
            if (random.nextInt(260)==0 && level.isEmptyBlock(pos))
                level.addParticle(SoulWastes.ECTOPLASM,pos.getX()+random.nextDouble(),
                        pos.getY()+random.nextDouble(),pos.getZ()+random.nextDouble(),0,0,0);
            return true;
        }

        // Reuse vanilla's near and far samples. Only inspect terrain on a hit.
        if (random.nextInt(160)!=0 || !level.isEmptyBlock(pos)) return false;
        var ground=pos.below();
        var state=level.getBlockState(ground);
        if (!(state.is(Blocks.SOUL_SAND) || state.is(Blocks.SOUL_SOIL)
                || state.is(SoulBlocks.SAND) || state.is(SoulBlocks.SANDSTONE))) return false;
        if (!level.getBiome(ground).is(SoulTerrain.BIOME)) return false;

        // Soul sand's surface is lower than the top of its block.
        double y=ground.getY()+state.getCollisionShape(level,ground).max(Direction.Axis.Y);
        level.addParticle(ParticleTypes.SOUL,ground.getX()+.15+.7*random.nextDouble(),y+.06,
                ground.getZ()+.15+.7*random.nextDouble(),(random.nextDouble()-.5)*.018,
                .055+random.nextDouble()*.045,(random.nextDouble()-.5)*.018);
        return false;
    }
}
