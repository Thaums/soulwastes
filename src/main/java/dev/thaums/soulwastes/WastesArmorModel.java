package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.Set;

/** Humanoid outfits use separate box nets with one texel per model unit. */
final class WastesArmorModel extends Model<HumanoidRenderState> implements ArmorRenderer {
    private static final Set<Direction> FRONT=Set.of(Direction.NORTH);
    private final Identifier texture;
    private final ModelPart hood, cloak, apron;
    private final boolean bottles;

    static void register() {
        ArmorRenderer.register(ctx -> draugr(EquipmentSlot.HEAD),Draugr.HELMET);
        ArmorRenderer.register(ctx -> draugr(EquipmentSlot.CHEST),Draugr.CHEST);
        ArmorRenderer.register(ctx -> draugr(EquipmentSlot.LEGS),Draugr.LEGS);
        ArmorRenderer.register(ctx -> draugr(EquipmentSlot.FEET),Draugr.BOOTS);
        ArmorRenderer.register(ctx -> royal(true),Regalia.QUEEN_CROWN);
        ArmorRenderer.register(ctx -> royal(false),Regalia.QUEEN_MANTLE);
        ArmorRenderer.register(ctx -> ripperCloak(false),Regalia.RIPPER_CLOAK);
        ArmorRenderer.register(ctx -> ripperCloak(true),Regalia.NOBLE_CLOAK);
        ArmorRenderer.register(ctx -> robe(Regalia.Robe.MANTLE,"elite_ripper"),Regalia.MANTLE);
        ArmorRenderer.register(ctx -> robe(Regalia.Robe.TRAVELLER,"traveller_ripper"),Regalia.TRAVELLER);
        ArmorRenderer.register(ctx -> robe(Regalia.Robe.TATTERED,"tattered_ripper"),Regalia.TATTERED);
    }

    private static WastesArmorModel royal(boolean crown) {
        return new WastesArmorModel(QueenGarb.humanoid(crown),128,QueenGarb.FITTED,false);
    }

    private WastesArmorModel(MeshDefinition mesh,int width,String atlas,boolean bottles) {
        super(LayerDefinition.create(mesh,width,128).bakeRoot(),RenderTypes::armorCutoutNoCull);
        this.bottles=bottles;
        texture=SoulWastes.id("textures/entity/"+atlas+".png");
        hood=getChildPart("hood");
        cloak=getChildPart("cloak");
        apron=getChildPart("apron");
    }

    @Override public void render(PoseStack pose, SubmitNodeCollector collector, ItemStack stack,
                                 HumanoidRenderState state, EquipmentSlot slot, int light,
                                 HumanoidModel<HumanoidRenderState> wearer) {
        var material=stack.hasFoil() ? RenderTypes.armorCutoutNoCullGlint(texture) : renderType(texture);
        ArmorRenderer.submitTransformCopyingModel(wearer,state,this,state,true,collector,pose,
                material,light,OverlayTexture.NO_OVERLAY,state.outlineColor);
        if (!bottles || state.isInvisibleToPlayer) return;
        // The submitted model runs later. Sample the same torso now for the two glass passes.
        wearer.setupAnim(state);
        pose.pushPose();
        wearer.root().translateAndRotate(pose);
        wearer.body.translateAndRotate(pose);
        for (int s=-1;s<=1;s+=2) {
            pose.pushPose();
            root.getChild("body").getChild("belt"+s).translateAndRotate(pose);
            CollectorBottles.drawWorn(pose,collector,light,state.ageInTicks,s);
            pose.popPose();
        }
        pose.popPose();
    }

    @Override public void setupAnim(HumanoidRenderState state) {
        // Fabric has already posed the named humanoid joints. Only move their cloth children.
        if (hood!=null) hood.visible=state.headEquipment.isEmpty()
                || (state.chestEquipment.is(Regalia.QUEEN_MANTLE) && state.headEquipment.is(Regalia.QUEEN_CROWN));
        float swing=state.walkAnimationSpeed*Math.abs((float)Math.cos(state.walkAnimationPos*.6662f));
        if (cloak!=null) {
            // Use the player's interpolated cape lag, including jumps and sideways
            // turns. These panels already face backwards under the torso joint.
            cloak.resetPose();
            if (state instanceof AvatarRenderState player) {
                float lift=6+player.capeLean*.5f+player.capeFlap;
                float sway=player.capeLean2*.5f*Mth.DEG_TO_RAD;
                cloak.rotateBy(new org.joml.Quaternionf()
                        .rotateX(Math.clamp(lift,2,100)*Mth.DEG_TO_RAD)
                        .rotateZ(sway).rotateY(-sway));
            } else cloak.xRot=.13f+.63f*swing+.03f*(float)Math.sin(state.ageInTicks*.09f);
        }
        if (apron!=null) {
            // The robe already has its own hanging stole over the Draugr belt.
            var chest=state.chestEquipment;
            apron.visible=hood!=null || !(chest.is(Regalia.QUEEN_MANTLE) || chest.is(Regalia.NOBLE_CLOAK) || chest.is(Regalia.MANTLE) || chest.is(Regalia.TRAVELLER) || chest.is(Regalia.TATTERED));
            apron.xRot=state.isPassenger ? -1.35f : -.13f-1.1f*swing-root.getChild("body").xRot;
        }
    }

