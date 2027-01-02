package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.util.LightCoordsUtil;

final class EctoplasmMote extends SingleQuadParticle {
    private final float phase, drift;

    static void register() {
        ParticleProviderRegistry.getInstance().register(SoulWastes.ECTOPLASM,
                sprites -> (type,level,x,y,z,vx,vy,vz,random) -> new EctoplasmMote(level,x,y,z,sprites));
    }

    private EctoplasmMote(ClientLevel level,double x,double y,double z,SpriteSet sprites) {
        super(level,x,y,z,sprites.first());
        setSprite(sprites.get(random));
        lifetime=64+random.nextInt(57);
        phase=random.nextFloat()*(float)(Math.PI*2);
        drift=.005f+random.nextFloat()*.009f;
        quadSize=.08f+random.nextFloat()*.09f;
        setColor(.31f+random.nextFloat()*.39f,.96f,1);
        setAlpha(0);
        setSize(.08f,.08f);
    }

    @Override public void tick() {
        double angle=phase+age*.058;
        xd=drift*Math.cos(angle);
        zd=drift*Math.sin(angle);
        yd=.006+.011*Math.sin(angle*1.6);
        super.tick();
        float fade=Math.clamp(Math.min(age,lifetime-age)/16f,0,1);
        setAlpha(fade*(.75f+.18f*(float)Math.sin(angle*2)));
    }

    @Override protected int getLightCoords(float delta) { return LightCoordsUtil.FULL_BRIGHT; }
    @Override protected Layer getLayer() { return Layer.TRANSLUCENT; }
}
