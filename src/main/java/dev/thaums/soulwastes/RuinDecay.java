package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

import static dev.thaums.soulwastes.DeepPlan.*;
import static dev.thaums.soulwastes.RuinBuilder.*;
import static dev.thaums.soulwastes.SoulBlocks.*;
import static dev.thaums.soulwastes.SoulBlocks.SANDSTONE;
import static net.minecraft.world.level.block.Blocks.*;

/** Local coordinates run across, up and along a passage. Each feature is
 * replayed from its own seed in every intersecting chunk. No neighbour reads. */
final class RuinDecay {
    private final RuinBuilder b;
    private final Direction along, across;
    private final RandomSource random;

    private RuinDecay(RuinBuilder b, Direction along, long seed) {
        this.b=b;
        this.along=along;
        across=along.getClockWise();
        random=RandomSource.create(seed);
    }

    private void put(int x,int y,int z,BlockState state) {
        b.put(x*across.getStepX()+z*along.getStepX(),y,x*across.getStepZ()+z*along.getStepZ(),state);
    }

    private void put(int x,int y,int z,Block block) {
        put(x,y,z,block.defaultBlockState());
    }

    private void fruit(int x,int cap,int z,int drop) {
        for (int k=1;k<drop;k++) put(x,cap-k,z,k==1 ? SpoulVine.link() : SpoulVine.extension());
        put(x,cap-drop,z,fringe(true));
    }

    private void arm(int x,int y,int z) {
        put(x,y,z,STEM.defaultBlockState().setValue(RotatedPillarBlock.AXIS,across.getAxis()));
    }

    static void passage(RuinBuilder b,Link link,long seed) {
        // The north and south wings age differently, across all their floors.
        var from=link.from().at();
        var mid=from.relative(link.dir(),link.middle());
        // The grotto extends beyond the passage and its room. Test its own
        // bounds so the far wall is still generated across a chunk boundary.
        if (link.to().room()==Room.COLLAPSED) {
            var cave=link.to().at();
            if (b.intersects(cave.getX(),cave.getZ(),10))
                new RuinDecay(b.at(cave),link.dir(),seed ^ mid.asLong()).grotto(link.to().height());
        }
        if (!b.intersects(mid.getX(),mid.getZ(),link.length()/2+5)) return;
        var scar=new RuinDecay(b.at(from),link.dir(),seed ^ mid.asLong() ^ 0x73582c1739L);
        boolean colonised=mid.getZ()==0 ? scar.random.nextBoolean() : (mid.getZ()>0)==((seed&1)==0);
        int start=link.from().room().radius+1;
        int end=link.length()-link.to().room().radius-1;
        if (link.type()==Passage.PROCESSION) {
            scar.avenue(start,end,colonised);
        } else {
            scar.corridor(link,start,end,colonised);
        }
    }

    // A band of failing masonry, with the thickest debris below the breach.
    // Never narrow the central flight lane or bury either side of a tripwire.
    private void corridor(Link link,int start,int end,boolean colonised) {
        int height=link.type().height, half=link.type().width/2;
        int peak=start+random.nextInt(Math.max(1,end-start+1));
        int side=random.nextBoolean() ? 1 : -1;
        int reach=colonised ? 4+random.nextInt(6) : 1+random.nextInt(3);
        boolean dig=link.type()==Passage.DIG;
        for (int t=start;t<=end;t++) {
            if (link.wired() && Math.abs(t-link.middle())<=1) continue;
            if (link.to().room()==Room.COLLAPSED && t==end) continue;
            int depth=reach-Math.abs(peak-t);
            if (depth<0) continue;
            int s=dig ? (side>0 ? 1 : 0) : half*side;
            int wall=s+side;
            boolean thick=colonised && depth>1;
            put(s,0,t,thick ? ROOTED : FRACTURED);
            put(s,1,t,thick && random.nextBoolean() ? SHROOM : RUBBLE);
            put(wall,1,t,random.nextBoolean() ? SOUL_SAND : FRACTURED);
            put(wall,height,t,thick ? ROOTED : SANDSTONE);
            if (dig) {
                // Chisel marks in a rough, low excavation. No headroom to spare.
                put(s,height+1,t,thick ? ROOTED : SOUL_SAND);
                if (depth>1) put(wall,2,t,SOUL_SAND);
                continue;
            }
            put(s,height+1,t,thick ? ROOTED : FRACTURED);
            if (thick) put(s,height,t,ROOTS);
            if (thick && depth%3==0) {
                put(wall,2,t,STEM);
                put(wall,3,t,CAP);
                put(wall,4,t,height>=4 ? ROOTED : FRACTURED);
                put(s,height+1,t,CAP);
                fruit(s,height+1,t,1);
            }
            if (half==2 && depth>1) {
                put(s,1,t,depth%3==0 ? FRACTURED : SLAB);
                if (depth%3==0) put(s,2,t,thick ? SHROOM : RUBBLE);
            }
        }
    }

