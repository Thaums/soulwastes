package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.HashSet;

import static dev.thaums.soulwastes.SoulBlocks.*;

/** Upgrade intact pre-106 landings after their entities and neighbouring
 * chunks load. Never force-load a room or clear space through a player's work. */
final class CryptLanding {
    static void register() {
        var pending=new HashSet<ArmorStand>();
        ServerEntityEvents.ENTITY_LOAD.register((entity,level) -> {
            if (entity instanceof ArmorStand stand && original(stand)) pending.add(stand);
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity,level) -> {
            if (entity instanceof ArmorStand stand) pending.remove(stand);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (pending.isEmpty()) return;
            for (var stand : java.util.List.copyOf(pending))
                if (upgrade(stand)) pending.remove(stand);
        });
    }

    private static boolean original(ArmorStand stand) {
        if (!stand.showArms() || stand.showBasePlate() || stand.hasCustomName() || stand.isMarker()
                || !stand.getMainHandItem().isEmpty() || !stand.getOffhandItem().isEmpty()
                || !stand.getItemBySlot(EquipmentSlot.HEAD).is(Items.SKELETON_SKULL)) return false;
        for (var slot : new EquipmentSlot[]{EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET}) {
            var item=stand.getItemBySlot(slot);
            var dye=item.get(DataComponents.DYED_COLOR);
            if (dye==null || dye.rgb()!=0x392C2B || item.isEnchanted() || item.has(DataComponents.CUSTOM_NAME)
                    || !item.is(slot==EquipmentSlot.CHEST ? Items.LEATHER_CHESTPLATE
                    : slot==EquipmentSlot.LEGS ? Items.LEATHER_LEGGINGS : Items.LEATHER_BOOTS)) return false;
        }
        return true;
    }

    static boolean upgrade(ArmorStand stand) {
        if (!stand.isAlive() || !original(stand) || SoulWastes.occupied(stand)) return true;
        var level=(ServerLevel)stand.level();
        var right=Direction.fromYRot(stand.getYRot());
        var out=right.getClockWise();
        var gate=stand.blockPosition().relative(right,2).relative(out,-3);
        for (int s : new int[]{-3,3}) for (int t : new int[]{0,3})
            if (!level.isLoaded(gate.relative(right,s).relative(out,t))) return false;
        for (int s=-1;s<=1;s++) for (int y=0;y<3;y++) {
            var panel=level.getBlockState(gate.relative(right,s).above(y));
            if (!panel.is(WARD) || panel.getValue(CryptWard.ROYAL) || panel.getValue(CryptWard.PANEL)!=7-3*y+s
                    || panel.getValue(BlockStateProperties.HORIZONTAL_FACING)!=out) return true;
        }
        for (int side : new int[]{-1,1}) move(level,gate.relative(right,2*side),out,side==1 ? right : right.getOpposite());
        stand.discard();
        return true;
    }

    private static void move(ServerLevel level,BlockPos jamb,Direction out,Direction side) {
        var from=jamb.relative(out,2);
        var to=jamb.relative(out);
        var base=RIPPER_STATUE.facing(out);
        for (var part : FuneraryStatue.FIGURE) {
            if (!level.isEmptyBlock(to.above(part.offset)) ||
                    level.getBlockState(from.above(part.offset))!=base.setValue(FuneraryStatue.PART,part)) return;
        }
        for (var part : FuneraryStatue.FIGURE) {
            int y=part.offset;
            var stone=y==1 ? CHISELED : CUT;
            var wall=to.relative(side).above(y);
            var recess=from.relative(side).above(y);
            if (level.getBlockState(wall).is(stone) && level.isEmptyBlock(recess)) {
                level.removeBlock(wall,false);
                level.setBlock(recess,stone.defaultBlockState(),Block.UPDATE_CLIENTS);
            }
            level.setBlock(to.above(y),base.setValue(FuneraryStatue.PART,part),Block.UPDATE_CLIENTS);
        }
        // Removing the plinth also removes the two matched upper parts.
        level.removeBlock(from,false);
    }
}
