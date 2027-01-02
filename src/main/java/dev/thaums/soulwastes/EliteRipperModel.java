package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

import java.util.Set;

/** The Regent. Model units are sixteenths of a block. */
final class EliteRipperModel {
    private static final Set<Direction> SIDE = Set.of(Direction.WEST);
    private static final Set<Direction> FRONT = Set.of(Direction.NORTH);
    private static final Set<Direction> WRAP = Set.of(Direction.WEST, Direction.EAST, Direction.UP, Direction.DOWN);
    final ModelPart flight;
    private final ModelPart body, hood, back, train, fringe, stole;
    private final Arm[] arms;
    private final ModelPart[] robes;
    private final CollectorKit kit;

    // The face, limbs and body are the same in both outfits. The Mantle
    // only adds fabric to the animated joints, never a replacement skin.
    private static void robe(PartDefinition joint, CubeListBuilder cloth) {
        joint.addOrReplaceChild("robe",cloth,PartPose.ZERO);
    }

    static void define(PartDefinition root) {
        var flight = root.addOrReplaceChild("regent", CubeListBuilder.create(), PartPose.offset(0,-10,0));
        var body = flight.addOrReplaceChild("mantle", CubeListBuilder.create()
                .texOffs(80,0).addBox(-6,-4.5f,-3.8f,12,10,12)
                .texOffs(12,98).addBox(-7.5f,-5.5f,-2,15,4,6), PartPose.ZERO);
        robe(body, CubeListBuilder.create()
                .texOffs(0,24).addBox(-8,-5,-4,16,11,14)
                .texOffs(62,24).addBox(-9,-6.75f,-4.5f,18,6,13));
        var hood = body.addOrReplaceChild("hood", CubeListBuilder.create()
                .texOffs(0,0).addBox(-4.5f,-4,-8.5f,9,8,9)
                .texOffs(0,18).addBox(-4.5f,4,-8.5f,9,2,0,FRONT),
                PartPose.offset(0,-0.3f,-4.1f));
        robe(hood, CubeListBuilder.create().texOffs(38,0).addBox(-5.5f,-5.5f,-9,11,13,10));
        body.addOrReplaceChild("stole",CubeListBuilder.create()
                .texOffs(60,74).addBox(-4,0,0,8,15,0,FRONT),
                PartPose.offset(0,3.6f,-4.45f));
        var back = body.addOrReplaceChild("back",CubeListBuilder.create()
                .texOffs(69,74).addBox(-5,-4,-1,10,8,8),PartPose.offset(0,0,RipperSpine.SHOULDERS));
        robe(back, CubeListBuilder.create().texOffs(0,50).addBox(-6.5f,-5,-1,13,10,10));
        var train = back.addOrReplaceChild("train",CubeListBuilder.create()
                .texOffs(34,109).addBox(-4,-3,-2,8,6,9),PartPose.offset(0,0,RipperSpine.BACK));
        robe(train, CubeListBuilder.create().texOffs(48,50).addBox(-7,-5.7f,-2.5f,14,12,10));
        var fringe = train.addOrReplaceChild("fringe",CubeListBuilder.create()
                .texOffs(104,104).addBox(-2.5f,-2,-1.6f,5,4,7)
                .texOffs(104,116).addBox(-2.5f,-2,5.4f,5,4,7,WRAP),PartPose.offset(0,0,RipperSpine.TRAIN));
        robe(fringe, CubeListBuilder.create().texOffs(0,73).addBox(-8,-6,-2.25f,16,12,13,WRAP));
        CollectorKit.define(body,hood,back,train);
        for (int side : new int[]{-1,1}) {
            String name = side>0 ? "left" : "right";
            var high = body.addOrReplaceChild(name,CubeListBuilder.create()
                    .texOffs(60,90).addBox(-1.5f,-1.5f,-1.5f,3,14,3)
                    .texOffs(69,118).addBox(-2.5f,-1.8f,-2.5f,5,5,5),PartPose.offset(8*side,-2.6f,1.3f));
            robe(high, CubeListBuilder.create().texOffs(98,48).addBox(-3.5f,-2,-3.5f,7,7,7));
            var outer = high.addOrReplaceChild("forearm",CubeListBuilder.create()
                    .texOffs(76,90).addBox(-2,-2,-2,4,13,4),PartPose.offset(0,12,0));
            outer.addOrReplaceChild("cuff",CubeListBuilder.create()
                    .texOffs(60,108).addBox(-2.5f,5.8f,-2.5f,5,4,5),PartPose.ZERO);
            var hook = outer.addOrReplaceChild("wrist",CubeListBuilder.create(),PartPose.offset(0,10.6f,0));
            hook.addOrReplaceChild("blade",CubeListBuilder.create()
                    .texOffs(0,98).addBox(0,-.8f,-5.6f,0,20,10,SIDE),PartPose.ZERO);

            var low = body.addOrReplaceChild(name+"Inner",CubeListBuilder.create()
                    .texOffs(98,90).addBox(-1,-1,-1,2,11,2)
                    .texOffs(108,75).addBox(-2,-1.5f,-2,4,4,4),
                    PartPose.offset(RegentCradle.SHOULDER_X*side,RegentCradle.SHOULDER_Y,RegentCradle.SHOULDER_Z));
            robe(low, CubeListBuilder.create().texOffs(98,63).addBox(-2.5f,-1.6f,-2.5f,5,6,5));
            var inner = low.addOrReplaceChild("forearm",CubeListBuilder.create()
                    .texOffs(108,90).addBox(-1.5f,-1.5f,-1.5f,3,11,3),PartPose.offset(0,RegentCradle.UPPER,0));
            inner.addOrReplaceChild("cuff",CubeListBuilder.create()
                    .texOffs(86,108).addBox(-2,4.7f,-2,4,3,4),PartPose.ZERO);
            var sickle = inner.addOrReplaceChild("wrist",CubeListBuilder.create(),PartPose.offset(0,RegentCradle.LOWER,0));
            sickle.addOrReplaceChild("blade",CubeListBuilder.create()
                    .texOffs(24,100).addBox(0,-.6f,-5,0,16,9,SIDE),PartPose.ZERO);
        }
    }

