package dev.thaums.soulwastes;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;

import java.util.Locale;

public final class WastesRenderer extends MobRenderer<Mob, WastesRenderer.State, WastesRenderer.Model> {
    enum Kind { GHOUL, SOUL, RIPPER }
    private final Kind kind;

    public static void register(WritableRegistry<EntityRendererProvider<?>> registry) {
        for (Kind kind : Kind.values()) {
            String name = switch (kind) {
                case SOUL -> "lost_soul";
                case GHOUL -> "spoul_ghoul";
                case RIPPER -> "ripper";
            };
            EntityRendererProvider<Mob> factory = ctx -> new WastesRenderer(ctx, kind);
            Registry.register(registry, SoulWastes.id(name), factory);
        }
    }

    WastesRenderer(EntityRendererProvider.Context context, Kind kind) {
        super(context, new Model(kind), kind == Kind.SOUL ? 0 : kind == Kind.GHOUL ? 0.45f : 0.9f);
        this.kind = kind;
    }

    static final class State extends LivingEntityRenderState {
        int pose;
    }

    @Override public State createRenderState() { return new State(); }

    @Override public void extractRenderState(Mob mob, State state, float delta) {
        super.extractRenderState(mob, state, delta);
        state.pose = mob.getAttachedOrElse(WastesMobs.POSE, 0);
        if (kind == Kind.SOUL) state.lightCoords = 0x00f000f0;
    }

    @Override protected int getModelTint(State state) {
        if (kind != Kind.SOUL) return -1;
        return state.pose == LostSoul.FADE || state.pose == LostSoul.PASSING ? 0x56ffffff : 0xd8ffffff;
    }

    @Override public Identifier getTextureLocation(State state) {
        String texture = switch (kind) {
            case SOUL -> "lost_soul_" + (state.pose == LostSoul.PASSING ? "kind" : state.pose == LostSoul.SCARE ? "scare" : state.pose == LostSoul.FADE
                    ? "angry" : LostSouls.Nature.values()[state.pose].name().toLowerCase(Locale.ROOT));
            case GHOUL -> "spoul_ghoul";
            case RIPPER -> state.pose == Ripper.RAGE ? "ripper_rage" : state.pose == Ripper.IDLE ? "ripper" : "ripper_alert";
        };
        return SoulWastes.id("textures/entity/" + texture + ".png");
    }

    static final class Model extends EntityModel<State> {
        final Kind kind;
        final ModelPart body, head;

        Model(Kind kind) {
            super(make(kind), kind == Kind.SOUL ? RenderTypes::entityTranslucent : RenderTypes::entityCutout);
            this.kind = kind;
            body = root.getChild("body");
            head = body.getChild("head");
        }

