package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.*;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static dev.thaums.soulwastes.SoulBlocks.*;

public class NobleTests {
    private Ripper post(GameTestHelper h,ServerPlayer player,int y) {
        var p=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(y);
        var level=h.getLevel();
        for (var tile:BlockPos.betweenClosed(p.offset(-2,-1,-2),p.offset(2,-1,2)))
            level.setBlock(tile,COINS.defaultBlockState(),2);
        var r=WastesMobs.RIPPER.create(level,EntitySpawnReason.STRUCTURE);
        r.snapTo(p,0,0);
        r.noble(p,p.below());
        level.addFreshEntity(r);
        player.snapTo(r.position().add(0,0,3));
        return r;
    }

    private void step(Ripper r) {
        r.tickCount+=5;
        r.customServerAiStep((net.minecraft.server.level.ServerLevel)r.level());
    }

    @GameTest public void goldenSkullBounds(GameTestHelper h) {
        var pos=h.absolutePos(BlockPos.ZERO);
        for (var face:Direction.Plane.HORIZONTAL) {
            var state=GOLDEN_SKULL.facing(face);
            var box=state.getShape(h.getLevel(),pos).bounds();
            boolean side=face.getAxis()==Direction.Axis.X;
            h.assertTrue(box.minY==0 && box.maxY==10.0/16
                    && box.minX==(side ? 3.5 : 3)/16 && box.maxX==1-box.minX
                    && box.minZ==(side ? 3 : 3.5)/16 && box.maxZ==1-box.minZ,
                    "Golden skull bounds do not fit the jaw facing "+face);
        }
        h.succeed();
    }

    @GameTest public void nobleRetaliates(GameTestHelper h) {
        var level=h.getLevel();
        var p=SpiritTests.player(h,1.5);
        var other=SpiritTests.player(h,2);
        var r=post(h,p,168);
        other.snapTo(r.position().add(1,0,0));
        var neighbour=post(h,p,168);
        neighbour.snapTo(r.position().add(4,0,0));
        for (boolean ranged:new boolean[]{false,true}) {
            p.snapTo(r.position().add(0,0,ranged ? 28 : 3));
            step(r);
            h.assertTrue(!r.hunts() && r.prey==null,"Aggressive before being attacked");
            var arrow=EntityTypes.ARROW.create(level,EntitySpawnReason.TRIGGERED);
            var hit=ranged ? p.damageSources().arrow(arrow,p) : p.damageSources().playerAttack(p);
            r.damageCooldownTime=0;
            h.assertTrue(r.hurtServer(level,hit,2),"Hit failed");
            step(r);
            step(neighbour);
            h.assertTrue(r.hunts() && r.prey==p && !r.sees(other) && !neighbour.hunts(),
                    "Noble failed to single out attacker or provoked neighbour");
            r.standDown();
        }
        r.discard();
        neighbour.discard();
        p.discard();
        other.discard();
        h.succeed();
    }

    @GameTest public void completedBreakOnly(GameTestHelper h) {
        var level=h.getLevel();
        var p=SpiritTests.player(h,1.5);
        var other=SpiritTests.player(h,2);
        var r=post(h,p,136);
        other.snapTo(r.position().add(1,0,0));
        var at=r.blockPosition().south(2).below();
        p.gameMode.handleBlockBreakAction(at,Action.START_DESTROY_BLOCK,Direction.UP,level.getMaxY(),1);
        p.gameMode.handleBlockBreakAction(at,Action.ABORT_DESTROY_BLOCK,Direction.UP,level.getMaxY(),2);
        p.gameEvent(GameEvent.PROJECTILE_SHOOT);
        RipperAlarm.ring(level,at.east(9));
        step(r);
        h.assertTrue(level.getBlockState(at).is(COINS) && !r.hunts() && !r.investigating()
                && r.getAttachedOrElse(WastesMobs.POSE,-1)==Ripper.RUMMAGE,"Aborted mining, sound or bystander interrupted the noble");
        var plain=at.east(2);
        level.setBlockAndUpdate(plain,OSSUARY.defaultBlockState());
        p.gameMode.destroyBlock(plain);
        h.assertTrue(!r.hunts(),"Ordinary stone counted as treasure");
        for (var block:java.util.List.of(COINS,GOLDEN_SKULL,GILDED_OSSUARY,GOLDEN_RIPPER_STATUE,
                GOLDEN_REGENT_STATUE,GOLDEN_HUMAN_RIPPER_STATUE,GOLDEN_HUMAN_REGENT_STATUE,GOLDEN_HUMAN_QUEEN_STATUE,
                Blocks.GOLD_BLOCK,Blocks.NETHER_GOLD_ORE,Blocks.RAW_GOLD_BLOCK,Blocks.GILDED_BLACKSTONE)) {
            level.setBlockAndUpdate(at,block.defaultBlockState());
            h.assertTrue(!r.hunts(),"Placement alerted a noble");
            h.assertTrue(p.gameMode.destroyBlock(at) && level.isEmptyBlock(at),"Could not break "+block);
            step(r);
            h.assertTrue(r.prey==p && !r.sees(other),"Noble did not identify the player who broke "+block);
            r.standDown();
        }
        other.discard();
        r.discard();
        p.discard();
        h.succeed();
    }