    EliteRipperModel(ModelPart root) {
        flight = root.getChild("regent");
        body = flight.getChild("mantle");
        hood = body.getChild("hood");
        stole = body.getChild("stole");
        back = body.getChild("back");
        train = back.getChild("train");
        fringe = train.getChild("fringe");
        kit = new CollectorKit(body,hood,back,train);
        arms = new Arm[]{new Arm("left",1,false), new Arm("right",-1,false),
                new Arm("leftInner",1,true), new Arm("rightInner",-1,true)};
        robes = new ModelPart[]{stole,body.getChild("robe"),hood.getChild("robe"),back.getChild("robe"),
                train.getChild("robe"),fringe.getChild("robe")};
    }

    private static float sin(float a) { return (float)Math.sin(a); }

    void translateToBottle(PoseStack stack, int index) {
        flight.translateAndRotate(stack);
        body.translateAndRotate(stack);
        kit.translateToBottle(stack,back,index);
    }

    void animate(WastesRenderer.State state) {
        for (var cloth : robes) cloth.visible = state.mantled;
        for (var arm : arms) {
            arm.upper.getChild("robe").visible = state.mantled;
            arm.forearm.getChild("cuff").visible = state.mantled;
        }
        float t=state.stroke, rest=state.hover;
        var cradle=state.move==Regent.Move.CARRY ? RegentCradle.at(state.elapsed) : null;
        flight.y += sin(t)*(.43f+.65f*rest)-rest;
        flight.xRot=state.pitch;
        body.zRot=state.bank;
        body.xRot=.32f*rest+sin(t+1.2f)*(.024f+.04f*state.speed);
        if (cradle!=null) {
            flight.y=cradle.rootY();
            flight.xRot=body.xRot=0;
            body.zRot=cradle.roll();
            rest=0;
        }
        hood.y+=1.04f*rest;
        hood.z-=.72f*rest;
        hood.xRot=state.hoodPitch-.72f*body.xRot+.08f*rest-.12f*state.windup;
        hood.yRot=state.hoodYaw+.08f*rest*sin(t);
        if (cradle!=null && state.swatAge>=0) {
            float look=RipperRush.smooth(state.swatAge/3)*(1-RipperRush.smooth((state.swatAge-Regent.SWAT_CONTACT)/6));
            hood.yRot=Mth.lerp(look,hood.yRot,-Math.clamp(state.swatYaw,-1.15f,1.15f));
            hood.xRot=Mth.lerp(look,hood.xRot,-.5f*state.swatPitch);
        }
        float wave=.069f+.105f*state.speed;
        back.xRot=state.backPitch-.88f*rest+wave*sin(t-.45f);
        train.xRot=state.trainPitch-.14f-.74f*rest+wave*sin(t-1.35f);
        fringe.xRot=state.fringePitch-.14f-.32f*rest+1.3f*wave*sin(t-2.35f);
        back.yRot=state.backYaw;
        train.yRot=state.trainYaw;
        fringe.yRot=state.fringeYaw+.056f*sin(t-2.8f);
        stole.xRot=-.36f*rest+.68f*state.speed+.10f*sin(t-.8f);
        stole.zRot=-.4f*state.bank+.042f*sin(t-1.2f);
        body.z+=2.8f*state.gather-1.45f*state.thrust;
        body.xRot+=-.31f*state.gather+.19f*state.thrust;
        hood.z+=1.35f*state.gather-1.45f*state.thrust;
        hood.xRot+=.22f*state.gather-.2f*state.thrust;
        float weight=state.move==Regent.Move.REST ? 0 : amount(state);
        if (state.move==Regent.Move.STUN) {
            hood.xRot+=.81f*weight;
            body.zRot+=.24f*weight*sin(t*2);
        } else if (state.move==Regent.Move.ROAR) {
            hood.xRot-=.66f*weight;
            body.xRot+=.19f*weight;
        } else if (state.move==Regent.Move.DIVE) {
            hood.xRot+=.35f*weight;
        }
        float age=state.ageInTicks+(state.motionSeed & 255);
        float fury=0;
        if (state.rage>0 && cradle==null && state.move!=Regent.Move.STUN) {
            // The roar happens once. Break a prolonged chase into short
            // flurries, then leave just a restless curl on patrol.
            float chase=state.pursuit*chaseFury(age);
            fury=state.rage*Mth.lerp(weight,chase,state.move==Regent.Move.ROAR ? 1 : 0);
            float twist=fury*sin(.49f*age);
            flight.y-=fury*.94f*sin(.86f*age);
            body.zRot+=.19f*twist;
            body.yRot+=fury*.16f*sin(.49f*age+.94f);
            hood.zRot+=fury*.25f*sin(1.06f*age);
            hood.yRot-=fury*.21f*sin(.68f*age);
            hood.xRot+=fury*.14f*sin(1.18f*age);
            stole.zRot-=.31f*twist;
            back.yRot-=.14f*twist;
            train.yRot-=fury*.18f*sin(.49f*age-.67f);
            fringe.yRot-=fury*.23f*sin(.49f*age-1.43f);
        }
        for (Arm arm:arms) {
            if (arm.inner && cradle!=null) arm.carry(cradle);
            else arm.animate(state,weight,fury,age);
        }
        kit.animate(state,body,hood,back);
        if (state.move!=Regent.Move.STUN) hood.xRot+=state.stun*.78f;
    }

