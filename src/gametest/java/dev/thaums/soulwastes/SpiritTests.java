package dev.thaums.soulwastes;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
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
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static dev.thaums.soulwastes.SoulWastes.*;

public class SpiritTests {
    static ServerPlayer player(GameTestHelper h, double x) {
        // Vanilla's in-level mock hardcodes Creative and never acknowledges loading.
        var server = h.getLevel().getServer();
        UUID id = UUID.randomUUID();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(id, "soul_" + id.toString().substring(0, 8)), false);
        var p = new ServerPlayer(server, h.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, p, cookie);
        p.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        p.setGameMode(GameType.SURVIVAL);
        p.setInvulnerableTime(0);
        p.snapTo(h.absoluteVec(new Vec3(x, 2, 1.5)));
        return p;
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
        Spirits.enter(p, s.body);
        h.assertTrue(!p.getAbilities().mayfly && s.body.isRemoved(), "flight or body left behind");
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
        zombie.hurtServer(h.getLevel(), zombie.damageSources().generic(), 5);
        h.assertTrue(zombie.getHealth() == health && p.getHealth() < p.getMaxHealth(), "shield failed");
        Spirits.disconnect(p);
        h.assertTrue(!Spirits.occupied(zombie) && zombie.getMainHandItem().getItem() == Items.IRON_SWORD &&
                p.getInventory().isEmpty() && !p.getAbilities().mayfly, "logout cleanup");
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
        Spirits.disconnect(p);
        h.assertTrue(skeleton.getMainHandItem().getDamageValue() == 7 && skeleton.getOffhandItem().getCount() == 3
                && skeleton.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET) && !skeleton.hasAttached(WEARER),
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
        Spirits.disconnect(p);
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
        bodyA.hurtServer(h.getLevel(), a.damageSources().generic(), 1000);
        h.assertTrue(b.isDeadOrDying() && a.isAlive() && form(a) == FREE, "death didn't eject surviving player");
        a.snapTo(bodyA.position()); // Fly back after being thrown out of the dying host.
        Spirits.enter(a, bodyA);
        h.assertTrue(a.getMainHandItem().getItem() == Items.DIAMOND && bodyB.isRemoved(), "wrong inventory on return");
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
        p.hurtServer(p.level(), p.damageSources().generic(), 1000);
        h.assertTrue(p.isAlive() && form(p) == AFTERLIFE && Spirits.of(p).body == null, "amulet didn't break on death");
        p.kill(p.level());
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
    public void lostSoulShield(GameTestHelper h) {
        var p = player(h, 1.5);
        var z = h.spawn(EntityTypes.ZOMBIE, 2, 2, 1);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LostSouls.bottles.get(LostSouls.Nature.NEUTRAL)));
        LostSouls.interact(p, InteractionHand.MAIN_HAND, z);
        h.assertTrue(Spirits.occupied(z) && p.getMainHandItem().getItem() == Items.GLASS_BOTTLE, "bottle was not used");
        float hp = z.getHealth();
        z.hurtServer(h.getLevel(), z.damageSources().generic(), 13);
        h.assertTrue(!Spirits.occupied(z) && z.getHealth() == hp, "lost soul didn't shield the host");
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
    public void ownerBootsInvader(GameTestHelper h) {
        var a = player(h, 1.5);
        var b = player(h, 2.5);
        b.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.ENDER_PEARL, 6));
        Spirits.separate(a, false);
        Spirits.separate(b, false);
        var bodyB = Spirits.of(b).body;
        Spirits.enter(a, bodyB);
        a.getMainHandItem().shrink(2);
        Spirits.enter(b, bodyB);
        h.assertTrue(form(a) == FREE && form(b) == NORMAL && b.getMainHandItem().getCount() == 4,
                "reclaim lost inventory changes or failed to eject invader");
        Spirits.disconnect(a);
        h.succeed();
    }
}
