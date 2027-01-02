package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.UUID;

/** Server-side duties of a ward noble. The cloak can change hands without
 * transferring the post, the Queen's orders or a grudge to its new owner. */
public final class NobleRipper {
    private static final TagKey<Block> TREASURE=TagKey.create(Registries.BLOCK,SoulWastes.id("ward_treasure"));
    static final int MEMORY=400;
    private static final int RANGE=24;
    private final BlockPos heart;
    private final HashMap<UUID,Integer> offenders=new HashMap<>();
    private BlockPos pile;
    private Direction facing;
    private int search, stay, travel;

    NobleRipper(BlockPos heart) { this.heart=heart.immutable(); }

    void save(ValueOutput out) {
        out.store("NobleWard",BlockPos.CODEC,heart);
        if (!offenders.isEmpty()) {
            var entries=out.childrenList("HoardOffenders");
            offenders.forEach((id,ticks)->{
                var entry=entries.addChild();
                entry.store("Player",UUIDUtil.CODEC,id);
                entry.putInt("Ticks",ticks);
            });
        }
    }

    static NobleRipper load(ValueInput in) {
        var heart=in.read("NobleWard",BlockPos.CODEC);
        if (heart.isEmpty()) return null;
        var noble=new NobleRipper(heart.get());
        for (var entry:in.childrenListOrEmpty("HoardOffenders")) {
            int time=Math.clamp(entry.getIntOr("Ticks",0),0,MEMORY);
            if (time>0) entry.read("Player",UUIDUtil.CODEC).ifPresent(id->noble.offenders.put(id,time));
        }
        return noble;
    }

    private boolean inside(BlockPos at) {
        int x=Math.abs(at.getX()-heart.getX()),z=Math.abs(at.getZ()-heart.getZ());
        int y=at.getY()-heart.getY();
        int limit=QueenWing.SPAN+QueenWing.RADIUS;
        return x<limit && z<limit && y>=-4 && y<22;
    }

    public static boolean guarded(Container container) {
        return container instanceof ChestBlockEntity
                || container instanceof ClosedSarcophagus.Storage || container instanceof CompoundContainer;
    }

    public static boolean treasure(ServerLevel level,BlockPos at) {
        var state=level.getBlockState(at);
        if (state.is(TREASURE)) return true;
        if (!state.hasBlockEntity()) return false;
        // Checking a pending loot table must never roll it on behalf of the player.
        if (level.getBlockEntity(at) instanceof ChestBlockEntity chest)
            return chest.getLootTable()!=null || !chest.isEmpty();
        return state.getBlock() instanceof ClosedSarcophagus tomb && tomb.hasLoot(state,level,at);
    }

    public static void theft(ServerPlayer player,BlockPos at) {
        if (!WastesMobs.prey(player) || !SoulWastes.hands(player)) return;
        var group=new RipperAlarm.Group();
        for (var mob:player.level().getEntitiesOfClass(Ripper.class,new AABB(at).inflate(RANGE),
                r->r.noble!=null && r.isAlive() && !r.isNoAi())) {
            if (!mob.noble.inside(at) || mob.distanceToSqr(Vec3.atCenterOf(at))>RANGE*RANGE) continue;
            mob.noble.offendedBy(player);
            // Fly to the last known location if the thief has already ducked behind cover.
            mob.hear(player.blockPosition(),RipperAlarm.Kind.THEFT,group);
        }
    }

    void offendedBy(LivingEntity attacker) { offenders.put(attacker.getUUID(),MEMORY); }

    void forget() { offenders.clear(); }

    void tick() {
        if (offenders.isEmpty()) return;
        offenders.replaceAll((uuid,ticks)->ticks-1);
        offenders.values().removeIf(ticks->ticks<=0);
    }

    private boolean defending(Ripper mob) {
        return mob.alarm!=null && mob.alarm.kind==RipperAlarm.Kind.BROOD;
    }

    boolean alert(Ripper mob) { return !offenders.isEmpty() || defending(mob); }

    boolean sees(Ripper mob,LivingEntity entity) {
        // An ongoing chase may outlast the Queen's arrival sweep. A theft
        // alone never gives permission to switch to a passing bystander.
        if (!defending(mob) && !offenders.containsKey(entity.getUUID()) && mob.prey!=entity && !Ripper.looseSpirit(entity)) return false;
        if (!inside(entity.blockPosition()) || mob.distanceToSqr(entity)>RANGE*RANGE) return false;
        if (defending(mob) && entity!=mob.prey && !(entity instanceof ServerPlayer)
                && entity.distanceToSqr(mob.alarmPost)>100) return false;
        return mob.hasLineOfSight(entity);
    }

    // One packet per gesture. The low byte selects the motion, leading claw
    // and extra beats spent looking. The upper bits timestamp the first frame
    // so observers joining halfway through see contact at the same instant.
    enum Sift {
        RAKE(55,45), PEER(85,50), APPRAISE(77,40);

        private static final Sift[] ALL=values();
        static final int REACH=12, RETURN=62;
        final int length, hold;

        Sift(int length,int hold) { this.length=length; this.hold=hold; }

        static Sift from(int action) { return ALL[(action>>>1)&3]; }

        static int age(long now,int action) { return ((int)now-(action>>>8))&0xffffff; }

        static int side(int action) { return (action&1)==0 ? -1 : 1; }

        // Stretch only the middle of the pause, never the rake or the release.
        float frame(int action,float age) {
            int extra=(action>>>4)&15;
            return age-Math.clamp(age-hold,0,extra);
        }

