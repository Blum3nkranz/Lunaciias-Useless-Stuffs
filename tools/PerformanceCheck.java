import dev.sanctuaryorbs.*;
import java.util.Arrays;

/** CPU microbenchmark only: explicitly excludes driver upload, GUI batching and in-game FPS. */
public class PerformanceCheck {
    static volatile int sink;
    public static void main(String[] args){
        var d=new HudPainter.Data(new ActionBarParser.Resource(5647,5647),1400,new ActionBarParser.Resource(863,1342),600,
            new ActionBarParser.Resource(74,124),1047,398,.67);
        var f=HudPainter.Fills.of(d);int[] calls={0};
        HudPainter.paintArtwork((x,y,w,h,c)->calls[0]++,400,240,1,true,0,d.xp(),f);
        System.out.println("Unbatched preview pixel calls: "+calls[0]);
        System.out.println("Runtime artwork texture submissions per frame: 1 (native text excluded from both counts)");
        for(var style:HudStyle.values()) {
        var cache=new HudFrameCache();
        for(int i=0;i<150;i++){cache.update(i*HudFrameCache.FRAME_NANOS,1,true,true,d.xp(),f,style);sink=cache.raster.pixelsABGR()[22000];}
        long[] times=new long[1000];
        for(int i=0;i<times.length;i++){
            long start=System.nanoTime();cache.update((i+150L)*HudFrameCache.FRAME_NANOS,1,true,true,d.xp(),f,style);
            times[i]=System.nanoTime()-start;sink=cache.raster.pixelsABGR()[22000];
        }
        Arrays.sort(times);System.out.printf(java.util.Locale.ROOT,"%s CPU raster rebuild median: %.3f ms; p95: %.3f ms%n",style,times[500]/1e6,times[950]/1e6);
        }
        var staticCache=new HudFrameCache();staticCache.update(0,1,true,false,d.xp(),f);
        long start=System.nanoTime();int skips=0;
        for(int i=0;i<100000;i++)if(!staticCache.update((i+1L)*HudFrameCache.FRAME_NANOS,1,true,false,d.xp(),f))skips++;
        System.out.printf(java.util.Locale.ROOT,"Static cache checks: %d skipped; average %.3f us%n",skips,(System.nanoTime()-start)/100000d/1000);
        var animated=new HudFrameCache();int updates=0;
        for(int i=0;i<300;i++)if(animated.update(i*1_000_000_000L/300,1,true,true,d.xp(),f))updates++;
        System.out.println("300 simulated game frames over one second: "+updates+" texture rebuilds");
        System.out.printf("Texture allocation: %d x %d x 4 = %d bytes; reused, not allocated per frame.%n",HudFrameCache.TEXTURE_WIDTH,HudFrameCache.TEXTURE_HEIGHT,HudFrameCache.TEXTURE_WIDTH*HudFrameCache.TEXTURE_HEIGHT*4);
        System.out.println("These are CPU-side measurements, not a measured in-game FPS improvement.");
    }
}

