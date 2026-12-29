package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.*;

import java.util.*;

import static dev.thaums.soulwastes.CatacombPlan.*;

public class WastesTests {
    @GameTest public void connectedMazes(GameTestHelper h) {
        var layouts = new HashSet<String>();
        for (long seed = 1; seed <= 128; seed++) {
            var plan = new CatacombPlan(seed);
            var queue = new ArrayDeque<Integer>();
            var seen = new HashSet<Integer>();
            var signature = new StringBuilder();
            queue.add(ENTRY);
            while (!queue.isEmpty()) {
                int cell = queue.removeFirst();
                if (!seen.add(cell)) continue;
                signature.append(plan.exits(cell));
                for (var d : plan.exits(cell)) {
                    int next = neighbor(cell, d);
                    h.assertTrue(plan.exits(next).contains(d.getOpposite()), "unpaired doorway");
                    queue.add(next);
                }
            }
            h.assertTrue(seen.size() == CELLS && plan.patrols.length == 3, "unreachable room or no patrol");
            layouts.add(signature.toString());
        }
        h.assertTrue(layouts.size() > 120, "repetitive maze layouts");
        h.succeed();
    }

    @GameTest public void vaultAndGhoulNest(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(new BlockPos(0,170,0));
        var ctx = StructurePieceSerializationContext.fromLevel(level);
        var piece = new Ruins.Piece(Ruins.Kind.CATACOMBS,origin,61);
        var loaded = (Ruins.Piece)Ruins.PIECE.load(ctx,piece.createTag(ctx));
        h.assertTrue(loaded.getLocatorPosition().equals(origin) && loaded.seed == 61 && loaded.kind == piece.kind,
                "changed ruin on reload");
        var plan = new CatacombPlan(loaded.seed);
        for (int cell=0; cell<CELLS; cell++) {
            if (plan.room(cell)!=Room.VAULT && plan.room(cell)!=Room.NEST) continue;
            var center = origin.offset(x(cell),RuinBuilder.FLOOR,z(cell));
            var clip = new BoundingBox(center).inflatedBy(7,10,7);
            new RuinBuilder(level,clip,origin,loaded.seed).build(loaded.kind);
            if (plan.room(cell)==Room.NEST) {
                h.assertTrue(level.getBlockEntity(center.below()) instanceof SpawnerBlockEntity spawner
                        && spawner.getSpawner().getOrCreateDisplayEntity(level,center.below()) instanceof SpoulGhoul,
                        "missing concealed Ghoul spawner");
                h.assertTrue(level.getBlockState(center.east(2).below()).is(SoulBlocks.CHEST), "missing nest loot");
                var p = SpiritTests.player(h,1.5);
                p.snapTo(Vec3.atBottomCenterOf(center.above()));
                var spawner = (SpawnerBlockEntity)level.getBlockEntity(center.below());
                var box = new AABB(center).inflate(5);
                for (int tick=0; tick<1200 && level.getEntitiesOfClass(SpoulGhoul.class,box).isEmpty(); tick++)
                    SpawnerBlockEntity.serverTick(level,center.below(),spawner.getBlockState(),spawner);
                h.assertTrue(!level.getEntitiesOfClass(SpoulGhoul.class,box).isEmpty(),"buried spawner unable to spawn");

            } else {
                var at = center.above();
                var state = level.getBlockState(at);
                h.assertTrue(state.is(SoulBlocks.CHEST) && CursedChest.locked(level,at,state), "vault is unlocked");
                var joined = ChestBlock.getContainer(SoulBlocks.CHEST,state,level,at,false);
                h.assertTrue(joined != null && joined.getContainerSize()==54, "vault not double");
                level.removeBlock(center,false);
                h.assertTrue(CursedChest.locked(level,at,state), "one redstone block opened the vault");
                level.removeBlock(center.east(),false);
                h.assertTrue(!CursedChest.locked(level,at,state), "vault stayed locked");
                h.assertTrue(level.getEntitiesOfClass(Ripper.class,new AABB(at).inflate(5)).size()==2, "missing guards");
            }
        }
        h.succeed();
    }

    @GameTest public void formationGap(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(1,127,1));
        for (var p : BlockPos.betweenClosed(at.offset(-6,0,-6),at.offset(6,0,6)))
            level.setBlockAndUpdate(p, Blocks.SOUL_SAND.defaultBlockState());
        var random = RandomSource.create(49);
        h.assertTrue(SpoulGrove.formation(level,at,random,true), "failed arch");
        h.assertTrue(level.isEmptyBlock(at.above()) && level.isEmptyBlock(at.above(2)), "arch is impassable");
        boolean cap = false;
        for (int y=4;y<=7;y++) cap |= level.getBlockState(at.above(y)).is(SoulBlocks.SANDSTONE);
        h.assertTrue(cap, "arch has no span");
        h.succeed();
    }

    @GameTest public void guideWithBottle(GameTestHelper h) { follow(h,true); }
    @GameTest public void guideWithoutBottle(GameTestHelper h) { follow(h,false); }

    private void follow(GameTestHelper h, boolean bottle) {
        var p = SpiritTests.player(h,1.5);
        var level = p.level();
        var pos = h.absolutePos(new BlockPos(1,bottle?194:223,1));
        var grave = pos.east(15).below(2);
        Ruins.chest(level,grave,Ruins.REMAINS,92);
        level.setBlockAndUpdate(grave.above(),Blocks.SOUL_SAND.defaultBlockState());
        var soul = h.spawn(WastesMobs.SOUL,1,2,1);
        soul.setNature(LostSouls.Nature.KIND);
        soul.setPos(Vec3.atCenterOf(pos));
        p.snapTo(soul.position().add(0,0,-1));
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.GLASS_BOTTLE,2));
        LostSouls.interact(p,InteractionHand.MAIN_HAND,soul);
        h.assertTrue(soul.isAlive() && p.getMainHandItem().getCount()==2, "caught the guide early");
        for (int i=0;i<3;i++) {
            p.snapTo(soul.position().add(0,0,-1));
            for (int j=0;j<17;j++) soul.customServerAiStep(level);
            if (i==0) h.assertTrue(soul.getX()>pos.getX()+4 && soul.getX()<grave.getX()-5, "guide skipped the first stop");
        }
        h.assertTrue(soul.blockPosition().equals(grave.above(2)) && !soul.isInvisible(), "guide off target");
        p.snapTo(Vec3.atCenterOf(grave.north(2)));
        if (!bottle) p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        level.removeBlock(grave.above(),false);
        var hit = new BlockHitResult(Vec3.atCenterOf(grave),Direction.UP,grave,false);
        level.getBlockState(grave).useWithoutItem(level,p,hit);
        h.assertTrue(p.containerMenu!=p.inventoryMenu,"couldn't loot remains");
        p.closeContainer();
        if (bottle) {
            h.assertTrue(soul.isRemoved() && p.getMainHandItem().getCount()==1 &&
                    p.getInventory().contains(new ItemStack(LostSouls.bottles.get(LostSouls.Nature.KIND))), "bottle not filled");
        } else {
            h.assertTrue(!level.getEntitiesOfClass(ExperienceOrb.class,p.getBoundingBox().inflate(2)).isEmpty(),"no XP");
            for (int i=0; i<25; i++) soul.customServerAiStep(level);
            h.assertTrue(soul.isRemoved(),"guide never ascended");
        }
        h.succeed();
    }
}
