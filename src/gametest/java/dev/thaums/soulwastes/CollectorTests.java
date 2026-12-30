package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.*;

public class CollectorTests {
    private static Collector spawn(GameTestHelper h, boolean infected, int height) {
        var level=h.getLevel();
        var type=infected ? WastesMobs.INFESTED_COLLECTOR : WastesMobs.COLLECTOR;
        var mob=type.create(level,EntitySpawnReason.TRIGGERED);
        mob.snapTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2,height,2))));
        level.addFreshEntity(mob);
        return mob;
    }

    private static Collector reload(Collector mob) {
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,mob.registryAccess());
        mob.saveWithoutId(out);
        var data=out.buildResult();
        var loaded=(Collector)mob.getType().create(mob.level(),EntitySpawnReason.LOAD);
        loaded.load(TagValueInput.create(ProblemReporter.DISCARDING,mob.registryAccess(),data));
        return loaded;
    }

    @GameTest public void bothCollectorsTrade(GameTestHelper h) {
        var p=SpiritTests.player(h,1.5);
        for (boolean infected:new boolean[]{true,false}) {
            var mob=spawn(h,infected,82);
            p.snapTo(mob.position().add(0,0,-2));
            var offer=mob.getOffers().getFirst();
            if (infected) for (var bottle:LostSouls.bottles.values())
                h.assertTrue(mob.getOffers().stream().anyMatch(o->o.getCostA().is(bottle)),"Rejected a soul nature");
            h.assertTrue(infected ? offer.getCostA().is(LostSouls.bottles.get(LostSouls.Nature.NEUTRAL))
                    : offer.getCostA().is(Items.EMERALD) && offer.getResult().is(SoulWastes.FRUIT),"Reversed offer");
            p.setItemInHand(InteractionHand.MAIN_HAND,offer.getCostA().copy());
            p.interactOn(mob,InteractionHand.MAIN_HAND,Vec3.ZERO);
            h.assertTrue(p.containerMenu instanceof MerchantMenu && mob.stillValid(p),"Merchant did not open");
            var menu=(MerchantMenu)p.containerMenu;
            menu.getSlot(0).set(p.getMainHandItem().copy());
            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            menu.getSlot(1).set(offer.getCostB().copy());
            menu.updateSellItem();
            h.assertTrue(menu.quickMoveStack(p,2).is(offer.getResult().getItem()),"Failed to trade");
            h.assertTrue(offer.getUses()==1 && !menu.getSlot(0).hasItem() && !menu.getSlot(1).hasItem(),
                    "Payment or stock not consumed");
            p.closeContainer();
            h.assertTrue(mob.getTradingPlayer()==null && reload(mob).getOffers().getFirst().getUses()==1,
                    "Customer or stock failed to persist correctly");
            mob.discard();
        }
        h.succeed();
    }

    @GameTest public void onlyExposedSoulsProvokeInfestation(GameTestHelper h) {
        var p=SpiritTests.player(h,1.5);
        var level=h.getLevel();
        var sick=spawn(h,true,135);
        var peaceful=spawn(h,false,135);
        var pos=sick.position();
        p.snapTo(pos.add(1,0,0));
        for (var trader:new Collector[]{sick,peaceful}) {
            trader.hear(p.blockPosition(), RipperAlarm.Kind.ALARM,new RipperAlarm.Group());
            trader.customServerAiStep(level);
            h.assertTrue(!trader.investigating() && trader.prey==null,"Ordinary visitor hunted");
        }
        sick.mobInteract(p,InteractionHand.MAIN_HAND);
        h.assertTrue(sick.stillValid(p),"No active trade");
        Spirits.separate(p,false);
        p.snapTo(pos.add(1,0,0));
        p.setShiftKeyDown(true);
        float health=p.getHealth();
        sick.customServerAiStep(level);
        peaceful.customServerAiStep(level);
        h.assertTrue(p.getHealth()<health && sick.prey==p && !sick.stillValid(p),"Missed a crouching free soul");
        h.assertTrue(peaceful.prey==null && !peaceful.sees(p),"Traveller hunted a free spirit");
        p.closeContainer();
        Spirits.enter(p,Spirits.of(p).body);
        sick.customServerAiStep(level);
        h.assertTrue(!SoulWastes.ghost(p) && sick.prey==null,"Pursuit continued after reclaim");
        var soul=WastesMobs.SOUL.create(level,EntitySpawnReason.TRIGGERED);
        soul.snapTo(pos.add(1,0,1));
        level.addFreshEntity(soul);
        h.assertTrue(!peaceful.sees(soul) && sick.sees(soul),"Wrong Lost Soul reaction");
        for (int i=0;i<15;i++) sick.customServerAiStep(level);
        h.assertTrue(soul.isRemoved(),"Lost Soul escaped contact");
        var cow=EntityTypes.COW.create(level,EntitySpawnReason.TRIGGERED);
        cow.snapTo(pos.add(0,0,1));
        level.addFreshEntity(cow);
        h.assertTrue(!sick.sees(cow) && LooseSouls.rip(cow,p),"Bad scythe setup");
        var loose=level.getEntitiesOfClass(Mob.class,cow.getBoundingBox(),SoulWastes::ghost).getFirst();
        h.assertTrue(sick.sees(loose) && !peaceful.sees(loose),"Wrong scythe spirit reaction");
        for (int i=0;i<25;i++) sick.customServerAiStep(level);
        h.assertTrue(loose.isRemoved() && cow.hasAttached(SoulWastes.EMPTY),"Scythe spirit survived");
        cow.discard();
        peaceful.discard();
        sick.discard();
        h.succeed();
    }

    @GameTest public void robesBelongToTheirHosts(GameTestHelper h) {
        var p=SpiritTests.player(h,1.5);
        var level=h.getLevel();
        for (boolean infected:new boolean[]{false,true}) {
            var mob=spawn(h,infected,infected?185:165);
            var robe=infected ? Regalia.TATTERED : Regalia.TRAVELLER;
            var slot=EquipmentSlot.CHEST;
            h.assertTrue(mob.getItemBySlot(slot).is(robe),"Missing robe");
            p.snapTo(mob.position().add(0,0,2));
            Spirits.separate(p,false);
            LooseSouls.empty(mob);
            Spirits.enter(p,mob);
            h.assertTrue(p.getItemBySlot(slot).is(robe) && SoulWastes.claws(p) && p.getAbilities().flying,
                    "Collector possession lost equipment or flight");
            h.assertTrue(HostControl.restore(p,p.getAttachedOrThrow(SoulWastes.STOWED)).target
                    .getItemBySlot(slot).isEmpty(),"Stowed trader duplicated robe");
            var worn=p.getItemBySlot(slot);
            p.setItemSlot(slot,ItemStack.EMPTY);
            p.getInventory().setItem(18,worn);
            Spirits.exitHost(p);
            h.assertTrue(reload(mob).getItemBySlot(slot).isEmpty(),"Robe regrew after reload");
            Spirits.enter(p,mob);
            p.setItemSlot(slot,p.getInventory().removeItemNoUpdate(18));
            Spirits.exitHost(p);
            Spirits.enter(p,Spirits.of(p).body);
            mob.hurtServer(level,level.damageSources().genericKill(),1000);
            int drops=level.getEntitiesOfClass(ItemEntity.class,mob.getBoundingBox().inflate(3)).stream()
                    .filter(e->e.getItem().is(robe)).mapToInt(e->e.getItem().getCount()).sum();
            h.assertTrue(drops==1,"Expected one robe after death, got "+drops);
        }
        h.succeed();
    }

    @GameTest public void rotatedDens(GameTestHelper h) {
        ServerLevel level=h.getLevel();
        var context=StructurePieceSerializationContext.fromLevel(level);
        // Keep the resident in the test's ticking chunk. Generating a room's
        // blocks in a distant chunk doesn't make its entities queryable yet.
        var residentChunk=ChunkPos.containing(h.absolutePos(BlockPos.ZERO));
        int height=65;
        for (var face:Direction.Plane.HORIZONTAL) {
            var base=residentChunk.getMiddleBlockPosition(height);
            height+=24;
            boolean infected=face.getAxis()==Direction.Axis.X;
            var original=new CollectorLair.Piece(base,face,infected,height);
            var piece=new CollectorLair.Piece(original.createTag(context));
            for (int x=1;x>=-1;x--) for (int z=1;z>=-1;z--) {
                var corner=base.offset(16*x-8,0,16*z-8);
                var clip=new BoundingBox(corner.below(3)).encapsulate(corner.offset(15,13,15));
                piece.postProcess(level,level.structureManager(),level.getChunkSource().getGenerator(),
                        level.getRandom(),clip,ChunkPos.containing(corner),base);
            }
            var residents=level.getEntitiesOfClass(Collector.class,new AABB(base).inflate(9));
            h.assertTrue(residents.size()==1 && residents.getFirst().infested()==infected,
                    "Wrong residents at "+base+" facing "+face+": "+residents);
            var back=base.relative(face.getOpposite(),5);
            h.assertTrue(level.getBlockState(back.above()).is(infected ? Blocks.SOUL_CAMPFIRE : Blocks.OBSIDIAN),
                    "Wrong den decoration");
            if (!infected) h.assertTrue(level.getBlockState(back.above(6).relative(face.getClockWise())).isAir()
                    || level.getBlockState(back.above(6).relative(face.getCounterClockWise())).isAir(),"Intact portal");
            for(int i=2;i<=CollectorLair.MOUTH;i++) h.assertTrue(level.getBlockState(base.relative(face,i).above(2)).isAir(),"Blocked tunnel");
            residents.getFirst().discard();
        }
        h.succeed();
    }
}
