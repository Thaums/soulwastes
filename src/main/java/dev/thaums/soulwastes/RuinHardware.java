package dev.thaums.soulwastes;

import com.mojang.math.Quadrant;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperUnbakedRootBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.Half;
import java.util.function.Predicate;

/** Keep vanilla circuits, block entities, loot and item models. Select the
 * funerary finish at mesh time, using the block that supports the device. */
public final class RuinHardware {
    public static final RenderStateDataKey<Boolean> ALARM = RenderStateDataKey.create();

    static void register() {
        ModelLoadingPlugin.register(plugin -> plugin.modifyBlockModelOnLoad().register((original,ctx) -> {
            var variant = variant(ctx.state());
            if (variant==null) return original;
            return new WrapperUnbakedRootBlockStateModel(original) {
                @Override public void resolveDependencies(ResolvableModel.Resolver resolver) {
                    super.resolveDependencies(resolver);
                    variant.resolveDependencies(resolver);
                }

                @Override public BlockStateModel bake(BlockState state, ModelBaker baker) {
                    return new Mounted(super.bake(state,baker),new SingleVariant(variant.bake(baker)));
                }
            };
        }));
    }

    static boolean mounted(BlockGetter world,BlockPos pos,BlockState state) {
        if (state.is(Blocks.BELL)) return RipperAlarm.isAlarm(world,pos);
        if (state.is(Blocks.TRIPWIRE_HOOK))
            return world.getBlockState(pos.relative(state.getValue(TripWireHookBlock.FACING).getOpposite()))
                    .is(SoulBlocks.CHISELED);
        if (state.is(Blocks.DISPENSER)) return world.getBlockState(pos.below()).is(SoulBlocks.CHISELED);
        if (state.is(Blocks.STONE_PRESSURE_PLATE)) return world.getBlockState(pos.below()).is(SoulBlocks.CUT);
        // The iron leaves face the pressure plates. Read their support so
        // opening a trap or removing the sensor never changes the finish.
        return state.is(Blocks.IRON_TRAPDOOR) && state.getValue(TrapDoorBlock.HALF)==Half.TOP
                && world.getBlockState(pos.relative(state.getValue(TrapDoorBlock.FACING))).is(SoulBlocks.CUT);
    }

    private static Variant facing(String name,Direction direction) {
        return new Variant(SoulWastes.id("block/crypt/"+name)).withYRot(switch (direction) {
            case EAST -> Quadrant.R90;
            case SOUTH -> Quadrant.R180;
            case WEST -> Quadrant.R270;
            default -> Quadrant.R0;
        });
    }

    static Variant variant(BlockState state) {
        if (state.is(Blocks.BELL) && state.getValue(BellBlock.ATTACHMENT)==BellAttachType.FLOOR)
            return facing("bell",state.getValue(BellBlock.FACING));
        if (state.is(Blocks.TRIPWIRE_HOOK)) {
            String name = state.getValue(TripWireHookBlock.ATTACHED) ? "hook_attached" : "hook";
            if (state.getValue(TripWireHookBlock.POWERED)) name+="_on";
            return facing(name,state.getValue(TripWireHookBlock.FACING));
        }
        if (state.is(Blocks.DISPENSER) && state.getValue(DispenserBlock.FACING).getAxis().isHorizontal())
            return facing("dispenser",state.getValue(DispenserBlock.FACING));
        if (state.is(Blocks.STONE_PRESSURE_PLATE))
            return facing(state.getValue(PressurePlateBlock.POWERED) ? "plate_down" : "plate",Direction.NORTH);
        if (state.is(Blocks.IRON_TRAPDOOR) && state.getValue(TrapDoorBlock.HALF)==Half.TOP)
            return state.getValue(TrapDoorBlock.OPEN) ? facing("grate_open",state.getValue(TrapDoorBlock.FACING))
                    : facing("grate",Direction.NORTH);
        return null;
    }

    private static final class Mounted extends WrapperBlockStateModel {
        private final BlockStateModel crypt;

        Mounted(BlockStateModel original,BlockStateModel crypt) {
            super(original);
            this.crypt=crypt;
        }

        private BlockStateModel select(BlockAndTintGetter view, BlockPos pos, BlockState state) {
            return mounted(view,pos,state) ? crypt : wrapped;
        }

        @Override public void emitQuads(QuadEmitter emitter, BlockAndTintGetter view, BlockPos pos,
                                        BlockState state, RandomSource random, Predicate<Direction> cull) {
            select(view,pos,state).emitQuads(emitter,view,pos,state,random,cull);
        }

        @Override public Object createGeometryKey(BlockAndTintGetter view, BlockPos pos, BlockState state, RandomSource random) {
            return select(view,pos,state).createGeometryKey(view,pos,state,random);
        }

        @Override public Material.Baked particleMaterial(BlockAndTintGetter view, BlockPos pos, BlockState state) {
            return select(view,pos,state).particleMaterial(view,pos,state);
        }

        @Override public int materialFlags(BlockAndTintGetter view, BlockPos pos, BlockState state, RandomSource random) {
            return select(view,pos,state).materialFlags(view,pos,state,random);
        }

        @Override public boolean hasMaterialFlag(BlockAndTintGetter view, BlockPos pos, BlockState state,
                                                  RandomSource random, int flag) {
            return select(view,pos,state).hasMaterialFlag(view,pos,state,random,flag);
        }
    }
}
