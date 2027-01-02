package dev.thaums.soulwastes;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;

import java.util.Locale;

public final class WastesRenderer extends MobRenderer<Mob, WastesRenderer.State, EntityModel<WastesRenderer.State>> {
    enum Kind { GHOUL, SOUL, LARVA, QUEEN, RIPPER, REGENT, COLLECTOR, INFESTED_COLLECTOR }
    private final Kind kind;
    private final ItemModelResolver items;

    public static void register(WritableRegistry<EntityRendererProvider<?>> registry) {
        EntityRendererProvider<Draugr> draugr=DraugrRenderer::new;
        Registry.register(registry,SoulWastes.id("draugr"),draugr);
        EntityRendererProvider<FlyingEgg> egg=FlyingEggRenderer::new;
        Registry.register(registry,SoulWastes.id("flying_phantasmal_egg"),egg);
        for (Kind kind : Kind.values()) {
            String name = switch (kind) {
                case SOUL -> "lost_soul";
                case QUEEN -> "ripper_queen";
                case LARVA -> "soul_larva";
                case GHOUL -> "spoul_ghoul";
                case RIPPER -> "ripper";
                case REGENT -> "regent";
                case COLLECTOR -> "collector";
                case INFESTED_COLLECTOR -> "infested_collector";
            };
            EntityRendererProvider<Mob> factory = ctx -> new WastesRenderer(ctx, kind);
            Registry.register(registry, SoulWastes.id(name), factory);
        }
    }

    WastesRenderer(EntityRendererProvider.Context context, Kind kind) {
        super(context, switch (kind) {
            case GHOUL -> new SpoulGhoulModel();
            case SOUL -> new LostSoulModel();
            case QUEEN -> new QueenModel();
            case LARVA -> new LarvaModel();
            case RIPPER, REGENT, COLLECTOR, INFESTED_COLLECTOR -> new RipperModel();
        }, kind == Kind.SOUL || kind == Kind.LARVA ? 0 : kind == Kind.GHOUL ? 0.45f : 0.9f);
        this.kind = kind;
        items = context.getItemModelResolver();
        if (model instanceof RipperModel || model instanceof QueenModel)
            addLayer(new RipperEyesLayer(this, kind == Kind.QUEEN));
        if (kind==Kind.SOUL) addLayer(new RenderLayer<>(this) {
            private final LostSoulModel playerHead=new LostSoulModel(true);

            @Override public void submit(PoseStack stack, SubmitNodeCollector nodes, int light,
                                         State state, float yaw, float pitch) {
                if (state.playerSkin!=null) nodes.submitModel(playerHead,state,stack,
                        LostSoulRenderType.TEXTURED.apply(state.playerSkin),LightCoordsUtil.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY,0xc982bcff,null,state.outlineColor);
            }
        });
        if (model instanceof QueenModel) addLayer(new QueenFractures(this));
        if (model instanceof RipperModel ripper) {
            hands(ripper);
            if (kind!=Kind.RIPPER) addLayer(new CollectorBottles(this,ripper));
            addLayer(new QueenGarb(this,kind!=Kind.RIPPER));
        }
    }

    private <M extends EntityModel<State> & net.minecraft.client.model.ArmedModel<State>> void hands(M armed) {
        var hands = new ItemInHandLayer<State,M>(() -> armed);
        addLayer(new RenderLayer<>(this) {
            @Override public void submit(PoseStack stack, SubmitNodeCollector nodes, int light,
                                         State state, float yaw, float pitch) {
                hands.submit(stack,nodes,light,state,yaw,pitch);
            }
        });
    }

    static final class State extends ArmedEntityRenderState {
        int pose;
        Identifier playerSkin;
        boolean showHat;
        boolean clinging;
        float crawl;
        org.joml.Quaternionf grip;
        QueenPose queenPose;
        float queenDeath;
        boolean wild, elite, mantled, looseRipper, royalAttack;
        Regalia.Robe robe = Regalia.Robe.NONE;
        boolean queenCrown, queenMantle, queenHood;

