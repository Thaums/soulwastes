package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/** Baked from the same forearms, planar blades and cuffs as the world model.
 * The render thread only reads the local camera's extracted pose. */
public final class ClawHands {
    private static final RenderStateDataKey<Frame> FRAME = RenderStateDataKey.create();
    private static final RenderStateDataKey<Boolean> DISEMBODIED = RenderStateDataKey.create();
    private record Frame(ClawHands model, float pull, float reach, float innerReach, float sway, boolean royal) {}
    private static final Frame NONE = new Frame(null,0,0,0,0,false);
    private static final ModelPart WRIST=QueenGarb.wrist(false,false);
    private static final ModelPart OUTER=QueenGarb.wrist(false,true);
    private static final ModelPart INNER=QueenGarb.wrist(true,true);
    private static final ClawHands WILD = new ClawHands("wild_ripper",false,true);
    private static final ClawHands GUARD = new ClawHands("ripper",false,false);
    private static final ClawHands NOBLE = new ClawHands("noble_ripper",false,false);
    private static final ClawHands REGENT = new ClawHands("elite_ripper",true,false);
    private static final ClawHands TRAVELLER = new ClawHands("traveller_ripper",true,false);
    private static final ClawHands TATTERED = new ClawHands("tattered_ripper",true,false);
    private static final ClawHands UNROBED = new ClawHands("elite_ripper",true,false).withoutCuffs();

    private final Identifier texture;
    private final ModelPart right, left, innerRight, innerLeft;

    private ClawHands(String name, boolean elite, boolean wild) {
        texture = SoulWastes.id("textures/entity/"+name+".png");
        var body = new RipperModel().root().getChild(elite ? "regent" : "flight").getChild("mantle");
        right = arm(body,"right",1,wild);
        left = arm(body,"left",-1,wild);
        if (!elite && !name.equals("noble_ripper")) right.getChild("cuff").visible = left.getChild("cuff").visible = false;
        innerRight = elite ? arm(body,"rightInner",1,false) : null;
        innerLeft = elite ? arm(body,"leftInner",-1,false) : null;
    }

    private ClawHands withoutCuffs() {
        for (var arm : new ModelPart[]{right,left,innerRight,innerLeft}) arm.getChild("cuff").visible = false;
        return this;
    }

    private static ModelPart arm(ModelPart body,String name,int sign,boolean wild) {
        var arm = body.getChild(name).getChild("forearm");
        var joint = arm.getChild("wrist");
        arm.setPos(0,-joint.y,0);
        joint.xRot = 1.02f;
        joint.getChild("blade").yRot = sign*1.06f;
        if (arm.hasChild("armGrowth")) arm.getChild("armGrowth").visible = wild;
        return arm;
    }

    public static void extract(Entity camera, float delta, PlayerRenderState state) {
        state.setData(DISEMBODIED, camera instanceof Player p && SoulWastes.ghost(p));
        state.setData(FRAME,NONE);
        if (!(camera instanceof Player p) || !SoulWastes.claws(p) || p.isInvisible() || p.isSpectator()) return;
        var look = p.getAttached(SoulWastes.LOOK);
        var model = p.getAttached(SoulWastes.HOST)==WastesMobs.RIPPER ?
                Regalia.Robe.worn(p)==Regalia.Robe.NOBLE ? NOBLE :
                (look!=null && look.getBooleanOr(Ripper.GUARD_LOOK,false) ? GUARD : WILD) :
                switch (Regalia.Robe.worn(p)) {
                    case MANTLE -> REGENT;
                    case TRAVELLER -> TRAVELLER;
                    case TATTERED -> TATTERED;
                    case NONE, RIPPER, NOBLE -> UNROBED;
                };
        int action = p.getAttachedOrElse(WastesMobs.ACTION,0);
        float t = (((int)p.level().getGameTime() - (action >>> 4)) & 0xffffff) + delta;
        boolean grasp = (action & 15)==Regent.Move.GRASP.ordinal();
        float pull = grasp ? Math.clamp(Math.min(t/15,(24-t)/5),0,1) : 0;
        float reach = action==0 ? 0 : Math.clamp(1-Math.abs(t-(grasp ? 24 : 18))/8,0,1);
        state.setData(FRAME,new Frame(model,pull,reach,grasp ? reach : 0,(float)Math.sin((p.tickCount+delta)*.11f),
                p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(Regalia.QUEEN_MANTLE)));
    }

