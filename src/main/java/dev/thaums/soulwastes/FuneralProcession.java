package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

/** Carry the real host. Only players need a spirit session. Neither the Regent
 * nor its save data owns a second copy of the captive or its equipment. */
final class FuneralProcession {
    private final Regent regent;
    final LivingEntity body;
    private final Spirits owner;
    private final Berth berth;
    private int ticks;
    private float beforeTurn;

    private FuneralProcession(Regent regent,LivingEntity body,Berth berth) {
        this.regent=regent;
        this.body=body;
        this.berth=berth;
        var player=Spirits.owner(body);
        owner=player==null ? null : Spirits.of(player);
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
                e->e!=r && available(e) && !r.deferred(e) && r.hasLineOfSight(e)).stream()
                .min(Comparator.comparingDouble(r::distanceToSqr)).orElse(null);
        return body!=null && Berth.find(r,body)!=null ? body : null;
    }

    private static boolean clear(LivingEntity body,AABB box) {
        var level=body.level();
        return level.hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                && level.noCollision(body,box) && !level.containsAnyLiquid(box);
    }

    // The seated hitbox fits closer to a wall than a horizontal captive.
    // Check the sweep of the lower arms before changing the body's posture.
    static boolean canLift(LivingEntity body,Vec3 feet,float yaw) {
        var low=RegentCradle.at(0).bounds(feet,yaw);
        var high=RegentCradle.at(10).bounds(feet,yaw);
        return clear(body,low.minmax(high).inflate(.04));
    }

    // Back out first, then try the sides. Only choose a spot that the
    // Regent can fly to directly, without crossing a wall or loading terrain.
    static Vec3 pickupPoint(Regent r,LivingEntity body) {
        var away=r.position().subtract(body.position()).horizontal().normalize();
        if (away.lengthSqr()<.5) away=new Vec3(0,0,-1);
        for (int turn:new int[]{0,1,-1,2,-2,3,-3,4}) {
            var offset=away.yRot((float)(turn*Math.PI/4)).scale(2);
            var feet=body.position().add(offset).add(0,.18,0);
            var swept=r.getBoundingBox().deflate(.00001).expandTowards(feet.subtract(r.position()));
            float yaw=(float)Math.toDegrees(Math.atan2(offset.x,-offset.z));
            if (FlightSteering.clear(r.level(),r,swept) && !r.level().containsAnyLiquid(swept)
                    && canLift(body,feet,yaw)) return feet;
        }
        return null;
    }

    static FuneralProcession begin(Regent r,LivingEntity body) {
        if (body==null || body==r || body.level()!=r.level() || !available(body)) return null;
        if (!canLift(body,r.position(),r.getYRot())) return null;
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

    private AABB carryBounds() {
        var pose=RegentCradle.at(ticks);
        var box=pose.bounds(regent.position(),regent.getYRot());
        // A diagonal turn can swing the captive into a bridge in the shaft.
        // Leave room for the arms to sway, waiting to turn until clear.
        if (ticks>0 && beforeTurn!=regent.getYRot()) {
            if (clear(body,box.inflate(.08,0,.08))) return box;
            var straight=pose.bounds(regent.position(),beforeTurn);
            if (clear(body,straight)) {
                regent.carryYaw(beforeTurn);
                return straight;
            }
        }
        return clear(body,box) ? box : null;
    }

    void follow() {
        if (!valid()) { release(); return; }
        var box=carryBounds();
        if (box==null) { failed(); return; }
        body.setPos(box.getCenter().x,box.minY,box.getCenter().z);
        body.setBoundingBox(box);
        body.setDeltaMovement(Vec3.ZERO);
        body.resetFallDistance();
    }

    void tick() {
        if (!valid()) { release(); return; }
        if (++ticks>400 || !berth.empty(regent,body)) { failed(); return; }
        var approach=berth.approach(regent);
        var p=regent.position();
        Vec3 goal=approach;
        if (berth.shaft && p.y<berth.head.getY()-.2) {
            // Enter the free vertical lane first, then rise to the balcony.
            var center=Vec3.atBottomCenterOf(regent.throne);
            boolean inColumn=p.subtract(center).horizontalDistanceSqr()<1;
            goal=new Vec3(center.x,inColumn ? berth.head.getY()+.3 : Math.max(p.y,center.y+1),center.z);
        }
        beforeTurn=regent.getYRot();
        regent.glide(goal,.13);
        if (ticks>32 && p.distanceToSqr(approach)<.45) {
            Burial.lay(body,berth.head,berth.face);
            Spirits.burst(body);
            release();
        }
    }

    private void failed() {
        regent.defer(body);
        release();
    }

    void release() {
        if (regent.procession!=this) return;
        body.removeAttached(WastesMobs.BEARER);
        boolean arrived=Burial.resting(body);
        if (!arrived) {
            HostControl.recover(body);
            if (body instanceof Draugr d) d.rest();
            // Undo the horizontal cradle hitbox in place. Travel now handles the fall.
            body.setBoundingBox(body.getDimensions(body.getPose()).makeBoundingBox(body.position()));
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