        void royalDress(net.minecraft.world.entity.LivingEntity wearer) {
            var head=wearer.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
            queenCrown=head.is(Regalia.QUEEN_CROWN);
            queenMantle=wearer.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(Regalia.QUEEN_MANTLE);
            queenHood=queenMantle && (head.isEmpty() || queenCrown);
        }

        void dress(net.minecraft.world.entity.LivingEntity wearer) {
            royalDress(wearer);
            // Each rig accepts only the clothing fitted to its own frame.
            var worn = Regalia.Robe.worn(wearer);
            robe = looseRipper ? Regalia.Robe.NONE : switch (worn) {
                case MANTLE, TRAVELLER, TATTERED -> elite ? worn : Regalia.Robe.NONE;
                case RIPPER, NOBLE -> elite ? Regalia.Robe.NONE : worn;
                default -> Regalia.Robe.NONE;
            };
            mantled = robe != Regalia.Robe.NONE;
        }
        Regent.Move move=Regent.Move.REST;
        float elapsed, gather, thrust, pursuit, cutAge;
        float swatAge, swatYaw, swatPitch;
        int claw;
        int motionSeed;
        NobleRipper.Sift gesture=NobleRipper.Sift.RAKE;
        int lead=-1;
        float leftSway,leftTrail,rightSway,rightTrail;
        float pitch, bank, stroke, speed, hover, windup, rage, rageAge, stun, rummage, sift;
        float hoodYaw, hoodPitch, backYaw, backPitch, trainYaw, trainPitch, fringeYaw, fringePitch;
        float depth, reach, bite, swayPhase, trailingYaw, burial, emerging, slump, climb;
    }

    @Override public State createRenderState() { return new State(); }

    @Override protected boolean shouldShowName(Mob mob, double distance) {
        // Vanilla also shows custom names on mouseover. Keep name tags applied by players.
        if (mob instanceof Ripper && Ripper.GUARD_NAME.equals(mob.getCustomName())) return false;
        return super.shouldShowName(mob, distance);
    }

    @Override public void extractRenderState(Mob mob, State state, float delta) {
        super.extractRenderState(mob, state, delta);
        state.pose = mob.getAttachedOrElse(WastesMobs.POSE, 0);
        if (mob instanceof Ripper ripper) {
            if (!mob.getMainHandItem().isEmpty() || !mob.getOffhandItem().isEmpty())
                ArmedEntityRenderState.extractArmedEntityRenderState(mob,state,items,delta);
            flightPose(ripper,state,delta);
            if (ripper instanceof RipperQueen queen) {
                state.queenPose=queen.poseAt(delta);
                // The Queen has her own articulated death sequence instead of the vanilla roll.
                state.queenDeath=state.deathTime;
                state.deathTime=0;
                if (state.queenDeath>0) {
                    state.hasRedOverlay=state.queenDeath<4;
                    state.windup=0;
                    state.pose=state.queenDeath<QueenEffects.SLUMP ? Ripper.WINDUP : Ripper.IDLE;
                }
                // A faint residual glow remains after the luminous brood launches.
                int glow=ripper.isVehicle() ? 11 : 9;
                if (state.queenDeath>0) glow=state.queenDeath>=QueenEffects.FLARE ? 15 : 12;
                state.lightCoords=LightCoordsUtil.lightCoordsWithEmission(state.lightCoords,glow);
            }
        } else if (mob instanceof SpoulGhoul ghoul) {
            state.depth = ghoul.depth(delta);
            state.burial = ghoul.burial(delta);
            state.emerging = ghoul.emerging(delta);
            state.slump = ghoul.slump(delta);
            state.reach = ghoul.reach(delta);
            state.bite = ghoul.bite(delta);
            state.swayPhase = (ghoul.getId() & 255) * 2.4f;
            state.trailingYaw = ghoul.trailingYaw(delta);
            state.climb = ghoul.climbing(delta);
            var victim=ghoul.held();
            state.clinging=victim!=null || ghoul.embracing();
            if (victim!=null) {
                // Sample both models at the same render time, even for the local
                // player who moves before the server sends the ghoul's position.
                float yaw=ghoul.gripYaw(victim,delta);
                var pos=SpoulGhoul.anchor(victim,victim.getPosition(delta),yaw);
                float t=state.reach*state.reach*(3-2*state.reach);
                state.x=Mth.lerp(t,state.x,pos.x);
                state.y=Mth.lerp(t,state.y,pos.y);
                state.z=Mth.lerp(t,state.z,pos.z);
                state.bodyRot=Mth.rotLerp(t,state.bodyRot,yaw);
                state.shadowRadius*=1-t;
                if (t==1) state.shadowPieces.clear();
            }
        } else {
            state.swayPhase = (mob.getId() & 255) * 2.4f;
            state.lightCoords = 0x00f000f0;
            state.clinging=mob.getVehicle() instanceof RipperQueen;
            if (mob instanceof SoulLarva larva && !state.clinging && larva.flight!=null) {
                state.motionSeed=larva.getUUID().hashCode();
                state.bodyRot=larva.flight.heading(delta);
                sampleFlight(larva.flight,state,delta);
            }
            if (mob.getVehicle() instanceof RipperQueen q) {
                state.bodyRot=q.flight.initialized() ? q.flight.heading(delta) : bearing(q,delta);
                var grip=q.grip(mob,state.bodyRot,delta);
                state.grip=grip.rotation();
                state.crawl=grip.stride();
                // Interpolate the hinge angles before placing each larva, just
                // as for the shell. Linear rider interpolation cuts corners.
                state.passengerOffset=q.getPosition(delta).add(grip.offset())
                        .subtract(state.x,state.y,state.z);
            }
        }
    }