        private static ModelPart make(Kind kind) {
            var mesh = new MeshDefinition();
            var root = mesh.getRoot();
            if (kind == Kind.SOUL) {
                var body = root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.offset(0, 16, 0));
                body.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4,-4,-4,8,8,8)
                        .texOffs(0,16).addBox(-3,4,-3,6,1,6), PartPose.ZERO);
                for (int i = 0; i < 8; i++) {
                    float t = (float)(Math.PI * i / 4);
                    body.addOrReplaceChild("wisp"+i, CubeListBuilder.create().texOffs(i*4,24)
                                    .addBox(-0.5f,0,-0.5f,1,4+i%4,1),
                            PartPose.offset(2.3f*(float)Math.cos(t),4.25f,2.3f*(float)Math.sin(t)));
                }
            } else if (kind == Kind.GHOUL) {
                var body = root.addOrReplaceChild("body", CubeListBuilder.create()
                        .texOffs(0,18).addBox(-4,-1,-2,8,6,5)
                        .texOffs(30,17).addBox(-2,4,-1,4,3,4)
                        .texOffs(33,25).addBox(-1,6,0,2,3,3), PartPose.offset(0,16,0));
                var head = body.addOrReplaceChild("head", CubeListBuilder.create()
                        .texOffs(0,0).addBox(-4,-7,-4,8,7,8)
                        .texOffs(32,0).addBox(-3.5f,-8,0,3,1,3)
                        .texOffs(44,0).addBox(1,-8,-3,2,1,2), PartPose.offset(0,0,-1));
                head.addOrReplaceChild("jaw", CubeListBuilder.create().texOffs(32,6)
                        .addBox(-3.5f,0,-6,7,2,6), PartPose.offset(0,-1,2));
                for (int i : new int[]{-1,1}) {
                    var arm = body.addOrReplaceChild("arm"+i, CubeListBuilder.create().texOffs(0,31)
                            .addBox(-1.5f,-1,-1.5f,3,9,3), PartPose.offset(i*5,0,0));
                    arm.addOrReplaceChild("forearm", CubeListBuilder.create().texOffs(14,31)
                                    .addBox(-1,0,-1,2,10,2).texOffs(24,31).addBox(-1.5f,9,-1,3,3,2),
                            PartPose.offset(0,7,0));
                }
            } else {
                var body = root.addOrReplaceChild("body", CubeListBuilder.create()
                        .texOffs(0,26).addBox(-7,-6,0,14,12,18)
                        .texOffs(0,59).addBox(-5,-4,17,10,9,9)
                        .texOffs(50,0).addBox(-6,-8,2,12,3,12), PartPose.offset(0,-9,-2));
                body.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0,0)
                        .addBox(-6,-6,-10,12,12,10)
                        .texOffs(64,18).addBox(-7,-7,-9,14,3,10)
                        .texOffs(70,34).addBox(-5,5,-10,10,3,7), PartPose.offset(0,0,0));
                for (int i=-4; i<=4; i++)
                    body.addOrReplaceChild("tail"+i, CubeListBuilder.create().texOffs(80,60)
                                    .addBox(-1,0,0,2,2,8-Math.abs(i)), PartPose.offset(i,2,24));
                for (int i : new int[]{-1,1}) {
                    var arm = body.addOrReplaceChild("arm"+i, CubeListBuilder.create().texOffs(0,80)
                            .addBox(-2.5f,-2,-2.5f,5,16,5), PartPose.offset(8*i,0,2));
                    var claw = arm.addOrReplaceChild("claw", CubeListBuilder.create().texOffs(22,80)
                            .addBox(-3,-2,-3,6,7,6), PartPose.offset(0,14,0));
                    for (int k=0;k<7;k++) {
                        float radius = 3.25f - 0.35f*k;
                        claw = claw.addOrReplaceChild("hook", CubeListBuilder.create().texOffs(k*16,104)
                                .addBox(-radius/2,-0.5f,-radius/2,radius,4,radius),
                                PartPose.offsetAndRotation(0,k==0?4:3,0,-0.22f,0,0.18f*i));
                    }
                }
            }
            int size = kind == Kind.RIPPER ? 128 : kind == Kind.SOUL ? 32 : 64;
            return LayerDefinition.create(mesh,size,size).bakeRoot();
        }

        @Override public void setupAnim(State state) {
            super.setupAnim(state);
            float t = state.ageInTicks;
            float bob = (float)Math.sin(t*0.12);
            head.yRot = (float)Math.toRadians(state.yRot);
            head.xRot = (float)Math.toRadians(state.xRot);
            if (kind == Kind.SOUL) {
                body.y += bob * 1.25f;
                body.zRot = 0.08f * (float)Math.sin(t * 0.09);
                if (state.pose == LostSoul.SCARE) body.xScale = body.yScale = body.zScale = 1.65f;
                for (int i=0;i<8;i++) {
                    var wisp = body.getChild("wisp"+i);
                    wisp.xRot = 0.24f + 0.24f*(float)Math.sin(t*0.18+i);
                    wisp.zRot = 0.15f*(float)Math.cos(t*0.16+i);
                }
            } else if (kind == Kind.GHOUL) {
                boolean grabbing = state.pose == SpoulGhoul.GRAB;
                float tilt = state.pose == SpoulGhoul.CRAWL ? 1.03f : 0.35f;
                body.xRot = tilt;
                body.y += state.pose == SpoulGhoul.DIVE ? 17 : state.pose == SpoulGhoul.SAND ? 5 : 1;
                head.xRot -= tilt * 0.8f;
                head.getChild("jaw").xRot = grabbing ? 0.28f + 0.25f*(float)Math.sin(t) : 0.23f + bob*0.08f;
                for (int i : new int[]{-1,1}) {
                    var arm = body.getChild("arm"+i);
                    arm.xRot = -tilt + (grabbing ? -1.3f : -0.25f+(float)Math.sin(t*0.44)*0.4f*i);
                    arm.zRot = -0.32f*i;
                    arm.getChild("forearm").xRot = grabbing ? -0.3f : -1.18f;
                }
            } else {
                body.y += 1.15f * bob;
                body.xRot = 0.06f*bob;
                for (int i=-4;i<=4;i++) body.getChild("tail"+i).xRot = -0.35f + 0.14f*(float)Math.cos(t*0.16+i);
                for (int i : new int[]{-1,1}) {
                    var arm = body.getChild("arm"+i);
                    arm.xRot = -0.42f + 0.16f*bob;
                    arm.zRot = -0.61f*i;
                    var claw = arm.getChild("claw");
                    claw.xRot = 0.16f;
                    claw.zRot = i*0.35f;
                    if (state.pose == Ripper.WINDUP) arm.xRot = -2.15f;
                    if (state.pose == Ripper.RAGE) {
                        arm.xRot = -1.1f + 1.25f*i*(float)Math.sin(t*0.66);
                        arm.zRot += 0.65f*(float)Math.cos(t*0.66);
                    }
                }
            }
        }
    }
}
