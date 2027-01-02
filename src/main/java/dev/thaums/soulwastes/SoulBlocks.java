package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.PushReaction;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static dev.thaums.soulwastes.SoulWastes.id;

public final class SoulBlocks {
    private static final List<Block> BUILDING = new ArrayList<>();
    private static final List<Block> NATURAL = new ArrayList<>();

    private static <T extends Block> T block(String name, List<Block> tab, Block base, Function<Properties, T> create) {
        var key = ResourceKey.create(Registries.BLOCK, id(name));
        T block = Registry.register(BuiltInRegistries.BLOCK, key,
                create.apply(Properties.ofFullCopy(base).setId(key)));
        if (tab != null) {
            SoulWastes.item(name, new Item.Properties().useBlockDescriptionPrefix(), p -> new BlockItem(block, p));
            tab.add(block);
        }
        return block;
    }

    public static final Block SANDSTONE = block("soul_sandstone", BUILDING, Blocks.SANDSTONE, Block::new);
    static final Block SLAB = block("soul_sandstone_slab", BUILDING, Blocks.SANDSTONE, SlabBlock::new);
    static final Block STAIRS = block("soul_sandstone_stairs", BUILDING, Blocks.SANDSTONE,
            p -> new StairBlock(SANDSTONE.defaultBlockState(), p) {});
    static final Block WALL = block("soul_sandstone_wall", BUILDING, Blocks.SANDSTONE, WallBlock::new);
    static final Block CUT = sandstone("cut_soul_sandstone", false);
    static final Block SMOOTH = sandstone("smooth_soul_sandstone", true);
    static final Block CHISELED = block("chiseled_soul_sandstone", BUILDING, Blocks.CHISELED_SANDSTONE, Block::new);
    static final Block SEAL = block("grave_seal", null, Blocks.CHISELED_SANDSTONE,
            p -> new GraveSeal(p.pushReaction(PushReaction.IMMOVEABLE)));

    static final FuneraryStone BONES = block("skeletal_remains", BUILDING, Blocks.BONE_BLOCK,
            p -> new BrittleRemains(p,0));
    static final Block OSSUARY = block("ossuary",BUILDING,Blocks.SANDSTONE,Block::new);
    static final FuneraryStatue DRAUGR_STATUE = block("draugr_statue",BUILDING,Blocks.SANDSTONE,FuneraryStatue::new);
    static final FuneraryStatue RIPPER_STATUE = block("ripper_statue",BUILDING,Blocks.SANDSTONE,FuneraryStatue::new);
    static final FuneraryStatue REGENT_STATUE = block("regent_statue",BUILDING,Blocks.SANDSTONE,FuneraryStatue::new);
    static final FuneraryStatue GOLDEN_RIPPER_STATUE = block("golden_ripper_statue",BUILDING,Blocks.GOLD_BLOCK,FuneraryStatue::new);
    static final FuneraryStatue GOLDEN_REGENT_STATUE = block("golden_regent_statue",BUILDING,Blocks.GOLD_BLOCK,FuneraryStatue::new);
    static final FuneraryStatue HUMAN_RIPPER_STATUE = block("human_ripper_statue",BUILDING,Blocks.SANDSTONE,FuneraryStatue::new);
    static final FuneraryStatue HUMAN_REGENT_STATUE = block("human_regent_statue",BUILDING,Blocks.SANDSTONE,FuneraryStatue::new);
    static final FuneraryStatue HUMAN_QUEEN_STATUE = block("human_queen_statue",BUILDING,Blocks.SANDSTONE,FuneraryStatue::new);
    static final FuneraryStatue GOLDEN_HUMAN_RIPPER_STATUE = block("golden_human_ripper_statue",BUILDING,Blocks.GOLD_BLOCK,FuneraryStatue::new);
    static final FuneraryStatue GOLDEN_HUMAN_REGENT_STATUE = block("golden_human_regent_statue",BUILDING,Blocks.GOLD_BLOCK,FuneraryStatue::new);
    static final FuneraryStatue GOLDEN_HUMAN_QUEEN_STATUE = block("golden_human_queen_statue",BUILDING,Blocks.GOLD_BLOCK,FuneraryStatue::new);
    static final ClosedSarcophagus TOMB = block("sarcophagus",BUILDING,Blocks.SANDSTONE,ClosedSarcophagus::new);
    static final Sarcophagus OPEN = block("open_sarcophagus",BUILDING,Blocks.SANDSTONE,Sarcophagus::new);
    static final FuneraryStone SKULL = block("weathered_skull",BUILDING,Blocks.BONE_BLOCK,
            p -> new BrittleRemains(p,4));
    static final CrumblingSandstone CRUMBLING = block("crumbling_soul_sandstone", BUILDING, Blocks.SANDSTONE, CrumblingSandstone::new);
    static final FuneraryStone GOLDEN_SKULL = block("golden_draugr_skull",BUILDING,Blocks.GOLD_BLOCK,
            p -> new FuneraryStone(p,3,10,3.5));
    static final Block GILDED_OSSUARY = block("gilded_ossuary",BUILDING,Blocks.SANDSTONE,Block::new);
    static final Block BONE_PILE = block("weathered_bone_pile",BUILDING,Blocks.BONE_BLOCK,Block::new);
    static final Block COINS = block("gold_coin_pile",BUILDING,Blocks.GOLD_BLOCK,Block::new);
    static final Block ROOTED = block("rooted_soul_sandstone", BUILDING, Blocks.SANDSTONE, Block::new);
    static final Block ROOTS = block("spoul_roots", NATURAL, Blocks.HANGING_ROOTS, HangingRootsBlock::new);