    static void flightPose(Ripper ripper, State state, float delta) {
        state.looseRipper=(ripper.getType()==WastesMobs.RIPPER || ripper instanceof Regent)
                && SoulWastes.form(ripper)==SoulWastes.LOOSE;
        if (state.looseRipper) state.lightCoords=LightCoordsUtil.FULL_BRIGHT;
        state.elite = ripper instanceof Regent || ripper instanceof Collector;
        state.pursuit = ripper instanceof Regent regent ? regent.pursuitWeight(delta) : 0;
        state.dress(ripper);
        state.pose=ripper.getAttachedOrElse(WastesMobs.POSE,0);
        state.gather=state.thrust=state.cutAge=0;
        state.claw=0;
        state.royalAttack=false;
        state.move=Regent.Move.REST;
        int action=ripper.getAttachedOrElse(WastesMobs.ACTION,0);
        state.swatAge=-1;
        if (state.elite) {
            state.move=Regent.Move.ALL[action&15];
            state.elapsed=elapsed(ripper,action,delta);
            if (state.move==Regent.Move.CARRY) {
                state.bodyRot=bearing(ripper,delta);
                Integer swat=ripper.getAttached(WastesMobs.SWAT);
                if (swat!=null) {
                    int ticks=((int)ripper.level().getGameTime()-(swat>>>8))&0xffffff;
                    if (ticks<Regent.SWAT_END) {
                        state.swatAge=ticks+delta;
                        state.swatYaw=(((swat+16)&31)-15.5f)*Mth.PI/16;
                        state.swatPitch=(((swat>>>5)&7)-4)/3f;
                    }
                }
            }
        }
        state.wild = ripper instanceof Collector c ? c.infested() : !state.elite && !ripper.isGuard();
        state.motionSeed = ripper.getUUID().hashCode();
        FlightMotion flight = ripper.flight;
        if (flight.initialized() && !(state.elite && state.move!=Regent.Move.REST && state.move!=Regent.Move.DIVE))
            state.bodyRot = flight.heading(delta);
        sampleFlight(flight,state,delta);
        if (state.pose!=Ripper.STUNNED && !state.looseRipper) {
            if (state.elite && state.move.rush()!=null) {
                state.royalAttack=true;
                int released=action>>>28;
                // The clock alone must never predict a swing. Clamp to the
                // next ready pose until the release arrives from the server.
                if (released<state.move.cuts())
                    state.elapsed=Math.min(state.elapsed,state.move.cutFrame(released));
                float ready=RipperRush.smooth(state.elapsed/(state.move.rush().launch*.72f));
                float cut=released==0 ? 0 : state.elapsed-state.move.cutFrame(released-1);
                state.thrust=RipperRush.smooth(cut/Ripper.CUT_TICKS)
                        *(1-RipperRush.smooth((cut-Ripper.CUT_TICKS)/Ripper.FOLLOW_THROUGH));
                state.gather=released==state.move.cuts() && cut>=Ripper.CUT_TICKS
                        ? 0 : ready*(1-state.thrust);
                state.windup=state.gather;
            } else if (ripper.getType()==WastesMobs.RIPPER) {
                float age=elapsed(ripper,action,delta);
                state.claw=action>>>28;
                if ((action&15)==Regent.Move.SWEEP.ordinal() && age<Ripper.CUT_TICKS+Ripper.FOLLOW_THROUGH) {
                    state.cutAge=age;
                    state.windup=1-RipperRush.smooth((age-Ripper.CUT_TICKS)/Ripper.FOLLOW_THROUGH);
                    state.thrust=state.windup*RipperRush.smooth(age/Ripper.CUT_TICKS);
                    state.gather=state.windup-state.thrust;
                } else if (state.pose==Ripper.WINDUP) {
                    state.windup=state.gather=RipperRush.smooth(age/(state.claw==1 || state.claw==2 ? 6 : 10));
                }
            }
        }
        if (!state.elite) NobleJewelry.sample(ripper,state,delta);
        if (state.rummage>0) {
            int siftAction=ripper.getAttachedOrElse(WastesMobs.SIFT,0);
            state.gesture=NobleRipper.Sift.from(siftAction);
            state.lead=NobleRipper.Sift.side(siftAction);
            state.sift=state.gesture.frame(siftAction,NobleRipper.Sift.age(ripper.level().getGameTime(),siftAction)+delta);
        }
        if (ripper instanceof Regent && state.pose==Ripper.STUNNED) {
            // A living Regent uses a timed STUN action. Hold the fully bowed
            // part of that action on the vacant body while its sway continues.
            state.move=Regent.Move.STUN;
            state.elapsed=state.move.duration*.5f;
            state.rage=state.windup=0;
        }
    }