    private static float amount(WastesRenderer.State s) {
        float age=s.elapsed;
        float fade=s.move.duration==0 ? 1 : Math.min(1,(s.move.duration-age)/6);
        return Math.clamp(Math.min(fade,age/6),0,1);
    }

    private static float pulse(float age,float peak,float width) {
        float u=Math.clamp(1-Math.abs(age-peak)/width,0,1);
        return u*u*(3-2*u);
    }

    static float chaseFury(float age) {
        return .34f+.55f*pulse((age+5*sin(.09f*age))%42,18,16);
    }

    static float beat(float time,boolean inner,int side) {
        float rate=inner ? (side>0 ? .66f : .57f) : (side>0 ? .45f : .51f);
        float phase=inner ? (side>0 ? 1.3f : 4.6f) : (side>0 ? 0 : 2.7f);
        return time*rate+phase+.47f*sin(time*rate*.59f+phase);
    }

    private final class Arm {
        final boolean inner;
        final int side;
        final ModelPart upper, forearm, wrist, blade;
        Arm(String name, int side, boolean inner) {
            this.inner=inner;
            this.side=side;
            upper=body.getChild(name);
            forearm=upper.getChild("forearm");
            wrist=forearm.getChild("wrist");
            blade=wrist.getChild("blade");
        }