    private void avenue(int start,int end,boolean colonised) {
        int side=random.nextBoolean() ? 1 : -1;
        int split=5*((start+end)/10)+(random.nextBoolean() ? 0 : 5);
        // Keep the arch at each end and the opposite colonnade as landmarks.
        // Rebuild one whole bay as exposed rock and a fallen rib of the vault.
        for (int t=start+1;t<end;t++) {
            int dz=t-split;
            int dist=Math.abs(dz);
            if (dist>7 && (!colonised || random.nextInt(3)!=0)) continue;
            int edge=3*side;
            put(edge,0,t,dist<4 ? ROOTED : FRACTURED);
            put(2*side,0,t,dist<4 && colonised ? ROOTED : FRACTURED);
            if (dist>4) {
                put(2*side,1,t,colonised && random.nextBoolean() ? SHROOM : RUBBLE);
                continue;
            }
            int drop=4-dist+random.nextInt(2);
            for (int y=1;y<=8;y++) {
                put(side*4,y,t,random.nextInt(3)==0 ? SOUL_SAND : y>5 ? ROOTED : SANDSTONE);
                put(edge,y,t,CAVE_AIR);
            }
            // Top of the cavity stays closed even under a lava lake.
            for (int x=3;x>=Math.max(0,dist-1);x--) {
                put(side*x,9,t,x==3 ? SOUL_SAND : colonised ? ROOTED : FRACTURED);
                if (x>=2 && random.nextBoolean()) put(side*x,8,t,ROOTS);
            }
            for (int j=0;j<drop/2;j++) put(edge,8-j,t,j==0 ? SOUL_SAND : ROOTED);
            int pile=1+drop/3;
            for (int j=1;j<=pile;j++) put(edge,j,t,j==1 ? SOUL_SAND : FRACTURED);
            put(edge,pile+1,t,colonised || dz%2==0 ? SHROOM : RUBBLE);
            put(2*side,1,t,dist<2 ? SLAB : random.nextBoolean() ? SHROOM : RUBBLE);
            // Carry the fault diagonally through the paving. Low fragments
            // and sprouts let the original centre line remain traversable.
            for (int x=1;x>=-1;x--) {
                int width=Math.abs(dz+x);
                if (width>2) continue;
                put(side*x,0,t,width==0 ? (colonised ? ROOTED : FRACTURED)
                        : random.nextBoolean() ? SANDSTONE : FRACTURED);
                if (width==0 || random.nextInt(4)==0)
                    put(side*x,1,t,colonised && random.nextBoolean() ? SHROOM : RUBBLE);
            }
        }
        if (colonised) {
            // The stem has split a column, elbowed into the nave and fruited.
            for (int y=1;y<=4;y++) put(3*side,y,split,STEM);
            arm(2*side,4,split);
            put(2*side,5,split,STEM);
            for (int dz=-2;dz<=2;dz++) {
                int z=split+dz;
                for (int x=Math.abs(dz)==2 ? 1 : 0;x<=3;x++) {
                    int y=x>=2 && dz>=0 ? 7 : 6;
                    put(side*x,y,z,CAP);
                    if (y==7 && (x==2 || dz==0)) put(side*x,6,z,CAP);
                    if (x<=1) put(side*x,7,z,random.nextBoolean() ? SHROOM : CAVE_AIR);
                }
            }
            fruit(0,6,split-1,2);
            fruit(side,6,split+2,1);
            put(side,5,split-1,ROOTS);
            put(0,5,split+1,ROOTS);
            for (int dz=-1;dz<=1;dz++) put(3*side,4,split+dz,dz==0 ? STEM : CAP);
            fruit(3*side,4,split-1,1);
        } else {
            // A wedge of fallen vaulting. The remaining arch stops abruptly.
            for (int dz=-1;dz<=1;dz++) {
                put(3*side,3,split+dz,dz==0 ? CHISELED : FRACTURED);
                put(3*side,4,split+dz,dz==0 ? CAP : SLAB);
                put(2*side,1,split+dz,FRACTURED);
                put(2*side,2,split+dz,dz==0 ? SLAB : RUBBLE);
            }
            put(2*side,8,split,FRACTURED);
            put(2*side,7,split,ROOTED);
            put(side,8,split,stairs(side>0 ? across : across.getOpposite(),true));
            put(2*side,6,split,ROOTS);
            put(3*side,5,split,SHROOM);
            put(3*side,8,split-2,FRACTURED);
            put(3*side,7,split-2,ROOTED);
            put(3*side,6,split-2,ROOTS);
        }
        // Offset wall shelves and small fruit clusters continue past the breach.
        for (int z=start+3;z<end-1;z+=(colonised ? 4 : 8)+random.nextInt(4)) {
            if (z%5==0) z++;
            int x=-3*side;
            int y=4+random.nextInt(2);
            put(x-side,y-1,z,ROOTED);
            arm(x,y-1,z);
            put(x,y,z,CAP);
            put(x+side,y,z,CAP);
            fruit(x+side,y,z,random.nextBoolean() ? 1 : 2);
            put(x,y+1,z,SHROOM);
            if (colonised) {
                put(x+side,y,z+1,CAP);
                put(x+side,y-1,z+1,ROOTS);
                put(x+side,1,z,SHROOM);
            }
        }
    }

