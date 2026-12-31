package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static dev.thaums.soulwastes.SoulBlocks.*;

public class BlockTests {
    private static BlockPos origin(GameTestHelper h) { return h.absolutePos(new BlockPos(1, 12, 1)); }
    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
    }

    @GameTest public void experienceBank(GameTestHelper h) {
        var p = SpiritTests.player(h,1.5);
        var level = p.level();
        var pos = origin(h);
        level.setBlockAndUpdate(pos, Blocks.SOUL_SAND.defaultBlockState());
        var bottle = new ItemStack(LostSouls.bottles.get(LostSouls.Nature.TIMID));
        p.setItemInHand(InteractionHand.MAIN_HAND, bottle);
        bottle.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, hit(pos)));
        h.assertTrue(p.getMainHandItem().is(Items.GLASS_BOTTLE) && level.getBlockState(pos).is(SAND), "bottle did not infuse sand");
        p.snapTo(pos.getX()+0.5,pos.getY()+0.875,pos.getZ()+0.5);
        p.setOnGround(true);
        p.giveExperiencePoints(1402);
        var bank = (PossessedSand.Store)level.getBlockEntity(pos);
        p.tickCount = 10;
        PossessedSand.tick(p);
        h.assertTrue(bank.points() == 4, "standing still did not deposit");
        for (int i=0; i<360; i++) bank.deposit(p);
        h.assertTrue(bank.points()==1395 && p.totalExperience==7 && level.getBlockState(pos).getValue(PossessedSand.CHARGE)==5,
                "incorrect capacity, charge or debit");
        var saved = bank.saveWithoutMetadata(level.registryAccess());
        var copy = SAND.newBlockEntity(pos,level.getBlockState(pos));
        copy.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),saved));
        h.assertTrue(((PossessedSand.Store)copy).points()==1395,"bank failed to persist");
        var tool = new ItemStack(Items.DIAMOND_SHOVEL);
        tool.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH),1);
        var loot = Block.getDrops(level.getBlockState(pos),level,pos,bank,p,tool);
        h.assertTrue(loot.size()==1 && loot.getFirst().is(Items.SOUL_SAND),"Silk Touch kept possession");
        h.assertTrue(level.getEntitiesOfClass(ExperienceOrb.class,new AABB(pos)).isEmpty(),"XP leaked on charge change");
        level.destroyBlock(pos,true);
        // Equal-value drops can merge. getValue() is the XP per pickup in that stack.
        int amount = 0;
        for (var orb : level.getEntitiesOfClass(ExperienceOrb.class,new AABB(pos).inflate(1))) {
            var data = TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            orb.saveWithoutId(data);
            amount += orb.getValue() * data.buildResult().getIntOr("Count",1);
        }
        h.assertTrue(amount==1395,"XP payout was " + amount);
        h.succeed();
    }

    @GameTest public void curseBothHalves(GameTestHelper h) {
        var p = SpiritTests.player(h,1.5);
        var level = p.level();
        var left = origin(h);
        var right = left.east();
        p.snapTo(Vec3.atCenterOf(left.north(2)));
        var base = CHEST.defaultBlockState().setValue(ChestBlock.FACING,Direction.NORTH);
        level.setBlockAndUpdate(left,base.setValue(ChestBlock.TYPE,ChestType.LEFT));
        level.setBlockAndUpdate(right,base.setValue(ChestBlock.TYPE,ChestType.RIGHT));
        var storage = (CursedChest.Storage)level.getBlockEntity(right);
        storage.setItem(1,new ItemStack(Items.DIAMOND,5));
        var joined = ChestBlock.getContainer(CHEST,level.getBlockState(left),level,left,false);
        h.assertTrue(joined!=null && joined.getContainerSize()==54, "double chest did not join");
        level.getBlockState(left).useWithoutItem(level,p,hit(left));
        h.assertTrue(p.containerMenu!=p.inventoryMenu && p.containerMenu.stillValid(p), "unpowered chest blocked");
        level.setBlockAndUpdate(right.below(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.assertTrue(!p.containerMenu.stillValid(p),"powered chest stayed open");
        p.closeContainer();
        for (var at : new BlockPos[]{left,right}) {
            var state = level.getBlockState(at);
            h.assertTrue(state.getMenuProvider(level,at)==null, "menu leaked while powered");
            state.useWithoutItem(level,p,hit(at));
            h.assertTrue(p.containerMenu==p.inventoryMenu,"opened locked chest");
        }
        level.removeBlock(right.below(),false);
        h.assertTrue(storage.canOpen(p) && storage.getItem(1).getCount()==5,"unlock lost contents");
        h.succeed();
    }

    @GameTest public void growHarvestAndShear(GameTestHelper h) {
        var p = SpiritTests.player(h,1.5);
        var level = p.level();
        var root = origin(h);
        level.setBlockAndUpdate(root.below(), Blocks.SOUL_SAND.defaultBlockState());
        SHROOM.plant(level,root,true);
        level.setBlockAndUpdate(root.above(3),Blocks.STONE.defaultBlockState());
        var bottle = new ItemStack(LostSouls.bottles.get(LostSouls.Nature.KIND),2);
        p.setItemInHand(InteractionHand.MAIN_HAND,bottle);
        var ctx = new UseOnContext(p,InteractionHand.MAIN_HAND,hit(root.above()));
        bottle.useOn(ctx);
        h.assertTrue(bottle.getCount()==2 && level.getBlockState(root).is(SHROOM),"blocked growth spent soul");
        level.removeBlock(root.above(3),false);
        bottle.useOn(ctx);
        h.assertTrue(bottle.getCount()==1 && level.getBlockState(root).is(STEM),"soul did not make giant");
        var vine = BlockPos.betweenClosedStream(root.offset(-3,3,-3),root.offset(3,7,3))
                .filter(at -> level.getBlockState(at).is(VINE) && level.getBlockState(at).getValue(SpoulVine.FRUIT)==2)
                .findFirst().orElseThrow().immutable();
        var ripe = level.getBlockState(vine);
        h.assertTrue(level.getBlockState(vine.above()).is(CAP) && ripe.getLightEmission()>0,"unlit or unsupported fruit");
        ripe.useWithoutItem(level,p,hit(vine));
        var harvested = level.getBlockState(vine);
        h.assertTrue(harvested.getValue(SpoulVine.FRUIT)==1 && harvested.getLightEmission()==0,"bad harvest");
        var drops = Block.getDrops(harvested,level,vine,null,p,new ItemStack(Items.SHEARS));
        h.assertTrue(drops.size()==1 && drops.getFirst().is(VINE.asItem()),"shears lost the vine");
        h.assertTrue(VINE.defaultBlockState().getValue(SpoulVine.FRUIT)==0,"placed vines can produce");
        h.succeed();
    }

    @GameTest public void glassFloorLaunch(GameTestHelper h) {
        var p = SpiritTests.player(h,1.5);
        var level = p.level();
        var floor = origin(h);
        level.setBlockAndUpdate(floor,GLASS.defaultBlockState());
        var at = Vec3.atBottomCenterOf(floor.above());
        p.snapTo(at);
        var phase = new GlassPhasing(p,Direction.DOWN);
        h.assertTrue(phase.path(p)==GlassPhasing.Path.THROUGH,"single glass floor blocked");
        for (int i=0; i<12; i++) phase.advance(p,Direction.DOWN);
        h.assertTrue(p.getBoundingBox().maxY<floor.getY(),"floor phasing failed");
        p.snapTo(at);
        level.setBlockAndUpdate(floor.below(),GLASS.defaultBlockState());
        phase = new GlassPhasing(p,Direction.DOWN);
        h.assertTrue(phase.path(p)==GlassPhasing.Path.THICK,"double floor allowed phasing");
        for (int i=0; i<25; i++) phase.advance(p,Direction.DOWN);
        phase.advance(p,null);
        h.assertTrue(p.position().distanceToSqr(at)<0.0001 && p.getDeltaMovement().y>0.8,"no upward launch");
        level.setBlockAndUpdate(floor.below(),Blocks.STONE.defaultBlockState());
        h.assertTrue(phase.path(p)==GlassPhasing.Path.NONE,"could tunnel into stone");
        h.succeed();
    }

    @GameTest(maxTicks = 140) public void glassPreservesBeacon(GameTestHelper h) {
        var level = h.getLevel();
        // Large structure tests build high above adjacent test cells.
        // Keep the beam above their roofs regardless of chunk alignment.
        var pos = origin(h).atY(level.getMaxY()-5);
        for (var at : BlockPos.betweenClosed(pos.offset(-1,-1,-1),pos.offset(1,-1,1)))
            level.setBlockAndUpdate(at,Blocks.IRON_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(pos,Blocks.BEACON.defaultBlockState());
        level.setBlockAndUpdate(pos.above(),GLASS.defaultBlockState());
        var beacon = (BeaconBlockEntity)level.getBlockEntity(pos);
        // The base check only runs every 80 world ticks.
        h.succeedWhen(() -> {
            h.assertTrue(SoulSight.covered(level,pos) && !beacon.getBeamSections().isEmpty(),"glass blocked the beacon");
            level.removeBlock(pos.above(),false);
            h.assertTrue(!SoulSight.covered(level,pos),"beam remained hidden");
        });
    }

    @GameTest public void fortressLoot(GameTestHelper h) {
        var level = h.getLevel();
        var pos = origin(h);
        var bounds = new BoundingBox(pos);
        class Corridor extends StructurePiece {
            Corridor() { super(StructurePieceType.NETHER_FORTRESS_CASTLE_SMALL_CORRIDOR_LEFT_TURN, 0, bounds); }
            void chest() { createChest(level, bounds, level.getRandom(), pos, BuiltInLootTables.NETHER_BRIDGE, null); }
            @Override protected void addAdditionalSaveData(
                    net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext context,
                    net.minecraft.nbt.CompoundTag tag) {}
            @Override public void postProcess(net.minecraft.world.level.WorldGenLevel world,
                    net.minecraft.world.level.StructureManager manager, net.minecraft.world.level.chunk.ChunkGenerator generator,
                    net.minecraft.util.RandomSource random, BoundingBox box, net.minecraft.world.level.ChunkPos chunk, BlockPos root) {}
        }
        new Corridor().chest();
        h.assertTrue(level.getBlockEntity(pos) instanceof CursedChest.Storage chest
                && BuiltInLootTables.NETHER_BRIDGE.equals(chest.getLootTable()),"fortress lost loot table or chest");
        h.succeed();
    }
}
