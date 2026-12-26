package dev.sanctuaryorbs;
import java.util.Arrays;
import dev.sanctuaryorbs.hud.HdHudArt;
import dev.sanctuaryorbs.hud.HudFrameCache;
import dev.sanctuaryorbs.hud.HudOptions;
import dev.sanctuaryorbs.hud.HudPainter;
import dev.sanctuaryorbs.hud.HudRaster;
import dev.sanctuaryorbs.hud.HudStyle;
/** CPU raster only. Does not measure upload/GPU/frame time. Run against compiled main classes. */
public final class HudOptimizationBenchmark {
    public static void main(String[] args){
        var fills=new HudPainter.Fills(.7,.9,.6,.8,.4);
        for(boolean animate:new boolean[]{false,true}){
            var cache=new HudFrameCache();var direct=new HudRaster(640,128);
            long[] full=new long[300],incremental=new long[300];
            for(int i=0;i<400;i++){
                long now=i*50_000_000L;double phase=now/1e9*1.5;
                long begin=System.nanoTime();direct.clear();HdHudArt.paint(direct,640,128,1,1,animate?phase:0,phase,.4,fills,HudStyle.GOTHIC,HudOptions.DEFAULT);
                long middle=System.nanoTime();cache.update(now,1,true,animate,.4,fills);long end=System.nanoTime();
                if(i>=100){full[i-100]=middle-begin;incremental[i-100]=end-middle;}
                if(!Arrays.equals(direct.pixelsABGR(),cache.raster.pixelsABGR()))throw new AssertionError("pixel mismatch");
            }
            Arrays.sort(full);Arrays.sort(incremental);
            System.out.printf(java.util.Locale.ROOT,"liquid_animation=%s full_p50_us=%.1f layered_p50_us=%.1f full_p95_us=%.1f layered_p95_us=%.1f liquid_paints=%d rail_paints=%d%n",animate,full[149]/1000d,incremental[149]/1000d,full[284]/1000d,incremental[284]/1000d,cache.liquidPaints,cache.experiencePaints);
        }
    }
}