    private static Block sandstone(String name, boolean stairs) {
        var base = name.startsWith("smooth") ? Blocks.SMOOTH_SANDSTONE : Blocks.SANDSTONE;
        var full = block(name, BUILDING, base, Block::new);
        if (stairs) block(name + "_stairs", BUILDING, base, p -> new StairBlock(full.defaultBlockState(), p) {});
        block(name + "_slab", BUILDING, base, SlabBlock::new);
        return full;
    }

    public static final Block GLASS = block("soul_glass", BUILDING, Blocks.GLASS, PhaseEffect.Glass::new);
    static final Block WARD_STONE = block("warded_soul_sandstone", null, Blocks.SANDSTONE,
            p -> new Block(ward(p).requiresCorrectToolForDrops()));
    static final CryptWard WARD = block("crypt_ward", null, Blocks.GLASS,
            p -> new CryptWard(ward(p).noLootTable()));

    private static Properties ward(Properties p) {
        return p.strength(-1.0f,3600000.0f).pushReaction(PushReaction.IMMOVEABLE);
    }

    static final Block STEM = block("spoul_stem", NATURAL, Blocks.MUSHROOM_STEM, RotatedPillarBlock::new);
    static final Block CAP = block("spoul_cap", NATURAL, Blocks.BROWN_MUSHROOM_BLOCK, Block::new);
    static final SpoulShroom SHROOM = block("spoul_shroom", NATURAL, Blocks.NETHER_SPROUTS, SpoulShroom::new);
    static final SpoulVine VINE = block("spoul_vine", NATURAL, Blocks.WEEPING_VINES, SpoulVine::new);
    // The existing edible item places this block. Never register a second item for the fruit.
    static final Block FRUIT = block("spoul_fruit", null, Blocks.SHROOMLIGHT, SpoulVine.Fruit::new);
    static final PossessedSand SAND = block("possessed_soul_sand", NATURAL, Blocks.SOUL_SAND,
            p -> new PossessedSand(p.speedFactor(0.22f).pushReaction(PushReaction.IMMOVEABLE)));
    public static final CursedChest CHEST = block("cursed_chest", BUILDING, Blocks.TRAPPED_CHEST, CursedChest::new);

    static final PhantasmalEgg EGG = block("phantasmal_egg", NATURAL, Blocks.GLASS, PhantasmalEgg::new);
    static final BlockEntityType<ClosedSarcophagus.Storage> TOMB_TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
            id("sarcophagus"), FabricBlockEntityTypeBuilder.create(ClosedSarcophagus.Storage::new, TOMB).build());
    static final BlockEntityType<PhantasmalEgg.Sac> EGG_TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
            id("phantasmal_egg"), FabricBlockEntityTypeBuilder.create(PhantasmalEgg.Sac::new, EGG).build());
    static final BlockEntityType<PossessedSand.Store> SAND_TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
            id("possessed_soul_sand"), FabricBlockEntityTypeBuilder.create(PossessedSand.Store::new, SAND).build());
    public static final BlockEntityType<CursedChest.Storage> CHEST_TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
            id("cursed_chest"), FabricBlockEntityTypeBuilder.create(CursedChest.Storage::new, CHEST).build());

    private static void rename(String old,String replacement) {
        BuiltInRegistries.BLOCK.addAlias(id(old),id(replacement));
        BuiltInRegistries.ITEM.addAlias(id(old),id(replacement));
    }

    static void register() {
        rename("fractured_soul_sandstone","soul_sandstone");
        // Old debris was non-solid. Keep those spaces open on migration.
        BuiltInRegistries.BLOCK.addAlias(id("soul_sandstone_rubble"),Identifier.withDefaultNamespace("air"));
        BuiltInRegistries.ITEM.addAlias(id("soul_sandstone_rubble"),id("soul_sandstone"));
        rename("cracked_sarcophagus","open_sarcophagus");
        rename("overgrown_sarcophagus","sarcophagus");
        rename("hooded_mourner","draugr_statue");
        tab("building_blocks", BUILDING);
        tab("natural_blocks", NATURAL);
        tab("functional_blocks", List.of(CHEST,TOMB));
        SoulTerrain.register();
        Ruins.register();
        CollectorLair.register();
    }

    private static void tab(String name, List<Block> blocks) {
        CreativeModeTabEvents.modifyOutputEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB,
                Identifier.withDefaultNamespace(name))).register(output -> blocks.forEach(output::accept));
    }
}
