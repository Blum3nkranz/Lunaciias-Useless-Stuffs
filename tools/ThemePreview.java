import dev.sanctuaryorbs.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;

/** Exports the exact cached artwork used by the game; includes the generated frame assets. */
public class ThemePreview {
    public static void main(String[] args)throws Exception {
        Path root=Path.of(args[0]);Files.createDirectories(root);
        var full=new HudPainter.Data(new ActionBarParser.Resource(5647,5647),1400,
            new ActionBarParser.Resource(863,1342),600,new ActionBarParser.Resource(74,124),1047,398,.67);
        var partial=new HudPainter.Data(new ActionBarParser.Resource(1832,5647),500,
            new ActionBarParser.Resource(280,1342),160,new ActionBarParser.Resource(32,124),1047,398,.32);
        String[] titles={"风格1 / STYLE 1","风格2 / STYLE 2","风格3 / STYLE 3","风格4 / STYLE 4"};
        BufferedImage image=new BufferedImage(1200,1510,BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();
        g.setColor(new Color(0x101319));g.fillRect(0,0,image.getWidth(),image.getHeight());
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0xf4ebef));g.setFont(new Font("Microsoft YaHei",Font.BOLD,30));g.drawString("Lunaciia's Useless Stuffs",28,44);
        g.setColor(new Color(0xb0abb7));g.setFont(new Font("Microsoft YaHei",Font.PLAIN,16));
        g.drawString("资源球 HUD / 四种皮肤 · 同一数据、同一布局 · 实际缓存像素预览，非游戏截图",28,77);
        for(var style:HudStyle.values()) {
            int y=110+style.ordinal()*344;
            g.setColor(new Color(0xe8d8e0));g.setFont(new Font("Microsoft YaHei",Font.BOLD,20));g.drawString(titles[style.ordinal()],28,y+25);
            RenderPreview.panel(g,full,y+44,style);
            export(root,style,"full",full);export(root,style,"partial",partial);
        }
        g.dispose();ImageIO.write(image,"png",root.resolve("hud-styles-v0.6.1.png").toFile());
    }
    private static void export(Path root,HudStyle style,String state,HudPainter.Data data)throws Exception {
        var cache=new HudFrameCache();cache.update(0,1,true,false,data.xp(),HudPainter.Fills.of(data),style);
        var image=new BufferedImage(HudFrameCache.TEXTURE_WIDTH,HudFrameCache.TEXTURE_HEIGHT,BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++)image.setRGB(x,y,HudRaster.swapRedBlue(cache.raster.pixelsABGR()[y*image.getWidth()+x]));
        ImageIO.write(image,"png",root.resolve(style.name().toLowerCase(java.util.Locale.ROOT)+"-"+state+".png").toFile());
    }
}