    @GameTest public void actualLootOnly(GameTestHelper h) {
        var level=h.getLevel();
        var p=SpiritTests.player(h,1.5);
        var r=post(h,p,112);
        var at=r.blockPosition().south(3).east();
        var other=at.east();
        for (int i=0;i<3;i++) {
            if (i==0) level.setBlockAndUpdate(at,Blocks.CHEST.defaultBlockState());
            if (i==1) {
                var state=CHEST.defaultBlockState().setValue(ChestBlock.FACING,Direction.NORTH);
                level.setBlockAndUpdate(at,state.setValue(ChestBlock.TYPE,ChestType.LEFT));
                level.setBlockAndUpdate(other,state.setValue(ChestBlock.TYPE,ChestType.RIGHT));
            }
            if (i==2) new RuinBuilder(level,new BoundingBox(at).inflatedBy(3),at,24)
                    .tomb(0,0,0,TOMB,Direction.EAST);
            var hit=new BlockHitResult(Vec3.atCenterOf(at),Direction.UP,at,false);
            level.getBlockState(at).useWithoutItem(level,p,hit);
            h.assertTrue(p.containerMenu instanceof ChestMenu,"No inventory "+i);
            var menu=(ChestMenu)p.containerMenu;
            var chest=menu.getContainer();
            int slot=chest.getContainerSize()-1;
            chest.clearContent();
            menu.setCarried(new ItemStack(Items.EMERALD,3));
            menu.clicked(slot,0,ContainerInput.PICKUP,p);
            h.assertTrue(!r.hunts() && chest.getItem(slot).getCount()==3,"Looking or depositing triggered pursuit");
            menu.clicked(slot,0,i==1 ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP,p);
            h.assertTrue(r.hunts() && chest.getItem(slot).isEmpty(),"Taking loot failed to alert "+i);
            p.closeContainer();
            r.standDown();
            level.removeBlock(at,false);
            level.removeBlock(other,false);
        }
        r.discard();
        p.discard();
        h.succeed();
    }

    @GameTest public void breakingLoadedStorage(GameTestHelper h) {
        var level=h.getLevel();
        var p=SpiritTests.player(h,1.5);
        var r=post(h,p,178);
        var at=r.blockPosition().south(3);
        level.setBlockAndUpdate(at,Blocks.CHEST.defaultBlockState());
        h.assertTrue(p.gameMode.destroyBlock(at) && !r.hunts(),"Breaking an empty chest counted as theft");
        level.setBlockAndUpdate(at,CHEST.defaultBlockState());
        ((CursedChest.Storage)level.getBlockEntity(at)).setItem(0,new ItemStack(Items.EMERALD));
        h.assertTrue(p.gameMode.destroyBlock(at) && r.hunts(),"Smashing a full chest bypassed the noble");
        r.standDown();
        new RuinBuilder(level,new BoundingBox(at).inflatedBy(3),at,24).tomb(0,0,0,TOMB,Direction.EAST);
        h.assertTrue(p.gameMode.destroyBlock(at.east()) && r.hunts(),"Smashing the foot bypassed the tomb's loot");
        r.discard();
        p.discard();
        h.succeed();
    }

    @GameTest public void screechAndReturn(GameTestHelper h) {
        var p=SpiritTests.player(h,1.5);
        // Reserve an isolated vertical band for the whole 24-block sight
        // radius. A responding noble can acquire another test's player.
        var r=post(h,p,236);
        var level=h.getLevel();
        var queen=WastesMobs.QUEEN.create(level,EntitySpawnReason.STRUCTURE);
        queen.snapTo(r.position().add(7,2,0));
        queen.bind(r.blockPosition().below(),QueenChamber.HEIGHT,true);
        level.addFreshEntity(queen);
        p.setAttached(SoulWastes.FORM,SoulWastes.FREE);
        step(r);
        h.assertTrue(!r.sees(p) && !r.inCombat(),"Noble hunted a free spirit");
        queen.tickCount=5;
        queen.customServerAiStep(level);
        h.assertTrue(r.investigating() && r.alarm.kind==RipperAlarm.Kind.BROOD,"Missed the Queen's actual screech");
        step(r);
        h.assertTrue(r.prey==p && r.getAttached(WastesMobs.POSE)==Ripper.RAGE,"Ignored intruder after screech");
        p.removeAttached(SoulWastes.FORM);
        p.discard();
        for (var e:java.util.List.copyOf(queen.getPassengers())) e.discard();
        queen.discard();
        boolean back=false;
        for (int i=0;i<1300;i++) {
            step(r);
            r.move(MoverType.SELF,r.getDeltaMovement());
            if (r.getAttachedOrElse(WastesMobs.POSE,-1)==Ripper.RUMMAGE) { back=true; break; }
        }
        h.assertTrue(back && !r.hunts(),"Never returned to the hoard, prey was "+r.prey);
        r.discard();
        h.succeed();
    }