    private static void sampleFlight(FlightMotion flight,State state,float delta) {
        state.pitch = flight.pitch(delta);
        state.bank = flight.bank(delta);
        state.speed = flight.speed(delta);
        state.hover = flight.hover(delta);
        state.stroke = flight.initialized() ? flight.stroke(delta) : state.ageInTicks * 0.105f;
        state.windup = flight.windup(delta);
        state.rage = flight.rage(delta);
        state.rageAge = flight.rageAge(delta);
        state.stun = flight.stun(delta);
        state.rummage = flight.rummage(delta);
        var spine = flight.spine;
        state.hoodYaw = spine.head.yaw(delta);
        state.hoodPitch = spine.head.pitch(delta);
        state.backYaw = spine.back.yaw(delta);
        state.backPitch = spine.back.pitch(delta);
        state.trainYaw = spine.train.yaw(delta);
        state.trainPitch = spine.train.pitch(delta);
        state.fringeYaw = spine.fringe.yaw(delta);
        state.fringePitch = spine.fringe.pitch(delta);
    }

    static float bearing(Ripper regent,float delta) {
        return Mth.rotLerp(delta,regent.yRotO,regent.getYRot());
    }

    static float elapsed(Entity entity,int action,float delta) {
        int age=((int)entity.level().getGameTime()-(action>>>4)) & 0xffffff;
        // An action packet may arrive just ahead of the local world clock.
        // Start at rest instead of jumping straight to the fully drawn pose.
        return age>0xffffff-20 ? 0 : age+delta;
    }

