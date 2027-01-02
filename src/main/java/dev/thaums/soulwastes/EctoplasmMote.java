package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.util.LightCoordsUtil;

final class EctoplasmMote extends SingleQuadParticle {
    private final boolean expelled;
    private final float phase, drift, lift, opacity;

    static void register() {
        ParticleProviderRegistry.getInstance().register(SoulWastes.ECTOPLASM,
                sprites -> (type,level,x,y,z,vx,vy,vz,random) -> new EctoplasmMote(level,x,y,z,vx,vy,vz,sprites));
    }

    // Sample the actual animated jaw each client tick. One replicated
    // timestamp suffices, including for players who start tracking mid-meal.
    private static final class Sampler {
        static final RipperModel MODEL=new RipperModel();
    }

    static void tickHunters(ClientLevel level) {
        var camera=Minecraft.getInstance().getCameraEntity();
        if (camera==null) return;
        for (var r:level.getEntitiesOfClass(Ripper.class,camera.getBoundingBox().inflate(40),
                e->e.hasAttached(WastesMobs.FEEDING))) breath(r,r);
    }

    static void breath(LivingEntity wearer,Ripper proxy) {
        var level=wearer.level();
        int age=(int)level.getGameTime()-wearer.getAttachedOrThrow(WastesMobs.FEEDING);
        if (age<0 || age>=SoulFeast.DURATION || !wearer.isAlive() || SoulWastes.ghost(wearer)) return;
        var random=level.getRandom();
        if (age>24 && random.nextInt(SoulFeast.DURATION-24)<age-24) return;
        var state=new WastesRenderer.State();
        state.bodyRot=wearer.yBodyRot;
        state.ageInTicks=wearer.tickCount;
        WastesRenderer.flightPose(proxy,state,1);
        if (wearer instanceof Player p) WastesRenderer.pilot(p,state,1);
        Sampler.MODEL.setupAnim(state);
        var mouth=Sampler.MODEL.mouth(wearer,state);
        var p=mouth.origin();
        // Let the breath clear the hood even during forward flight.
        var drift=wearer.position().subtract(wearer.getPosition(0));
        if (drift.lengthSqr()>.04) drift=drift.normalize().scale(.2);
        for (int n=age<9 ? 3 : age<24 ? 2 : 1;n>0;n--) {
            var v=mouth.direction().scale(.048+random.nextDouble()*.045).add(drift);
            level.addParticle(SoulWastes.ECTOPLASM,p.x+random.triangle(0,.06),p.y,
                    p.z+random.triangle(0,.06),v.x+random.triangle(0,.035),
                    v.y+random.triangle(.022,.044),v.z+random.triangle(0,.035));
        }
    }

    private EctoplasmMote(ClientLevel level,double x,double y,double z,double vx,double vy,double vz,SpriteSet sprites) {
        super(level,x,y,z,sprites.first());
        expelled=vx!=0 || vy!=0 || vz!=0;
        if (expelled) {
            phase=drift=lift=0;
            opacity=.78f+.22f*random.nextFloat();
            boolean burst=vx*vx+vy*vy+vz*vz>.004;
            lifetime=(burst ? 14 : 10)+random.nextInt(10);
            quadSize=(burst ? .19f : .15f)+random.nextFloat()*.16f;
            setSize(.035f,.035f);
            setColor(.48f+random.nextFloat()*.28f,.94f,1f);
            setAlpha(opacity);
            setParticleSpeed(vx,vy,vz);
            friction=burst ? .87f : .96f;
            return;
        }
        lifetime=160+random.nextInt(81);
        phase=random.nextFloat()*(float)(Math.PI*2);
        drift=.0009f+random.nextFloat()*.00085f;
        lift=(random.nextFloat()-.5f)*.0016f;
        opacity=.4f+random.nextFloat()*.2f;
        // Only one texel of the 8x8 ash sprite is visible.
        quadSize=.075f+random.nextFloat()*.075f;
        setColor(.48f+random.nextFloat()*.2f,.88f,.94f);
        setAlpha(0);
        setSize(quadSize*.25f,quadSize*.25f);
    }

    @Override public void tick() {
        if (expelled) {
            super.tick();
            setAlpha(opacity*Math.clamp((lifetime-age)/(lifetime*.68f),0,1));
            return;
        }
        // A gentle cross-current, with some grains settling and others rising.
        double angle=phase+age*.009;
        xd=drift*Math.cos(angle);
        zd=drift*Math.sin(angle);
        yd=lift+.00065*Math.sin(phase+age*.018);
        super.tick();
        float fade=Math.clamp(Math.min(age,lifetime-age)/40f,0,1);
        setAlpha(opacity*fade);
    }

    @Override protected int getLightCoords(float delta) { return LightCoordsUtil.FULL_BRIGHT; }
    @Override protected Layer getLayer() { return Layer.TRANSLUCENT; }
}
