package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

import java.util.Random;

/** The same position always picks the same shell on the client and server.
 * All transforms pivot at the attachment, leaving the web flush with the stone. */
record EggPose(float scale,float angle,Vec3 anchor,VoxelShape shell) {
    private static final int COUNT=256;
    private static final EggPose[][] POSES=bake();

    static EggPose at(BlockPos pos,Direction face) {
        return POSES[face.ordinal()][(int)Mth.getSeed(pos)&(COUNT-1)];
    }

    Vec3 center(BlockPos pos) { return shell.bounds().move(pos).getCenter(); }

    private static EggPose[][] bake() {
        var random=new Random(0x45474753L);
        var poses=new EggPose[6][COUNT];
        for (var face : Direction.values()) {
            var rotation=face.getRotation();
            var right=axis(rotation.transform(new Vector3f(1,0,0)));
            var back=axis(rotation.transform(new Vector3f(0,0,1)));
            var normal=Vec3.atLowerCornerOf(face.getStep());
            var base=new Vec3(.5,.5,.5).subtract(normal.scale(.5));
            for (int i=0;i<COUNT;i++) {
                float size=random.nextFloat(.65f,1.31f);
                float angle=random.nextFloat()*Mth.TWO_PI;
                // Limit the sideways drift only when a rotated corner would
                // enter the next egg's cell. The wispy strands can overlap.
                double radius=size*.25;
                double turn=angle%(Math.PI/2);
                double cos=Math.cos(turn), sin=Math.sin(turn);
                double extent=radius*(cos+sin);
                double room=Math.min(.26,.49-extent);
                var anchor=base.add(right.scale(random.nextDouble(-room,room))).add(back.scale(random.nextDouble(-room,room)));
                // Enclose the rotated square in narrow strips. Using the whole
                // bounding box makes the empty corners of diagonal eggs burst.
                var shell=Shapes.empty();
                for (int n=0;n<8;n++) {
                    double z0=extent*(n/4.-1), z1=extent*((n+1)/4.-1);
                    double x0=Math.max(-extent,Math.max((-radius+z0*sin)/cos,(-radius-z1*cos)/sin));
                    double x1=Math.min(extent,Math.min((radius+z1*sin)/cos,(radius-z0*cos)/sin));
                    var lo=anchor.add(right.scale(x0)).add(back.scale(z0)).add(normal.scale(size/16));
                    var hi=anchor.add(right.scale(x1)).add(back.scale(z1)).add(normal.scale(11*size/16));
                    shell=Shapes.or(shell,Shapes.create(new AABB(lo,hi)));
                }
                poses[face.ordinal()][i]=new EggPose(size,angle,anchor,shell);
            }
        }
        return poses;
    }

    private static Vec3 axis(Vector3f dir) {
        return new Vec3(Math.round(dir.x),Math.round(dir.y),Math.round(dir.z));
    }
}