    private static PartDefinition joint(PartDefinition root,String name) {
        return root.addOrReplaceChild(name,CubeListBuilder.create(),PartPose.ZERO);
    }

    private static WastesArmorModel draugr(EquipmentSlot slot) {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        switch (slot) {
            case HEAD -> root.addOrReplaceChild("head",CubeListBuilder.create()
                    .texOffs(0,64).addBox(-4,-7.55f,-4,8,6,8,new CubeDeformation(.72f,1.12f,.72f)),PartPose.ZERO);
            case CHEST -> {
                var body=root.addOrReplaceChild("body",CubeListBuilder.create()
                        .texOffs(0,112).addBox(-5,0,-3,10,8,6,new CubeDeformation(-.15f,.6f,.06f))
                        .texOffs(32,64).addBox(-5,0,-3,10,8,6,new CubeDeformation(0,.8f,.24f)),PartPose.ZERO);
                body.addOrReplaceChild("cloak",CubeListBuilder.create()
                        .texOffs(32,105).addBox(-4,0,0,8,13,0,Set.of(Direction.SOUTH)),PartPose.offset(0,5,3.24f));
                for (int s:new int[]{-1,1}) {
                    float x=s*1.1f;
                    var arm=CubeListBuilder.create()
                            .texOffs(s<0?0:22,80).addBox(x-2.5f,-2.8f,-3,5,5,6,new CubeDeformation(.13f))
                            .texOffs(s<0?32:44,118).addBox(x-1.5f,4.6f,-1.5f,3,6,3,new CubeDeformation(.96f,-.5f,.96f));
                    if (s<0) arm.texOffs(33,54).addBox(-6.3f,.95f,-2.2f,3,0,4,Set.of(Direction.DOWN));
                    root.addOrReplaceChild(s<0?"right_arm":"left_arm",arm,PartPose.ZERO);
                }
                root.getChild("right_arm").addOrReplaceChild("sprouts",CubeListBuilder.create()
                        .texOffs(36,43).addBox(-2.5f,-4,0,5,4,0,FRONT)
                        .texOffs(48,43).addBox(0,-4,-2.5f,0,4,5,Set.of(Direction.WEST)),
                        PartPose.offsetAndRotation(-2.1f,-2.88f,.38f,.1f,.4f,-.25f));
            }
            case LEGS -> {
                var belt=root.addOrReplaceChild("body",CubeListBuilder.create()
                        .texOffs(0,92).addBox(-4,8.4f,-3,8,4,6,new CubeDeformation(.5f,.14f,-.05f)),PartPose.ZERO);
                belt.addOrReplaceChild("apron",CubeListBuilder.create()
                        .texOffs(0,103).addBox(-3,0,0,6,8,0,FRONT),PartPose.offset(0,12,-3.2f));
            }
            case FEET -> {
                for (int s:new int[]{-1,1}) {
                    root.addOrReplaceChild(s<0?"right_leg":"left_leg",CubeListBuilder.create()
                            .texOffs(s<0?28:46,92).addBox(-2+s*.14f,4,-2.6f,4,8,5,
                                    new CubeDeformation(.4f,.16f,.32f)),PartPose.ZERO);
                }
            }
            default -> throw new IllegalArgumentException(slot.toString());
        }
        return new WastesArmorModel(mesh,64,"draugr",false);
    }

