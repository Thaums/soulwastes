package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class BroodTests {
    private static BlockPos stage(GameTestHelper h,int y) {
        return ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(y);
    }

    static void rescue(GameTestHelper h,BlockPos base,DeepPlan plan,Ripper guard) {
        var level=h.getLevel();
        var entrance=base.offset(QueenChamber.landing(plan));
        var nest=entrance.offset(QueenChamber.OFFSET,2,0);
        var queens=level.getEntitiesOfClass(RipperQueen.class,new AABB(nest).inflate(5));
        h.assertTrue(queens.size()==1 && queens.getFirst().blockPosition().equals(nest),"Missing queen in separate wing");
        var husks=level.getEntitiesOfClass(Mob.class,new AABB(nest).inflate(7),e->e.hasAttached(SoulWastes.EMPTY));
        h.assertTrue(husks.size()==2 && husks.stream().allMatch(SoulLarva::vessel),"Missing empty sentinels");
        var gate=entrance.offset(9,3,1);
        var state=level.getBlockState(gate);
        var hit=new BlockHitResult(Vec3.atCenterOf(gate),Direction.WEST,gate,false);
        var p=SpiritTests.player(h,2);
        state.useWithoutItem(level,p,hit);
        h.assertTrue(level.getBlockState(gate).getValue(CryptWard.ROYAL),"Opened seal with an empty hand");
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Regalia.SEAL));
        state.useWithoutItem(level,p,hit);
        for (int z=-1;z<=1;z++) for (int y=1;y<=3;y++)
            h.assertTrue(level.isEmptyBlock(entrance.offset(9,y,z)),"Blocked royal ward");
        var queen=queens.getFirst();
        queen.customServerAiStep(level);
        guard.snapTo(Vec3.atBottomCenterOf(base.offset(plan.west,plan.decks[plan.decks.length-1]+1,plan.north)));
        queen.hurtServer(level,queen.damageSources().generic(),1);
        h.assertTrue(guard.alarm!=null && guard.alarm.kind==RipperAlarm.Kind.BROOD,"Far patrol missed distress call");
        for (int tick=0;tick<1800 && guard.investigating() && guard.distanceToSqr(queen)>36;tick++) {
            guard.customServerAiStep(level);
            guard.move(MoverType.SELF,guard.getDeltaMovement());
        }
        h.assertTrue(guard.distanceToSqr(queen)<=36,"Relief stopped at "+guard.position()+" en route to "+nest+" on "+plan.decks.length+" floors");
    }

    private static RipperQueen mother(ServerLevel level,BlockPos spot) {
        var q=WastesMobs.QUEEN.create(level,EntitySpawnReason.TRIGGERED);
        q.snapTo(spot,0,0);
        level.addFreshEntity(q);
        q.customServerAiStep(level);
        return q;
    }

    @GameTest public void returnToMother(GameTestHelper h) {
        var level=h.getLevel();
        var spot=stage(h,300);
        var q=mother(level,spot);
        q.bind(spot);
        var wild=WastesMobs.RIPPER.create(level,EntitySpawnReason.NATURAL);
        var outside=WastesMobs.RIPPER.create(level,EntitySpawnReason.NATURAL);
        wild.snapTo(spot.west(5),0,0);
        outside.snapTo(spot.below(10),0,0);
        level.addFreshEntity(wild);
        level.addFreshEntity(outside);
        q.hurtServer(level,q.damageSources().generic(),1);
        h.assertTrue(wild.investigating() && !outside.investigating(),"Call escaped the catacomb or missed a wild Ripper");
        var data=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        q.saveWithoutId(data);
        var restored=WastesMobs.QUEEN.create(level,EntitySpawnReason.LOAD);
        restored.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data.buildResult()));
        restored.customServerAiStep(level);
        var brood=level.getEntitiesOfClass(SoulLarva.class,new AABB(spot).inflate(4));
        h.assertTrue(restored.threatened() && !restored.isVehicle() && brood.size()==6,"Reload replenished the clutch");
        for (int i=0;i<165;i++) q.customServerAiStep(level);
        for (var larva : brood) larva.customServerAiStep(level);
        h.assertTrue(q.getPassengers().size()==6,"Survivors did not return");
        h.succeed();
    }

    @GameTest public void larvalPossession(GameTestHelper h) {
        var level=h.getLevel();
        var spot=stage(h,242);
        var q=mother(level,spot);
        h.assertTrue(q.getPassengers().size()==6,"Missing brood");
        var p=SpiritTests.player(h,1);
        p.snapTo(Vec3.atBottomCenterOf(spot.east(5)));
        var husk=EntityTypes.SKELETON.create(level,EntitySpawnReason.TRIGGERED);
        husk.snapTo(spot.east(4),0,0);
        LooseSouls.empty(husk);
        level.addFreshEntity(husk);
        q.tickCount=5;
        q.customServerAiStep(level);
        h.assertTrue(q.threatened() && !q.isVehicle(),"Brood did not detach");
        var brood=level.getEntitiesOfClass(SoulLarva.class,new AABB(spot).inflate(5));
        h.assertTrue(brood.size()==6,"Brood lost on launch");
        var larva=brood.getFirst();
        larva.snapTo(husk.position());
        larva.tickCount=80;
        larva.customServerAiStep(level);
        h.assertTrue(larva.isRemoved() && LostSouls.brood(husk) && !Ripper.hasSoul(husk),"Larva failed to inhabit or attracted a Ripper");
        LostSouls.unload(husk);
        LostSouls.restore(husk);
        h.assertTrue(LostSouls.brood(husk) && !SoulLarva.vessel(husk),"Defender lost on reload");
        float before=p.getHealth();
        for (int i=0;i<20;i++) LostSouls.tick();
        h.assertTrue(p.getHealth()<before,"Inhabited husk failed to protect queen");
        q.discard();
        for (int i=0;i<5;i++) LostSouls.tick();
        h.assertTrue(!Spirits.occupied(husk) && husk.isNoAi() && husk.isSilent() &&
                level.getEntitiesOfClass(SoulLarva.class,new AABB(spot).inflate(7)).size()==6,"Lost the larva or left a controlled host");
        h.succeed();
    }

    @GameTest public void soulOnlyBite(GameTestHelper h) {
        var level=h.getLevel();
        var spot=stage(h,277);
        var q=mother(level,spot);
        var p=SpiritTests.player(h,1);
        p.snapTo(Vec3.atBottomCenterOf(spot.east(2)));
        q.tickCount=5;
        for (int i=0;i<20;i++) q.customServerAiStep(level);
        p.snapTo(Vec3.atBottomCenterOf(spot.east(6)));
        q.customServerAiStep(level);
        p.snapTo(Vec3.atBottomCenterOf(spot.east(2)));
        var larva=level.getEntitiesOfClass(SoulLarva.class,new AABB(spot).inflate(5)).getFirst();
        larva.snapTo(p.position());
        float before=p.getHealth();
        larva.tickCount=80;
        larva.customServerAiStep(level);
        for (int i=1;i<RipperQueen.REACH_TICKS;i++) q.customServerAiStep(level);
        h.assertTrue(!SoulWastes.ghost(p) && p.getHealth()==before,"Retreat did not interrupt reach or larva bit flesh");
        q.customServerAiStep(level);
        h.assertTrue(SoulWastes.ghost(p),"Did not extract an exposed player");
        larva.snapTo(p.position());
        larva.customServerAiStep(level);
        h.assertTrue(p.getHealth()<before,"Larva failed to bite the exposed spirit");
        h.succeed();
    }
}
