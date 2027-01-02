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

    @GameTest public void weatheredDraugr(GameTestHelper h) {
        var p=SpiritTests.player(h,1.5);
        var level=p.level();
        var pos=origin(h);
        var pick=new ItemStack(Items.DIAMOND_PICKAXE);
        var silk=pick.copy();
        silk.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH),1);
        for (var relic:java.util.List.of(SKULL,BONES)) {
            var state=relic.defaultBlockState();
            level.setBlockAndUpdate(pos,state);
            p.setItemInHand(InteractionHand.MAIN_HAND,silk);
            state.attack(level,pos,p);
            var drops=Block.getDrops(state,level,pos,null,p,silk);
            h.assertTrue(level.getBlockState(pos)==state && drops.size()==1 && drops.getFirst().is(relic.asItem()),"Silk Touch failed");
            p.setItemInHand(InteractionHand.MAIN_HAND,pick);
            state.attack(level,pos,p);
            h.assertTrue(level.isEmptyBlock(pos) && Block.getDrops(state,level,pos,null,p,pick).isEmpty(),"Relic survived a hit");
            level.setBlockAndUpdate(pos,state);
            p.setOnGround(true);
            ((BrittleRemains)relic).entityInside(state,level,pos,p,null,true);
            h.assertTrue(level.isEmptyBlock(pos),"Relic survived trampling");
        }
        for (var block:java.util.List.of(OSSUARY,COINS,BONE_PILE)) {
            level.setBlockAndUpdate(pos,block.defaultBlockState());
            h.assertTrue(EGG.facing(Direction.UP).canSurvive(level,pos.above()),"Egg cannot attach to "+block);
        }
        h.succeed();
    }

    @GameTest public void generatedOfferings(GameTestHelper h) {
        var p=SpiritTests.player(h,1.5);
        var level=p.level();
        var head=origin(h);
        var foot=head.east();
        p.snapTo(Vec3.atCenterOf(head.north(2)));
        for (var at:java.util.List.of(foot,head))
            new RuinBuilder(level,new BoundingBox(at),head,17).tomb(0,0,0,TOMB,Direction.EAST);
        var storage=(ClosedSarcophagus.Storage)level.getBlockEntity(head);
        var other=(ClosedSarcophagus.Storage)level.getBlockEntity(foot);
        var data=storage.saveWithoutMetadata(level.registryAccess());
        var copy=TOMB.newBlockEntity(head,level.getBlockState(head));
        copy.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
        h.assertTrue(Ruins.SARCOPHAGUS.equals(copy.getLootTable()) && copy.getLootTableSeed()==storage.getLootTableSeed()
                && other.getLootTable()==null,"Lost or duplicated offering table");
        level.getBlockState(foot).useWithoutItem(level,p,hit(foot));
        h.assertTrue(storage.getLootTable()==null && !storage.isEmpty(),"Opening foot did not generate offerings");
        p.closeContainer();
        storage.clearContent();
        level.getBlockState(head).useWithoutItem(level,p,hit(head));
        h.assertTrue(storage.isEmpty() && other.isEmpty(),"Offerings regenerated");
        p.closeContainer();
        h.succeed();
    }

    @GameTest public void crackedPaving(GameTestHelper h) {
        var p=SpiritTests.player(h,1.5);
        var level=p.level();
        var start=origin(h);
        var second=start.east();
        var island=start.south().east(2);
        var intact=CRUMBLING.defaultBlockState();
        for (var tile:java.util.List.of(start,second,island)) level.setBlockAndUpdate(tile,intact);
        p.snapTo(Vec3.atBottomCenterOf(start.above()));
        p.setOnGround(true);
        CRUMBLING.stepOn(level,start,intact,p);
        CRUMBLING.stepOn(level,second,level.getBlockState(second),p);
        h.assertTrue(level.getBlockState(start).getValue(CrumblingSandstone.STRESS)==2
                && level.getBlockState(second).getValue(CrumblingSandstone.STRESS)==1
                && level.getBlockState(island)==intact,"Cracks crossed a gap or a seam broke the floor");
        p.snapTo(Vec3.atBottomCenterOf(island.above()));
        CRUMBLING.tick(level.getBlockState(start),level,start,level.getRandom());
        p.snapTo(Vec3.atBottomCenterOf(second.above()));
        p.setOnGround(true);
        CRUMBLING.stepOn(level,second,level.getBlockState(second),p);
        h.assertTrue(level.isEmptyBlock(start) && level.isEmptyBlock(second),"Return step did not break patch");
        level.setBlockAndUpdate(start,intact);
        level.setBlockAndUpdate(second,intact);
        CRUMBLING.stepOn(level,start,intact,p);
        for (int i=0;i<10;i++) CRUMBLING.tick(level.getBlockState(start),level,start,level.getRandom());
        h.assertTrue(level.isEmptyBlock(start) && level.isEmptyBlock(second) && level.getBlockState(island)==intact,
                "Standing pressure did not break the connected patch");
        h.succeed();
    }

    @GameTest public void stoneCoffers(GameTestHelper h) {
        var player=SpiritTests.player(h,1.5);
        var level=player.level();
        var head=origin(h);
        var foot=head.east();
        player.snapTo(Vec3.atCenterOf(head.north(2)));
        for (var end:java.util.List.of(head,foot)) {
            level.setBlockAndUpdate(head,TOMB.part(Direction.EAST,Sarcophagus.Section.HEAD));
            level.setBlockAndUpdate(foot,TOMB.part(Direction.EAST,Sarcophagus.Section.FOOT));
            level.getBlockState(foot).useWithoutItem(level,player,hit(foot));
            var menu=player.containerMenu;
            h.assertTrue(menu!=player.inventoryMenu && menu.slots.size()==90,"Foot did not open a double inventory");
            menu.getSlot(0).set(new ItemStack(Items.EMERALD,4));
            menu.getSlot(53).set(new ItemStack(Items.DIAMOND,3));
            player.closeContainer();
            for (var pos:java.util.List.of(head,foot)) {
                var be=level.getBlockEntity(pos);
                var copy=net.minecraft.world.level.block.entity.BlockEntity.loadStatic(pos,level.getBlockState(pos),
                        be.saveWithFullMetadata(level.registryAccess()),level.registryAccess());
                h.assertTrue(copy instanceof ClosedSarcophagus.Storage store && !store.isEmpty(),"Empty saved half");
                level.removeBlockEntity(pos);
                level.setBlockEntity(copy);
            }
            level.getBlockState(head).useWithoutItem(level,player,hit(head));
            menu=player.containerMenu;
            h.assertTrue(menu.getSlot(0).getItem().is(Items.EMERALD) && menu.getSlot(53).getItem().is(Items.DIAMOND),
                    "Reopened inventory was reversed or empty");
            level.destroyBlock(end,true);
            h.assertTrue(!menu.stillValid(player),"Destroyed sarcophagus left menu open");
            player.closeContainer();
            int emeralds=0, diamonds=0, tombs=0;
            for (var entity:level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(head).inflate(2))) {
                var stack=entity.getItem();
                if (stack.is(Items.EMERALD)) emeralds+=stack.getCount();
                if (stack.is(Items.DIAMOND)) diamonds+=stack.getCount();
                if (stack.is(TOMB.asItem())) tombs+=stack.getCount();
                entity.discard();
            }
            h.assertTrue(emeralds==4 && diamonds==3 && tombs==1,"Incorrect drops "+emeralds+"/"+diamonds+"/"+tombs);
        }
        level.setBlockAndUpdate(head,OPEN.part(Direction.EAST,Sarcophagus.Section.HEAD));
        h.assertTrue(level.getBlockEntity(head)==null && level.getBlockState(head).getMenuProvider(level,head)==null,
                "Open sarcophagus became storage");
        h.succeed();
    }

    @GameTest public void carvedLid(GameTestHelper h) {
        var pos=origin(h);
        var level=h.getLevel();
        var head=TOMB.part(Direction.NORTH,Sarcophagus.Section.HEAD).getShape(level,pos);
        var foot=TOMB.part(Direction.NORTH,Sarcophagus.Section.FOOT).getShape(level,pos.north());
        var single=TOMB.part(Direction.NORTH,Sarcophagus.Section.SINGLE).getShape(level,pos);
        // For a vertical query VoxelShape.max takes the remaining axes in Z, X order.
        var y=Direction.Axis.Y;
        h.assertTrue(foot.max(y,2.0/16,.5)==12.0/16,"collision above the shortened boots");
        h.assertTrue(head.max(y,.5/16,.5)==14.0/16 && foot.max(y,15.5/16,.5)==14.0/16,
                "folded hands interrupted at the seam");
        h.assertTrue(single.max(y,.5/16,.5)==9.0/16 && single.max(y,.5,.5)==14.0/16,
                "legacy lid extends past the carving");
        h.succeed();
    }

    @GameTest public void placeCarvings(GameTestHelper h) {
        var player=SpiritTests.player(h,1.5);
        var level=player.level();
        var pos=origin(h);
        player.snapTo(Vec3.atCenterOf(pos.north(2)));
        level.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
        for (var block:java.util.List.of(DRAUGR_STATUE,RIPPER_STATUE,REGENT_STATUE,
                GOLDEN_RIPPER_STATUE,GOLDEN_REGENT_STATUE,
                HUMAN_RIPPER_STATUE,HUMAN_REGENT_STATUE,HUMAN_QUEEN_STATUE,
                GOLDEN_HUMAN_RIPPER_STATUE,GOLDEN_HUMAN_REGENT_STATUE,GOLDEN_HUMAN_QUEEN_STATUE,TOMB,OPEN)) {
            var dir=player.getDirection();
            var other=block instanceof FuneraryStatue ? pos.above(2) : pos.relative(dir);
            level.setBlockAndUpdate(other,Blocks.STONE.defaultBlockState());
            var stack=new ItemStack(block);
            player.setItemInHand(InteractionHand.MAIN_HAND,stack);
            stack.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit(pos.below())));
            h.assertTrue(level.isEmptyBlock(pos) && level.getBlockState(other).is(Blocks.STONE)
                    && !stack.isEmpty(),"Carving placed into an obstruction");
            level.removeBlock(other,false);
            stack.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit(pos.below())));
            h.assertTrue(level.getBlockState(pos).is(block) && level.getBlockState(other).is(block),
                    "Item failed to place all parts of "+block);
            level.removeBlock(pos,false);
            h.assertTrue(level.isEmptyBlock(other),"Left part behind after removal");
        }
        h.succeed();
    }

    @GameTest public void carvedStatues(GameTestHelper h) {
        var pos=origin(h);
        var level=h.getLevel();
        for (var figure:java.util.List.of(DRAUGR_STATUE,RIPPER_STATUE,REGENT_STATUE,
                GOLDEN_RIPPER_STATUE,GOLDEN_REGENT_STATUE,
                HUMAN_RIPPER_STATUE,HUMAN_REGENT_STATUE,HUMAN_QUEEN_STATUE,
                GOLDEN_HUMAN_RIPPER_STATUE,GOLDEN_HUMAN_REGENT_STATUE,GOLDEN_HUMAN_QUEEN_STATUE)) {
            for (var end:java.util.List.of(pos,pos.above(),pos.above(2))) {
                new RuinBuilder(level,new BoundingBox(pos).inflatedBy(2),pos,0).statue(0,0,0,figure,Direction.SOUTH);
                h.assertTrue(!Graves.remains(level,pos) && level.getBlockState(pos.above()).is(figure),"Statue mistaken for a grave");
                level.destroyBlock(end,true);
                var drops=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(pos).expandTowards(0,2,0).inflate(1));
                h.assertTrue(level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above()) && level.isEmptyBlock(pos.above(2)) && drops.size()==1 &&
                        drops.getFirst().getItem().is(figure.asItem()),"Orphaned statue section or duplicate drop");
                drops.getFirst().discard();
            }
            var legacy=figure.facing(Direction.NORTH);
            level.setBlockAndUpdate(pos,legacy.setValue(FuneraryStatue.PART,FuneraryStatue.Part.LOWER));
            level.setBlockAndUpdate(pos.above(),legacy.setValue(FuneraryStatue.PART,FuneraryStatue.Part.UPPER));
            level.setBlockAndUpdate(pos.above(2),legacy);
            level.removeBlock(pos.above(),false);
            h.assertTrue(level.isEmptyBlock(pos) && level.getBlockState(pos.above(2))==legacy,
                    "Legacy figure took the bust above it");
            level.removeBlock(pos.above(2),false);
        }
        var blocks=net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        h.assertTrue(blocks.getValue(SoulWastes.id("cracked_sarcophagus"))==OPEN &&
                blocks.getValue(SoulWastes.id("overgrown_sarcophagus"))==TOMB &&
                blocks.getValue(SoulWastes.id("hooded_mourner"))==DRAUGR_STATUE,"Old carving failed to migrate");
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

    @GameTest public void spoulFruitOutline(GameTestHelper h) {
        var pos = origin(h);
        var level = h.getLevel();
        double[] bottom = {3.5, 4.5, 5, 4.5, 3.5, 2.5, 2, 2.5};
        for (int side=0; side<=2; side++) for (int bob=0; bob<bottom.length; bob++) {
            var state = FRUIT.defaultBlockState().setValue(SpoulVine.Fruit.SIDE, side)
                    .setValue(SpoulVine.Fruit.BOB, bob);
            double y = side==0 ? bottom[bob] : side==1 ? 0 : 7;
            var shape = state.getShape(level, pos);
            h.assertTrue(shape.bounds().equals(new AABB(5/16., y/16, 5/16., 11/16., (y+9)/16, 11/16.)),
                    "fruit outline missed its support or bob height");
            h.assertTrue(shape.toAabbs().contains(new AABB(6/16., (y+7)/16, 6/16., 10/16., (y+9)/16, 10/16.)),
                    "fruit collar missing from outline");
        }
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
