package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.levelgen.GenerationStep;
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

    public static final Block SANDSTONE = sandstone("soul_sandstone", true, true);
    static final Block CUT = sandstone("cut_soul_sandstone", false, false);
    static final Block SMOOTH = sandstone("smooth_soul_sandstone", true, false);
    static final Block CHISELED = block("chiseled_soul_sandstone", BUILDING, Blocks.CHISELED_SANDSTONE, Block::new);

    private static Block sandstone(String name, boolean stairs, boolean wall) {
        var base = name.startsWith("smooth") ? Blocks.SMOOTH_SANDSTONE : Blocks.SANDSTONE;
        var full = block(name, BUILDING, base, Block::new);
        if (stairs) block(name + "_stairs", BUILDING, base, p -> new StairBlock(full.defaultBlockState(), p) {});
        block(name + "_slab", BUILDING, base, SlabBlock::new);
        if (wall) block(name + "_wall", BUILDING, base, WallBlock::new);
        return full;
    }

    public static final Block GLASS = block("soul_glass", BUILDING, Blocks.GLASS, p -> new TransparentBlock(p) {});
    static final Block STEM = block("spoul_stem", NATURAL, Blocks.MUSHROOM_STEM, RotatedPillarBlock::new);
    static final Block CAP = block("spoul_cap", NATURAL, Blocks.BROWN_MUSHROOM_BLOCK, Block::new);
    static final SpoulShroom SHROOM = block("spoul_shroom", NATURAL, Blocks.NETHER_SPROUTS, SpoulShroom::new);
    static final SpoulVine VINE = block("spoul_vine", NATURAL, Blocks.WEEPING_VINES, SpoulVine::new);
    // The existing edible item places this block. Never register a second item for the fruit.
    static final Block FRUIT = block("spoul_fruit", null, Blocks.SHROOMLIGHT, SpoulVine.Fruit::new);
    static final PossessedSand SAND = block("possessed_soul_sand", NATURAL, Blocks.SOUL_SAND,
            p -> new PossessedSand(p.speedFactor(0.22f).pushReaction(PushReaction.IMMOVEABLE)));
    public static final CursedChest CHEST = block("cursed_chest", BUILDING, Blocks.TRAPPED_CHEST, CursedChest::new);

    static final BlockEntityType<PossessedSand.Store> SAND_TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
            id("possessed_soul_sand"), FabricBlockEntityTypeBuilder.create(PossessedSand.Store::new, SAND).build());
    public static final BlockEntityType<CursedChest.Storage> CHEST_TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
            id("cursed_chest"), FabricBlockEntityTypeBuilder.create(CursedChest.Storage::new, CHEST).build());

    static void register() {
        tab("building_blocks", BUILDING);
        tab("natural_blocks", NATURAL);
        tab("functional_blocks", List.of(CHEST));
        Registry.register(BuiltInRegistries.FEATURE_TYPE, id("valley"), ValleyFeature.CODEC);
        BiomeModifications.addFeature(BiomeSelectors.includeByKey(Biomes.SOUL_SAND_VALLEY),
                GenerationStep.Decoration.VEGETAL_DECORATION, ResourceKey.create(Registries.PLACED_FEATURE, id("valley")));
    }

    private static void tab(String name, List<Block> blocks) {
        CreativeModeTabEvents.modifyOutputEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB,
                Identifier.withDefaultNamespace(name))).register(output -> blocks.forEach(output::accept));
    }
}
