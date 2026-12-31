package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.TrailParticleOption;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A short-lived, non-damaging projectile. Trace only terrain so the Queen,
 * her riders and passing defenders can't intercept the egg. */
final class FlyingEgg extends Projectile {
    static final double HALF_HEIGHT=5/16.0;
    private static final double GRAVITY=.028;
    private static final DustColorTransitionOptions MIST=new DustColorTransitionOptions(0xe2e9ff,0x9185be,.95f);
    private static final DustColorTransitionOptions WISP=new DustColorTransitionOptions(0xd8dfff,0x7a709d,.65f);

    FlyingEgg(EntityType<? extends FlyingEgg> type,Level level) { super(type,level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    static void release(ServerLevel level,RipperQueen queen,Vec3 origin,Vec3 velocity) {
        var egg=new FlyingEgg(WastesMobs.FLYING_EGG,level);
        egg.setOwner(queen);
        egg.snapTo(origin.add(0,-HALF_HEIGHT,0));
        egg.setDeltaMovement(velocity);
        if (!level.addFreshEntity(egg)) return;
        level.sendParticles(MIST,origin.x,origin.y,origin.z,9,.16,.12,.16,.024);
        // Stretch the last threads from the outlet along the initial arc.
        var tip=origin.add(velocity.scale(3)).add(0,-3*GRAVITY,0);
        level.sendParticles(new TrailParticleOption(tip,0xcbd4ff,4),origin.x,origin.y,origin.z,7,.17,.14,.17,0);
    }

    private static void splash(ServerLevel level,BlockHitResult hit,BlockPos pos) {
        var face=hit.getDirection();
        var normal=Vec3.atLowerCornerOf(face.getStep());
        var contact=hit.getLocation().add(normal.scale(.09));
        var shell=EggPose.at(pos,face).center(pos);
        // Spread along the struck surface, then draw the stray droplets into
        // the actual offset shell during the projectile-to-block transition.
        double x=normal.x==0 ? .26 : .045, y=normal.y==0 ? .26 : .045, z=normal.z==0 ? .26 : .045;
        level.sendParticles(MIST,contact.x,contact.y,contact.z,16,x,y,z,.042);
        level.sendParticles(new TrailParticleOption(shell,0xd6deff,8),contact.x,contact.y,contact.z,12,x,y,z,0);
        level.sendParticles(ParticleTypes.END_ROD,shell.x,shell.y,shell.z,4,.09,.09,.09,.024);
    }

    // Velocity is integrated before gravity. Aim a fraction into the support
    // so a shot exactly on the edge of its final tick still makes contact.
    static Vec3 arc(Vec3 from,BlockHitResult hit) {
        var to=Vec3.atCenterOf(hit.getBlockPos()).relative(hit.getDirection(),.38);
        var d=to.subtract(from);
        int ticks=Math.clamp((int)Math.ceil(d.length()/.65),6,24);
        return d.scale(1.0/ticks).add(0,GRAVITY*(ticks-1)/2,0);
    }

    static BlockHitResult trace(Level level,RipperQueen queen,Vec3 from,Vec3 to) {
        if (!level.hasChunksAt(BlockPos.containing(from),BlockPos.containing(to))) return null;
        return level.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,queen));
    }

    static boolean canAttach(ServerLevel level,RipperQueen queen,BlockHitResult hit) {
        if (hit==null || hit.getType()!=HitResult.Type.BLOCK) return false;
        var face=hit.getDirection();
        var pos=hit.getBlockPos().relative(face);
        return level.hasChunkAt(pos) && level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos)
                && queen.insideVault(Vec3.atCenterOf(pos)) && level.isEmptyBlock(pos)
                && SoulBlocks.EGG.facing(face).canSurvive(level,pos);
    }

    @Override public void tick() {
        super.tick();
        if (isRemoved()) return;
        var velocity=getDeltaMovement();
        if (level() instanceof ServerLevel level) {
            if (tickCount>60 || !(getOwner() instanceof RipperQueen queen) || !queen.isAlive()) {
                discard();
                return;
            }
            var from=getBoundingBox().getCenter();
            var hit=trace(level,queen,from,from.add(velocity));
            if (hit==null || hit.getType()!=HitResult.Type.MISS) {
                if (level.getGameRules().get(GameRules.MOB_GRIEFING) && canAttach(level,queen,hit)) {
                    Direction face=hit.getDirection();
                    var pos=hit.getBlockPos().relative(face);
                    if (level.setBlockAndUpdate(pos,SoulBlocks.EGG.facing(face))) {
                        splash(level,hit,pos);
                        level.playSound(null,pos,SoundEvents.SLIME_SQUISH_SMALL,SoundSource.BLOCKS,.45f,1.4f);
                    }
                }
                discard();
                return;
            }
        } else if (tickCount<=6) {
            var p=getBoundingBox().getCenter().subtract(velocity.scale(.4));
            level().addParticle(WISP,p.x,p.y,p.z,0,.006,0);
        }
        setPos(position().add(velocity));
        setDeltaMovement(velocity.add(0,-GRAVITY,0));
    }
}
