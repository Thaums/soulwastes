package dev.thaums.soulwastes;

import net.minecraft.util.Mth;

import java.util.Random;
import java.util.UUID;

/** A small crawling area on one face of a plate, in model pixels. Face 0
 * is the back, ±1 the flanks, and 2 the underside facing the Queen's head. */
record BroodPatch(boolean thorax, int face, float u, float v, float angle, int period, int phase) {
    static final int COUNT=18;

    static BroodPatch[] scatter(UUID queen) {
        // Both sides reconstruct the same layout without sending per-tick motion.
        var random=new Random(queen.getLeastSignificantBits() ^ queen.getMostSignificantBits());
        var patches=new BroodPatch[COUNT];
        int next=0;
        for (int face=-1;face<=2;face++) {
            int count=face==2 ? 3 : 4;
            fillFace(random,patches,next,face,count);
            next+=count;
        }
        // The raised back plate is pitched steeply. Leave the arm sockets
        // and collar clear by gripping the upper part of its two side faces.
        for (int side : new int[]{-1,1}) {
            float angle=side*Mth.HALF_PI+random.nextFloat(-.26f,.26f);
            patches[next++]=patch(random,true,side,random.nextFloat(-.55f,.55f),
                    random.nextFloat(-4.7f,-3.2f),angle);
        }
        patches[next]=patch(random,true,0,random.nextFloat(-2,2),random.nextFloat(-1.8f,1.8f),
                random.nextFloat()*Mth.TWO_PI);
        // A depleted brood should still be scattered across the whole body.
        for (int i=patches.length-1;i>0;i--) {
            int j=random.nextInt(i+1);
            var swap=patches[i];
            patches[i]=patches[j];
            patches[j]=swap;
        }
        return patches;
    }

    private static BroodPatch patch(Random random,boolean thorax,int face,float u,float v,float angle) {
        int period=random.nextInt(76,169);
        return new BroodPatch(thorax,face,u,v,angle,period,random.nextInt(period));
    }

    private static void fillFace(Random random,BroodPatch[] out,int start,int face,int count) {
        // Prefer gaps large enough for the whole wriggling body, not just
        // its centre. Bound the search even if the first patch blocks a corner.
        float width=Math.abs(face)==1 ? 10.5f : 12;
        var row=new BroodPatch[count];
        float best=-1;
        for (int attempt=0;attempt<14 && best<7*7;attempt++) {
            float clearance=Float.MAX_VALUE;
            for (int i=0;i<count;i++) {
                float space=-1;
                for (int n=0;n<80 && space<9*9;n++) {
                    float angle=random.nextFloat()*Mth.TWO_PI;
                    float u=random.nextFloat(-1,1)*(width-2.5f-3.6f*Math.abs(Mth.sin(angle)));
                    float v=random.nextFloat(-1,1)*(13.5f-3.6f*Math.abs(Mth.cos(angle)));
                    var candidate=patch(random,false,face,u,v,angle);
                    float nearest=Float.MAX_VALUE;
                    for (int j=0;j<i;j++) nearest=Math.min(nearest,candidate.clearanceSqr(row[j]));
                    if (nearest>space) {
                        row[i]=candidate;
                        space=nearest;
                    }
                }
                clearance=Math.min(clearance,space);
            }
            if (clearance>best) {
                System.arraycopy(row,0,out,start,count);
                best=clearance;
            }
        }
    }

    private float clearanceSqr(BroodPatch other) {
        float du=4*Mth.sin(angle), dv=4*Mth.cos(angle);
        float ou=4*Mth.sin(other.angle), ov=4*Mth.cos(other.angle);
        float nearest=Float.MAX_VALUE;
        for (int i=-1;i<=1;i++) for (int j=-1;j<=1;j++) {
            float x=u+i*du-other.u-j*ou, y=v+i*dv-other.v-j*ov;
            nearest=Math.min(nearest,x*x+y*y);
        }
        return nearest;
    }
}