        int contact(int tick) {
            if (tick==REACH || this==APPRAISE && tick==RETURN) return 1;
            if (this==RAKE && tick==37) return -1;
            return 0;
        }
    }

    private Sift current, previous;
    private int action, duration;

    private void begin(Ripper mob,long now) {
        var random=mob.getRandom();
        // No consecutive repeats. Prefer the least recent gesture without
        // forcing a fixed three-step sequence.
        Sift next;
        do {
            next=Sift.ALL[random.nextInt(Sift.ALL.length)];
        } while (next==current || next==previous && random.nextBoolean());
        previous=current;
        current=next;
        int extra=random.nextInt(16);
        duration=next.length+extra;
        action=((int)now<<8)|(extra<<4)|(next.ordinal()<<1)|random.nextInt(2);
        mob.setAttached(WastesMobs.SIFT,action);
    }

    private boolean usable(ServerLevel level,Ripper mob,BlockPos at,Direction face) {
        var front=at.relative(face);
        if (!level.hasChunkAt(at) || !level.hasChunkAt(front)
                || !level.getBlockState(at).is(SoulBlocks.COINS) || !level.getBlockState(front).is(SoulBlocks.COINS)
                || !level.getBlockState(at.above()).isAir() || !level.getBlockState(front.above()).isAir()) return false;
        var feet=Vec3.atBottomCenterOf(at.above());
        var box=mob.getBoundingBox().move(feet.subtract(mob.position()));
        return RipperSteering.clear(level,mob,box) && level.getEntitiesOfClass(LivingEntity.class,box,
                e->e instanceof Draugr || e instanceof Ripper r && r!=mob && r.noble!=null).isEmpty();
    }

    private void find(ServerLevel level,Ripper mob) {
        var rand=mob.getRandom();
        var home=BlockPos.containing(mob.patrol.fixedPost()).below();
        var forward=Direction.fromYRot(mob.patrol.postYaw);
        // Revisit different patches in this vault. Bound the probes and
        // fall back to the original bank if eggs or broken tiles crowd it.
        for (int i=0;i<=24;i++) {
            boolean post=i==24 || i==0 && pile==null;
            var at=post ? home : home.relative(forward,rand.nextInt(8)-1)
                    .relative(forward.getClockWise(),rand.nextInt(9)-4);
            if (!post && pile!=null && at.distSqr(pile)<4) continue;
            var dir=post ? forward : Direction.from2DDataValue(rand.nextInt(4));
            for (int y=2;y>=-2;y--) {
                var tile=at.above(y);
                if (!usable(level,mob,tile,dir)) continue;
                pile=tile;
                facing=dir;
                stay=150+rand.nextInt(60);
                duration=0;
                travel=120;
                return;
            }
        }
        pile=null;
        search=35+rand.nextInt(36);
    }

    void rummage(ServerLevel level,Ripper mob) {
        if (search>0) {
            mob.pose(Ripper.IDLE);
            search--;
            mob.patrol.tick(level,mob);
            return;
        }
        long now=level.getGameTime();
        int t=Sift.age(now,action);
        if (pile==null || (stay<=0 && t>=duration) || travel<=0
                || !level.hasChunkAt(pile) || !level.hasChunkAt(pile.relative(facing))
                || !level.getBlockState(pile).is(SoulBlocks.COINS)
                || !level.getBlockState(pile.relative(facing)).is(SoulBlocks.COINS)
                || mob.tickCount%8==0 && !usable(level,mob,pile,facing))
            find(level,mob);
        if (pile==null) { mob.pose(Ripper.IDLE); mob.brake(); return; }
        var target=Vec3.atBottomCenterOf(pile.above());
        var delta=target.subtract(mob.position());
        if (delta.lengthSqr()>.025) {
            mob.pose(Ripper.IDLE);
            travel--;
            // Fly in a shallow arc, easing down as the bank approaches.
            // Only climb steeply when the next ledge is in the way.
            double distance=delta.horizontalDistance();
            if (distance>.1) {
                target=target.add(0,Math.min(distance*.42,1.25),0);
                var ahead=target.subtract(mob.position());
                if (!RipperSteering.clear(level,mob,mob.getBoundingBox().expandTowards(
                        ahead.scale(Math.min(1,.6/ahead.length())))))
                    target=mob.position().add(delta.x*.12,1,delta.z*.12);
            }
            mob.glide(target,Math.clamp(delta.length()*.26,.045,.12));
            return;
        }
        mob.brake();
        WastesMobs.face(mob,Vec3.directionFromRotation(0,facing.toYRot()));
        if (mob.getAttachedOrElse(WastesMobs.POSE,Ripper.IDLE)!=Ripper.RUMMAGE || t>=duration) {
            begin(mob,now);
            t=0;
        }
        mob.pose(Ripper.RUMMAGE);
        stay--;
        int frame=(int)current.frame(action,t);
        int contact=current.contact(frame);
        if (contact==0) return;
        var at=target.relative(facing,1).relative(facing.getClockWise(),-.32*contact*Sift.side(action));
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,SoulBlocks.COINS.defaultBlockState()),
                at.x,at.y+.09,at.z,4,.085,.03,.08,.045);
        if ((contact<0 || frame==Sift.RETURN) && !mob.isSilent())
            level.playSound(null,at.x,at.y,at.z,SoundEvents.ARMOR_EQUIP_CHAIN.value(),
                    SoundSource.HOSTILE,.22f,1.65f+mob.getRandom().nextFloat()*.2f);
    }
}