        int strikeIndex() { return (inner ? 2 : 0)+(side>0 ? 0 : 1); }

        void carry(RegentCradle pose) {
            upper.xRot=pose.shoulder();
            forearm.xRot=pose.elbow();
            wrist.xRot=pose.wrist();
            // Turn the cutting edges back over the captive, palms up.
            blade.yRot=(float)Math.PI;
        }

        // The outer arms rake overhead. The shorter hooks jab forward below
        // them. Each shoulder has its own cadence and drives a delayed wrist.
        void flail(float time,float strength,float flare) {
            float beat=beat(time,inner,side);
            float reach=sin(beat), lift=sin(beat+Mth.HALF_PI);
            float spread=inner ? .65f+.44f*lift : 1.67f+.72f*lift;
            float pitch=inner ? -.42f-.72f*reach : -.12f-.78f*reach;
            upper.zRot=Mth.lerp(strength,upper.zRot,-side*Mth.lerp(flare,spread,inner ? 1.12f : 2.38f));
            upper.xRot=Mth.lerp(strength,upper.xRot,Mth.lerp(flare,pitch,inner ? -.55f : .16f));
            forearm.xRot=Mth.lerp(strength,forearm.xRot,-1.25f+.62f*sin(beat-.34f));
            forearm.yRot+=strength*side*(inner ? -.19f : .31f)*sin(beat-.6f);
            wrist.xRot=Mth.lerp(strength,wrist.xRot,1.08f-.66f*sin(beat-.93f));
            blade.zRot+=strength*side*.45f*sin(beat-1.24f);
            blade.yRot+=strength*side*(.33f+.36f*sin(beat-.72f));
        }