    // An old excavation broke into a natural pocket behind the collapsed
    // crypt. The upper deck has no room above it. Cut down one block instead.
    // A continuous stone shell protects the room from external cave air/lava.
    private void grotto(int h) {
        for (int z=3;z<=10;z++) {
            int width=switch (z) {
                case 3,4,9 -> 3;
                case 10 -> 2;
                default -> 4;
            };
            // Fill the corners too, so adjacent slices always share a rim.
            for (int x=-4;x<=4;x++) {
                int rim=width-Math.abs(x);
                int bottom=z<5 || rim<=1 ? 0 : -1;
                int top=h-Math.max(0,2-rim)-random.nextInt(2);
                if (rim>=2) top=h;
                for (int y=-2;y<=h+1;y++) {
                    boolean solid=rim<=0 || z==10 || y<=bottom || y>top;
                    Block block=random.nextInt(4)==0 ? SOUL_SAND : SANDSTONE;
                    if (solid && y==top+1 && random.nextBoolean()) block=ROOTED;
                    if (solid && y==bottom && z<=4) block=FRACTURED;
                    if (y==-2 || y==h+1 || z==10 || Math.abs(x)==4)
                        block=block==SOUL_SAND ? FRACTURED : block;
                    put(x,y,z,solid ? block : CAVE_AIR);
                }
                if (rim<=0 || z==10) continue;
                if (top>=3 && random.nextInt(3)==0) put(x,top,z,ROOTS);
                if (random.nextInt(3)!=0) put(x,bottom+1,z,z<=4 ? RUBBLE : SHROOM);
            }
        }
        // A broken stair disappears into the rock, with sand burying its edge.
        for (int z=3;z<=5;z++) {
            for (int y=1;y<z-2;y++) put(-2,y,z,SOUL_SAND);
            put(-2,z-2,z,stairs(along,false));
            put(-1,1,z,z==3 ? RUBBLE : z==4 ? SLAB : FRACTURED);
        }
        put(-2,3,6,ROOTED);
        put(-2,2,6,FRACTURED);
        put(-2,1,6,SOUL_SAND);
        put(-2,0,6,SOUL_SAND);
        // A living colony reaches out through the breach. Leave the loot,
        // sleeping Ghoul and entrance plug on the other side untouched.
        for (int y=0;y<h-1;y++) put(1,y,7,STEM);
        if (h>=6) {
            arm(0,3,7);
            put(0,4,7,CAP);
            put(-1,4,7,CAP);
            put(0,4,6,CAP);
            put(-1,3,7,ROOTS);
        }
        for (int z=5;z<=8;z++) for (int x=-1;x<=2;x++) {
            if ((x==-1 || x==2) && (z==5 || z==8)) continue;
            put(x,h-1,z,CAP);
            if (x==2 || z==8) put(x,h,z,CAP);
        }
        fruit(0,h-1,5,1);
        fruit(-1,h-1,6,2);
        put(1,h-2,5,ROOTS);
        put(2,h-2,6,ROOTS);
        // A taper of loose rock spills from the torn edge into the crypt.
        put(3,1,2,ROOTED);
        put(3,2,2,FRACTURED);
        put(3,3,2,SHROOM);
        put(2,1,2,SLAB);
        put(1,1,2,RUBBLE);
        put(2,1,3,FRACTURED);
        put(2,2,3,SHROOM);
        put(2,h,3,ROOTED);
        put(2,h-1,3,ROOTS);
        put(1,h,3,CAP);
        put(1,h-1,3,fringe(true));
        for (int x=-3;x<=3;x++) {
            put(x,h+1,-4,x%2==0 ? ROOTED : SOUL_SAND);
            put(x,h,-4,Math.abs(x)<2 ? FRACTURED : ROOTS);
            if (Math.abs(x)<2) put(x,h-1,-4,ROOTS);
            put(x,1,-4,Math.abs(x)>=2 ? SOUL_SAND : RUBBLE);
            if (Math.abs(x)>=2) put(x,2,-4,x>0 ? SHROOM : SLAB);
        }
    }

