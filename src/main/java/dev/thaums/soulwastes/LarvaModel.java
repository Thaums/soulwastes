package dev.thaums.soulwastes;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.core.Direction;

import java.util.Set;

final class LarvaModel extends EntityModel<WastesRenderer.State> {
    private final ModelPart larva, middle, tail;

    LarvaModel() {
        super(make(),LostSoulRenderType.TEXTURED);
        larva=root.getChild("larva");
        middle=larva.getChild("middle");
        tail=middle.getChild("tail");
    }

    private static ModelPart make() {
        var mesh=new MeshDefinition();
        var body=mesh.getRoot().addOrReplaceChild("larva",CubeListBuilder.create()
                .texOffs(0,0).addBox(-3,-3,-6,6,6,5,Set.of(Direction.NORTH,Direction.UP,Direction.DOWN,Direction.EAST,Direction.WEST)),
                PartPose.offset(0,21,0));
        var mid=body.addOrReplaceChild("middle",CubeListBuilder.create()
                .texOffs(0,12).addBox(-3.5f,-3.5f,0,7,7,5,Set.of(Direction.UP,Direction.DOWN,Direction.EAST,Direction.WEST)),PartPose.offset(0,0,-1));
        mid.addOrReplaceChild("tail",CubeListBuilder.create()
                .texOffs(0,25).addBox(-2.5f,-2.5f,0,5,5,4,Set.of(Direction.SOUTH,Direction.UP,Direction.DOWN,Direction.EAST,Direction.WEST)),
                PartPose.offset(0,0,5));
        for (int s : new int[]{-1,1})
            body.addOrReplaceChild("claw"+s,CubeListBuilder.create()
                    .texOffs(26,0).addBox(-1,0,-1,2,3,2)
                    .texOffs(36,0).addBox(0,3,-3,0,4,4,Set.of(Direction.WEST)),PartPose.offset(s*3,1,-3));
        return LayerDefinition.create(mesh,64,64).bakeRoot();
    }

    @Override public void setupAnim(WastesRenderer.State state) {
        super.setupAnim(state);
        float t=state.ageInTicks*.26f+state.swayPhase;
        float wiggle=(float)Math.sin(t);
        if (state.clinging) {
            larva.rotateBy(state.grip);
            // The middle segment bunches up as the claws pull the tail in.
            middle.zScale=.95f+.10f*state.crawl;
            middle.xRot=.07f+.055f*state.crawl;
            tail.xRot=-.12f-.12f*state.crawl;
            larva.xScale=larva.yScale=larva.zScale=.9f;
        } else {
            larva.xRot=state.pitch+.1f*wiggle;
            middle.xRot=.17f*wiggle;
            tail.xRot=.28f*(float)Math.sin(t-1.1f);
        }
        middle.yRot=.12f*(float)Math.cos(t);
        tail.yRot=-.23f*wiggle;
        for (int s : new int[]{-1,1}) {
            var claw=larva.getChild("claw"+s);
            claw.zRot=-s*(.4f+.22f*wiggle);
            claw.xRot=-.96f+.22f*wiggle;
            if (state.clinging) claw.xRot+=s*.32f*state.crawl;
        }
    }
}