    public static boolean disembodied(PlayerRenderState player) {
        return player.getDataOrDefault(DISEMBODIED, false);
    }

    public static boolean active(PlayerRenderState player) {
        return player.getDataOrDefault(FRAME,NONE).model != null;
    }

    public static void draw(PlayerRenderState player, HumanoidArm arm, PoseStack stack, SubmitNodeCollector nodes,
                            int light, float swing, float equip) {
        var frame = player.getDataOrDefault(FRAME,NONE);
        if (frame.model==null) return;
        var model = frame.model;
        boolean right = arm==HumanoidArm.RIGHT;
        int side = right ? 1 : -1;
        float strike = (float)Math.sin(Math.sqrt(swing)*Math.PI);
        stack.pushPose();
        stack.translate(side*(.08f*frame.pull-.12f*frame.reach),.07f*frame.pull,-.18f*frame.reach);
        stack.translate(side*(.60f-.19f*strike),-.36f+.012f*frame.sway-.52f*equip+.1f*strike,-.81f-.2f*strike);
        float hit = frame.reach + strike;
        float roll=side*(15+26*hit-12*frame.pull);
        float pitch=-68-32*hit+13*frame.pull;
        stack.rotateDegrees(Axis.ZP,roll);
        stack.rotateDegrees(Axis.XP,pitch);
        stack.scale(.51f,.51f,.51f);
        var forearm=right ? model.right : model.left;
        if (model==NOBLE) {
            // This separate camera rig uses +Y up. Cancel its roll and pitch
            // before hanging the loop below the empty claw.
            var loop=forearm.getChild("cuff").getChild("pendant");
            loop.resetPose();
            loop.rotateBy(new Quaternionf().rotationX(-pitch*Mth.DEG_TO_RAD).rotateZ(-roll*Mth.DEG_TO_RAD)
                    .rotateX((float)Math.PI-.20f*strike).rotateY(side*.4f));
        }
        model.submit(forearm,stack,nodes,light);
        if (frame.royal) QueenGarb.wrist(model.innerRight==null ? WRIST : OUTER,forearm,stack,nodes,light,side,roll,pitch);
        stack.popPose();
    }

    public static void inner(PlayerRenderState player, PoseStack stack, SubmitNodeCollector nodes) {
        var f = player.getDataOrDefault(FRAME,NONE);
        if (f.model == null || f.model.innerRight == null || player.avatarRenderState==null || player.firstPersonHandsAndItems.isScoping) return;
        for (int side=-1;side<=1;side+=2) {
            stack.pushPose();
            stack.translate(side*(.36f+.05f*f.pull-.18f*f.innerReach),-.53f-.012f*f.sway+.1f*f.pull+.16f*f.innerReach,-.84f-.3f*f.innerReach);
            float roll=side*(24+22*f.innerReach), pitch=-80-23*f.innerReach;
            stack.rotateDegrees(Axis.ZP,roll);
            stack.rotateDegrees(Axis.XP,pitch);
            stack.scale(.38f,.38f,.38f);
            var arm=side>0 ? f.model.innerRight : f.model.innerLeft;
            int light=player.avatarRenderState.lightCoords;
            f.model.submit(arm,stack,nodes,light);
            if (f.royal) QueenGarb.wrist(INNER,arm,stack,nodes,light,side,roll,pitch);
            stack.popPose();
        }
    }

    private void submit(ModelPart arm, PoseStack stack, SubmitNodeCollector nodes, int light) {
        nodes.submitModelPart(arm,stack,RenderTypes.entityCutout(texture),light,OverlayTexture.NO_OVERLAY,null);
    }
}
