package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.illager.IllagerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.IllagerRenderState;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class ProcessionClientTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext ctx) {
        try (var world=ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksDownload();
            var server=world.getServer();
            var input=ctx.getInput();
            input.pressKey(o -> o.keyToggleGui);
            var id=server.computeOnServer(game -> {
                var p=game.getPlayerList().getPlayers().getFirst();
                var level=p.level();
                var at=p.blockPosition().above(14);
                var clip=new BoundingBox(at).inflatedBy(9,24,9);
                GrandShaft.build(new RuinBuilder(level,clip,at,72),new DeepPlan(72,5));
                for (int y=3;y<21;y+=4)
                    level.setBlockAndUpdate(at.offset(1,y,3),Blocks.LIGHT.defaultBlockState());
                var r=level.getEntitiesOfClass(Regent.class,new AABB(at).inflate(14)).getFirst();
                var start=Vec3.atBottomCenterOf(at.above(2));
                r.snapTo(start,0,0);
                r.setYHeadRot(0);
                r.setYBodyRot(0);
                p.setGameMode(GameType.SURVIVAL);
                p.teleportTo(start.x,start.y,start.z+2);
                // Run the initial windup before gravity can pull the test
                // player off the starting point in the open shaft.
                for (int i=0;i<25;i++) r.customServerAiStep(level);
                if (r.procession==null) throw new AssertionError("Grasp missed, action "+r.action());
                return r.getId();
            });
            ctx.waitFor(mc -> SoulWastes.form(mc.player)==SoulWastes.FREE,120);
            world.getConnection().waitForClientboundEntityUpdates(net.minecraft.world.entity.EntityTypes.MANNEQUIN);
            ctx.runOnClient(mc -> mc.options.fov().set(47));
            record View(String name,double x,double y,double z,float yaw,float pitch) {}
            for (var view:java.util.List.of(new View("carry",2.85,1.45,3.2,138,8),
                    new View("side",3.05,1.15,2.85,132,3), new View("ascent",2.65,2.6,3.35,142,25),
                    new View("overhead",2.25,3.3,3.4,147,35))) {
                server.runOnServer(game -> {
                    var p=game.getPlayerList().getPlayers().getFirst();
                    var r=(Regent)p.level().getEntity(id);
                    if (r.procession==null) throw new AssertionError("Premature release");
                    p.teleportTo(r.getX()+view.x,r.getY()+view.y,r.getZ()+view.z);
                });
                input.lookAt(view.yaw,view.pitch);
                ctx.waitTicks(9);
                ctx.takeScreenshot(view.name);
                ctx.runOnClient(mc -> {
                    var bearer=(Regent)mc.level.getEntity(id);
                    var bodies=mc.level.getEntitiesOfClass(Mannequin.class,bearer.getBoundingBox().inflate(3));
                    if (bodies.size()!=1) throw new AssertionError("Missing or duplicate body");
                    var body=bodies.getFirst();
                    var renderer=mc.getEntityRenderDispatcher();
                    float delta=.5f;
                    var state=(WastesRenderer.State)renderer.extractEntity(bearer,delta);
                    var avatar=(AvatarRenderState)SpiritRenderer.appearance(body,delta,renderer.extractEntity(body,delta));
                    checkContact(state,avatar);
                    if (view.name.equals("carry")) checkPillager(mc,bearer);
                });
            }
            ctx.runOnClient(mc -> mc.options.fov().set(70));
            input.pressKey(o -> o.keyToggleGui);
        }
    }

    static void checkPillager(Minecraft mc,Regent bearer) {
        var body=EntityTypes.PILLAGER.create(mc.level,EntitySpawnReason.TRIGGERED);
        body.setId(-1); // The item renderer needs an ID even for an untracked test entity.
        body.snapTo(bearer.position());
        body.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.CROSSBOW));
        body.setAttached(WastesMobs.BEARER,bearer.getId());
        var state=(IllagerRenderState)SpiritRenderer.appearance(body,.5f,
                mc.getEntityRenderDispatcher().extractEntity(body,.5f));
        var root=mc.getEntityModels().bakeLayer(ModelLayers.PILLAGER);
        new IllagerModel<IllagerRenderState>(root).setupAnim(state);
        if (!root.getChild("right_arm").visible || !root.getChild("left_arm").visible
                || root.getChild("arms").visible || !state.getMainHandItemState().isEmpty()
                || !body.getMainHandItem().is(Items.CROSSBOW))
            throw new AssertionError("Carried pillager lost its arms or weapon, or kept aiming");
    }

    private static void checkContact(WastesRenderer.State state,AvatarRenderState avatar) {
        var model=new RipperModel();
        model.setupAnim(state);
        var torso=model.root().getChild("regent");
        var mantle=torso.getChild("mantle");
        var body=new PoseStack();
        body.translate(avatar.x-state.x,avatar.y-state.y,avatar.z-state.z);
        body.rotateDegrees(Axis.YP,180-avatar.bodyRot);
        SpiritRenderer.rotateCaptive(avatar,body);
        for (int side : new int[]{-1,1}) {
            var stack=new PoseStack();
            stack.rotateDegrees(Axis.YP,180-state.bodyRot);
            stack.scale(-1,-1,1);
            stack.translate(0,-1.501f,0);
            torso.translateAndRotate(stack);
            mantle.translateAndRotate(stack);
            var upper=mantle.getChild(side<0 ? "rightInner" : "leftInner");
            upper.translateAndRotate(stack);
            upper.getChild("forearm").translateAndRotate(stack);
            var arm=stack.last().pose().transformPosition(new Vector3f(0,6.15f/16,0));
            var back=body.last().pose().transformPosition(new Vector3f(0,.9375f-side*6.75f/16,4.1f/16));
            if (arm.distance(back)>.002f) throw new AssertionError("Detached forearm "+side+" at "+arm+" vs "+back);
        }
    }
}
