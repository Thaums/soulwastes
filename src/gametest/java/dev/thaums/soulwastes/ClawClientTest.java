package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static dev.thaums.soulwastes.SoulWastes.*;

public class ClawClientTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext ctx) {
        try (var world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksDownload();
            var pos = world.getServer().computeOnServer(game -> {
                var p = game.getPlayerList().getPlayers().getFirst();
                p.setGameMode(GameType.SURVIVAL);
                var level = p.level();
                var at = p.blockPosition().above(14);
                for (int x=-10; x<=10; x++) for (int z=-9; z<=9; z++) {
                    level.setBlockAndUpdate(at.offset(x,-1,z), SoulBlocks.SMOOTH.defaultBlockState());
                    if (Math.abs(z)==9 || Math.abs(x)==10) for (int y=0; y<6; y++) {
                        var block = x%4==2 ? SoulBlocks.CHISELED : y==0 ? SoulBlocks.CUT : Blocks.NETHER_BRICKS;
                        level.setBlockAndUpdate(at.offset(x,y,z), block.defaultBlockState());
                    }
                }
                p.teleportTo(at.getX()+9.5,at.getY(),at.getZ()+.5);
                Spirits.separate(p,false);
                return at;
            });
            ctx.waitFor(mc -> form(mc.player)==FREE,100);
            testHost(ctx,world,pos,"wild",false,false);
            testHost(ctx,world,pos,"regent",true,false);
            testHost(ctx,world,pos,"guard",false,true);
        }
    }

    private void testHost(ClientGameTestContext ctx, TestSingleplayerContext world, BlockPos pos,
                          String name, boolean elite, boolean guard) {
        var server = world.getServer();
        var input = ctx.getInput();
        server.runOnServer(game -> {
            var p = game.getPlayerList().getPlayers().getFirst();
            var level = p.level();
            var r = (elite ? WastesMobs.REGENT : WastesMobs.RIPPER).create(level,EntitySpawnReason.TRIGGERED);
            r.snapTo(Vec3.atBottomCenterOf(pos),0,0);
            if (guard) r.guard(pos,List.of(pos));
            level.addFreshEntity(r);
            LooseSouls.empty(r);
            p.snapTo(r.position().add(0,0,-1.5),0,0);
            Spirits.enter(p,r);
        });
        ctx.waitFor(mc -> form(mc.player)==EQUIPPED && claws(mc.player),100);
        input.lookAt(0,10);
        ctx.waitTicks(24);
        ctx.takeScreenshot(name+"-empty");
        server.runOnServer(game -> {
            var p = game.getPlayerList().getPlayers().getFirst();
            p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.DIAMOND_PICKAXE));
            p.inventoryMenu.broadcastFullState();
        });
        ctx.waitFor(mc -> mc.player.getMainHandItem().is(Items.DIAMOND_PICKAXE),80);
        ctx.waitTicks(42);
        ctx.takeScreenshot(name+"-one-hand");
        server.runOnServer(game -> {
            var p = game.getPlayerList().getPlayers().getFirst();
            p.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Items.TORCH,16));
            p.inventoryMenu.broadcastFullState();
        });
        ctx.waitFor(mc -> mc.player.getOffhandItem().is(Items.TORCH) && mc.player.getMainHandItem().is(Items.DIAMOND_PICKAXE),100);
        ctx.waitTicks(20);
        ctx.takeScreenshot(name+"-held");
        ctx.runOnClient(mc -> {
            var p = mc.player;
            var state = (WastesRenderer.State)SpiritRenderer.appearance(p,1,mc.getEntityRenderDispatcher().extractEntity(p,1));
            if (state.elite!=elite || state.wild!=(!guard && !elite)
                    || !state.getMainHandItemStack().is(Items.DIAMOND_PICKAXE) || state.leftHandItemState.isEmpty())
                throw new AssertionError("Wrong equipment or appearance for "+name);
            mc.options.fov().set(36);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        });
        input.lookAt(0,-5);
        ctx.waitTicks(10);
        ctx.takeScreenshot(name+"-front");
        ctx.runOnClient(mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.fov().set(70);
        });
        var id = server.computeOnServer(game -> {
            var p = game.getPlayerList().getPlayers().getFirst();
            var e = EntityTypes.COW.create(p.level(),EntitySpawnReason.TRIGGERED);
            e.snapTo(Vec3.atBottomCenterOf(pos).add(0,0,2.5));
            e.setNoAi(true);
            p.level().addFreshEntity(e);
            return e.getId();
        });
        input.lookAt(0,elite ? 34 : 27);
        ctx.waitTicks(10);
        input.pressKey(SoulClient.RIP);
        ctx.waitTicks(16);
        ctx.takeScreenshot(name+"-grasp");
        server.waitFor(game -> game.getPlayerList().getPlayers().getFirst().level().getEntity(id).hasAttached(EMPTY),60);
        var stone = pos.south(2).above();
        server.runOnServer(game -> {
            var level = game.getPlayerList().getPlayers().getFirst().level();
            level.getEntity(id).discard();
            level.setBlockAndUpdate(stone,Blocks.STONE.defaultBlockState());
        });
        ctx.waitFor(mc -> mc.level.getBlockState(stone).is(Blocks.STONE),50);
        input.lookAt(stone);
        ctx.waitTicks(5);
        input.holdKey(o -> o.keyAttack);
        ctx.waitFor(mc -> mc.level.getBlockState(stone).isAir() && mc.player.getMainHandItem().getDamageValue()==1,60);
        input.releaseKey(o -> o.keyAttack);
        server.waitFor(game -> game.getPlayerList().getPlayers().getFirst().level().getBlockState(stone).isAir(),50);
        // Right-click must reach the offhand while the Regent is equipped.
        var torch = pos.south(2);
        input.lookAt(torch.below());
        ctx.waitTicks(5);
        input.pressKey(o -> o.keyUse);
        server.waitFor(game -> game.getPlayerList().getPlayers().getFirst().level().getBlockState(torch).is(Blocks.TORCH),50);
        ctx.waitFor(mc -> mc.player.getOffhandItem().getCount()==15,50);
        input.pressKey(SoulClient.LEAVE);
        ctx.waitFor(mc -> form(mc.player)==FREE && mc.player.getInventory().isEmpty(),100);
        server.runOnServer(game -> {
            var p = game.getPlayerList().getPlayers().getFirst();
            p.level().removeBlock(torch,false);
            for (var drop : p.level().getEntitiesOfClass(ItemEntity.class,p.getBoundingBox().inflate(5))) drop.discard();
            for (var body : p.level().getEntitiesOfClass(Ripper.class,p.getBoundingBox().inflate(5))) body.discard();
        });
    }
}
