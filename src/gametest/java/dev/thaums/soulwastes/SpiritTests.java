package dev.thaums.soulwastes;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import java.util.Set;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.network.CommonListenerCookie;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static dev.thaums.soulwastes.SoulWastes.*;

public class SpiritTests {
    static ServerPlayer player(GameTestHelper h, double x) {
        return connect(h, x).player();
    }

    record Session(ServerPlayer player, EmbeddedChannel channel) {}

    static Session connect(GameTestHelper h, double x) {
        // Vanilla's in-level mock hardcodes Creative and never acknowledges loading.
        var server = h.getLevel().getServer();
        UUID id = UUID.randomUUID();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(id, "soul_" + id.toString().substring(0, 8)), false);
        var p = new ServerPlayer(server, h.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        var channel = new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, p, cookie);
        p.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        p.setGameMode(GameType.SURVIVAL);
        p.setInvulnerableTime(0);
        p.snapTo(h.absoluteVec(new Vec3(x, 2, 1.5)));
        return new Session(p, channel);
    }

    @GameTest public void bodyExperience(GameTestHelper h) {
        var p = player(h, 1.5);
        p.giveExperiencePoints(100);
        p.setExperienceLevels(21);
        p.setExperiencePoints(5);
        float progress = p.experienceProgress;
        Spirits.separate(p, false);
        var s = Spirits.of(p);
        var orb = new ExperienceOrb(p.level(), p.position(), Vec3.ZERO, 13);
        p.level().addFreshEntity(orb);
        orb.playerTouch(p);
        p.giveExperiencePoints(7);
        p.giveExperienceLevels(2);
        p.setExperienceLevels(12);
        p.setExperiencePoints(2);
        h.assertTrue(orb.isAlive() && p.totalExperience == 0 && p.experienceLevel == 0 && p.experienceProgress == 0,
                "A spirit collected XP or took its body's levels");

        var zombie = h.spawn(EntityTypes.ZOMBIE, 2, 2, 1);
        Spirits.enter(p, zombie);
        h.assertTrue(form(p) == ZOMBIE && p.totalExperience == 0, "New zombie inherited XP");
        orb.playerTouch(p);
        h.assertTrue(!orb.isAlive() && p.totalExperience == 13, "Occupied body could not collect XP");
        Spirits.exitHost(p);
        h.assertTrue(p.totalExperience == 0, "XP followed the spirit out of the zombie");

        var cow = h.spawn(EntityTypes.COW, 2, 2, 2);
        cow.setAttached(EMPTY, true);
        Spirits.enter(p, cow);
        h.assertTrue(form(p) == MOB && p.totalExperience == 0, "Handless host inherited XP");
        p.giveExperiencePoints(55);
        Spirits.exitHost(p);
        Spirits.enter(p, zombie);
        h.assertTrue(p.totalExperience == 13 && p.experienceLevel == 1, "Zombie lost its XP");
        p.giveExperienceLevels(-1);
        Spirits.exitHost(p);
        Spirits.enter(p, cow);
        h.assertTrue(p.totalExperience == 55 && p.experienceLevel == 5, "Handless host lost its XP");
        Spirits.exitHost(p);
        Spirits.enter(p, zombie);
        h.assertTrue(p.totalExperience == 13 && p.experienceLevel == 0, "Spent XP returned");
        Spirits.exitHost(p);

        new HostKit(s.body).save();
        p.snapTo(s.body.position());
        Spirits.enter(p, s.body);
        h.assertTrue(form(p) == NORMAL && p.totalExperience == 100 && p.experienceLevel == 21
                && p.experienceProgress == progress, "Original level, fraction or total changed");
        h.succeed();
    }

    @GameTest public void xpDropsAtBody(GameTestHelper h) {
        var p = player(h, 1.5);
        p.setExperienceLevels(8);
        Spirits.separate(p, false);
        var body = Spirits.of(p).body;
        var area = body.getBoundingBox().inflate(1);
        p.snapTo(body.position().add(0, 10, 0));
        p.kill(p.level());
        int amount = 0;
        for (var orb : p.level().getEntitiesOfClass(ExperienceOrb.class, area)) {
            var data = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, p.registryAccess());
            orb.saveWithoutId(data);
            amount += orb.getValue() * data.buildResult().getIntOr("Count", 1);
        }
        h.assertTrue(amount == 56 && p.level().getEntitiesOfClass(ExperienceOrb.class,
                p.getBoundingBox().inflate(1)).isEmpty(), "XP duplicated or dropped away from the body: " + amount);
        h.succeed();
    }

    @GameTest public void retainedExperience(GameTestHelper h) {
        var p = player(h, 1.5);
        var world = p.level();
        var rules = world.getGameRules();
        boolean keep = rules.get(GameRules.KEEP_INVENTORY);
        try {
            rules.set(GameRules.KEEP_INVENTORY, true, world.getServer());
            p.giveExperiencePoints(55);
            Spirits.separate(p, false);
            var host = h.spawn(EntityTypes.ZOMBIE, 2, 2, 1);
            Spirits.enter(p, host);
            p.giveExperiencePoints(18);
            p.kill(world);
            h.assertTrue(p.totalExperience == 55 && p.experienceLevel == 5
                    && host.getAttachedOrThrow(BODY_XP).total() == 18, "Death mixed body and host XP");
            h.assertTrue(world.getEntitiesOfClass(ExperienceOrb.class, p.getBoundingBox().inflate(2)).isEmpty(),
                    "XP dropped with keepInventory enabled");
        } finally {
            rules.set(GameRules.KEEP_INVENTORY, keep, world.getServer());
        }
        h.succeed();
    }

    @GameTest public void legacyExperience(GameTestHelper h) {
        var p = player(h, 1.5);
        Spirits.separate(p, false);
        var key = Spirits.of(p).origin;
        Spirits.disconnect(p);
        var old = BodyStore.get(p, key);
        BodyStore.put(p, key, new BodyStore(old.dimension(), old.point(), old.yaw(), old.slot(),
                old.pack(), java.util.Optional.empty()));
        p.experienceLevel = 17;
        p.experienceProgress = .375f;
        Spirits.recover(p);
        h.assertTrue(p.experienceLevel == 0, "Legacy spirit kept its XP");
        Spirits.disconnect(p);
        Spirits.recover(p);
        Spirits.enter(p, Spirits.of(p).body);
        h.assertTrue(p.experienceLevel == 17 && p.experienceProgress == .375f, "Lost XP while upgrading");
        h.succeed();
    }

    @GameTest public void undeadHostsKeepHunger(GameTestHelper h) {
        var p=player(h,1.5);
        var food=p.getFoodData();
        food.setFoodLevel(13);
        food.setSaturation(0);
        food.addExhaustion(5); // A living body would spend a point next tick.
        Spirits.separate(p,false);
        for (var type:java.util.List.of(WastesMobs.DRAUGR,WastesMobs.GHOUL,
                EntityTypes.ZOMBIE,EntityTypes.SKELETON,EntityTypes.PHANTOM)) {
            var host=h.spawn(type,2,2,1);
            Spirits.enter(p,host);
            h.assertTrue(p.getAttached(HOST)==type,"Failed to enter "+type);
            for (int i=0;i<20;i++) {
                p.causeFoodExhaustion(6);
                food.tick(p);
            }
            h.assertTrue(food.getFoodLevel()==13,"Hunger fell in "+type);
            Spirits.exitHost(p);
            host.discard();
        }
        var cow=h.spawn(EntityTypes.COW,2,2,1);
        cow.setAttached(EMPTY,true);
        Spirits.enter(p,cow);
        h.assertTrue(p.getAttached(HOST)==EntityTypes.COW,"Failed to enter living host");
        food.tick(p);
        food.tick(p);
        h.assertTrue(food.getFoodLevel()==12,"Lost prior exhaustion or charged for undead activity");
        p.causeFoodExhaustion(4);
        food.tick(p);
        h.assertTrue(food.getFoodLevel()==11,"Living host stopped consuming food");
        Spirits.disconnect(p);
        h.succeed();
    }

    @GameTest public void draugrHealingAndStarvation(GameTestHelper h) {
        var p=player(h,1.5);
        var d=h.spawn(WastesMobs.DRAUGR,2,2,1);
        Spirits.separate(p,false);
        Spirits.enter(p,d);
        h.assertTrue(p.getAttached(HOST)==WastesMobs.DRAUGR,"Failed to enter Draugr");
        var food=p.getFoodData();
        p.setHealth(15);
        food.setFoodLevel(0);
        food.setSaturation(0);
        for (int i=0;i<100;i++) food.tick(p);
        h.assertTrue(p.getHealth()==15,"Starving player took damage in an undead host");
        food.setFoodLevel(20);
        food.setSaturation(6);
        for (int i=0;i<25;i++) food.tick(p);
        h.assertTrue(p.getHealth()>15 && food.getSaturationLevel()==6,"Undead healing or saturation changed");
        Spirits.exitHost(p);
        food.tick(p);
        h.assertTrue(food.getSaturationLevel()==6,"Undead healing cost carried over on exit");
        Spirits.disconnect(p);
        h.succeed();
    }

    @GameTest public void spiritContact(GameTestHelper h) {
        var p=player(h,1.5);
        var cow=h.spawn(EntityTypes.COW,2,2,1);
        var lost=h.spawn(WastesMobs.SOUL,2,2,1);
        var larva=h.spawn(WastesMobs.LARVA,2,2,1);
        for (var e:java.util.List.of(cow,lost,larva)) e.setPos(p.position().add(.22,0,0));
        p.setDeltaMovement(Vec3.ZERO);
        cow.push(p);
        h.assertTrue(p.getDeltaMovement().lengthSqr()>0,"Physical contact suppressed");
        p.setDeltaMovement(Vec3.ZERO);
        cow.setDeltaMovement(Vec3.ZERO);
        checkContact(h,p,lost);
        checkContact(h,p,larva);
        cow.setAttached(FORM,LOOSE);
        checkContact(h,p,cow);
        cow.removeAttached(FORM);
        for (int form:new int[]{FREE,AFTERLIFE}) {
            p.setAttached(FORM,form);
            checkContact(h,cow,p);
        }
        p.setAttached(FORM,EQUIPPED);
        cow.push(p);
        h.assertTrue(p.getDeltaMovement().lengthSqr()>0,"Physical host lost collisions");
        p.removeAttached(FORM);
        h.succeed();
    }

    private void checkContact(GameTestHelper h,LivingEntity physical,LivingEntity soul) {
        var velocity=new Vec3(.06,.02,.01);
        soul.setDeltaMovement(velocity);
        physical.push(soul);
        soul.push(physical);
        h.assertTrue(physical.getDeltaMovement().equals(Vec3.ZERO) && soul.getDeltaMovement().equals(velocity),
                "Spirit contact changed movement of "+soul.getType());
        h.assertTrue(soul.isIgnoringBlockTriggers() && !physical.isIgnoringBlockTriggers(),
                "Wrong block contact for "+soul.getType());
        h.assertTrue(!soul.isPushable() && soul.isPickable(),"Contact changed targeting");
        soul.setDeltaMovement(Vec3.ZERO);
    }

    @GameTest
    public void fruitAndReclaim(GameTestHelper h) {
        var p = player(h, 1.5);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FRUIT, 3));
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        FRUIT.finishUsingItem(p.getMainHandItem(), p.level(), p);
        Spirits.tick();
        var s = Spirits.of(p);
        h.assertTrue(s != null && p.getAbilities().flying && s.body.isAlive(), "fruit did not separate");
        h.assertTrue(p.getInventory().isEmpty() && !hands(p), "spirit has a physical inventory");
        h.assertTrue(!s.body.shouldBeSaved(), "temporary body saved");
        float health = p.getHealth();
        p.hurtServer(p.level(), p.damageSources().cactus(), 2);
        h.assertTrue(p.getHealth() == health, "contact injured a free spirit");
        s.body.hurtServer(p.level(), p.damageSources().cactus(), 2);
        h.assertTrue(p.getHealth() < health && p.getAttachedOrElse(FLASH, 0) == 1, "body damage not linked");
        var original = s.body;
        Spirits.enter(p, original);
        h.assertTrue(form(p) == FREE, "held fruit use immediately re-entered the body");
        for (int i = 0; i < 10; i++) Spirits.tick();
        Spirits.enter(p, original);
        h.assertTrue(!p.getAbilities().mayfly && original.isRemoved(), "flight or body left behind");
        h.assertTrue(p.getMainHandItem().getCount() == 2 && p.getItemBySlot(EquipmentSlot.CHEST).getItem() == Items.IRON_CHESTPLATE,
                "gear not restored");
        h.succeed();
    }

    @GameTest
    public void zombieLosesSpiritButSeesBody(GameTestHelper h) {
        var p = player(h, 1.5);
        var zombie = h.spawn(EntityTypes.ZOMBIE, 3, 2, 1);
        var combat = TargetingConditions.forCombat();
        var look = TargetingConditions.forNonCombat();
        zombie.setTarget(p);
        h.assertTrue(zombie.getTarget() == p && combat.test(h.getLevel(), zombie, p), "no initial target");
        Spirits.separate(p, false);
        var body = Spirits.of(p).body;
        h.assertTrue(zombie.getTarget() == null, "zombie kept chasing a spirit");
        zombie.setTarget(p);
        h.assertTrue(zombie.getTarget() == null && !combat.test(h.getLevel(), zombie, p)
                && !look.test(h.getLevel(), zombie, p), "zombie spotted a spirit");
        h.assertTrue(combat.test(h.getLevel(), zombie, body), "abandoned body was hidden");
        p.tickCount = 20;
        Spirits.tick();
        h.assertTrue(zombie.getTarget() == body, "zombie did not target the body");
        Spirits.enter(p, body);
        h.assertTrue(combat.test(h.getLevel(), zombie, p), "player stayed hidden after reclaiming");
        Spirits.separate(p, true);
        h.assertTrue(!combat.test(h.getLevel(), zombie, p), "zombie spotted an amulet spirit");
        Spirits.disconnect(p);
        h.succeed();
    }

    @GameTest
    public void zombieCanMineButSpiritCannot(GameTestHelper h) {
        var p = player(h, 1.5);
        var zombie = h.spawn(EntityTypes.ZOMBIE, 2, 2, 1);
        zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_PICKAXE));
        var stone = new BlockPos(2, 2, 3);
        h.setBlock(stone, Blocks.STONE);
        var pos = h.absolutePos(stone);
        var attack = AttackBlockCallback.EVENT.invoker();
        Spirits.separate(p, false);
        h.assertTrue(attack.interact(p, p.level(), InteractionHand.MAIN_HAND, pos, Direction.NORTH)
                == InteractionResult.FAIL && !p.gameMode.destroyBlock(pos), "spirit mined stone");
        h.assertBlockPresent(Blocks.STONE, stone);
        Spirits.enter(p, zombie);
        h.assertTrue(form(p) == ZOMBIE && attack.interact(p, p.level(), InteractionHand.MAIN_HAND,
                pos, Direction.NORTH) == InteractionResult.PASS, "zombie could not start mining");
        h.assertTrue(p.gameMode.destroyBlock(pos), "server refused zombie mining");
        h.assertBlockPresent(Blocks.AIR, stone);
        Spirits.exitHost(p);
        h.assertTrue(zombie.getMainHandItem().getDamageValue() == 1, "tool wear did not stay with zombie");
        Spirits.disconnect(p);
        h.succeed();
    }

    @GameTest
    public void possessionShieldsHost(GameTestHelper h) {
        var p = player(h, 1.5);
        var zombie = h.spawn(EntityTypes.ZOMBIE, 2, 2, 1);
        zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        float health = zombie.getHealth();
        Spirits.separate(p, false);
        Spirits.enter(p, zombie);
        h.assertTrue(form(p) == ZOMBIE && p.getMainHandItem().getItem() == Items.IRON_SWORD, "zombie control");
        h.assertTrue(p.level().getEntity(zombie.getId()) == null && p.canUsePortal(false), "duplicate body or blocked portal");
        p.hurtServer(h.getLevel(), p.damageSources().generic(), 5);
        h.assertTrue(zombie.getHealth() == health && p.getHealth() < p.getMaxHealth(), "shield failed");
        p.getInventory().setItem(33, new ItemStack(Items.OBSIDIAN, 12));
        p.getInventory().setItem(5, new ItemStack(Items.FLINT_AND_STEEL));
        p.igniteForSeconds(5);
        Spirits.tick();
        h.assertTrue(p.isOnFire() && p.getInventory().getItem(33).getCount() == 12, "fire or inventory lost");
        Spirits.exitHost(p);
        h.assertTrue(p.level().getEntity(zombie.getId()) == zombie && zombie.isOnFire() && !p.isOnFire()
                && p.getInventory().isEmpty(), "host did not return cleanly");
        Spirits.enter(p, zombie);
        h.assertTrue(p.getInventory().getItem(33).getCount() == 12 && p.getInventory().getItem(5).is(Items.FLINT_AND_STEEL),
                "stored inventory lost");
        Spirits.disconnect(p);
        Spirits.recover(p);
        h.assertTrue(form(p) == ZOMBIE && p.getMainHandItem().is(Items.IRON_SWORD)
                && p.getInventory().getItem(33).getCount() == 12, "session lost on reconnect");
        Spirits.exitHost(p);
        Spirits.enter(p, Spirits.of(p).body);
        h.assertTrue(form(p) == NORMAL && p.getInventory().isEmpty() && !p.getAbilities().mayfly, "return cleanup");
        h.succeed();
    }

    @GameTest
    public void skeletonGearSurvivesSlotChanges(GameTestHelper h) {
        var p = player(h, 1.5);
        p.getInventory().setSelectedSlot(6);
        p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND, 3));
        var skeleton = h.spawn(EntityTypes.SKELETON, 2, 2, 1);
        skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        skeleton.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SPECTRAL_ARROW, 4));
        skeleton.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        Spirits.separate(p, false);
        Spirits.enter(p, skeleton);
        var bow = p.getMainHandItem();
        h.assertTrue(form(p) == EQUIPPED && bow.is(Items.BOW) && p.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET)
                && skeleton.getMainHandItem().isEmpty(), "missing or duplicated gear");
        h.assertTrue(p.getProjectile(bow).is(Items.SPECTRAL_ARROW), "real ammunition must take priority");
        p.getOffhandItem().shrink(1);
        bow.setDamageValue(7);
        p.getInventory().setSelectedSlot(0);
        Spirits.tick();
        h.assertTrue(p.getInventory().getItem(6).is(Items.BOW), "scrolling dropped the bow");
        p.getInventory().setSelectedSlot(6);
        Spirits.exitHost(p);
        Spirits.enter(p, Spirits.of(p).body);
        h.assertTrue(skeleton.getMainHandItem().getDamageValue() == 7 && skeleton.getOffhandItem().getCount() == 3
                && skeleton.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET),
                "changed gear did not return");
        h.assertTrue(p.getMainHandItem().is(Items.DIAMOND) && p.getMainHandItem().getCount() == 3
                && p.getOffhandItem().isEmpty() && p.getProjectile(bow).isEmpty(), "player pack or ammunition leaked");
        h.succeed();
    }

    @GameTest
    public void pillagerLoadsCrossbow(GameTestHelper h) {
        var p = player(h, 1.5);
        var pillager = h.spawn(EntityTypes.PILLAGER, 2, 2, 1);
        pillager.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
        h.assertTrue(LooseSouls.rip(pillager, p), "could not extract pillager");
        Spirits.separate(p, false);
        Spirits.enter(p, pillager);
        var weapon = p.getMainHandItem();
        h.assertTrue(weapon.is(Items.CROSSBOW) && !useAbility(p) && p.getProjectile(weapon).has(DataComponents.INTANGIBLE_PROJECTILE),
                "pillager cannot use the crossbow");
        h.assertTrue(UseItemCallback.EVENT.invoker().interact(p, p.level(), InteractionHand.MAIN_HAND)
                == InteractionResult.PASS, "weapon use was intercepted");
        p.gameMode.useItem(p, p.level(), weapon, InteractionHand.MAIN_HAND);
        h.assertTrue(p.isUsingItem(), "crossbow did not start charging");
        weapon.onUseTick(p.level(), p, weapon.getUseDuration(p) - CrossbowItem.getChargeDuration(weapon, p));
        h.assertTrue(CrossbowItem.isCharged(weapon), "crossbow did not load");
        Spirits.exitHost(p);
        h.assertTrue(CrossbowItem.isCharged(pillager.getMainHandItem()) && p.getInventory().isEmpty(), "charged weapon lost");
        Spirits.disconnect(p);
        h.succeed();
    }

    @GameTest
    public void equippedHostUsesOffhand(GameTestHelper h) {
        var p = player(h, 1.5);
        var mob = h.spawn(EntityTypes.COW, 2, 2, 1);
        mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        mob.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        h.assertTrue(LooseSouls.rip(mob, p), "could not extract equipped mob");
        Spirits.separate(p, false);
        Spirits.enter(p, mob);
        h.assertTrue(p.getMainHandItem().is(Items.IRON_SWORD) && p.getOffhandItem().is(Items.SHIELD), "missing hands");
        p.gameMode.useItem(p, p.level(), p.getOffhandItem(), InteractionHand.OFF_HAND);
        h.assertTrue(p.isUsingItem() && p.getUseItem().is(Items.SHIELD), "shield blocked");
        Spirits.boot(mob);
        h.assertTrue(!p.isUsingItem() && p.getInventory().isEmpty() && mob.getOffhandItem().is(Items.SHIELD)
                && mob.getMainHandItem().is(Items.IRON_SWORD), "forced exit lost gear");
        Spirits.disconnect(p);
        h.succeed();
    }

    @GameTest
    public void villagerKeepsStorageAndGearSeparate(GameTestHelper h) {
        var p = player(h, 1.5);
        var v = h.spawn(EntityTypes.VILLAGER, 2, 2, 1);
        v.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_HOE));
        v.getInventory().setItem(0, new ItemStack(Items.CARROT, 15));
        h.assertTrue(LooseSouls.rip(v, p), "could not extract villager");
        Spirits.separate(p, false);
        Spirits.enter(p, v);
        Spirits.tick();
        h.assertTrue(p.getMainHandItem().is(Items.IRON_HOE) && p.getInventory().getItem(1).is(Items.CARROT),
                "villager inventory overwrote hand");
        Spirits.exitHost(p);
        h.assertTrue(v.getMainHandItem().is(Items.IRON_HOE) && v.getInventory().getItem(0).getCount() == 15,
                "villager inventory lost");
        h.succeed();
    }

    @GameTest
    public void chargeExtractAndReclaim(GameTestHelper h) {
        var p = player(h, 1.5);
        var scythe = new ItemStack(SCYTHE);
        p.setItemInHand(InteractionHand.MAIN_HAND, scythe);
        var cow = h.spawn(EntityTypes.COW, 2, 2, 1);
        for (int i = 0; i < 4; i++) {
            h.assertTrue(!SoulScythe.charged(p), "early full charge");
            scythe.hurtEnemy(cow, p);
        }
        h.assertTrue(SoulScythe.charged(p) && scythe.getBarWidth() == 13, "not charged");
        cow.hurtServer(h.getLevel(), p.damageSources().playerAttack(p), 5);
        h.assertTrue(cow.hasAttached(EMPTY) && cow.isNoAi() && !SoulScythe.charged(p), "charged strike failed");
        Spirits.separate(p, false);
        Spirits.enter(p, cow);
        h.assertTrue(form(p) == MOB, "empty host rejected");
        for (int i = 0; i < 150; i++) LooseSouls.tick();
        h.assertTrue(!cow.hasAttached(EMPTY) && form(p) == FREE, "soul did not reclaim and eject");
        Spirits.disconnect(p);
        h.succeed();
    }

    @GameTest
    public void livingSoulReclaimsOnLogout(GameTestHelper h) {
        var p = player(h, 1.5);
        var villager = h.spawn(EntityTypes.VILLAGER, 2, 2, 1);
        h.assertTrue(LooseSouls.rip(villager, p), "could not extract villager");
        Spirits.separate(p, false);
        Spirits.enter(p, villager);
        h.assertTrue(form(p) == VILLAGER, "could not possess villager");
        p.getInventory().setItem(20, new ItemStack(Items.EMERALD, 13));
        Spirits.disconnect(p);
        Spirits.recover(p);
        h.assertTrue(form(p) == FREE && !villager.hasAttached(EMPTY) && !p.hasAttached(STOWED)
                && villager.hasAttached(CARGO), "logout bypassed a living soul's right to return");
        Spirits.enter(p, Spirits.of(p).body);
        h.succeed();
    }

    @GameTest
    public void craftInPossessedInventory(GameTestHelper h) {
        var p = player(h, 1.5);
        var z = h.spawn(EntityTypes.ZOMBIE, 2, 2, 1);
        Spirits.separate(p, false);
        Spirits.enter(p, z);
        var menu = p.inventoryMenu;
        for (var slot : menu.getInputGridSlots()) slot.set(new ItemStack(Items.OAK_PLANKS));
        h.assertTrue(menu.getResultSlot().getItem().is(Items.CRAFTING_TABLE), "inventory crafting failed");
        menu.quickMoveStack(p, 0);
        h.assertTrue(p.getInventory().countItem(Items.CRAFTING_TABLE) == 1, "craft failed to move into pack");
        menu.getInputGridSlots().getFirst().set(new ItemStack(Items.DIAMOND, 5));
        Spirits.exitHost(p);
        h.assertTrue(p.getInventory().isEmpty(), "free spirit kept items");
        Spirits.enter(p, z);
        h.assertTrue(p.getInventory().countItem(Items.DIAMOND) == 5
                && p.getInventory().countItem(Items.CRAFTING_TABLE) == 1, "lost or duplicated crafting contents");
        Spirits.exitHost(p);
        Spirits.enter(p, Spirits.of(p).body);
        h.succeed();
    }

    @GameTest
    public void swappedPlayers(GameTestHelper h) {
        var a = player(h, 1.5);
        var b = player(h, 2.5);
        a.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND));
        b.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD));
        Spirits.separate(a, false);
        Spirits.separate(b, false);
        var bodyA = Spirits.of(a).body;
        var bodyB = Spirits.of(b).body;
        Spirits.enter(a, bodyB);
        Spirits.enter(b, bodyA);
        h.assertTrue(a.getMainHandItem().getItem() == Items.EMERALD && b.getMainHandItem().getItem() == Items.DIAMOND,
                "player swaps failed");
        b.hurtServer(h.getLevel(), a.damageSources().generic(), 1000);
        h.assertTrue(b.isDeadOrDying() && a.isAlive() && form(a) == BORROWED
                && a.getMainHandItem().is(Items.EMERALD), "other soul's death ended possession");
        Spirits.exitHost(a);
        Spirits.enter(a, Spirits.of(a).body);
        h.assertTrue(a.getMainHandItem().getItem() == Items.DIAMOND, "wrong inventory on return");
        h.succeed();
    }

    @GameTest
    public void amulet(GameTestHelper h) {
        var p = player(h, 1.5);
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(AMULET));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND, 5));
        Spirits.separate(p, false);
        var s = Spirits.of(p);
        Spirits.tick();
        h.assertTrue(s.preservation == Spirits.FULL, "amulet did not pause drain");
        Spirits.enter(p, s.body);
        p.setExperienceLevels(3);
        p.hurtServer(p.level(), p.damageSources().generic(), 1000);
        h.assertTrue(p.isAlive() && form(p) == AFTERLIFE && Spirits.of(p).body == null, "amulet didn't break on death");
        h.assertTrue(p.experienceLevel == 0 && !p.level().getEntitiesOfClass(ExperienceOrb.class,
                p.getBoundingBox().inflate(1)).isEmpty(), "Final flight carried the body's XP away");
        p.snapTo(p.position().add(0, 5, 0));
        p.kill(p.level());
        h.assertTrue(p.level().getEntitiesOfClass(ExperienceOrb.class, p.getBoundingBox().inflate(1)).isEmpty(),
                "Final death duplicated XP");
        var drops = p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(2),
                item -> item.getItem().getItem() == CASING);
        h.assertTrue(drops.size() == 1, "missing casing");
        var contents = drops.getFirst().getItem().get(DataComponents.CONTAINER);
        h.assertTrue(contents.nonEmptyItemCopyStream().mapToInt(ItemStack::getCount).sum() == 5, "casing contents");
        h.succeed();
    }

    @GameTest
    public void thinWallsOnly(GameTestHelper h) {
        var p = player(h, 1.69);
        h.setBlock(2, 2, 1, Blocks.STONE);
        h.assertTrue(Phasing.destination(p, Direction.EAST) != null, "one layer should pass");
        h.setBlock(3, 2, 1, Blocks.STONE);
        h.assertTrue(Phasing.destination(p, Direction.EAST) == null, "two layers should block");
        h.setBlock(3, 2, 1, Blocks.AIR);
        h.setBlock(2, 2, 1, Blocks.OBSIDIAN);
        h.assertTrue(Phasing.destination(p, Direction.EAST) == null, "obsidian should block");
        h.succeed();
    }

    @GameTest
    public void preservationAndSoulDamage(GameTestHelper h) {
        var p = player(h, 1.5);
        var attacker = player(h, 2.5);
        Spirits.separate(p, false);
        var s = Spirits.of(p);
        Spirits.tick();
        int near = Spirits.FULL - s.preservation;
        p.snapTo(s.body.position().add(48, 0, 0));
        Spirits.tick();
        h.assertTrue(Spirits.FULL - near - s.preservation > near, "distance has no effect");
        float hp = p.getHealth();
        p.hurtServer(p.level(), attacker.damageSources().playerAttack(attacker), 4);
        h.assertTrue(p.getHealth() == hp, "ordinary attack hit a spirit");
        attacker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SCYTHE));
        p.hurtServer(p.level(), attacker.damageSources().playerAttack(attacker), 4);
        h.assertTrue(p.getHealth() < hp && p.getAttachedOrElse(FLASH, 0) == 2, "soul hit did not flash white");
        p.damageCooldownTime = 0;
        s.preservation = 1;
        hp = p.getHealth();
        p.tickCount = 20;
        Spirits.tick();
        h.assertTrue(p.getHealth() < hp, "depletion did not wither");
        Spirits.disconnect(p);
        h.succeed();
    }

    @GameTest
    public void lostSoulHostDamage(GameTestHelper h) {
        var p = player(h, 1.5);
        var z = h.spawn(EntityTypes.ZOMBIE, 2, 2, 1);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LostSouls.bottles.get(LostSouls.Nature.NEUTRAL)));
        LostSouls.interact(p, InteractionHand.MAIN_HAND, z);
        h.assertTrue(Spirits.occupied(z) && p.getMainHandItem().getItem() == Items.GLASS_BOTTLE, "bottle was not used");
        float hp = z.getHealth();
        var hit = p.damageSources().playerAttack(p);
        h.assertTrue(z.hurtServer(h.getLevel(), hit, 13) && z.getHealth() < hp && Spirits.occupied(z),
                "physical hit went to the Lost Soul instead of the zombie");
        h.assertTrue(!z.hurtServer(h.getLevel(), hit, 13), "occupied zombie ignored hurt cooldown");
        LostSouls.tick();
        h.assertTrue(z.isAggressive() && z.getCurrentSwing() != null && p.getHealth() < p.getMaxHealth(),
                "neutral soul did not retaliate with its host's melee attack");
        z.hurtServer(h.getLevel(), hit, 100);
        LostSouls.tick();
        var freed=h.getLevel().getEntitiesOfClass(LostSoul.class,z.getBoundingBox().inflate(2),LivingEntity::isAlive);
        h.assertTrue(!z.isAlive() && !Spirits.occupied(z) && freed.size()==1
                && freed.getFirst().nature()==LostSouls.Nature.NEUTRAL && freed.getFirst().isPersistenceRequired(),
                "host death failed to release exactly one matching bottled soul");
        h.succeed();
    }

    @GameTest
    public void slayLooseSoulWithStoredCharge(GameTestHelper h) {
        var p = player(h, 1.5);
        var cow = h.spawn(EntityTypes.COW, 2, 2, 1);
        ItemStack tool = new ItemStack(SCYTHE);
        p.setItemInHand(InteractionHand.MAIN_HAND, tool);
        p.attack(cow);
        h.assertTrue(tool.getBarWidth() == 3, "first melee hit did not charge");
        for (int i = 0; i < 3; i++) {
            p.tickCount += 24000;
            tool.inventoryTick(p.level(), p, EquipmentSlot.MAINHAND);
            tool.hurtEnemy(cow, p);
        }
        p.tickCount += 24000;
        tool.inventoryTick(p.level(), p, EquipmentSlot.MAINHAND);
        h.assertTrue(SoulScythe.charged(p), "charge expired");
        p.getInventory().setItem(1, new ItemStack(SCYTHE));
        p.getInventory().setSelectedSlot(1);
        h.assertTrue(!SoulScythe.charged(p), "another scythe inherited charge");
        p.getInventory().setSelectedSlot(0);
        Spirits.separate(p, false);
        Spirits.enter(p, Spirits.of(p).body);
        h.assertTrue(SoulScythe.charged(p), "charge lost when stored in body");
        h.assertTrue(LooseSouls.rip(cow, p), "extraction failed");
        var soul = p.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                cow.getBoundingBox().inflate(1), e -> form(e) == LOOSE).getFirst();
        soul.hurtServer(h.getLevel(), p.damageSources().playerAttack(p), 1);
        h.assertTrue(soul.isRemoved() && cow.hasAttached(EMPTY) && HostControl.available(cow), "vacant body lost");
        h.assertTrue(!SoulScythe.charged(p), "charge still present after use");
        h.succeed();
    }

    @GameTest
    public void pvpHitsPlayerControllingBody(GameTestHelper h) {
        var pilot = player(h, 1.5);
        var owner = player(h, 2.5);
        var attacker = player(h, 3.5);
        var level = h.getLevel();
        var zombie = h.spawn(EntityTypes.ZOMBIE, 2, 2, 1);
        float mobHp = zombie.getHealth();
        Spirits.separate(pilot, false);
        Spirits.enter(pilot, zombie);
        float hp = pilot.getHealth();
        var hit = attacker.damageSources().playerAttack(attacker);
        h.assertTrue(pilot.hurtServer(level, hit, 3) && pilot.getHealth() < hp && form(pilot) == ZOMBIE
                && zombie.getHealth() == mobHp, "PvP hit missed the pilot or damaged the stowed mob");
        Spirits.exitHost(pilot);
        zombie.discard();

        owner.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        Spirits.separate(owner, false);
        float ownerHp = owner.getHealth();
        Spirits.enter(pilot, Spirits.of(owner).body);
        h.assertTrue(form(pilot) == BORROWED && pilot.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE),
                "did not take control of the armored body");
        // Vanilla applies the new equipment modifiers on the first player tick.
        pilot.doTick();
        h.assertTrue(pilot.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR) > 0,
                "borrowed chestplate has no active armor");
        pilot.damageCooldownTime = 0;
        hp = pilot.getHealth();
        h.assertTrue(pilot.hurtServer(level, hit, 4)
                && pilot.getHealth() < hp && pilot.getHealth() > hp - 4 && owner.getHealth() == ownerHp,
                "PvP hit bypassed borrowed armor or hurt the displaced owner");
        LostSouls.punch(owner, pilot);
        h.assertTrue(form(pilot) == BORROWED, "a spirit punch expelled a player");
        Spirits.enter(owner, pilot);
        h.assertTrue(form(owner) == NORMAL && form(pilot) == FREE, "owner could not reclaim after a PvP hit");
        Spirits.disconnect(pilot);
        h.succeed();
    }

    @GameTest
    public void chargedScytheEjectsInvader(GameTestHelper h) {
        var a = player(h, 1.5);
        var b = player(h, 2.5);
        var attacker = player(h, 3.5);
        b.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND, 8));
        Spirits.separate(a, false);
        Spirits.separate(b, false);
        Spirits.enter(a, Spirits.of(b).body);
        a.getInventory().setItem(30, new ItemStack(Items.EMERALD, 7));
        Spirits.disconnect(a);
        Spirits.disconnect(b);
        Spirits.recover(a);
        h.assertTrue(form(a) == BORROWED && a.canUsePortal(false), "owner logout blocked play");
        var scythe = new ItemStack(SCYTHE);
        attacker.setItemSlot(EquipmentSlot.MAINHAND, scythe);
        for (int i = 0; i < 4; i++) scythe.hurtEnemy(a, attacker);
        a.hurtServer(h.getLevel(), attacker.damageSources().playerAttack(attacker), 4);
        h.assertTrue(form(a) == FREE && a.getInventory().isEmpty() && !SoulScythe.charged(attacker), "scythe failed to eject");
        Spirits.recover(b);
        Spirits.enter(b, Spirits.of(b).body);
        h.assertTrue(b.getInventory().getItem(30).getCount() == 7 && b.getMainHandItem().getCount() == 8,
                "body inventory lost when vacated offline");
        Spirits.disconnect(a);
        h.succeed();
    }

    @GameTest
    public void travelWithFullInventory(GameTestHelper h) {
        var p = player(h, 1.5);
        var zombie = h.spawn(EntityTypes.ZOMBIE, 2, 2, 1);
        p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.APPLE, 6));
        Spirits.separate(p, false);
        Spirits.enter(p, zombie);
        var original = Spirits.of(p).body;
        for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Items.STONE, i + 1));
        var nether = p.level().getServer().getLevel(Level.NETHER);
        var end = p.level().getServer().getLevel(Level.END);
        for (var level : java.util.List.of(nether, end)) {
            h.assertTrue(p.canUsePortal(false), "portal denied while possessed");
            p.teleportTo(level, 2.5, 100, 2.5, Set.of(), 0, 0, true);
            Spirits.tick();
            h.assertTrue(p.level() == level && form(p) == ZOMBIE && original.level() == h.getLevel(),
                    "dimension change broke possession");
        }
        Spirits.exitHost(p);
        // The destination chunk may still be outside the entity tracking range on tick zero.
        h.assertTrue(zombie.level() == end && end.getEntityManager().isLoaded(zombie.getUUID())
                && !h.getLevel().getEntityManager().isLoaded(zombie.getUUID()), "wrong release dimension");
        h.assertTrue(p.getInventory().isEmpty(), "pack stayed with the free soul");
        Spirits.enter(p, zombie);
        for (int i = 0; i < 36; i++) h.assertTrue(p.getInventory().getItem(i).getCount() == i + 1,
                "host slot lost on dimension change");
        Spirits.exitHost(p);
        p.teleportTo(h.getLevel(), original.getX(), original.getY(), original.getZ(), Set.of(), 0, 0, true);
        Spirits.enter(p, original);
        h.assertTrue(form(p) == NORMAL && p.getMainHandItem().is(Items.APPLE), "original body lost");
        zombie.discard();
        h.succeed();
    }

    @GameTest
    public void ownerBootsInvader(GameTestHelper h) {
        var a = player(h, 1.5);
        var b = player(h, 2.5);
        b.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.ENDER_PEARL, 6));
        a.giveExperiencePoints(82);
        b.giveExperiencePoints(30);
        Spirits.separate(a, false);
        Spirits.separate(b, false);
        var bodyB = Spirits.of(b).body;
        Spirits.enter(a, bodyB);
        var late = h.spawn(WastesMobs.LARVA, 1, 1, 1);
        LostSouls.invade(late, bodyB, null);
        LostSouls.invade(late, a, null);
        h.assertTrue(late.isAlive() && !LostSouls.occupied(bodyB) && !LostSouls.occupied(a)
                && Spirits.physical(bodyB) == a, "larva entered a borrowed player body");
        late.discard();
        h.assertTrue(a.totalExperience == 30 && b.totalExperience == 0, "Wrong body XP on invasion");
        a.giveExperiencePoints(9);
        a.getMainHandItem().shrink(2);
        Spirits.disconnect(b);
        Spirits.disconnect(a);
        Spirits.recover(b);
        Spirits.recover(a);
        h.assertTrue(Spirits.of(b).body == null && a.getMainHandItem().getCount() == 4
                && a.getAttachedOrThrow(PROFILE).partialProfile().id().equals(b.getUUID()), "borrowed body lost or duplicated");
        h.assertTrue(a.totalExperience == 39 && b.totalExperience == 0, "Host XP lost on reconnect");
        Spirits.enter(b, a);
        h.assertTrue(form(a) == FREE && form(b) == NORMAL && b.getMainHandItem().getCount() == 4,
                "reclaim lost inventory changes or failed to eject invader");
        h.assertTrue(a.totalExperience == 0 && b.totalExperience == 39, "XP failed to return to owner");
        a.snapTo(Spirits.of(a).body.position());
        Spirits.enter(a, Spirits.of(a).body);
        h.assertTrue(a.totalExperience == 82, "Invader's own XP changed");
        h.succeed();
    }
}