    @GameTest public void nobleGestures(GameTestHelper h) {
        var p=SpiritTests.player(h,1.5);
        var r=post(h,p,228);
        NobleRipper.Sift last=null;
        for (int i=0;i<12;i++) {
            // Resume from an interruption. Each arrival starts at the start
            // of a gesture, independent of the previous world clock phase.
            r.pose(Ripper.IDLE);
            step(r);
            int action=r.getAttachedOrElse(WastesMobs.SIFT,-1);
            var current=NobleRipper.Sift.from(action);
            long now=h.getLevel().getGameTime();
            h.assertTrue(action!=-1 && current!=last && NobleRipper.Sift.age(now,action)==0,
                    "Replayed a gesture or started partway through");
            int contacts=0;
            for (int tick=0;tick<current.length+16;tick++) {
                int age=NobleRipper.Sift.age(now+tick,action);
                int frame=(int)current.frame(action,age);
                if (current.contact(frame)!=0) contacts++;
            }
            h.assertTrue(contacts==(current==NobleRipper.Sift.PEER ? 1 : 2),"Missed or repeated a coin strike");
            last=current;
        }
        h.assertTrue(h.getLevel().getBlockState(r.blockPosition().below()).is(COINS) && !r.hunts(),
                "Inspection disturbed the hoard");
        r.discard();
        p.discard();
        h.succeed();
    }

    @GameTest public void changeBanks(GameTestHelper h) {
        var p=SpiritTests.player(h,1.5);
        var r=post(h,p,88);
        var level=h.getLevel();
        var origin=r.blockPosition();
        step(r);
        h.assertTrue(r.getAttached(WastesMobs.POSE)==Ripper.RUMMAGE,"Did not begin sifting");
        // Simulate a destroyed bank without attributing the change to a player.
        for (var at:BlockPos.betweenClosed(origin.offset(-2,-1,-2),origin.offset(2,-1,2)))
            level.removeBlock(at,false);
        step(r);
        h.assertTrue(!r.hunts() && r.getAttached(WastesMobs.POSE)==Ripper.IDLE,"Raking thin air");
        for (var at:BlockPos.betweenClosed(origin.offset(-4,0,3),origin.offset(4,0,6)))
            level.setBlock(at,COINS.defaultBlockState(),2);
        for (int i=0;i<500;i++) {
            step(r);
            r.move(MoverType.SELF,r.getDeltaMovement());
            if (r.getAttachedOrElse(WastesMobs.POSE,-1)==Ripper.RUMMAGE) break;
        }
        h.assertTrue(r.getAttached(WastesMobs.POSE)==Ripper.RUMMAGE && r.getZ()>origin.getZ()+3
                && Math.abs(r.getY()-origin.getY()-1)<.2 && !r.hunts(),"Did not move to the raised bank");
        r.discard();
        p.discard();
        h.succeed();
    }

    @GameTest public void noblePostReload(GameTestHelper h) {
        var p=SpiritTests.player(h,1.5);
        var r=post(h,p,200);
        var level=h.getLevel();
        h.assertTrue(Regalia.Robe.worn(r)==Regalia.Robe.NOBLE,"Missing ceremonial cloak");
        r.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);
        NobleRipper.theft(p,p.blockPosition());
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        r.saveWithoutId(out);
        r.discard();
        var loaded=WastesMobs.RIPPER.create(level,EntitySpawnReason.LOAD);
        loaded.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult()));
        h.assertTrue(loaded.noble!=null && loaded.isGuard() && loaded.isPersistenceRequired()
                && loaded.sees(p) && Regalia.Robe.worn(loaded)==Regalia.Robe.NONE,"Reload lost the post, forgot a thief or duplicated the cloak");
        loaded.standDown();
        step(loaded);
        h.assertTrue(!loaded.sees(p),"Role depended on an equipped cloak");
        loaded.discard();
        p.discard();
        h.succeed();
    }
}