        // Wind the near arm up and out, flick the sickle across the
        // bearing at contact, then fold it back. The lower pair never
        // enters this path and the opposite shoulder counterbalances.
        void swat(WastesRenderer.State state) {
            float t=state.swatAge;
            if (t<0) return;
            float cut=t-(Regent.SWAT_CONTACT-Ripper.CUT_TICKS);
            float swing=RipperRush.smooth(cut/Ripper.CUT_TICKS);
            float follow=RipperRush.smooth((t-Regent.SWAT_CONTACT)/2);
            float w=RipperRush.smooth(t/3)*(1-RipperRush.smooth((t-Regent.SWAT_CONTACT-2)/5));
            if (side*state.swatYaw<0) {
                upper.zRot-=side*.24f*w;
                forearm.xRot-=.32f*w;
                return;
            }
            float bearing=Math.abs(state.swatYaw);
            float arc=Math.min(Mth.PI+.16f,bearing+.95f);
            float curl=RipperRush.smooth((cut-.7f)/Ripper.CUT_TICKS);
            upper.xRot=Mth.lerp(w,upper.xRot,-1.94f+.41f*swing-state.swatPitch*swing+.25f*follow);
            upper.yRot=Mth.lerp(w,upper.yRot,-side*(Mth.lerp(swing,arc,bearing-.17f)-.48f*follow));
            upper.zRot=Mth.lerp(w,upper.zRot,-side*.12f*(1-swing));
            forearm.xRot=Mth.lerp(w,forearm.xRot,-1.12f+1.27f*swing-.44f*follow);
            forearm.yRot=Mth.lerp(w,forearm.yRot,side*.15f*swing);
            wrist.xRot=Mth.lerp(w,wrist.xRot,1.47f-1.8f*curl+.33f*follow);
            blade.yRot=Mth.lerp(w,blade.yRot,-side*(.40f+1.07f*curl-.66f*follow));
            blade.zRot=Mth.lerp(w,blade.zRot,side*(.12f+1.15f*curl));
        }

        // Four lanes across the target. The long arms cut high and the
        // short hooks scoop underneath. Let one pair lead by a fraction of
        // the stroke so the grasp and the broad sweep read differently.
        void reap(WastesRenderer.State state,float weight) {
            boolean grasp=state.move==Regent.Move.GRASP;
            boolean flurry=state.move==Regent.Move.FLURRY;
            float t=state.elapsed-state.move.cutFrame(flurry ? strikeIndex() : 0);
            float lag=flurry || inner==grasp ? 0 : .68f;
            float arc=RipperRush.smooth((t-lag)/(Ripper.CUT_TICKS+.38f-lag));
            float curl=RipperRush.smooth((t-.54f-lag)/(Ripper.CUT_TICKS-lag));
            float pass=RipperRush.smooth((t-Ripper.CUT_TICKS)/2.5f);
            // A spent arm trails the next cut, then fans out again. The
            // waiting arms stay open, even during the permanent rage phase.
            if (flurry) {
                float recover=RipperRush.smooth((t-5.5f)/5.5f);
                arc*=1-recover;
                curl*=1-recover;
                pass*=1-recover;
            }
            float lift=inner ? (grasp ? -.82f : -.66f) : (grasp ? -1.77f : -1.52f);
            float open=inner ? (grasp ? 1.08f : .90f) : (grasp ? 1.23f : 1.49f);
            float plane=(inner ? -1.09f : -1.33f)+side*(inner ? .078f : .085f)-.28f*state.hover;
            float pitch=Mth.lerp(arc,lift,plane)+pass*(inner ? -.16f : .21f);
            float yaw=-side*(Mth.lerp(arc,open,-.025f)-.19f*pass);
            upper.xRot=Mth.lerp(weight,upper.xRot,pitch);
            upper.yRot=Mth.lerp(weight,upper.yRot,yaw);
            upper.zRot=Mth.lerp(weight,upper.zRot,-side*(.18f-.15f*arc));
            forearm.xRot=Mth.lerp(weight,forearm.xRot,Mth.lerp(arc,inner ? -.82f : -.76f,.08f));
            forearm.yRot=Mth.lerp(weight,forearm.yRot,side*.05f*arc);
            wrist.xRot=Mth.lerp(weight,wrist.xRot,Mth.lerp(curl,inner ? .53f : 1.37f,inner ? -.39f : -.12f));
            blade.zRot=Mth.lerp(weight,blade.zRot,side*(.26f+.48f*curl+.40f*pass));
            blade.yRot=Mth.lerp(weight,blade.yRot,-side*(.53f+.74f*arc-.48f*pass));
        }

