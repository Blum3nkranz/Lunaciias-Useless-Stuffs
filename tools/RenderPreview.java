import dev.sanctuaryorbs.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.Map;

/** Calls the same HudPainter as the game. Inventory is illustrative; digits use a 5x7 bitmap font. */
public class RenderPreview {
    private static final Map<Character,String> GLYPHS=Map.ofEntries(
        Map.entry('0',"01110100011001110101110011000101110"),Map.entry('1',"00100011000010000100001000010001110"),
        Map.entry('2',"01110100010000100010001000100011111"),Map.entry('3',"11110000010000101110000010000111110"),
        Map.entry('4',"00010001100101010010111110001000010"),Map.entry('5',"11111100001000011110000010000111110"),
        Map.entry('6',"01110100001000011110100011000101110"),Map.entry('7',"11111000010001000100010000100001000"),
        Map.entry('8',"01110100011000101110100011000101110"),Map.entry('9',"01110100011000101111000010000101110"),
        Map.entry('D',"11110100011000110001100011000111110"),Map.entry('E',"11111100001000011110100001000011111"),
        Map.entry('F',"11111100001000011110100001000010000"),Map.entry('+',"00000001000010011111001000010000000"),
        Map.entry('/',"00001000100001000100010000100010000"),Map.entry('%',"11001110100001000100010001001110011"),
        Map.entry(',',"00000000000000000000000000010001000"),Map.entry('.',"00000000000000000000000000000000100"),
        Map.entry('·',"00000000000000000100000000000000000"),Map.entry('-',"00000000000000001110000000000000000"));
    public static void main(String[] args)throws Exception {
        BufferedImage out=new BufferedImage(1200,730,BufferedImage.TYPE_INT_RGB);Graphics2D g=out.createGraphics();
        g.setColor(new Color(0x0c1118));g.fillRect(0,0,1200,730);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(new Font("Microsoft YaHei",Font.BOLD,28));g.setColor(new Color(0xdfd5bf));g.drawString("庇护之球  /  SANCTUARY ORBS 0.2.1",28,42);
        g.setFont(new Font("Microsoft YaHei",Font.PLAIN,15));g.setColor(new Color(0x9ba8b5));
        g.drawString("等级数字下移居中 · HUD 合并为缓存纹理 · 数字独立刷新",28,73);
        g.drawString("使用新版缓存像素生成的示意图；演示数值与快捷栏物品，非游戏截图。",28,97);
        var full=new HudPainter.Data(new ActionBarParser.Resource(5647,5647),1200,new ActionBarParser.Resource(781,781),600,
            new ActionBarParser.Resource(124,124),1047,398,.67);
        var partial=new HudPainter.Data(new ActionBarParser.Resource(1832,5647),500,new ActionBarParser.Resource(280,781),160,
            new ActionBarParser.Resource(49,124),1047,398,.32);
        panel(g,full,132);panel(g,partial,448);
        g.setColor(new Color(0x73838d));g.setFont(new Font("Microsoft YaHei",Font.PLAIN,13));
        g.drawString("上：满资源与附加资源     下：受伤、魔力与 Vitality 消耗后的液面",28,429);
        g.dispose();ImageIO.write(out,"png",Path.of(args[0]).toFile());
    }
    static void panel(Graphics2D g,HudPainter.Data data,int top) {
        panel(g,data,top,HudStyle.GOTHIC);
    }
    static void panel(Graphics2D g,HudPainter.Data data,int top,HudStyle style) {
        int k=3,height=94;
        g.setColor(new Color(0x19232d));g.fillRect(0,top,1200,height*k);
        for(int y=0;y<height;y+=8)for(int x=0;x<400;x+=8){
            g.setColor(new Color((x/8+y/8)%2==0?0x1a242d:0x1b252e));g.fillRect(x*k,top+y*k,8*k,Math.min(8,height-y)*k);
        }
        PixelArt.Canvas c=(x,y,w,h,argb)->{g.setColor(new Color(argb,true));g.fillRect(x*k,top+y*k,w*k,h*k);};
        hotbar(c,height);
        var cache=new HudFrameCache();cache.update(0,HudPainter.scale(400,1),true,false,data.xp(),HudPainter.Fills.of(data),style);
        var artwork=new BufferedImage(HudFrameCache.TEXTURE_WIDTH,HudFrameCache.TEXTURE_HEIGHT,BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<artwork.getHeight();y++)for(int x=0;x<artwork.getWidth();x++)
            artwork.setRGB(x,y,HudRaster.swapRedBlue(cache.raster.pixelsABGR()[y*artwork.getWidth()+x]));
        g.drawImage(artwork,(400-HudFrameCache.WIDTH)/2*k,top+(height-HudFrameCache.HEIGHT)*k,HudFrameCache.WIDTH*k,HudFrameCache.HEIGHT*k,null);
        HudPainter.paintText((str,x,y,scale,maxWidth,color)->{
            double size=Math.min(scale,maxWidth/Math.max(1,str.length()*6-1));
            double start=x-(str.length()*6-1)*size/2;
            for(int i=0;i<str.length();i++){
                var glyph=GLYPHS.get(str.charAt(i));if(glyph==null)continue;
                for(int py=0;py<7;py++)for(int px=0;px<5;px++)if(glyph.charAt(py*5+px)=='1'){
                    int x1=(int)Math.round((start+(i*6+px)*size)*k),y1=top+(int)Math.round((y+py*size)*k);
                    int x2=(int)Math.round((start+(i*6+px+1)*size)*k),y2=top+(int)Math.round((y+(py+1)*size)*k);
                    g.setColor(new Color(0x99000000,true));g.fillRect(x1+1,y1+1,x2-x1,y2-y1);
                    g.setColor(new Color(color,true));g.fillRect(x1,y1,x2-x1,y2-y1);
                }
            }
        },400,height,1,true,data,style);
    }
    static void hotbar(PixelArt.Canvas c,int bottom){
        c.rect(109,bottom-22,182,22,0xff697174);c.rect(110,bottom-21,180,20,0xff252b31);
        for(int i=0;i<9;i++){
            int x=111+i*20;c.rect(x,bottom-20,18,18,0xff121821);c.rect(x,bottom-20,18,1,0xff404b52);
            int color=new int[]{0xffb665cf,0xff70bce2,0xffd5bde7,0xff6bafd3,0xffd76b3d,0xff83dadd,0xff543573,0xffe19a49,0xffded9b4}[i];
            if(i<4){for(int j=0;j<9;j++)c.rect(x+4+j,bottom-7-j,2,2,color);c.rect(x+3,bottom-11,6,2,0xffa28a5f);}
            else{c.rect(x+5,bottom-16,9,10,color);c.rect(x+6,bottom-15,3,3,0x55ffffff);}
        }
        c.rect(149,bottom-23,23,2,0xffd8c9a7);c.rect(149,bottom-23,2,23,0xffd8c9a7);c.rect(170,bottom-23,2,23,0xffd8c9a7);
    }
}