    static void shaft(RuinBuilder b,int turn,int[] decks,long seed) {
        int firstDeck=decks[1];
        var rise=Direction.from2DDataValue((turn+1)&3);
        var flight=new RuinDecay(b,rise,seed);
        int foot=6-firstDeck/2;
        for (int x=foot;x<=6;x++) {
            flight.put(x,1,7,SOUL_SAND);
            flight.put(x,2,7,x==foot ? ROOTED : FRACTURED);
            flight.put(x,3,7,x==foot ? CAP : ROOTED);
            // The return flight occupies x=6, including its buried risers.
            if (x<6) {
                flight.put(x,0,5,x==foot ? FRACTURED : ROOTED);
                flight.put(x,1,5,x==foot ? RUBBLE : SLAB);
            }
        }
        flight.put(foot-1,0,6,SOUL_SAND);
        flight.put(foot-1,1,6,SHROOM);
        // Reclaim a different corner under the first balcony, well away
        // from the openings and the centre of the flight shaft.
        var bank=new RuinDecay(b,rise.getOpposite(),seed);
        for (int x=3;x<=6;x++) {
            bank.put(x,0,5,ROOTED);
            bank.put(x,1,5,x==6 ? FRACTURED : SHROOM);
            bank.put(x,firstDeck,5,ROOTED);
        }
        for (int y=1;y<firstDeck-1;y++) bank.put(5,y,5,STEM);
        for (int x=3;x<=6;x++) for (int z=4;z<=6;z++) {
            if (x==3 && z!=5 || x==6 && z==4) continue;
            bank.put(x,firstDeck-1,z,CAP);
        }
        bank.fruit(3,firstDeck-1,5,1);
        bank.fruit(5,firstDeck-1,4,1);
        bank.put(4,firstDeck-2,6,ROOTS);
        // Grow shelves along the inside corners. The staircase follows the
        // outside walls, and the broken bridge tips occupy the cardinal axes.
        for (int i=1;i<decks.length;i++) {
            int y=decks[i];
            for (int j=0;j<4;j++) {
                if (bank.random.nextInt(4)==0) continue;
                var corner=new RuinDecay(b,Direction.from2DDataValue(j),seed);
                corner.put(3,y,4,ROOTED);
                corner.put(4,y,3,FRACTURED);
                corner.put(3,y+1,4,SHROOM);
                corner.put(4,y+1,3,RUBBLE);
                corner.put(4,y-1,3,ROOTS);
                if (bank.random.nextBoolean()) {
                    corner.put(3,y,3,CAP);
                    corner.put(3,y+1,3,SHROOM);
                    corner.fruit(3,y,3,1);
                }
            }
        }
    }

    static void mausoleum(RuinBuilder b,Mausoleum.Style style,int broken) {
        boolean ruined=style==Mausoleum.Style.RUINED || style==Mausoleum.Style.SUNKEN;
        var crypt=b.at(new BlockPos(0,FLOOR,0));
        // Confine the damage to the west wall, behind the screen. Leave
        // the east staircase, west flight opening and observer line intact.
        for (int z=-1;z<=(ruined ? 3 : 1);z++) {
            crypt.put(-6,6,z,ROOTED);
            crypt.put(-5,7,z,z==0 || ruined ? ROOTED : FRACTURED);
            crypt.put(-5,6,z,ROOTS);
            crypt.put(-5,0,z,ruined ? ROOTED : FRACTURED);
            crypt.put(-5,1,z,z==0 ? SHROOM : RUBBLE);
        }
        if (!ruined) return;
        for (int y=1;y<=4;y++) crypt.put(-5,y,1,STEM);
        for (int z=0;z<=2;z++) for (int x=-5;x<=-3;x++) {
            if (x==-3 && z!=1) continue;
            crypt.put(x,5,z,CAP);
        }
        crypt.put(-4,4,0,fringe(true));
        crypt.put(-3,4,1,ROOTS);
        crypt.put(-4,1,1,SLAB);
        crypt.put(-4,1,0,SHROOM);
        crypt.put(-4,1,2,RUBBLE);
        // A second stalk splits the rear of the roof on the damaged side.
        int x=3*broken;
        b.put(x,0,2,ROOTED);
        for (int y=1;y<=5;y++) b.put(x,y,2,STEM);
        for (int z=1;z<=3;z++) for (int i=2;i<=4;i++) {
            b.put(i*broken,6,z,CAP);
            if (i!=3 || z!=2) b.put(i*broken,5,z,ROOTED);
        }
        b.put(x,7,2,SHROOM);
        b.put(x,6,4,CAP);
        b.put(x,5,4,fringe(true));
        b.put(4*broken,5,4,ROOTS);
        b.put(4*broken,6,4,CAP);
        b.put(2*broken,1,2,RUBBLE);
        b.put(4*broken,1,3,FRACTURED);
        b.put(4*broken,2,3,SLAB);
    }
}
