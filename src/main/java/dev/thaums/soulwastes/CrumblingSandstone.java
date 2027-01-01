package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** A patch shares one pressure clock. Crossing a seam counts as the same footfall. */
final class CrumblingSandstone extends Block {
    // 0 intact, 1 armed, 2..11 the one tile timing two-tick intervals under load.
    static final IntegerProperty STRESS=IntegerProperty.create("stress",0,11);

    CrumblingSandstone(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(STRESS,0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(STRESS);
    }

    private Set<BlockPos> patch(ServerLevel level,BlockPos start) {
        var seen=new HashSet<BlockPos>();
        var queue=new ArrayDeque<BlockPos>();
        seen.add(start.immutable());
        queue.add(start);
        // Worldgen patches fit in 3x3. Bound work for player-built floors.
        while (!queue.isEmpty()) {
            var p=queue.remove();
            for (var d : Direction.Plane.HORIZONTAL) {
                var next=p.relative(d);
                if (seen.size()<256 && !seen.contains(next) && level.hasChunkAt(next)
                        && level.getBlockState(next).is(this)) {
                    seen.add(next);
                    queue.add(next);
                }
            }
        }
        return seen;
    }

    private static boolean weight(Player p) {
        return p.isAlive() && p.onGround() && !p.isSpectator() && !SoulWastes.ghost(p);
    }

    @Override public void stepOn(Level level,BlockPos pos,BlockState state,Entity entity) {
        if (!(level instanceof ServerLevel server) || !(entity instanceof Player p) || !weight(p)
                || !server.getBlockState(pos).is(this)) return;
        var tiles=patch(server,pos);
        boolean cracked=false;
        for (var tile : tiles) {
            int stress=server.getBlockState(tile).getValue(STRESS);
            if (stress>1) return;
            if (stress==1) cracked=true;
        }
        change(server,pos,tiles,cracked);
    }

    private void change(ServerLevel level,BlockPos origin,Set<BlockPos> tiles,boolean collapse) {
        for (var p : tiles) {
            if (collapse) level.removeBlock(p,false);
            else level.setBlock(p,defaultBlockState().setValue(STRESS,p.equals(origin) ? 2 : 1),UPDATE_CLIENTS);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,SoulBlocks.SANDSTONE.defaultBlockState()),
                    p.getX()+.5,p.getY()+1.04,p.getZ()+.5,collapse ? 18 : 6,.31,.06,.31,.055);
        }
        level.playSound(null,origin,collapse ? SoundEvents.POINTED_DRIPSTONE_LAND : SoundEvents.ARMOR_STAND_BREAK,
                SoundSource.BLOCKS,collapse ? 1.1f : .9f,collapse ? .68f : 1.25f);
        if (!collapse) level.scheduleTick(origin,this,2);
    }

    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        int stress=state.getValue(STRESS);
        if (stress<2) return;
        var tiles=patch(level,pos);
        for (var tile : tiles) {
            var feet=new AABB(tile.above()).setMaxY(tile.getY()+1.08);
            if (level.getEntitiesOfClass(Player.class,feet,CrumblingSandstone::weight).isEmpty()) continue;
            if (stress==11) change(level,pos,tiles,true);
            else {
                level.setBlock(pos,state.setValue(STRESS,stress+1),UPDATE_CLIENTS);
                level.scheduleTick(pos,this,2);
            }
            return;
        }
        level.setBlock(pos,state.setValue(STRESS,1),UPDATE_CLIENTS);
    }
}
