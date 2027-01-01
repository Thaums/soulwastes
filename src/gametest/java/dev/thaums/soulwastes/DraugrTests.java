package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.*;

public class DraugrTests {
    private BlockPos stage(GameTestHelper h,int y) {
        var at=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(y);
        for (var pos:BlockPos.betweenClosed(at.offset(-7,-1,-3),at.offset(7,-1,3)))
            h.getLevel().setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        return at;
    }

    static void equipSet(LivingEntity wearer) {
        wearer.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Draugr.HELMET));
        wearer.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Draugr.CHEST));
        wearer.setItemSlot(EquipmentSlot.LEGS,new ItemStack(Draugr.LEGS));
        wearer.setItemSlot(EquipmentSlot.FEET,new ItemStack(Draugr.BOOTS));
    }

    @GameTest public void crownedNoble(GameTestHelper h) {
        var p=SpiritTests.player(h,1);
        var d=h.spawn(WastesMobs.DRAUGR,2,2,1);
        d.arm(h.getLevel().getRandom(),Draugr.CROWNED);
        Spirits.separate(p,false);
        Spirits.enter(p,d);
        h.assertTrue(p.getAttachedOrThrow(SoulWastes.LOOK).getIntOr(Draugr.WARD_LOOK,0)==Draugr.CROWNED,
                "Lost crown when possessed");
        Spirits.exitHost(p);
        h.assertTrue(d.crowned() && d.posture()==Draugr.SLUMPED && !d.marksman(),"Lost crown when vacated");
        h.succeed();
    }

    @GameTest public void royalArcher(GameTestHelper h) {
        var p=SpiritTests.player(h,1);
        var d=WastesMobs.DRAUGR.create(h.getLevel(),EntitySpawnReason.TRIGGERED);
        d.arm(h.getLevel().getRandom(),Draugr.MARKSMAN);
        d.snapTo(p.position(),0,0);
        h.getLevel().addFreshEntity(d);
        var kit=new HostKit(d);
        kit.equip(false);
        h.assertTrue(d.getMainHandItem().is(SoulWastes.CEREMONIAL_SWORD) && kit.equip(true),"Missing royal sidearm or bow");
        Spirits.separate(p,false);
        Spirits.enter(p,d);
        h.assertTrue(p.getAttachedOrThrow(SoulWastes.LOOK).getIntOr(Draugr.WARD_LOOK,0)==Draugr.MARKSMAN,"Lost quiver when possessed");
        Spirits.exitHost(p);
        h.assertTrue(d.marksman() && d.posture()==Draugr.SLUMPED,"Lost regalia when vacated");
        h.succeed();
    }

    @GameTest public void maggotGuardsPerch(GameTestHelper h) {
        var level=h.getLevel();
        var at=stage(h,298).above(11);
        level.setBlockAndUpdate(at.below(),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(at.north().below(),Blocks.STONE.defaultBlockState());
        // A visible bell on the opposite side of a gap used to lure the
        // sentry off before its first shot, even with a clear target.
        level.setBlockAndUpdate(at.east(5).below(),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(at.east(5),Blocks.BELL.defaultBlockState());
        var p=SpiritTests.player(h,1);
        p.snapTo(Vec3.atBottomCenterOf(at.below(11).east(12)));
        var d=WastesMobs.DRAUGR.create(level,EntitySpawnReason.TRIGGERED);
        d.arm(level.getRandom(),Draugr.MARKSMAN);
        d.snapTo(Vec3.atBottomCenterOf(at));
        d.setOnGround(true);
        level.addFreshEntity(d);
        var m=maggot(h,at);
        m.enemy=p;
        LostSouls.invade(m,d,null);
        for (int i=0;i<38;i++) {
            d.commonTick();
            d.tick();
            LostSouls.tick();
        }
        h.assertTrue(d.blockPosition().equals(at) && d.onGround() && new HostKit(d).arrow().getCount()==7,
                "Marksman abandoned the ledge or failed to fire at range");
        p.snapTo(Vec3.atBottomCenterOf(at.below(11)));
        for (int i=0;i<40;i++) {
            d.commonTick();
            d.tick();
            LostSouls.tick();
        }
        h.assertTrue(d.getY()==at.getY() && d.onGround(),"Marksman pursued beneath its ledge");
        LostSouls.unload(d);
        d.discard();
        p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        h.succeed();
    }

    @GameTest public void burialEquipment(GameTestHelper h) {
        var random=net.minecraft.util.RandomSource.create(81);
        var d=WastesMobs.DRAUGR.create(h.getLevel(),EntitySpawnReason.TRIGGERED);
        var slots=new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
        int[] counts=new int[3];
        var combinations=new java.util.HashSet<Integer>();
        for (int n=0;n<2000;n++) {
            for (var slot:slots) d.setItemSlot(slot,ItemStack.EMPTY);
            d.arm(random);
            int mask=0;
            for (var slot:slots) mask=2*mask+(d.getItemBySlot(slot).isEmpty()?0:1);
            int pieces=Integer.bitCount(mask);
            h.assertTrue(pieces<=2 && !d.getMainHandItem().isEmpty(),"invalid burial gear");
            combinations.add(mask);
            counts[pieces]++;
        }
        h.assertTrue(combinations.size()==11,"missing an armor combination");
        h.assertTrue(Math.abs(counts[0]-1200)<80 && Math.abs(counts[1]-600)<80
                && Math.abs(counts[2]-200)<80,"unexpected armor distribution");
        h.succeed();
    }

    private void checkSpawnGear(GameTestHelper h,Draugr body) {
        int pieces=0;
        for (var slot: new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET})
            if (!body.getItemBySlot(slot).isEmpty()) pieces++;
        h.assertTrue(pieces<=2 && !body.getMainHandItem().isEmpty(),"unexpected starting gear on "+body.posture());
    }

    @GameTest public void eggEquipment(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(1,2,1));
        for (int i=0;i<32;i++) {
            var body=WastesMobs.DRAUGR.spawn(level,pos,EntitySpawnReason.SPAWN_ITEM_USE);
            h.assertTrue(body!=null,"spawn egg failed");
            checkSpawnGear(h,body);
            body.discard();
        }
        h.succeed();
    }

    private Draugr body(GameTestHelper h,BlockPos at,int roll) {
        var d=WastesMobs.DRAUGR.create(h.getLevel(),EntitySpawnReason.TRIGGERED);
        d.armWeapon(roll);
        equipSet(d);
        d.snapTo(at,0,0);
        h.getLevel().addFreshEntity(d);
        return d;
    }

    private SoulLarva maggot(GameTestHelper h,BlockPos at) {
        var m=WastesMobs.LARVA.create(h.getLevel(),EntitySpawnReason.TRIGGERED);
        m.snapTo(at,0,0);
        h.getLevel().addFreshEntity(m);
        return m;
    }

    @GameTest public void alarmAndExpulsion(GameTestHelper h) {
        var level=h.getLevel();
        var at=stage(h,148);
        var d=body(h,at,4);
        var m=maggot(h,at);
        body(h,at.west(3),4);
        h.assertTrue(SoulLarva.vessel(d) && !Ripper.hasSoul(d) && d.isNoAi() && d.posture()==Draugr.SLUMPED,"vacant sentry awake");
        m.customServerAiStep(level);
        h.assertTrue(!m.isRemoved(),"unprovoked invasion");
        var enemy=SpiritTests.player(h,1);
        enemy.snapTo(Vec3.atBottomCenterOf(at.east(1)));
        var bell=at.north(2);
        level.setBlockAndUpdate(bell.below(),SoulBlocks.CHISELED.defaultBlockState());
        level.setBlockAndUpdate(bell,Blocks.BELL.defaultBlockState());
        var r=WastesMobs.RIPPER.create(level,EntitySpawnReason.TRIGGERED);
        r.snapTo(at.west(6).above(2),0,0);
        level.addFreshEntity(r);
        m.tickCount=5;
        m.customServerAiStep(level);
        h.assertTrue(m.isRemoved() && LostSouls.brood(d) && d.posture()==Draugr.ACTIVE,"did not take closest body");
        LostSouls.tick();
        h.assertTrue(r.alarm!=null && r.alarm.kind==RipperAlarm.Kind.ALARM,"alarm never rang");
        h.assertTrue(enemy.getHealth()<20,"no melee after the bell");
        LostSouls.punch(enemy,d);
        h.assertTrue(LostSouls.brood(d),"ordinary punch exorcised sentry");
        Spirits.separate(enemy,false);
        AttackEntityCallback.EVENT.invoker().interact(enemy,level,InteractionHand.MAIN_HAND,d,null);
        h.assertTrue(!LostSouls.occupied(d) && d.posture()==Draugr.SLUMPED && d.getHealth()==d.getMaxHealth(),"spirit failed to expel larva");
        var fled=level.getEntitiesOfClass(SoulLarva.class,new AABB(at).inflate(3),Entity::isAlive);
        h.assertTrue(fled.size()==1 && fled.getFirst().getDeltaMovement().length()>.1,"no fleeing maggot");
        Spirits.enter(enemy,d);
        h.assertTrue(SoulWastes.hands(enemy) && enemy.getItemBySlot(EquipmentSlot.CHEST).is(Draugr.CHEST),"cannot wear Draugr");
        Spirits.exitHost(enemy);
        h.assertTrue(d.posture()==Draugr.SLUMPED && d.getMainHandItem().is(Items.IRON_SWORD),"failed to return gear");
        h.succeed();
    }

    @GameTest public void maggotInPlayerBody(GameTestHelper h) {
        var level=h.getLevel();
        var at=stage(h,173);
        var owner=SpiritTests.player(h,1);
        owner.snapTo(Vec3.atBottomCenterOf(at));
        owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.BOW));
        owner.getInventory().setItem(2,new ItemStack(Items.ARROW,4));
        Spirits.separate(owner,false);
        var body=Spirits.of(owner).body;
        var enemy=SpiritTests.player(h,2);
        enemy.snapTo(Vec3.atBottomCenterOf(at.east(6)));
        var m=maggot(h,at);
        m.customServerAiStep(level);
        h.assertTrue(LostSouls.brood(body),"ignored soulless player");
        var contender=maggot(h,at);
        LostSouls.invade(contender,body,null);
        h.assertTrue(contender.isAlive() && !SoulLarva.vessel(body),"second larva replaced player body occupant");
        contender.discard();
        LostSouls.tick();
        h.assertTrue(body.isUsingItem(),"did not draw owner's bow");
        for (int i=0;i<20;i++) {
            body.tick();
            LostSouls.tick();
        }
        h.assertTrue(!body.isUsingItem() && level.getEntitiesOfClass(AbstractArrow.class,new AABB(at).inflate(3)).size()==1,
                "did not fire owner's bow");
        float hp=owner.getHealth();
        body.hurtServer(level,enemy.damageSources().playerAttack(enemy),3);
        h.assertTrue(owner.getHealth()<hp && LostSouls.brood(body),"damage failed to reach the body owner");
        AttackEntityCallback.EVENT.invoker().interact(owner,level,InteractionHand.MAIN_HAND,body,null);
        h.assertTrue(!LostSouls.occupied(body),"owner could not dislodge maggot");
        owner.snapTo(Vec3.atBottomCenterOf(at.west(2)));
        Spirits.enter(owner,body);
        h.assertTrue(!SoulWastes.ghost(owner) && owner.getInventory().getItem(2).getCount()==3
                && owner.getMainHandItem().getDamageValue()==1,"lost or duplicated ammunition or durability");
        h.succeed();
    }

    @GameTest public void maggotFieldKit(GameTestHelper h) {
        var level=h.getLevel();
        var at=stage(h,115);
        var p=SpiritTests.player(h,1);
        p.snapTo(Vec3.atBottomCenterOf(at.east(6)));
        var d=body(h,at,1);
        d.setHealth(10);
        maggot(h,at).customServerAiStep(level);
        LostSouls.unload(d);
        LostSouls.restore(d);
        LostSouls.tick();
        h.assertTrue(d.getHealth()>10 && d.getAttached(SoulWastes.CARGO).nonEmptyItemCopyStream()
                .anyMatch(s->s.is(Items.GLASS_BOTTLE)),"undead did not drink harming");
        for (int i=0;i<18;i++) LostSouls.tick();
        h.assertTrue(d.isUsingItem() && d.isAggressive(),"crossbow not raised");
        for (int i=0;i<CrossbowItem.getChargeDuration(d.getMainHandItem(),d);i++) {
            d.tick();
            LostSouls.tick();
        }
        h.assertTrue(!d.isUsingItem() && level.getEntitiesOfClass(AbstractArrow.class,new AABB(at).inflate(3)).size()==1,
                "crossbow not fired");
        h.assertTrue(d.getAttached(SoulWastes.CARGO).nonEmptyItemCopyStream()
                .anyMatch(s->s.is(Items.ARROW) && s.getCount()==7),"crossbow spent the wrong ammunition");
        p.snapTo(Vec3.atBottomCenterOf(at.east()));
        for (int i=0;i<12;i++) LostSouls.tick();
        h.assertTrue(d.getMainHandItem().is(Items.STONE_SWORD),"no close weapon switch");
        float hp=d.getHealth();
        var hit=p.damageSources().playerAttack(p);
        h.assertTrue(d.hurtServer(level,hit,13) && LostSouls.brood(d) && d.getHealth()<hp && d.getHealth()>hp-13,
                "ordinary blow bypassed Draugr armor, health or possession");
        h.assertTrue(!d.hurtServer(level,hit,13),"repeated hit ignored damage cooldown");
        d.hurtServer(level,hit,100);
        h.assertTrue(!LostSouls.occupied(d) && !d.isAlive(),"lethal hit spared the host");
        h.assertTrue(level.getEntitiesOfClass(SoulLarva.class,new AABB(at).inflate(3),Entity::isAlive).size()==1,
                "host death did not free exactly one maggot");
        h.succeed();
    }

    @GameTest public void lostSoulInPlayerBody(GameTestHelper h) {
        var level=h.getLevel();
        var at=stage(h,238);
        var owner=SpiritTests.player(h,1);
        owner.snapTo(Vec3.atBottomCenterOf(at));
        Spirits.separate(owner,false);
        var body=Spirits.of(owner).body;
        var soul=h.spawn(WastesMobs.SOUL,1,1,1);
        soul.setNature(LostSouls.Nature.KIND);
        LostSouls.invade(soul,body);
        var player=SpiritTests.player(h,2);
        player.snapTo(Vec3.atBottomCenterOf(at.east(2)));
        float hp=owner.getHealth();
        body.hurtServer(level,player.damageSources().playerAttack(player),3);
        h.assertTrue(owner.getHealth()<hp && LostSouls.occupied(body),"Lost Soul shielded the player body");
        var rival=h.spawn(WastesMobs.SOUL,1,1,1);
        LostSouls.invade(rival,body);
        h.assertTrue(rival.isAlive(),"a second Lost Soul displaced the first");
        rival.discard();
        owner.snapTo(Vec3.atBottomCenterOf(at.west(2)));
        AttackEntityCallback.EVENT.invoker().interact(owner,level,InteractionHand.MAIN_HAND,body,null);
        h.assertTrue(!LostSouls.occupied(body),"spirit punch failed to release Lost Soul");
        Spirits.enter(owner,body);
        h.assertTrue(!SoulWastes.ghost(owner),"owner could not reclaim body");
        h.succeed();
    }

    @GameTest public void lostSoulSkeletonDraw(GameTestHelper h) {
        skeletonDraw(h,true);
    }

    @GameTest public void possessedSkeletonDraw(GameTestHelper h) {
        skeletonDraw(h,false);
    }

    private void skeletonDraw(GameTestHelper h,boolean lostSoul) {
        var level=h.getLevel();
        var at=stage(h,lostSoul ? 256 : 216);
        var p=SpiritTests.player(h,1);
        p.snapTo(Vec3.atBottomCenterOf(at.east(6)));
        var archer=EntityTypes.SKELETON.create(level,EntitySpawnReason.TRIGGERED);
        archer.snapTo(at,0,0);
        archer.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.IRON_HELMET));
        archer.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.BOW));
        level.addFreshEntity(archer);
        if (lostSoul) {
            var soul=h.spawn(WastesMobs.SOUL,1,1,1);
            soul.setNature(LostSouls.Nature.ANGRY);
            LostSouls.invade(soul,archer);
            LostSouls.unload(archer);
            LostSouls.restore(archer);
        } else {
            var larva=maggot(h,at);
            larva.enemy=p;
            LostSouls.invade(larva,archer,null);
        }
        LostSouls.tick();
        h.assertTrue(archer.isAggressive() && archer.getUseItem().is(Items.BOW),"skeleton missing bow pose");
        for (int i=0;i<19;i++) {
            archer.tick();
            LostSouls.tick();
        }
        var nearby=new AABB(at).inflate(3);
        h.assertTrue(archer.isUsingItem() && level.getEntitiesOfClass(AbstractArrow.class,nearby).isEmpty(),
                "arrow fired before completing the draw");
        archer.tick();
        LostSouls.tick();
        h.assertTrue(!archer.isUsingItem() && !archer.isAggressive()
                && level.getEntitiesOfClass(AbstractArrow.class,nearby).size()==1,"missing bow release");
        for (int i=0;i<13;i++) LostSouls.tick();
        h.assertTrue(archer.isUsingItem(),"skeleton never drew again");
        var wall=at.east(3).above();
        level.setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
        LostSouls.tick();
        h.assertTrue(!archer.isAggressive() && !archer.isUsingItem(),"drawing through a wall");
        level.removeBlock(wall,false);
        LostSouls.tick();
        h.assertTrue(archer.isUsingItem(),"failed to resume aim");
        LostSouls.release(archer);
        h.assertTrue(!archer.isUsingItem() && !archer.isAggressive() && !archer.isNoAi()
                && archer.getMainHandItem().getDamageValue()==1,"ejection left drawn bow or spent an extra shot");
        h.succeed();
    }

    @GameTest public void lostSoulArmorAndEviction(GameTestHelper h) {
        var level=h.getLevel();
        var at=stage(h,269);
        var p=SpiritTests.player(h,1);
        p.snapTo(Vec3.atBottomCenterOf(at.east()));
        var d=body(h,at,4);
        var soul=h.spawn(WastesMobs.SOUL,1,1,1);
        soul.setNature(LostSouls.Nature.KIND);
        LostSouls.invade(soul,d);
        // Vanilla applies equipment modifiers on the first entity tick.
        d.tick();
        h.assertTrue(d.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR)>0,
                "test body has no active armor");
        float hp=d.getHealth();
        h.assertTrue(d.hurtServer(level,p.damageSources().playerAttack(p),13) && d.getHealth()<hp,
                "Lost Soul intercepted a physical hit");
        h.assertTrue(d.getHealth()>hp-13 && LostSouls.occupied(d),"armor bypassed or Lost Soul knocked out");
        for (int i=0;i<25;i++) LostSouls.tick();
        h.assertTrue(!d.isAggressive() && !d.isUsingItem() && p.getHealth()==20,"kind inhabitant retaliated");
        var maggot=maggot(h,at);
        LostSouls.invade(maggot,d,null);
        h.assertTrue(maggot.isAlive() && !LostSouls.brood(d),"a wound opened the body to a second pilot");
        maggot.discard();
        float wounded=d.getHealth();
        Spirits.separate(p,false);
        LostSouls.punch(p,d);
        h.assertTrue(!LostSouls.occupied(d) && d.getHealth()==wounded && d.posture()==Draugr.SLUMPED,
                "spirit punch changed the body's health or left the pilot in control");
        Spirits.disconnect(p);
        h.succeed();
    }

    @GameTest public void draugrPaceAndInterrupt(GameTestHelper h) {
        var level=h.getLevel();
        var at=stage(h,194);
        var p=SpiritTests.player(h,1);
        p.snapTo(Vec3.atBottomCenterOf(at.east(6)));
        var d=body(h,at,0);
        var larva=maggot(h,at);
        larva.enemy=p;
        LostSouls.invade(larva,d,null);
        LostSouls.tick();
        h.assertTrue(d.isUsingItem(),"Draugr did not aim");
        LostSouls.release(d);
        h.assertTrue(!d.isUsingItem() && !d.isAggressive() && d.getAttached(SoulWastes.CARGO)
                .nonEmptyItemCopyStream().anyMatch(s->s.is(Items.ARROW) && s.getCount()==8),"interrupted shot spent ammunition");
        d.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SWORD));
        larva=maggot(h,at);
        larva.enemy=p;
        LostSouls.invade(larva,d,null);
        LostSouls.tick();
        double speed=d.getDeltaMovement().horizontalDistance();
        h.assertTrue(speed>.1 && speed<=.141,"Draugr pace "+speed);
        p.snapTo(Vec3.atBottomCenterOf(at.east()));
        LostSouls.tick();
        h.assertTrue(d.isAggressive() && d.getCurrentSwing()!=null,"missing Draugr melee swing");
        LostSouls.release(d);
        h.succeed();
    }

    @GameTest(maxTicks=145) public void chaseViaBell(GameTestHelper h) {
        var level=h.getLevel();
        var at=stage(h,96);
        var p=SpiritTests.player(h,1);
        p.snapTo(Vec3.atBottomCenterOf(at.east(4)));
        var d=body(h,at,4);
        var bell=at.west(6).above();
        level.setBlockAndUpdate(bell.below(),SoulBlocks.CHISELED.defaultBlockState());
        level.setBlockAndUpdate(bell,Blocks.BELL.defaultBlockState());
        var larva=maggot(h,at.east(2).above(2));
        // The bell is in the opposite direction to the player. Observe the
        // actual walking detour and return, without manually moving the host.
        var detour=new java.util.concurrent.atomic.AtomicBoolean();
        for (int tick=16;tick<=84;tick+=4) h.runAfterDelay(tick,()->{
            if (larva.isRemoved() && d.getX()<at.getX()-2) detour.set(true);
        });
        h.runAfterDelay(125,()->{
            h.assertTrue(detour.get(),"failed to fly to the body and walk to the alarm");
            h.assertTrue(p.getHealth()<20 && d.distanceToSqr(p)<6,"no return to melee: "+d.position()+" vs "+p.position());
            LostSouls.release(d);
            h.succeed();
        });
    }

    @GameTest public void lostSoulAndEquipment(GameTestHelper h) {
        var level=h.getLevel();
        var at=stage(h,127);
        var d=body(h,at,6);
        var p=SpiritTests.player(h,1);
        p.snapTo(Vec3.atBottomCenterOf(at.east()));
        d.setItemSlot(EquipmentSlot.HEAD,ItemStack.EMPTY);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Draugr.HELMET));
        d.mobInteract(p,InteractionHand.MAIN_HAND);
        h.assertTrue(d.getItemBySlot(EquipmentSlot.HEAD).is(Draugr.HELMET)
                && p.getMainHandItem().isEmpty(),"helmet exchange lost or duplicated gear");
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(LostSouls.bottles.get(LostSouls.Nature.KIND)));
        LostSouls.interact(p,InteractionHand.MAIN_HAND,d);
        LostSouls.tick();
        h.assertTrue(d.posture()==Draugr.ACTIVE && Ripper.hasSoul(d) && !LostSouls.brood(d)
                && p.getHealth()==20,"a kind inhabitant became a hostile sentry");
        Spirits.separate(p,false);
        AttackEntityCallback.EVENT.invoker().interact(p,level,InteractionHand.MAIN_HAND,d,null);
        h.assertTrue(d.posture()==Draugr.SLUMPED && !Ripper.hasSoul(d),"did not restore the vacant body");
        // The generated route test can put an upper gallery across this arena.
        // Retire the free spirit before a responding patrol can target it.
        Spirits.disconnect(p);
        p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        h.succeed();
    }

    @GameTest public void sentryBays(GameTestHelper h) {
        var level=h.getLevel();
        // Keep this clipped hallway below the full route tests. Its north edge
        // intentionally cuts across a two-block tomb in the next bay.
        var center=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(22);
        var origin=center.north(16);
        var bounds=new BoundingBox(center).inflatedBy(7,0,7).encapsulate(center.above(9));
        new DeepCatacomb(new RuinBuilder(level,bounds,origin,7),7,4).build();
        var box=new AABB(center).inflate(7,6,7);
        var bodies=level.getEntitiesOfClass(Draugr.class,box);
        h.assertTrue(bodies.size()==3 && level.getEntitiesOfClass(SoulLarva.class,box).size()==2,"missing sentries or scouts");
        for (var body:bodies) {
            checkSpawnGear(h,body);
            h.assertTrue(level.noCollision(body,body.getBoundingBox()),"buried by debris");
        }
        var tomb=bodies.stream().filter(b->b.posture()==Draugr.INTERRED).findFirst().orElseThrow();
        h.assertTrue(level.getBlockState(tomb.blockPosition()).is(SoulBlocks.OPEN),"missing open sarcophagus");
        h.succeed();
    }

    @GameTest public void competingSpirits(GameTestHelper h) {
        var level=h.getLevel();
        var at=stage(h,287);
        var d=body(h,at,4);
        var p=SpiritTests.player(h,1);
        p.snapTo(Vec3.atBottomCenterOf(at.east(3)));
        var first=maggot(h,at);
        var late=maggot(h,at.west(3));
        first.tickCount=late.tickCount=5;
        late.customServerAiStep(level);
        first.customServerAiStep(level);
        h.assertTrue(first.isRemoved() && LostSouls.brood(d),"first larva did not enter");
        late.snapTo(d.position());
        late.tickCount++;
        late.customServerAiStep(level);
        h.assertTrue(late.isAlive() && !SoulLarva.vessel(d),"second larva entered on arrival");

        // Force a stale choice past target selection to exercise the transfer itself.
        LostSouls.invade(late,d,null);
        h.assertTrue(late.isAlive() && LostSouls.brood(d),"larva replaced another larva");
        var soul=h.spawn(WastesMobs.SOUL,1,1,1);
        LostSouls.invade(soul,d);
        h.assertTrue(soul.isAlive() && LostSouls.brood(d),"Lost Soul displaced larva");
        LostSouls.release(d);
        LostSouls.invade(soul,d);
        h.assertTrue(soul.isRemoved() && LostSouls.occupied(d) && !LostSouls.brood(d),"vacated body remained locked");
        LostSouls.invade(late,d,null);
        h.assertTrue(late.isAlive() && !LostSouls.brood(d),"larva displaced Lost Soul");
        LostSouls.unload(d);
        h.assertTrue(!SoulLarva.vessel(d),"saved inhabitant ignored before restore");
        LostSouls.invade(late,d,null);
        LostSouls.restore(d);
        h.assertTrue(late.isAlive() && LostSouls.occupied(d) && !LostSouls.brood(d),"lost saved inhabitant");
        LostSouls.release(d);

        Spirits.separate(p,false);
        Spirits.enter(p,d);
        h.assertTrue(Spirits.physical(d)==p && !SoulLarva.vessel(p) && !SoulLarva.vessel(d),"player host exposed");
        h.assertTrue(SoulLarva.vessel(Spirits.of(p).body),"player control also locked their abandoned body");
        LostSouls.invade(late,d,null);
        h.assertTrue(late.isAlive() && !LostSouls.occupied(d) && Spirits.physical(d)==p,"larva displaced player");
        Spirits.exitHost(p);
        LostSouls.invade(late,d,null);
        h.assertTrue(late.isRemoved() && LostSouls.brood(d),"player's former host remained locked");
        LostSouls.release(d);
        Spirits.disconnect(p);
        p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        h.succeed();
    }
}
