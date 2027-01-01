package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

import static dev.thaums.soulwastes.SoulWastes.*;

public class ClawTests {
    private static ServerPlayer possess(GameTestHelper h, boolean elite) {
        var p=SpiritTests.player(h,1.5);
        var at=h.absolutePos(new BlockPos(2,112,2));
        p.snapTo(Vec3.atBottomCenterOf(at.north(2)));
        Spirits.separate(p,false);
        var r=(elite ? WastesMobs.REGENT : WastesMobs.RIPPER).create(p.level(),EntitySpawnReason.TRIGGERED);
        r.snapTo(Vec3.atBottomCenterOf(at));
        p.level().addFreshEntity(r);
        LooseSouls.empty(r);
        Spirits.enter(p,r);
        h.assertTrue(claws(p) && hands(p) && usesHostGear(p) && p.getAbilities().mayfly,"Missing claw inventory or flight");
        p.snapTo(r.position(),0,25);
        p.setOldPosAndRot();
        return p;
    }

    private static void advance(ServerPlayer p, int ticks) {
        var s=Spirits.of(p);
        for (int i=0;i<ticks;i++) {
            if (s.abilityDelay>0) s.abilityDelay--;
            s.host.tick(p);
        }
    }

    @GameTest public void royalGearStaysWithClawedHost(GameTestHelper h) {
        for (boolean elite : new boolean[]{false,true}) {
            var p=possess(h,elite);
            var body=Spirits.of(p).host.target;
            p.getInventory().setItem(20,p.getItemBySlot(EquipmentSlot.CHEST));
            p.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Regalia.QUEEN_CROWN));
            p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Regalia.QUEEN_MANTLE));
            Spirits.exitHost(p);
            h.assertTrue(body.getItemBySlot(EquipmentSlot.HEAD).is(Regalia.QUEEN_CROWN)
                    && body.getItemBySlot(EquipmentSlot.CHEST).is(Regalia.QUEEN_MANTLE)
                    && p.getInventory().isEmpty(),"Regalia did not stay on "+body.getType());
            Spirits.enter(p,body);
            h.assertTrue(p.getItemBySlot(EquipmentSlot.HEAD).is(Regalia.QUEEN_CROWN)
                    && p.getItemBySlot(EquipmentSlot.CHEST).is(Regalia.QUEEN_MANTLE)
                    && p.getInventory().getItem(20).is(elite ? Regalia.MANTLE : Regalia.RIPPER_CLOAK),
                    "Regalia or original cloak lost on re-entry");
            Spirits.exitHost(p);
        }
        h.succeed();
    }

    @GameTest public void regentKeepsOneMantle(GameTestHelper h) {
        var p=possess(h,true);
        var r=(Regent)Spirits.of(p).host.target;
        var chest=EquipmentSlot.CHEST;
        h.assertTrue(Regalia.mantled(p) && r.getItemBySlot(chest).isEmpty(),"Did not borrow the mantle");
        var saved=p.getAttachedOrThrow(STOWED).copy();
        h.assertTrue(!Regalia.mantled(HostControl.restore(p,saved).target),"Stowed Regent grew a second cloak");
        p.getInventory().setItem(20,p.getItemBySlot(chest));
        p.setItemSlot(chest,ItemStack.EMPTY);
        Spirits.exitHost(p);
        h.assertTrue(!Regalia.mantled(r) && p.getInventory().isEmpty(),"Unworn cloak re-equipped on release");
        Spirits.enter(p,r);
        h.assertTrue(!Regalia.mantled(p) && p.getInventory().getItem(20).is(Regalia.MANTLE),
                "Lost the unequipped cloak");
        p.setItemSlot(chest,p.getInventory().removeItemNoUpdate(20));
        Spirits.exitHost(p);
        h.assertTrue(Regalia.mantled(r) && p.getInventory().isEmpty(),"Failed to return mantle");
        h.succeed();
    }

    @GameTest public void legacyRegentPilot(GameTestHelper h) {
        var p=possess(h,true);
        Spirits.disconnect(p);
        var legacy=p.getAttachedOrThrow(STOWED).copy();
        legacy.remove("MantleIssued");
        p.setAttached(STOWED,legacy);
        p.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);
        Spirits.recover(p);
        h.assertTrue(Regalia.mantled(p) && !Regalia.mantled(Spirits.of(p).host.target),
                "Legacy pilot did not receive the original cloak");
        p.getInventory().setItem(20,p.getItemBySlot(EquipmentSlot.CHEST));
        p.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);
        Spirits.disconnect(p);
        Spirits.recover(p);
        h.assertTrue(!Regalia.mantled(p) && p.getInventory().getItem(20).is(Regalia.MANTLE),
                "A second login issued another cloak");
        p.getAbilities().flying=false;
        Spirits.tick();
        h.assertTrue(p.getAbilities().flying,"Server accepted a flight toggle from a Regent");
        Spirits.exitHost(p);
        Spirits.enter(p,Spirits.of(p).body);
        h.assertTrue(!p.getAbilities().mayfly && !p.getAbilities().flying,"Flight leaked into the original body");
        h.succeed();
    }

    @GameTest public void unrobedRegentStaysUnrobed(GameTestHelper h) {
        var level=h.getLevel();
        var r=WastesMobs.REGENT.create(level,EntitySpawnReason.TRIGGERED);
        h.assertTrue(Regalia.mantled(r),"Regent spawned without a mantle");
        r.snapTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2,95,2))));
        r.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        r.saveWithoutId(out);
        var data=out.buildResult();
        var loaded=WastesMobs.REGENT.create(level,EntitySpawnReason.LOAD);
        loaded.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
        h.assertTrue(loaded.getItemBySlot(EquipmentSlot.CHEST).isEmpty(),"Mantle reappeared after loading");
        level.addFreshEntity(loaded);
        loaded.hurtServer(level,level.damageSources().genericKill(),1000);
        var drops=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,loaded.getBoundingBox().inflate(3));
        h.assertTrue(drops.stream().noneMatch(e->e.getItem().is(Regalia.MANTLE))
                && drops.stream().anyMatch(e->e.getItem().is(Regalia.CLAW)),"Unrobed death loot");
        data.remove("MantleIssued");
        r.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
        h.assertTrue(Regalia.mantled(r),"Missing legacy mantle");
        h.succeed();
    }

    @GameTest public void ripperKeepsOneCloak(GameTestHelper h) {
        var p=possess(h,false);
        var r=(Ripper)Spirits.of(p).host.target;
        var chest=EquipmentSlot.CHEST;
        h.assertTrue(p.getItemBySlot(chest).is(Regalia.RIPPER_CLOAK) && r.getItemBySlot(chest).isEmpty(),
                "Ripper did not lend its cloak");
        h.assertTrue(HostControl.restore(p,p.getAttachedOrThrow(STOWED)).target.getItemBySlot(chest).isEmpty(),
                "Stowed Ripper duplicated its cloak");
        p.getInventory().setItem(20,p.getItemBySlot(chest));
        p.setItemSlot(chest,ItemStack.EMPTY);
        Spirits.exitHost(p);
        h.assertTrue(r.getItemBySlot(chest).isEmpty(),"Removed cloak came back");
        Spirits.enter(p,r);
        h.assertTrue(p.getItemBySlot(chest).isEmpty() && p.getInventory().getItem(20).is(Regalia.RIPPER_CLOAK),
                "Unequipped cloak lost or duplicated");
        p.setItemSlot(chest,p.getInventory().removeItemNoUpdate(20));
        Spirits.exitHost(p);
        h.assertTrue(r.getItemBySlot(chest).is(Regalia.RIPPER_CLOAK),"Missing cloak on release");
        var level=h.getLevel();
        r.hurtServer(level,level.damageSources().genericKill(),1000);
        var drops=level.getEntitiesOfClass(ItemEntity.class,r.getBoundingBox().inflate(3));
        h.assertTrue(drops.stream().filter(e->e.getItem().is(Regalia.RIPPER_CLOAK)).count()==1,
                "Expected one cloak from an equipped Ripper");
        h.succeed();
    }

    @GameTest public void legacyRipperCloak(GameTestHelper h) {
        var p=possess(h,false);
        Spirits.disconnect(p);
        var legacy=p.getAttachedOrThrow(STOWED).copy();
        legacy.remove("MantleIssued");
        p.setAttached(STOWED,legacy);
        p.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);
        Spirits.recover(p);
        h.assertTrue(Regalia.Robe.worn(p)==Regalia.Robe.RIPPER && Spirits.of(p).host.target.getItemBySlot(EquipmentSlot.CHEST).isEmpty(),
                "An older possessed Ripper should migrate the cloak to its pilot");
        p.getInventory().setItem(20,p.getItemBySlot(EquipmentSlot.CHEST));
        p.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);
        Spirits.disconnect(p);
        Spirits.recover(p);
        h.assertTrue(p.getItemBySlot(EquipmentSlot.CHEST).isEmpty() && p.getInventory().getItem(20).is(Regalia.RIPPER_CLOAK),
                "Reconnecting duplicated a Ripper cloak");
        h.succeed();
    }

    @GameTest public void clawsKeepTheirPack(GameTestHelper h) {
        var p=possess(h,false);
        var r=(Ripper)Spirits.of(p).host.target;
        h.assertTrue(p.getAttributeValue(Attributes.ATTACK_DAMAGE)==5,"Lost unarmed claw damage");
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));
        p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.TORCH,8));
        p.getInventory().setItem(20,new ItemStack(Items.COBBLESTONE,57));
        advance(p,1);
        h.assertTrue(!useAbility(p) && p.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(id("possession"))==null,
                "Claws multiplied weapon damage or blocked item use");
        Spirits.exitHost(p);
        h.assertTrue(p.getInventory().isEmpty() && !claws(p) && r.getMainHandItem().is(Items.IRON_PICKAXE)
                && r.getOffhandItem().getCount()==8,"Exit lost or duplicated a hand");
        Spirits.enter(p,r);
        h.assertTrue(p.getMainHandItem().is(Items.IRON_PICKAXE) && p.getOffhandItem().getCount()==8
                && p.getInventory().getItem(20).getCount()==57,"Re-entry lost cargo");
        var old=p.getAttachedOrThrow(STOWED).copy();
        old.putInt("soulwastes_form",MOB);
        h.assertTrue(HostControl.restore(p,old).form()==EQUIPPED,"Handless legacy save");
        h.succeed();
    }

    @GameTest public void graspAndDodge(GameTestHelper h) {
        var p=possess(h,false);
        var point=p.position().add(0,0,2.5);
        var cow=h.spawn(EntityTypes.COW,1,1,1);
        cow.snapTo(point);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_AXE));
        // The attack should follow a turn before the head animation catches up.
        p.setYHeadRot(90);
        ClawCombat.begin(p);
        h.assertTrue(p.hasAttached(WastesMobs.ACTION),"Grasp failed to start");
        advance(p,23);
        h.assertTrue(!cow.hasAttached(EMPTY),"No windup");
        cow.snapTo(point.add(0,0,5));
        advance(p,19);
        h.assertTrue(!cow.hasAttached(EMPTY),"Captured fleeing target");
        cow.snapTo(point);
        ClawCombat.begin(p);
        var wall=p.blockPosition().south();
        for(int i=0;i<3;i++) p.level().setBlockAndUpdate(wall.above(i),Blocks.STONE.defaultBlockState());
        advance(p,42);
        h.assertTrue(!cow.hasAttached(EMPTY),"Reached through cover");
        for(int i=0;i<3;i++) p.level().removeBlock(wall.above(i),false);
        p.setHealth(10);
        ClawCombat.begin(p);
        advance(p,24);
        h.assertTrue(cow.isNoAi() && cow.hasAttached(EMPTY) && cow.isAlive() && p.getHealth()==14
                && p.getMainHandItem().is(Items.IRON_AXE),"Failed to consume mob soul with a tool equipped");
        advance(p,18);
        ClawCombat.begin(p);
        h.assertTrue(!p.hasAttached(WastesMobs.ACTION),"Drained a body twice");
        h.succeed();
    }

    @GameTest public void graspCannotFollowAHostChange(GameTestHelper h) {
        var p=possess(h,false);
        var cow=h.spawn(EntityTypes.COW,1,1,1);
        cow.snapTo(p.position().add(0,0,2.5));
        ClawCombat.begin(p);
        advance(p,12);
        h.assertTrue(p.hasAttached(WastesMobs.ACTION),"Missing windup");
        LooseSouls.empty(cow);
        p.setHealth(10);
        advance(p,30);
        h.assertTrue(p.getHealth()==10,"Consumed an already extracted soul");
        cow.discard();
        var sheep=h.spawn(EntityTypes.SHEEP,1,1,1);
        sheep.snapTo(p.position().add(0,0,2.5));
        ClawCombat.begin(p);
        h.assertTrue(p.hasAttached(WastesMobs.ACTION),"Did not recover");
        Spirits.exitHost(p);
        ClawCombat.begin(p);
        h.assertTrue(!p.hasAttached(WastesMobs.ACTION) && !sheep.hasAttached(EMPTY),"Free spirit kept the attack");
        h.succeed();
    }

    @GameTest public void regentGraspAndSweep(GameTestHelper h) {
        var p=possess(h,true);
        var listener=SpiritTests.connect(h,3.5);
        listener.player().setGameMode(GameType.SPECTATOR);
        listener.player().snapTo(p.position().add(2,1,0));
        var zombie=h.spawn(EntityTypes.ZOMBIE,1,1,1);
        zombie.snapTo(p.position().add(0,0,2.5));
        ClawCombat.begin(p);
        h.assertTrue(!p.hasAttached(WastesMobs.ACTION),"A vacant zombie had a soul");
        LostSouls.invade(h.spawn(WastesMobs.SOUL,1,1,1),zombie);
        ClawCombat.begin(p);
        advance(p,24);
        h.assertTrue(!LostSouls.occupied(zombie) && zombie.isAlive(),"Did not consume the occupant");
        float health=zombie.getHealth();
        Spirits.ability(p);
        h.assertTrue(zombie.getHealth()==health,"Sweep bypassed grasp recovery");
        advance(p,18);
        p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.SHIELD));
        Spirits.ability(p);
        h.assertTrue(!useAbility(p) && zombie.getHealth()==health,"Shield triggered sweep");
        p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        h.assertTrue(useAbility(p),"Missing empty-hand sweep");
        Spirits.ability(p);
        h.assertTrue(zombie.getHealth()<health && Spirits.of(p).abilityDelay==40,"Lost Regent sweep");
        var pitches=new java.util.ArrayList<Float>();
        for (Object packet; (packet=listener.channel().readOutbound())!=null;)
            if (packet instanceof ClientboundSoundEntityPacket sound && sound.getId()==p.getId()
                    && sound.getSound().value()==SoundEvents.PLAYER_ATTACK_SWEEP) {
                h.assertTrue(sound.getSource()==SoundSource.PLAYERS,"Wrong channel for possessed claws");
                pitches.add(sound.getPitch());
            }
        h.assertTrue(pitches.equals(java.util.List.of(.90f,.85f)),"Possessed grasp and sweep pitches "+pitches);
        h.succeed();
    }

    @GameTest public void ripEjectsPlayerFromUndeadHost(GameTestHelper h) {
        var p=possess(h,false);
        var pilot=SpiritTests.player(h,3.5);
        pilot.snapTo(p.position().add(2,0,2.5));
        Spirits.separate(pilot,false);
        var original=Spirits.of(pilot).body;
        var zombie=h.spawn(EntityTypes.ZOMBIE,1,1,1);
        zombie.snapTo(p.position().add(0,0,2.5));
        Spirits.enter(pilot,zombie);
        h.assertTrue(form(pilot)==ZOMBIE,"Failed to possess zombie");
        pilot.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.BOW));
        ClawCombat.begin(p);
        advance(p,24);
        h.assertTrue(form(pilot)==FREE && Spirits.of(pilot).body==original && zombie.isAlive()
                && zombie.getMainHandItem().is(Items.BOW),"Failed to eject pilot and leave gear with host");
        h.succeed();
    }

    @GameTest public void playerGraspChecksPvp(GameTestHelper h) {
        var p=possess(h,true);
        var target=SpiritTests.player(h,3.5);
        target.snapTo(p.position().add(0,0,2.5));
        target.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND,5));
        var rules=p.level().getGameRules();
        var initial=rules.get(GameRules.PVP);
        try {
            rules.set(GameRules.PVP,false,p.level().getServer());
            ClawCombat.begin(p);
            h.assertTrue(!p.hasAttached(WastesMobs.ACTION),"PvP disabled");
            rules.set(GameRules.PVP,true,p.level().getServer());
            target.setGameMode(GameType.CREATIVE);
            ClawCombat.begin(p);
            h.assertTrue(!p.hasAttached(WastesMobs.ACTION),"Grasp targeted creative player");
            target.setGameMode(GameType.SURVIVAL);
            ClawCombat.begin(p);
            h.assertTrue(p.hasAttached(WastesMobs.ACTION),"Failed to target player");
            rules.set(GameRules.PVP,false,p.level().getServer());
            advance(p,42);
            h.assertTrue(form(target)==NORMAL,"PvP changed during windup");
            rules.set(GameRules.PVP,true,p.level().getServer());
            ClawCombat.begin(p);
            advance(p,24);
            var s=Spirits.of(target);
            h.assertTrue(form(target)==FREE && s.body!=null && s.procession==null
                    && target.getInventory().isEmpty() && s.body.getMainHandItem().getCount()==5,"Player rip lost body or invoked procession");
            target.snapTo(s.body.position().add(0,0,1));
            Spirits.enter(target,s.body);
            h.assertTrue(form(target)==NORMAL && target.getMainHandItem().getCount()==5,"Player failed to reclaim gear");
        } finally {
            rules.set(GameRules.PVP,initial,p.level().getServer());
        }
        h.succeed();
    }
}
