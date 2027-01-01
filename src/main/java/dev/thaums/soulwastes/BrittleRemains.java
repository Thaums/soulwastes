package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

/** Only a deliberate Silk Touch harvest leaves these bones intact. */
final class BrittleRemains extends FuneraryStone {
    BrittleRemains(Properties p,int inset) {
        super(p.noCollision().strength(.4f),inset,7);
    }

    private void crumble(Level level,BlockPos pos) {
        if (!(level instanceof ServerLevel server)) return;
        var state=server.getBlockState(pos);
        if (!state.is(this) || !server.removeBlock(pos,false)) return;
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,state),
                pos.getX()+.5,pos.getY()+.2,pos.getZ()+.5,18,.19,.09,.19,.04);
        server.sendParticles(ParticleTypes.POOF,pos.getX()+.5,pos.getY()+.2,pos.getZ()+.5,5,.18,.06,.18,.02);
        server.playSound(null,pos,SoundEvents.ARMOR_STAND_BREAK,SoundSource.BLOCKS,.65f,.72f);
    }

    @Override protected void attack(BlockState state,Level level,BlockPos pos,Player player) {
        if (level instanceof ServerLevel && !player.isSpectator() && EnchantmentHelper.getItemEnchantmentLevel(
                level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH),
                player.getMainHandItem())==0) crumble(level,pos);
    }

    @Override public BlockState playerWillDestroy(Level level,BlockPos pos,BlockState state,Player player) {
        // Instant mining can skip attack(). Loot also checks the tool independently.
        attack(state,level,pos,player);
        return state;
    }

    @Override protected VoxelShape getEntityInsideCollisionShape(BlockState state,BlockGetter level,BlockPos pos,Entity entity) {
        return state.getShape(level,pos);
    }

    @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext ctx) {
        return ctx instanceof EntityCollisionContext contact && contact.getEntity() instanceof Projectile
                ? state.getShape(level,pos) : Shapes.empty();
    }

    @Override protected void onProjectileHit(Level level,BlockState state,BlockHitResult hit,Projectile shot) {
        crumble(level,hit.getBlockPos());
    }

    @Override protected void entityInside(BlockState state,Level level,BlockPos pos,Entity entity,
                                           InsideBlockEffectApplier effects,boolean moving) {
        if (entity instanceof LivingEntity && entity.onGround() && !entity.isSpectator() && !SoulWastes.ghost(entity)
                && !(entity instanceof LostSoul || entity instanceof SoulLarva)
                && !(entity instanceof SpoulGhoul ghoul && ghoul.getAttachedOrElse(WastesMobs.POSE,0)==SpoulGhoul.DORMANT)
                && !(entity instanceof Draugr d && d.posture()!=Draugr.ACTIVE)) crumble(level,pos);
    }
}
