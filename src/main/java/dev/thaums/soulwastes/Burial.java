package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The host stays a real entity. A sarcophagus is not a vanilla bed and must
 * never affect the world's sleep count or a player's respawn point. */
public final class Burial {
    private Burial() {}

    static Direction facing(Level level,BlockPos head) {
        if (!level.hasChunkAt(head)) return null;
        var state=level.getBlockState(head);
        if (!state.is(SoulBlocks.OPEN) || state.getValue(Sarcophagus.SECTION)!=Sarcophagus.Section.HEAD) return null;
        var facing=state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        var foot=head.relative(facing);
        return level.hasChunkAt(foot) && level.getBlockState(foot)==SoulBlocks.OPEN.part(facing,Sarcophagus.Section.FOOT)
                ? facing : null;
    }

    static Vec3 center(BlockPos head,Direction face) {
        return Vec3.atBottomCenterOf(head).relative(face,.5).add(0,3/16.0,0);
    }

    static AABB bounds(BlockPos head,Direction face) {
        boolean across=face.getAxis()==Direction.Axis.X;
        return AABB.ofSize(center(head,face).add(0,.31,0),across ? 1.73 : .7,.62,across ? .7 : 1.73);
    }

    public static boolean resting(LivingEntity body) { return body.hasAttached(WastesMobs.TOMB); }

    public static boolean carried(LivingEntity body) { return Spirits.carried(body); }

    public static boolean inCustody(LivingEntity body) {
        return resting(body) || Spirits.carried(body);
    }

    static void still(LivingEntity body) {
        HostControl.remember(body);
        if (body instanceof Mob mob) {
            if (mob instanceof SpoulGhoul ghoul) ghoul.onPossessed();
            if (mob instanceof Draugr d) d.posture(Draugr.ACTIVE);
            mob.stopUsingItem();
            mob.setAggressive(false);
            mob.getNavigation().stop();
            mob.setTarget(null);
            mob.setNoAi(true);
        }
        body.setNoGravity(true);
        body.setDeltaMovement(Vec3.ZERO);
        body.resetFallDistance();
    }

    static void lay(LivingEntity body,BlockPos head,Direction face) {
        body.setAttached(WastesMobs.TOMB,head.immutable());
        if (body instanceof Draugr d) d.posture(Draugr.INTERRED);
        pin(body,head,face);
    }

    private static void pin(LivingEntity body,BlockPos head,Direction face) {
        // The existing Draugr model has its own offset from the head block.
        var at=center(head,face);
        if (body instanceof Draugr) at=at.relative(face,-.5);
        if (!at.equals(body.position())) body.setPos(at);
        body.setBoundingBox(bounds(head,face));
        body.setYRot(face.toYRot());
        body.setYHeadRot(face.toYRot());
        body.setYBodyRot(face.toYRot());
        body.setXRot(0);
        body.setDeltaMovement(Vec3.ZERO);
        body.resetFallDistance();
    }

    // A player's temporary mannequin is recreated from the saved body position.
    static void restoreMannequin(LivingEntity body) {
        var pos=body.blockPosition();
        var state=body.level().getBlockState(pos);
        if (!state.is(SoulBlocks.OPEN)) return;
        var face=state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        var head=state.getValue(Sarcophagus.SECTION)==Sarcophagus.Section.FOOT ? pos.relative(face.getOpposite()) : pos;
        if (facing(body.level(),head)==face && body.position().distanceToSqr(center(head,face))<1e-5) {
            still(body);
            lay(body,head,face);
        }
    }

    static void wake(LivingEntity body) {
        if (body.removeAttached(WastesMobs.TOMB)==null) return;
        if (body instanceof Draugr d) d.posture(Draugr.SLUMPED);
        HostControl.recover(body);
        body.setPos(body.position());
    }

    public static void tick(LivingEntity body) {
        var head=body.getAttached(WastesMobs.TOMB);
        if (head==null) {
            // NoAI also skips vanilla travel. Give vacant bodies one passive
            // physics step, including those saved midair by older versions.
            // LostSouls already supplies travel for occupied hosts.
            if (!body.level().isClientSide() && body instanceof Mob mob && mob.isNoAi()
                    && (mob instanceof Draugr d ? d.posture()==Draugr.SLUMPED : mob.hasAttached(SoulWastes.EMPTY))
                    && mob.isAlive() && !mob.isNoGravity() && !mob.isPassenger()
                    && !Spirits.carried(mob) && !Spirits.occupied(mob)) mob.travel(Vec3.ZERO);
            return;
        }
        var face=facing(body.level(),head);
        if (face==null || !body.isAlive() || body.distanceToSqr(Vec3.atCenterOf(head))>4) {
            if (!body.level().isClientSide()) wake(body);
        } else if (!body.level().isClientSide()) pin(body,head,face);
        else body.setBoundingBox(bounds(head,face));
    }
}
