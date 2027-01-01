package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.core.Direction;

import java.util.Set;

/** Accessories hang from the coat. The colony stays rooted in the host. */
final class CollectorKit {
    static final int BOTTLES=6;
    private static final Set<Direction> FRONT=Set.of(Direction.NORTH);
    private static final Set<Direction> SIDE=Set.of(Direction.WEST);
    private static final Set<Direction> CAP=Set.of(Direction.DOWN);
    private final ModelPart crown, bloom, shelf, sprouts, colony, bedroll;
    private final ModelPart[] goods, trinkets;

    private static CubeListBuilder tuft() {
        return CubeListBuilder.create().texOffs(120,90).addBox(-3.5f,-7,0,7,7,0,FRONT)
                .texOffs(120,90).addBox(0,-7,-3.5f,0,7,7,SIDE);
    }

    private static void pack(PartDefinition joint,String name,float x,float y,float z,float yaw,
                             float expansion,float bandExpansion) {
        // Swing in the torso's frame before turning the bundle to face out.
        // Otherwise the rear pair tilts into the coat when the spine curls.
        var pivot=joint.addOrReplaceChild(name,CubeListBuilder.create(),PartPose.offset(x,y,z));
        var strap = pivot.addOrReplaceChild("strap",CubeListBuilder.create()
                .texOffs(20,18).addBox(-.49f,-.52f,0,1,1,4)
                .texOffs(92,90).addBox(-.5f,0,-.5f,1,3,1),PartPose.offsetAndRotation(0,0,0,0,yaw,0));
        // The strap and swing pivot are shared. Keep the large glass lip on the
        // bottle only, so changing the leather band never stretches the glass.
        var bundle=strap.addOrReplaceChild("bundle",CubeListBuilder.create(),
                PartPose.ZERO.scaled(5f/6f).translated(0,1,0));
        bundle.addOrReplaceChild("cork",CubeListBuilder.create()
                .texOffs(106,83).addBox(-2,4,-2,4,2,4)
                .texOffs(92,43).addBox(-1,2,-1,2,2,2),PartPose.ZERO);
        // The belt, hip and back bags grow around the same centers. Convert
        // the bind model's margins to the local space of the swinging bundle.
        float margin=expansion*6/5, band=bandExpansion*6/5;
        bundle.addOrReplaceChild("pouch",CubeListBuilder.create()
                .texOffs(106,83).addBox(-2,4,-2,4,2,4,new CubeDeformation(band-.6f,band,band-.6f))
                .texOffs(46,24).addBox(-3,5.4f,-3,6,6,6,new CubeDeformation(margin-.6f)),PartPose.ZERO);
        float width=(4.6f+2*margin)/7, height=(1.8f+2*margin)/3;
        var folds=CubeListBuilder.create();
        // The expanded folds have two parallel faces with mirrored UVs.
        for (int i=0;i<(expansion==0 ? 1 : 2);i++) {
            float offset=(2*i-1)*margin/width, top=-3+margin/height;
            folds.texOffs(89,118).addBox(-3.5f,top,offset,7,3,0,FRONT)
                    .texOffs(89,115).addBox(offset,top,-3.5f,0,3,7,SIDE);
        }
        bundle.addOrReplaceChild("folds",folds,
                PartPose.rotation(0,.57f,0).scaled(width,height,width).translated(-.05f,4,.048f));
    }

    static CubeListBuilder container() {
        return CubeListBuilder.create().texOffs(46,23).addBox(-3.5f,5.5f,-3.5f,7,7,7,new CubeDeformation(-.5f));
    }

    static void showPouch(ModelPart pivot,boolean merchant) {
        var strap=pivot.getChild("strap");
        strap.skipDraw=merchant; // Preserve the swing joint and the bottle cords.
        var bundle=strap.getChild("bundle");
        bundle.getChild("folds").visible=bundle.getChild("pouch").visible=merchant;
        bundle.getChild("cork").visible=!merchant;
    }

