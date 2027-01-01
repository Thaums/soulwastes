package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static dev.thaums.soulwastes.SoulBlocks.*;

public class DraugrClientTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext ctx) {
        try (var world=ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksDownload();
            ctx.getInput().pressKey(o -> o.keyToggleGui);
            world.getServer().runOnServer(game -> {
                var p=game.getPlayerList().getPlayers().getFirst();
                p.setGameMode(GameType.CREATIVE);
                var level=p.level();
                var base=p.blockPosition().above(22);
                for (var pos:BlockPos.betweenClosed(base.offset(-8,-1,-2),base.offset(8,5,6))) {
                    int x=pos.getX()-base.getX(), y=pos.getY()-base.getY(), z=pos.getZ()-base.getZ();
                    if (y==-1 || z==6 || z==-2 || Math.abs(x)==8) {
                        var block=y==-1 ? SMOOTH : x%3==0 ? y==1 ? CHISELED : CUT : Blocks.NETHER_BRICKS;
                        if ((z==-2 && y==2) && x%3==0) block=Blocks.SHROOMLIGHT;
                        level.setBlockAndUpdate(pos,block.defaultBlockState());
                    }
                }
                p.teleportTo(base.getX()+.5,base.getY(),base.getZ()+.5);
                for (int i=0;i<4;i++) {
                    var d=WastesMobs.DRAUGR.create(level,EntitySpawnReason.TRIGGERED);
                    if (i!=2) { d.armWeapon(4); DraugrTests.equipSet(d); }
                    d.posture(i==0 ? Draugr.INTERRED : i==3 ? Draugr.SLUMPED : Draugr.ACTIVE);
                    var at=base.offset(3-2*i,0,(i==3 || i==0) ? 5 : 4);
                    if (i==0) {
                        level.setBlockAndUpdate(at,OPEN.part(Direction.NORTH,Sarcophagus.Section.HEAD));
                        level.setBlockAndUpdate(at.north(),OPEN.part(Direction.NORTH,Sarcophagus.Section.FOOT));
                    }
                    float yaw=i==1 ? 163 : i==2 ? 195 : 180;
                    d.snapTo(Vec3.atBottomCenterOf(at).add(0,i==0 ? .1875 : 0,0),yaw,0);
                    d.setYHeadRot(yaw);
                    d.setYBodyRot(yaw);
                    level.addFreshEntity(d);
                }
            });
            world.getConnection().waitForClientboundEntityUpdates(WastesMobs.DRAUGR);
            ctx.getInput().lookAt(0,7);
            ctx.waitTicks(35);
            ctx.takeScreenshot("draugr-lineup");
            world.getServer().runOnServer(game -> {
                var p=game.getPlayerList().getPlayers().getFirst();
                p.teleportTo(p.getX(),p.getY(),p.getZ()+1.4);
            });
            ctx.waitTicks(12);
            ctx.takeScreenshot("draugr-ribs");
            world.getServer().runOnServer(game -> {
                var p=game.getPlayerList().getPlayers().getFirst();
                p.teleportTo(p.getX(),p.getY(),p.getZ()-1.4);
            });
            var mannequin=world.getServer().computeOnServer(game -> {
                var p=game.getPlayerList().getPlayers().getFirst();
                var wearer=EntityTypes.MANNEQUIN.create(p.level(),EntitySpawnReason.TRIGGERED);
                wearer.snapTo(p.position().add(0,0,2.6),180,0);
                wearer.setYBodyRot(180);
                wearer.setYHeadRot(180);
                DraugrTests.equipSet(wearer);
                p.level().addFreshEntity(wearer);
                return wearer;
            });
            world.getConnection().waitForClientboundEntityUpdates(EntityTypes.MANNEQUIN);
            ctx.getInput().lookAt(0,9);
            ctx.waitTicks(10);
            ctx.takeScreenshot("draugr-armor");
            for (var robe:java.util.List.of(Regalia.RIPPER_CLOAK,Regalia.NOBLE_CLOAK,Regalia.MANTLE,Regalia.TRAVELLER,Regalia.TATTERED)) {
                world.getServer().runOnServer(game -> {
                    mannequin.setItemSlot(EquipmentSlot.HEAD,ItemStack.EMPTY);
                    mannequin.setItemSlot(EquipmentSlot.CHEST,new ItemStack(robe));
                });
                ctx.waitTicks(10);
                ctx.takeScreenshot("robe-"+robe.toString().replace(':','-'));
            }
        }
    }
}
