package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

/** Carry the real host. Only players need a spirit session. Neither the Regent
 * nor its save data owns a second copy of the captive or its equipment. */
final class FuneralProcession {
    private final Regent regent;
    final LivingEntity body;
    private final Spirits owner;
    private final Berth berth;
    private final Vec3 original;
    private Vec3 safe;
    private int ticks;

    private FuneralProcession(Regent regent,LivingEntity body,Berth berth) {
        this.regent=regent;
        this.body=body;
        this.berth=berth;
        var player=Spirits.owner(body);
        owner=player==null ? null : Spirits.of(player);
        safe=original=body.position();
        Burial.still(body);
        body.setAttached(WastesMobs.BEARER,regent.getId());
        if (owner!=null) {
            owner.procession=this;
            owner.player.sendOverlayMessage(Component.translatable("soulwastes.procession"));
        }
    }

    static boolean available(LivingEntity body) {
        return (body instanceof Mob || Spirits.owner(body)!=null) && HostControl.vacant(body)
                && !Burial.resting(body) && !body.isSleeping()
                && !(body instanceof Draugr d && d.posture()==Draugr.INTERRED)
                && !(body instanceof SpoulGhoul g && (g.buried() || g.holding()));
    }

    static LivingEntity findBody(Regent r) {
        var body=r.level().getEntitiesOfClass(LivingEntity.class,r.getBoundingBox().inflate(22),
                e->e!=r && available(e) && r.hasLineOfSight(e)).stream()
                .min(Comparator.comparingDouble(r::distanceToSqr)).orElse(null);
        return body!=null && Berth.find(r,body)!=null ? body : null;
    }

    static FuneralProcession begin(Regent r,LivingEntity body) {
        if (body==null || body==r || body.level()!=r.level() || !available(body)) return null;
        var berth=Berth.find(r,body);
        return berth==null ? null : new FuneralProcession(r,body,berth);
    }

    private record Berth(BlockPos head,Direction face,boolean shaft) {
        boolean empty(Regent r,LivingEntity body) {
            var level=r.level();
            if (Burial.facing(level,head)!=face) return false;
            var box=Burial.bounds(head,face);
            return level.noCollision(body,box) && !level.containsAnyLiquid(box)
                    && level.getEntitiesOfClass(LivingEntity.class,box.inflate(.02,.2,.02),
                    e->e!=body && e!=r && e.isAlive() && !SoulWastes.ghost(e) && !(e instanceof LostSoul)).isEmpty();
        }

        static Berth find(Regent r,LivingEntity body) {
            if (r.throne!=null) for (var offset : GrandShaft.BERTHS) {
                var pos=r.throne.offset(offset.rotate(r.shaftTurn));
                var berth=new Berth(pos,r.shaftTurn.rotate(Direction.SOUTH),true);
                if (berth.empty(r,body)) return berth;
            }
            // A broken or occupied balcony need not prevent a local burial.
            // Search only loaded blocks, and only once the Regent is in reach.
            for (var pos:BlockPos.withinManhattan(r.blockPosition(),12)) {
                var face=Burial.facing(r.level(),pos);
                if (face==null) continue;
                var berth=new Berth(pos.immutable(),face,false);
                if (berth.empty(r,body)) return berth;
            }
            return null;
        }

        Vec3 approach(Regent r) {
            var at=Burial.center(head,face);
            var across=face.getCounterClockWise();
            var from=shaft ? Vec3.atBottomCenterOf(r.throne) : r.position();
            double side=from.subtract(at).dot(Vec3.atLowerCornerOf(across.getUnitVec3i()));
            return at.relative(across,side<0 ? -1.8 : 1.8);
        }
    }

    static void interrupt(LivingEntity body) {
        var id=body.getAttached(WastesMobs.BEARER);
        if (id!=null && body.level().getEntity(id) instanceof Regent r
                && r.procession!=null && r.procession.body==body) r.procession.release();
    }

    boolean valid() {
        return regent.isAlive() && !regent.isNoAi() && body.isAlive() && body.level()==regent.level()
                && body.getAttachedOrElse(WastesMobs.BEARER,-1)==regent.getId() && !Spirits.occupied(body)
                && (owner==null ? body.hasAttached(SoulWastes.EMPTY) ||
                    body.typeHolder().is(EntityTypeTags.UNDEAD) : owner.body==body && owner.procession==this);
    }

    private boolean place(Vec3 p) {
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
        if (!valid() || ++ticks>400 || !berth.empty(regent,body)) { release(); return; }
        var approach=berth.approach(regent);
        var p=regent.position();
        Vec3 goal=approach;
        if (berth.shaft && p.y<berth.head.getY()-.2) {
            // Enter the free vertical lane first, then rise to the balcony.
            var center=Vec3.atBottomCenterOf(regent.throne);
            boolean inColumn=p.subtract(center).horizontalDistanceSqr()<1;
            goal=new Vec3(center.x,inColumn ? berth.head.getY()+.3 : Math.max(p.y,center.y+1),center.z);
        }
        regent.glide(goal,.13);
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
                if (level.noCollision(body,body.getDimensions(body.getPose()).makeBoundingBox(next))) safe=next;
                break;
            }
        }
        if (ticks>32 && p.distanceToSqr(approach)<.45) {
            Burial.lay(body,berth.head,berth.face);
            Spirits.burst(body);
            release();
        }
    }

    void release() {
        if (regent.procession!=this) return;
        body.removeAttached(WastesMobs.BEARER);
        boolean arrived=Burial.resting(body);
        if (!arrived) {
            HostControl.recover(body);
            body.setPos(body.position());
            if (body.isAlive() && !place(safe)) place(original);
            if (body instanceof Draugr d) d.rest();
        }
        regent.procession=null;
        regent.brake();
        if (owner!=null) {
            owner.procession=null;
            owner.rememberBody();
            owner.player.sendOverlayMessage(Component.translatable(arrived ? "soulwastes.entombed" : "soulwastes.rescued"));
        }
    }
}