    static void define(PartDefinition body, PartDefinition hood, PartDefinition back, PartDefinition train) {
        hood.addOrReplaceChild("crown",tuft(),PartPose.offsetAndRotation(-2.9f,-3.82f,-5.8f,-.16f,.28f,-.27f));
        hood.addOrReplaceChild("sprouts",tuft(),PartPose.offsetAndRotation(2.8f,-3.7f,-4.3f,-.55f,-.6f,.29f));
        hood.addOrReplaceChild("shelf",CubeListBuilder.create()
                .texOffs(118,62).addBox(-4.2f,0,-2.5f,5,0,5,CAP)
                .texOffs(118,62).addBox(-3.25f,2.2f,-.3f,5,0,5,CAP),
                PartPose.offsetAndRotation(-4.37f,-2.4f,-5,-.08f,.02f,-.17f));
        body.addOrReplaceChild("bloom",tuft(),PartPose.offsetAndRotation(6,-4.7f,2.3f,-.18f,.58f,.48f));
        train.addOrReplaceChild("colony",tuft(),PartPose.offsetAndRotation(-3,-2.8f,3,-.29f,.52f,-.15f));
        back.addOrReplaceChild("roll",CubeListBuilder.create().texOffs(60,44)
                .addBox(-6.5f,-3,-1.5f,13,3,3,new CubeDeformation(.5f/1.35f,.5f/1.6f,.5f/1.6f)),PartPose.offsetAndRotation(0,-4.8f,5,.14f,.06f,0));
        for (int s:new int[]{-1,1}) {
            pack(body,"belt"+s,s*8.65f,4.25f,-6.25f,s*-.28f,0,0);
            pack(body,"hip"+s,s*10.65f,2.65f,3.7f,s*-1.06f,.5f,.1f);
            pack(back,"pack"+s,s*9.4f,.7f,6.8f,s*-1.32f,1,.5f);
            body.addOrReplaceChild("charm"+s,CubeListBuilder.create()
                    .texOffs(20,18).addBox(-.5f,-.5f,0,1,1,4)
                    .texOffs(54,98).addBox(-2.5f,0,0,5,8,0,FRONT),
                    PartPose.offsetAndRotation(5.8f*s,2.6f,-6.7f,0,-.22f*s,0));
        }
    }

    CollectorKit(ModelPart body,ModelPart hood,ModelPart back,ModelPart train) {
        crown=hood.getChild("crown");
        shelf=hood.getChild("shelf");
        sprouts=hood.getChild("sprouts");
        bloom=body.getChild("bloom");
        colony=train.getChild("colony");
        bedroll=back.getChild("roll");
        goods=new ModelPart[]{body.getChild("belt1"),body.getChild("belt-1"),
                body.getChild("hip1"),body.getChild("hip-1"),back.getChild("pack1"),back.getChild("pack-1")};
        trinkets=new ModelPart[]{body.getChild("charm1"),body.getChild("charm-1")};
    }

    void translateToBottle(PoseStack stack, ModelPart back, int index) {
        if (index>=4) back.translateAndRotate(stack);
        translateBundle(stack,goods[index]);
    }

    static void translateBundle(PoseStack stack,ModelPart pivot) {
        pivot.translateAndRotate(stack);
        var strap=pivot.getChild("strap");
        strap.translateAndRotate(stack);
        strap.getChild("bundle").translateAndRotate(stack);
    }

    void animate(WastesRenderer.State state,ModelPart body,ModelPart hood,ModelPart back) {
        boolean merchant=state.robe==Regalia.Robe.TRAVELLER;
        boolean laden=merchant || state.robe==Regalia.Robe.TATTERED;
        crown.visible=sprouts.visible=bloom.visible=shelf.visible=colony.visible=state.wild;
        bedroll.visible=merchant;
        bedroll.xScale=1.35f;
        bedroll.yScale=bedroll.zScale=1.6f;
        if (state.wild) {
            RipperModel.feral(state,hood,body,back,crown,sprouts,bloom,colony,
                    body.getChild("left"),body.getChild("right"));
        }
        for (int i=0;i<goods.length;i++) {
            var part=goods[i];
            part.visible=laden;
            if (!laden) continue;
            showPouch(part,merchant);
            float swing=(float)Math.sin(state.stroke*2+i*1.7f);
            float side=(i%2==0 ? 1 : -1);
            // Keep the cords near vertical when hovering, stream behind on dives.
            part.xRot=-state.pitch*.6f + state.speed*.34f - .38f*state.hover + .08f*swing;
            part.zRot=-state.bank*.7f + side*(-.14f+.045f*swing);
            if (i>=4) part.xRot-=back.xRot;
            if (i==1 || i==2) part.y-=1;
        }
        for (int i=0;i<2;i++) {
            trinkets[i].visible=laden;
            trinkets[i].xRot=goods[i].xRot-.15f;
            trinkets[i].zRot=goods[i].zRot*.6f;
        }
    }
}
