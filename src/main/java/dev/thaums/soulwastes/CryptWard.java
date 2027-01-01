package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import static dev.thaums.soulwastes.SoulBlocks.*;
import static net.minecraft.world.level.block.Blocks.CAVE_AIR;
import static net.minecraft.world.level.block.Blocks.NETHER_BRICKS;

/** The nine panes share a mural, but each checks the approaching player
 * independently. No open state for another player to follow through. */
final class CryptWard extends TransparentBlock {
    static final BooleanProperty ROYAL=BooleanProperty.create("royal");
    static final IntegerProperty PANEL=IntegerProperty.create("panel",0,8);

    CryptWard(Properties props) {
        super(props.dynamicShape().lightLevel(s->s.getValue(PANEL)==4 ? 11 : 6));
        registerDefaultState(defaultBlockState().setValue(ROYAL,false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> states) {
        states.add(BlockStateProperties.HORIZONTAL_FACING,PANEL,ROYAL);
    }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        var facing=BlockStateProperties.HORIZONTAL_FACING;
        return state.setValue(facing,rotation.rotate(state.getValue(facing)));
    }

    static boolean protectedBlock(BlockState state) {
        return state.is(WARD_STONE) || state.is(WARD);
    }

    // The facing points out into the antechamber. A player who has already
    // crossed the outer face can finish crossing even if a potion runs out.
    private static boolean inside(Player player,BlockPos pos,Direction out) {
        var box=player.getBoundingBox();
        return switch (out) {
            case EAST -> box.minX < pos.getX()+1-1e-6;
            case WEST -> box.maxX > pos.getX()+1e-6;
            case SOUTH -> box.minZ < pos.getZ()+1-1e-6;
            case NORTH -> box.maxZ > pos.getZ()+1e-6;
            default -> false;
        };
    }

    @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext ctx) {
        if (state.getValue(ROYAL)) return Shapes.block();
        if (ctx instanceof EntityCollisionContext collision && collision.getEntity() instanceof Player player
                && (player.hasAttached(SoulWastes.HOST) || PhaseEffect.tier(player)>0
                    || inside(player,pos,state.getValue(BlockStateProperties.HORIZONTAL_FACING)))) return Shapes.empty();
        return Shapes.block();
    }

    private static void royalHint(BlockState state, Level level, BlockPos pos, Player player) {
        if (state.getValue(ROYAL) && !level.isClientSide() && !WardProtection.released(state,level,pos)
                && !inside(player,pos,state.getValue(BlockStateProperties.HORIZONTAL_FACING)))
            player.sendOverlayMessage(Component.translatable("soulwastes.queen_ward"));
    }

    @Override protected void attack(BlockState state, Level level, BlockPos pos, Player player) {
        royalHint(state,level,pos,player);
    }

    @Override protected InteractionResult useItemOn(ItemStack item, BlockState state, Level level, BlockPos pos,
                                                    Player player, InteractionHand hand, BlockHitResult hit) {
        if (state.getValue(ROYAL) && item.is(Regalia.SEAL)) return open(state,level,pos,player,item);
        return super.useItemOn(item,state,level,pos,player,hand,hit);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                         Player player, BlockHitResult hit) {
        // Vanilla tries the block's default interaction before it tries the off hand.
        if (state.getValue(ROYAL) && player.isHolding(Regalia.SEAL)) {
            var seal=player.getMainHandItem().is(Regalia.SEAL) ? player.getMainHandItem() : player.getOffhandItem();
            return open(state,level,pos,player,seal);
        }
        royalHint(state,level,pos,player);
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult open(BlockState state, Level level, BlockPos pos, Player player, ItemStack seal) {
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        if (server.getBlockState(pos)!=state) return InteractionResult.PASS;
        int panel=state.getValue(PANEL);
        var out=state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        var across=out.getCounterClockWise();
        var center=pos.relative(across,1-panel%3).above(panel/3-1);
        boolean opened=false;
        for (int z=-1;z<=1;z++) for (int y=-1;y<=1;y++) {
            var p=center.relative(across,z).above(y);
            var pane=server.getBlockState(p);
            if (pane.is(WARD) && pane.getValue(ROYAL) && pane.getValue(BlockStateProperties.HORIZONTAL_FACING)==out
                    && pane.getValue(PANEL)==(1-y)*3+z+1) opened |= server.removeBlock(p,false);
        }
        if (opened) {
            seal.consume(1,player);
            QueenEffects.unseal(server,center,out);
        }
        return InteractionResult.SUCCESS;
    }

    static void build(RuinBuilder b,DeepPlan.Link link) {
        var center=link.to().at();
        int r=link.to().room().radius, top=link.to().height()+1;
        if (!b.intersects(center.getX(),center.getZ(),r+5)) return;
        var local=b.at(center);
        // Wrap the room after the dig and its decorations are complete.
        // Keep the paving and the possessed sand on the inside of the shell.
        for (int x=-r;x<=r;x++) for (int z=-r;z<=r;z++) {
            local.put(x,-1,z,WARD_STONE);
            local.put(x,top,z,WARD_STONE);
            if (Math.max(Math.abs(x),Math.abs(z))==r) {
                for (int y=0;y<top;y++) local.put(x,y,z,WARD_STONE);
            }
        }
        var out=link.dir().getOpposite();
        var right=link.dir().getClockWise();
        var gate=center.relative(out,r);
        for (int s=-1;s<=1;s++) {
            var p=gate.relative(right,s);
            for (int y=1;y<=3;y++)
                b.put(p.getX(),p.getY()+y,p.getZ(),WARD.defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING,out).setValue(PANEL,3*(3-y)+s+1));
        }
        // Leave a clear central approach between the figures.
        for (int t=1;t<=4;t++) for (int s=-3;s<=3;s++) {
            var p=gate.relative(out,t).relative(right,s);
            var post=b.at(p);
            // Recess the side wall at shoulder height for the outer claws.
            boolean wall=Math.abs(s)==3 && t!=1 || t==4 && Math.abs(s)==2;
            post.put(0,0,0,s==0 ? SMOOTH : CUT);
            post.put(0,4,0,Math.abs(s)==2 ? CHISELED : NETHER_BRICKS);
            for (int y=1;y<=3;y++) post.put(0,y,0,wall ? y==2 ? CHISELED : CUT : CAVE_AIR);
            if (Math.abs(s)==2 && t==1) {
                post.statue(0,1,0,RIPPER_STATUE,out);
            }
            if (Math.abs(s)==2 && t==3) {
                post.put(0,4,0,CAP);
                post.put(0,3,0,RuinBuilder.fringe(true));
            }
        }
        // Preserve the burial niches inside the continuous stone lining.
        for (var side : Direction.Plane.HORIZONTAL) {
            for (int s : new int[]{-3,3}) {
                var loc=center.relative(side,r-1).relative(side.getClockWise(),s);
                var pillar=b.at(loc);
                pillar.put(0,1,0,CUT);
                pillar.put(0,2,0,OSSUARY);
                pillar.put(0,3,0,CHISELED);
            }
        }
    }
}