    private static WastesArmorModel ripperCloak(boolean noble) {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        var hood=joint(root,"head").addOrReplaceChild("hood",CubeListBuilder.create()
                .texOffs(0,0).addBox(-5,-9,-5,10,11,10),PartPose.ZERO);
        var body=joint(root,"body");
        body.addOrReplaceChild("coat",CubeListBuilder.create()
                .texOffs(0,26).addBox(-5,-.5f,-3,10,12,6),PartPose.ZERO);
        // The hinge sits on the top edge of the fabric.
        body.addOrReplaceChild("cloak",CubeListBuilder.create()
                .texOffs(0,50).addBox(-5,0,0,10,21,0,FRONT),PartPose.offset(0,.2f,3.12f));
        if (noble) {
            hood.addOrReplaceChild("diadem",CubeListBuilder.create()
                    .texOffs(50,0).addBox(-5.5f,-10.5f,-5.5f,11,4,11),PartPose.ZERO);
            body.addOrReplaceChild("apron",CubeListBuilder.create()
                    .texOffs(30,50).addBox(-3,0,0,6,17,0,FRONT),PartPose.offset(0,.1f,-3.3f));
            for (int side : new int[]{-1,1}) {
                joint(root,side<0 ? "right_arm" : "left_arm").addOrReplaceChild("finery",CubeListBuilder.create()
                        .texOffs(50,50).addBox(-2.5f,-2.4f,-2.5f,5,5,5)
                        .texOffs(76,50).addBox(-2.5f,6.3f,-2.5f,5,3,5),
                        PartPose.offset(side,0,0));
            }
        }
        return new WastesArmorModel(mesh,128,noble ? "garb/noble_ripper" : "garb/ripper",false);
    }

    private static WastesArmorModel robe(Regalia.Robe robe,String atlas) {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        joint(root,"head").addOrReplaceChild("hood",CubeListBuilder.create()
                .texOffs(0,0).addBox(-5.5f,-9.5f,-5,11,12,10),PartPose.ZERO);
        var body=joint(root,"body");
        body.addOrReplaceChild("coat",CubeListBuilder.create()
                .texOffs(0,26).addBox(-5,0,-3,10,12,6)
                .texOffs(34,26).addBox(-5.5f,-1,-3.5f,11,7,7),PartPose.ZERO);
        body.addOrReplaceChild("apron",CubeListBuilder.create()
                .texOffs(30,50).addBox(-3,0,0,6,12,0,FRONT),PartPose.offset(0,9,-3.3f));
        var cloak=body.addOrReplaceChild("cloak",CubeListBuilder.create()
                .texOffs(0,50).addBox(-5.5f,0,0,11,21,0,FRONT),PartPose.offset(0,1,3.55f));
        for (int side:new int[]{-1,1}) {
            var arm=joint(root,side<0?"right_arm":"left_arm");
            arm.addOrReplaceChild("sleeve",CubeListBuilder.create()
                    .texOffs(50,50).addBox(-3,-3,-3,6,6,6),PartPose.offset(side,0,0));
            arm.addOrReplaceChild("cuff",CubeListBuilder.create()
                    .texOffs(76,50).addBox(-2.5f,5,-2.5f,5,4,5),PartPose.offset(side,0,0));
            if (robe!=Regalia.Robe.MANTLE) accessories(body,side,robe==Regalia.Robe.TRAVELLER);
        }
        if (robe==Regalia.Robe.TRAVELLER) cloak.addOrReplaceChild("roll",CubeListBuilder.create()
                .texOffs(0,80).addBox(-6.5f,-1.5f,-1.5f,13,3,3),PartPose.offset(0,1,1.24f));
        return new WastesArmorModel(mesh,128,"garb/"+atlas,robe==Regalia.Robe.TATTERED);
    }

    // Keep the belt ornaments at player scale without shrinking the flyer's
    // pouch or glass model. The bottle pass reuses this exact belt joint.
    private static void accessories(PartDefinition body,int side,boolean leather) {
        var kit=CubeListBuilder.create().texOffs(50,80).addBox(-1,2,-1,2,1,2);
        if (leather) {
            kit.texOffs(34,80).addBox(-1.5f,3,-1.5f,3,3,3)
                    .texOffs(64,80).addBox(-1.5f,1,0,3,1,0,FRONT)
                    .texOffs(64,77).addBox(0,1,-1.5f,0,1,3,Set.of(Direction.WEST));
        } else {
            kit.texOffs(80,80).addBox(-.5f,0,-.5f,1,2,1);
        }
        body.addOrReplaceChild("belt"+side,kit,
                PartPose.offsetAndRotation(side*3.67f,7.75f,-4.65f,0,-side*.15f,0));
        body.addOrReplaceChild("charm"+side,CubeListBuilder.create()
                .texOffs(70,80).addBox(-1.5f,0,0,3,4,0,FRONT),PartPose.offset(side*1.7f,5,-4.15f));
    }
}
