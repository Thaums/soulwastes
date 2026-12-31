package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.*;

import java.util.Comparator;
import java.util.Map;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;

/** Facing points away from the stone. Only the sac, not its trailing slime,
 * can be struck or brushed. The block entity has no ticker. */
public final class PhantasmalEgg extends Block implements EntityBlock {
    private static final Map<Direction,VoxelShape> SHELL=Shapes.rotateAll(box(4,4,5,12,12,15));

    PhantasmalEgg(Properties props) {
        super(props.noCollision().noOcclusion().dynamicShape().noLootTable().strength(.15f)
                .pushReaction(PushReaction.POPPED).lightLevel(s->5));
        registerDefaultState(facing(Direction.UP));
    }

    public static final class Sac extends BlockEntity {
        Sac(BlockPos pos,BlockState state) { super(SoulBlocks.EGG_TYPE,pos,state); }
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new Sac(pos,state); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(FACING);
    }

    BlockState facing(Direction normal) { return defaultBlockState().setValue(FACING,normal); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) { return facing(ctx.getClickedFace()); }
    @Override protected BlockState rotate(BlockState state,Rotation r) {
        return facing(r.rotate(state.getValue(FACING)));
    }
    @Override protected BlockState mirror(BlockState state,Mirror m) {
        return facing(m.mirror(state.getValue(FACING)));
    }
    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        var normal=state.getValue(FACING);
        var support=pos.relative(normal.getOpposite());
        return level.getBlockState(support).isFaceSturdy(level,support,normal);
    }
    @Override protected BlockState updateShape(BlockState state,LevelReader level,ScheduledTickAccess ticks,
                                               BlockPos pos,Direction side,BlockPos other,BlockState neighbour,RandomSource random) {
        return side==state.getValue(FACING).getOpposite() && !canSurvive(state,level,pos)
                ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext ctx) {
        return SHELL.get(state.getValue(FACING));
    }
    @Override protected VoxelShape getEntityInsideCollisionShape(BlockState state,BlockGetter level,BlockPos pos,Entity entity) {
        return SHELL.get(state.getValue(FACING));
    }
    @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext ctx) {
        return ctx instanceof EntityCollisionContext contact && contact.getEntity() instanceof Projectile shot
                && shot.getOwner() instanceof Player ? SHELL.get(state.getValue(FACING)) : Shapes.empty();
    }

    private static void touch(Level level,BlockPos pos,Entity entity) {
        if (entity instanceof Projectile shot) entity=shot.getOwner();
        if (level instanceof ServerLevel server && entity instanceof ServerPlayer p && !p.isSpectator())
            burst(server,pos,null);
    }

    @Override protected void entityInside(BlockState state,Level level,BlockPos pos,Entity entity,
                                           InsideBlockEffectApplier effects,boolean moving) {
        touch(level,pos,entity);
    }
    @Override protected void onProjectileHit(Level level,BlockState state,BlockHitResult hit,Projectile shot) {
        touch(level,hit.getBlockPos(),shot);
    }
    @Override protected void attack(BlockState state,Level level,BlockPos pos,Player player) {
        touch(level,pos,player);
    }
    @Override public BlockState playerWillDestroy(Level level,BlockPos pos,BlockState state,Player player) {
        // Instant breaking can bypass the ordinary attack callback.
        touch(level,pos,player);
        return state;
    }

    static boolean burst(ServerLevel level,BlockPos pos,RipperQueen mother) {
        var state=level.getBlockState(pos);
        // Claim the block first. A projectile, player and Queen can all
        // reach the same egg in one tick, including stale block callbacks.
        if (!state.is(SoulBlocks.EGG) || !level.removeBlock(pos,false)) return false;
        var center=Vec3.atCenterOf(pos);
        if (mother==null) mother=level.getEntitiesOfClass(RipperQueen.class,new AABB(pos).inflate(56),
                q->q.isAlive() && q.ownsEgg(center)).stream()
                .min(Comparator.comparingDouble(q->q.distanceToSqr(center))).orElse(null);
        var normal=Vec3.atLowerCornerOf(state.getValue(FACING).getStep());
        SoulLarva.hatch(level,center,normal,mother);
        level.sendParticles(ParticleTypes.END_ROD,center.x,center.y,center.z,12,.18,.2,.18,.045);
        level.playSound(null,pos,SoundEvents.FROGSPAWN_HATCH,SoundSource.BLOCKS,.8f,1.3f);
        level.playSound(null,pos,SoundEvents.SOUL_ESCAPE.value(),SoundSource.BLOCKS,.55f,1.55f);
        return true;
    }
}
