package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.LivingEntity;

/** Move the real temporary mannequin, never a copy of its equipment. This
 * relationship is session-local, so saving the Regent cannot save a second body. */
final class FuneralProcession {
    private final Regent regent;
    private final Spirits owner;
    private final BlockPos berth;
    private final Vec3 original;
    private final boolean noGravity;
    private Vec3 safe;
    private int ticks;
    private boolean arrived;

    private FuneralProcession(Regent regent,Spirits owner,BlockPos berth) {
        this.regent=regent;
        this.owner=owner;
        this.berth=berth;
        safe=original=owner.body.position();
        noGravity=owner.body.isNoGravity();
        owner.body.setNoGravity(true);
        owner.body.setAttached(WastesMobs.BEARER,regent.getId());
        owner.procession=this;
        owner.player.sendOverlayMessage(Component.translatable("soulwastes.procession"));
    }

    static FuneralProcession begin(Regent r,Spirits s) {
        if (s==null || s.body==null || s.body.level()!=r.level() || s.procession!=null || Spirits.occupied(s.body)) return null;
        for (var offset : GrandShaft.BERTHS) {
            var pos=r.throne.offset(offset.rotate(r.shaftTurn));
            if (empty(r,pos,s.body)) return new FuneralProcession(r,s,pos);
        }
        return null;
    }

    private static boolean empty(Regent r,BlockPos pos,LivingEntity body) {
        var level=r.level();
        var direction=r.shaftTurn.rotate(Direction.SOUTH);
        var foot=pos.relative(direction);
        if (!level.hasChunkAt(pos) || !level.hasChunkAt(foot) ||
                level.getBlockState(pos)!=SoulBlocks.OPEN.part(direction,Sarcophagus.Section.HEAD) ||
                level.getBlockState(foot)!=SoulBlocks.OPEN.part(direction,Sarcophagus.Section.FOOT)) return false;
        var box=new AABB(pos).expandTowards(direction.getStepX(),2,direction.getStepZ());
        return level.getEntitiesOfClass(LivingEntity.class,box,e->e!=body && Spirits.owner(e)!=null).isEmpty()
                && level.noCollision(body,body.getDimensions(body.getPose()).makeBoundingBox(rest(r,pos)));
    }

    private static Vec3 rest(Regent r,BlockPos pos) {
        return Vec3.atBottomCenterOf(pos).relative(r.shaftTurn.rotate(Direction.SOUTH),.5).add(0,3/16.0,0);
    }

    boolean valid() {
        return regent.isAlive() && !regent.isNoAi() && owner.body!=null && owner.body.isAlive()
                && owner.body.level()==regent.level() && owner.procession==this;
    }

    private boolean place(Vec3 p) {
        var body=owner.body;
        var level=body.level();
        var box=body.getDimensions(body.getPose()).makeBoundingBox(p);
        if (!level.hasChunkAt(BlockPos.containing(p)) || !level.noCollision(body,box) || level.containsAnyLiquid(box)) return false;
        body.setPos(p);
        body.setDeltaMovement(Vec3.ZERO);
        body.resetFallDistance();
        return true;
    }

    void follow() {
        if (!valid()) { release(); return; }
        var body=owner.body;
        var level=body.level();
        var box=RegentCradle.at(ticks).bounds(regent.position(),regent.getYRot());
        if (!level.hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                || !level.noCollision(body,box) || level.containsAnyLiquid(box)) {
            release();
            return;
        }
        body.setPos(box.getCenter().x,box.minY,box.getCenter().z);
        body.setBoundingBox(box);
        body.setDeltaMovement(Vec3.ZERO);
        body.resetFallDistance();
    }

    void tick(ServerLevel level) {
        if (!valid() || ++ticks>340 || !empty(regent,berth,owner.body)) { release(); return; }
        // Enter the free vertical lane first, then rise to the receiving niche.
        var center=Vec3.atBottomCenterOf(regent.throne);
        var landing=Vec3.atBottomCenterOf(berth);
        var across=regent.shaftTurn.rotate(Direction.EAST);
        var approach=landing.relative(across,landing.subtract(center).dot(Vec3.atLowerCornerOf(across.getUnitVec3i()))>0 ? -1.8 : 1.8)
                .relative(regent.shaftTurn.rotate(Direction.SOUTH),.5).add(0,.15,0);
        var p=regent.position();
        boolean raised=p.y>=landing.y-0.2;
        boolean inColumn=p.subtract(center).horizontalDistanceSqr()<1;
        Vec3 goal=raised ? approach : new Vec3(center.x,inColumn ? landing.y+0.3 : Math.max(p.y,center.y+1),center.z);
        regent.glide(goal,0.13);
        var forward=regent.getForward().horizontal().normalize();
        if (ticks%5==0) {
            Vec3 mark=p.subtract(forward.scale(1.02)).add(0,1.55,0);
            level.sendParticles(ParticleTypes.END_ROD,mark.x,mark.y,mark.z,3,.1,.15,.1,.008);
        }
        if (ticks%12==0) {
            for (int i=0;i<26;i++) {
                var below=BlockPos.containing(p).below(i);
                if (!level.getBlockState(below).isSolid()) continue;
                var next=Vec3.atBottomCenterOf(below.above());
                if (level.noCollision(owner.body,owner.body.getDimensions(owner.body.getPose()).makeBoundingBox(next)))
                    safe=next;
                break;
            }
        }
        if (ticks>32 && p.distanceToSqr(approach)<0.45 && place(rest(regent,berth))) {
            arrived=true;
            Spirits.burst(owner.body);
            release();
        }
    }

    void release() {
        if (owner.procession!=this) return;
        if (owner.body!=null) {
            owner.body.removeAttached(WastesMobs.BEARER);
            owner.body.setNoGravity(noGravity);
            // Restore the standing box even if both fallback sites are blocked.
            owner.body.setPos(owner.body.position());
            if (!arrived && owner.body.isAlive() && !place(safe)) place(original);
        }
        owner.procession=null;
        regent.procession=null;
        regent.brake();
        owner.player.sendOverlayMessage(Component.translatable(arrived ? "soulwastes.entombed" : "soulwastes.rescued"));
    }
}
