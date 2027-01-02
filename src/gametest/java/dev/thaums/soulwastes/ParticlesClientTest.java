package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EmissiveRisingParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.Queue;

/** Exercise the actual ambient path with the Ward straddling two biomes. */
public class ParticlesClientTest implements FabricClientGameTest {
    private static final BlockPos FLOOR=new BlockPos(0,100,0);
    private static final BlockPos SAND=FLOOR.west(5).above();
    private static final BlockPos ASH=FLOOR.east(6).above();
    private static final BlockPos OUTSIDE=FLOOR.offset(13,1,6);

    // Inspect pending particles on the client thread, before rendering and ageing.
    @SuppressWarnings("unchecked")
    private static List<Particle> pending(Minecraft mc) {
        try {
            var field=ParticleEngine.class.getDeclaredField("particlesToAdd");
            field.setAccessible(true);
            return List.copyOf((Queue<Particle>)field.get(mc.particleEngine));
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static List<Particle> sample(Minecraft mc,BlockPos pos) {
        mc.particleEngine.clearParticles();
        var random=RandomSource.create(121);
        var at=new BlockPos.MutableBlockPos();
        // Radius one makes both vanilla offsets zero.
        for (int i=0;i<4096;i++)
            mc.level.doAnimateTick(pos.getX(),pos.getY(),pos.getZ(),1,random,null,at);
        return pending(mc);
    }

    private static void ordinary(Minecraft mc) {
        if (WardMusic.inside(mc.player)) throw new AssertionError("Ward remained active");
        var faces=sample(mc,SAND).stream().filter(EmissiveRisingParticle.class::isInstance).toList();
        if (faces.isEmpty() || faces.size()>60) throw new AssertionError("Wrong soul density "+faces.size());
        for (var face:faces) {
            double y=face.getBoundingBox().minY;
            face.tick();
            if (y<FLOOR.getY()+.85 || y>FLOOR.getY()+1.1 || face.getBoundingBox().minY<=y)
                throw new AssertionError("Face did not rise from the sand");
        }
        if (sample(mc,SAND.above()).stream().anyMatch(EmissiveRisingParticle.class::isInstance))
            throw new AssertionError("Midair soul");
        var ash=sample(mc,ASH);
        if (ash.size()<200 || ash.stream().anyMatch(p->p instanceof EctoplasmMote || p instanceof EmissiveRisingParticle))
            throw new AssertionError("Expected ordinary basalt ash, got "+ash.size());
        System.out.println("Ambient samples outside a living Ward, souls="+faces.size()+", ash="+ash.size());
        mc.particleEngine.clearParticles();
    }

    @Override public void runTest(ClientGameTestContext ctx) {
        try (var world=ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksDownload();
            var server=world.getServer();
            server.runOnServer(game->{
                var player=game.getPlayerList().getPlayers().getFirst();
                player.setGameMode(GameType.SPECTATOR);
                player.teleportTo(.5,102,6.5);
                game.overworld().setBlockAndUpdate(SAND.below(),Blocks.SOUL_SAND.defaultBlockState());
                game.overworld().setBlockAndUpdate(ASH.below(),Blocks.SOUL_SAND.defaultBlockState());
            });
            server.runCommand("fillbiome -16 92 -16 -1 111 15 soulwastes:soul_wastes");
            server.runCommand("fillbiome 0 92 -16 19 111 15 minecraft:basalt_deltas");
            ctx.waitFor(mc->mc.level.getBiome(SAND).is(SoulTerrain.BIOME)
                    && mc.level.getBiome(ASH).is(Biomes.BASALT_DELTAS),100);
            ctx.waitTicks(8);
            ctx.runOnClient(ParticlesClientTest::ordinary);
            int id=server.computeOnServer(game->{
                var level=game.overworld();
                var queen=WastesMobs.QUEEN.create(level,EntitySpawnReason.COMMAND);
                queen.snapTo(FLOOR.above(2),0,0);
                queen.bind(FLOOR,QueenChamber.HEIGHT,true);
                queen.setNoAi(true);
                level.addFreshEntity(queen);
                return queen.getId();
            });
            ctx.waitFor(mc->WardMusic.inside(mc.player),80);
            ctx.runOnClient(mc->{
                for (var point:List.of(SAND,ASH)) {
                    var motes=sample(mc,point);
                    System.out.println("Ward motes at "+point+" = "+motes.size());
                    if (motes.isEmpty() || !motes.stream().allMatch(EctoplasmMote.class::isInstance))
                        throw new AssertionError("Biome particles in the Ward at "+point+": "+motes.size());
                    // These same 4096 seeded samples produced eight grains at the old density.
                    if (motes.size()<10 || motes.size()>32)
                        throw new AssertionError("Unexpected Ward dust density: "+motes.size());
                    for (var mote:motes) {
                        var start=mote.getBoundingBox().getCenter();
                        for (int i=0;i<20;i++) mote.tick();
                        double distance=mote.getBoundingBox().getCenter().distanceTo(start);
                        if (distance<.01 || distance>.05)
                            throw new AssertionError("Unexpected dust drift in one second: "+distance);
                        if (mote.getLifetime()<160) throw new AssertionError("Short-lived dust");
                        for (int i=20;i<=mote.getLifetime();i++) mote.tick();
                        if (mote.isAlive()) throw new AssertionError("Mote outlived its fade");
                    }
                }
                if (sample(mc,OUTSIDE).size()<200) throw new AssertionError("Suppressed ash outside the wall");
                mc.particleEngine.clearParticles();
                mc.level.addParticle(ParticleTypes.SOUL,.5,103,.5,0,.1,0);
                if (pending(mc).size()!=1) throw new AssertionError("Suppressed a non-ambient soul");
            });
            server.runOnServer(game->game.overworld().getEntity(id).kill(game.overworld()));
            ctx.waitFor(mc->!WardMusic.inside(mc.player),80);
            ctx.runOnClient(ParticlesClientTest::ordinary);
        }
    }
}
