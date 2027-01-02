package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.util.LightCoordsUtil;

final class EctoplasmMote extends SingleQuadParticle {
    private final float phase, drift, lift, opacity;

    static void register() {
        ParticleProviderRegistry.getInstance().register(SoulWastes.ECTOPLASM,
                sprites -> (type,level,x,y,z,vx,vy,vz,random) -> new EctoplasmMote(level,x,y,z,sprites));
    }

    private EctoplasmMote(ClientLevel level,double x,double y,double z,SpriteSet sprites) {
        super(level,x,y,z,sprites.first());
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