    static void pilot(Player player, State state, float delta) {
        state.gather=state.thrust=0;
        state.royalAttack=false;
        state.dress(player);
        // Aim relative to the banked torso. Keep a little of the natural
        // head lead and avoid applying the flight incline a second time.
        float yaw = Mth.wrapDegrees(player.getViewYRot(delta) - state.bodyRot) * Mth.DEG_TO_RAD;
        float pitch = state.xRot * Mth.DEG_TO_RAD - state.pitch;
        float c = Mth.cos(state.bank), s = Mth.sin(state.bank);
        state.hoodYaw = Math.clamp(c*yaw - s*pitch + .25f*state.hoodYaw, -.95f, .95f);
        state.hoodPitch = Math.clamp(s*yaw + c*pitch + .25f*state.hoodPitch, -.95f, .95f);
        int action = player.getAttachedOrElse(WastesMobs.ACTION,0);
        state.move = Regent.Move.ALL[action & 15];
        state.elapsed = elapsed(player,action,delta);
        if (state.elapsed >= state.move.duration) state.move = Regent.Move.REST;
        if (state.move == Regent.Move.GRASP) {
            state.pose = Ripper.WINDUP;
            state.windup = Math.clamp(Math.min(state.elapsed / 20, (Ripper.RIP_TICKS-state.elapsed) / 4),0,1);
        } else if (state.move==Regent.Move.SWEEP) state.pose = Ripper.DETECTED;
    }

    @Override protected RenderType getRenderType(State state, boolean visible, boolean translucent, boolean glowing) {
        if (visible && kind==Kind.QUEEN && state.queenDeath>0)
            return QueenFractures.dissolve(getTextureLocation(state));
        if (state.looseRipper) return LostSoulRenderType.TEXTURED.apply(getTextureLocation(state));
        return super.getRenderType(state,visible,translucent,glowing);
    }

    @Override protected float getShadowRadius(State state) {
        if (kind==Kind.QUEEN && state.queenDeath>0)
            return super.getShadowRadius(state)*(1-QueenEffects.fractureProgress(state.queenDeath));
        return super.getShadowRadius(state) * (1 - state.burial);
    }

    @Override protected AABB getBoundingBoxForCulling(Mob mob, float delta) {
        var bounds = super.getBoundingBoxForCulling(mob, delta);
        // The trailing mantle and swept claws extend beyond the combat hitbox on steep banks.
        return model instanceof RipperModel || kind==Kind.QUEEN ? bounds.inflate(1.65) : bounds.inflate(0.6);
    }

    @Override protected int getModelTint(State state) {
        if (kind==Kind.QUEEN && state.queenDeath>0) return QueenFractures.tint(state.queenDeath);
        // More overlapping surfaces and a warmer base skin than the larvae.
        if (state.looseRipper) return 0xa67aa5e8;
        // Clinging larvae overlap edge-on and their glow adds together.
        if (kind == Kind.LARVA) return state.clinging ? 0x72b7bdd6 : 0xc5b7bdd6;
        if (kind != Kind.SOUL) return -1;
        if (state.playerSkin!=null) return 0xff9feaff;
        // Keep the same cool tint while an angry or passing soul fades out.
        int alpha = state.pose == LostSoul.FADE || state.pose == LostSoul.PASSING ? 0x56 : 0xdb;
        return (alpha << 24) | 0x94a3c1;
    }

    @Override public Identifier getTextureLocation(State state) {
        String texture = switch (kind) {
            case LARVA -> "soul_larva";
            case QUEEN -> "ripper_queen";
            case SOUL -> "lost_soul_" + (state.pose == LostSoul.PASSING ? "kind" : state.pose == LostSoul.SCARE ? "scare" : state.pose == LostSoul.FADE
                    ? "angry" : LostSouls.Nature.values()[state.pose].name().toLowerCase(Locale.ROOT));
            case GHOUL -> "spoul_ghoul";
            case RIPPER -> state.robe == Regalia.Robe.NOBLE ? "noble_ripper" : state.wild ? "wild_ripper" : "ripper";
            case REGENT, COLLECTOR, INFESTED_COLLECTOR -> switch (state.robe) {
                case TRAVELLER -> "traveller_ripper";
                case TATTERED -> "tattered_ripper";
                default -> "elite_ripper";
            };
        };
        return SoulWastes.id("textures/entity/" + texture + ".png");
    }
}
