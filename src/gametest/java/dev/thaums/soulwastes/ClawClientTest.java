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

    private static WastesRenderer.State pose(net.minecraft.client.Minecraft mc) {
        var p = mc.player;
        return (WastesRenderer.State)SpiritRenderer.appearance(p,1,mc.getEntityRenderDispatcher().extractEntity(p,1));
    }

    private static void flight(ClientGameTestContext ctx, TestSingleplayerContext world, BlockPos pos,
                               String name, boolean elite) {
        var input = ctx.getInput();
        var server = world.getServer();
        ctx.runOnClient(mc -> {
            var state = pose(mc);
            if (!mc.player.getAbilities().flying || state.hover<.85f || !state.mantled)
                throw new AssertionError("Wrong initial flight or mantle on "+name);
            mc.options.fov().set(44);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        });
        input.pressKey(o -> o.keyToggleGui);
        input.lookAt(0,0);
        ctx.waitTicks(8);
        ctx.takeScreenshot(name+"-hover");
        mantle(ctx,world,false);
        ctx.takeScreenshot(name+"-unrobed");
        if (elite) {
            input.pressKey(o -> o.keyToggleGui);
            ctx.runOnClient(mc -> {
                mc.options.fov().set(70);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            });
            ctx.waitTicks(5);
            ctx.takeScreenshot(name+"-bare-arms");
            input.pressKey(o -> o.keyToggleGui);
            ctx.runOnClient(mc -> {
                mc.options.fov().set(44);
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            });
        }

        // Lift without toggling, double-tap in midair, then bank to the side.
        input.holdKey(o -> o.keyJump);
        ctx.waitTicks(7);
        input.releaseKey(o -> o.keyJump);
        ctx.runOnClient(mc -> {
            var state = pose(mc);
            if (mc.player.getY() < pos.getY()+.5 || state.speed<.15f || state.pitch>-.3f || state.hover>.50f)
                throw new AssertionError("Missing climb on "+name+" pitch="+state.pitch+", speed="+state.speed+", hover="+state.hover);
        });
        ctx.waitTicks(8);
        input.pressKey(o -> o.keyJump);
        ctx.waitTicks(2);
        input.pressKey(o -> o.keyJump);
        ctx.waitTicks(10);
        input.holdKey(o -> o.keyRight);
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> {
            var state = pose(mc);
            if (!mc.player.getAbilities().flying || Math.abs(state.bank)<.02f || Math.abs(state.backYaw)<.01f)
                throw new AssertionError("Missing bank on "+name+" bank="+state.bank+", back="+state.backYaw);
        });
        ctx.takeScreenshot(name+"-bank");
        input.releaseKey(o -> o.keyRight);
        input.holdKey(o -> o.keyShift);
        ctx.waitFor(mc -> mc.player.getY()<=pos.getY()+.01,60);
        ctx.waitTicks(4);
        input.releaseKey(o -> o.keyShift);
        ctx.runOnClient(mc -> {
            if (!mc.player.getAbilities().flying) throw new AssertionError("Flight lost on touchdown");
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.fov().set(70);
        });
        input.pressKey(o -> o.keyToggleGui);
        server.runOnServer(game -> {
            var p = game.getPlayerList().getPlayers().getFirst();
            if (!p.getAbilities().flying) throw new AssertionError("Server lost flight");
            p.setDeltaMovement(Vec3.ZERO);
            p.teleportTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
        });
        mantle(ctx,world,true);
        ctx.waitTicks(12);
    }

    private static void mantle(ClientGameTestContext ctx, TestSingleplayerContext world, boolean wear) {
        world.getServer().runOnServer(game -> {
            var p = game.getPlayerList().getPlayers().getFirst();
            var inv = p.getInventory();
            var chest = p.getItemBySlot(EquipmentSlot.CHEST);
            p.setItemSlot(EquipmentSlot.CHEST,inv.removeItemNoUpdate(20));
            inv.setItem(20,chest);
            p.inventoryMenu.broadcastFullState();
        });
        ctx.waitFor(mc -> {
            var expected = mc.player.getAttached(HOST)==WastesMobs.RIPPER ? Regalia.Robe.RIPPER : Regalia.Robe.MANTLE;
            var outfit = wear ? expected : Regalia.Robe.NONE;
            return Regalia.Robe.worn(mc.player)==outfit && pose(mc).robe==outfit && pose(mc).mantled==wear;
        },60);
        ctx.waitTicks(6);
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
        flight(ctx,world,pos,name,elite);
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
            if (state.elite!=elite || !state.mantled || state.wild!=(!guard && !elite)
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