        void animate(WastesRenderer.State state,float weight,float fury,float time) {
            float t=state.stroke+side*.26f-(inner ? 1.37f : 0);
            float draw=state.windup, rest=state.hover;
            upper.zRot=-side*((inner ? .32f : .86f)+.09f*rest+(inner ? .1f : .26f)*draw)-.25f*state.bank;
            upper.xRot=(inner ? -.26f : -.04f)+.095f*sin(t)+.32f*state.speed-.66f*draw;
            forearm.xRot=(inner ? -1.48f : -1.67f)-.13f*rest-.13f*state.speed-.16f*draw+.067f*sin(t-.76f);
            forearm.yRot=side*(inner ? .04f : -.56f);
            wrist.xRot=(inner ? 1.51f : 1.49f)+.091f*sin(t-1.41f)-.39f*draw;
            blade.zRot=side*((inner ? .53f : .79f)+.24f*draw);
            blade.yRot=-side*((inner ? 1.14f : 1.19f)+.053f*sin(t-1.82f));
            float age=state.elapsed;
            // The idle lower pair folds into the stole. In the second phase
            // both pairs stay spread even during a pause between attacks.
            float fold=inner && state.pose==Ripper.IDLE ? rest*(1-state.rage) : 0;
            upper.zRot+=side*fold*.46f;
            blade.zRot+=side*fold*.78f;
            if (!inner) {
                float hit=RipperModel.swing(state,side);
                upper.xRot-=hit*.8f;
                upper.zRot+=side*hit*.52f;
                forearm.xRot+=hit*.48f;
                wrist.xRot-=hit*.53f;
            }
            if (state.rage>0 && state.move!=Regent.Move.CARRY && state.move!=Regent.Move.STUN) {
                float curl=state.rage*(1-weight)*(1-fury)*sin(time*(inner ? .19f : .145f)+side*1.8f);
                upper.xRot+=.17f*curl;
                forearm.xRot-=.13f*curl;
                wrist.xRot+=.21f*curl;
                // During an attack keep the striking pair on its authored
                // path. Free arms can still thrash between individual hits.
                float free=switch (state.move) {
                    case FLURRY -> 1-pulse(age,13+11*strikeIndex(),10);
                    case SWEEP, GUARD -> inner ? 1 : 0;
                    case GRASP -> inner ? 0 : 1;
                    default -> 0;
                };
                float strength=fury+.45f*state.rage*weight*free;
                float flare=state.move==Regent.Move.ROAR ? pulse(age,5,5) : 0;
                if (strength>0) flail(time,strength,flare);
            }
            if (state.move==Regent.Move.REST) return;
            if (state.royalAttack) {
                reap(state,state.gather+state.thrust);
                return;
            }
            float strike=0;
            switch(state.move) {
                case GUARD -> {
                    if (!inner) {
                        upper.zRot+=side*.75f*weight;
                        upper.xRot-=.8f*weight;
                        forearm.xRot+=.65f*weight;
                        blade.zRot+=side*1.15f*weight;
                    }
                }
                case SWEEP -> {
                    if (!inner) {
                        upper.zRot-=side*.48f*weight;
                        strike=pulse(age,18,8);
                    }
                }
                case FLURRY -> strike=pulse(age,13+11*strikeIndex(),7);
                case GRASP -> {
                    if (inner) {
                        upper.zRot-=side*.31f*weight;
                        strike=pulse(age,24,10);
                    }
                }
                case CARRY -> { swat(state); return; }
                case DIVE -> {
                    upper.zRot-=side*weight*.36f;
                    strike=weight*Math.clamp((age-16)/5,0,1);
                }
                case STUN -> {
                    upper.zRot*=1-.72f*weight;
                    forearm.xRot+=.86f*weight;
                    wrist.xRot-=.72f*weight;
                }
                default -> {}
            }
            upper.xRot-=strike*.9f;
            upper.zRot+=side*strike*.69f;
            forearm.xRot+=strike*.56f;
            blade.zRot+=side*strike*.85f;
            wrist.xRot-=strike*.71f;
        }
    }
}
