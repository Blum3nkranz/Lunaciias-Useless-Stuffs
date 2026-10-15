import dev.sanctuaryorbs.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
public class HdPreview {
 public static void main(String[] args)throws Exception{
  Path dir=Path.of(args[0]);Files.createDirectories(dir);
  var data=new HudPainter.Data(new ActionBarParser.Resource(5647,5647),1400,new ActionBarParser.Resource(863,1342),600,new ActionBarParser.Resource(74,124),1047,398,.67);
  BufferedImage sheet=new BufferedImage(2304,2400,BufferedImage.TYPE_INT_RGB);Graphics2D board=sheet.createGraphics();board.setColor(new Color(0x11151e));board.fillRect(0,0,2304,2400);board.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);board.setColor(new Color(0xe7e3eb));board.setFont(new Font("Microsoft YaHei",Font.PLAIN,27));board.drawString("LUNACIIA / RESOURCE ORBS   ·   4×",40,46);
  for(var style:HudStyle.values()){
   int top=95+style.ordinal()*560;board.setFont(new Font("Microsoft YaHei",Font.PLAIN,22));board.setColor(new Color(0xbbbcc9));board.drawString(new String[]{"风格1 / STYLE 1","风格2 / STYLE 2","风格3 / STYLE 3","风格4 / STYLE 4"}[style.ordinal()],40,top);
   var cache=new HudFrameCache();cache.update(0,1,true,false,data.xp(),HudPainter.Fills.of(data),style);
   BufferedImage art=new BufferedImage(HudFrameCache.TEXTURE_WIDTH,HudFrameCache.TEXTURE_HEIGHT,BufferedImage.TYPE_INT_ARGB);
   for(int y=0;y<art.getHeight();y++)for(int x=0;x<art.getWidth();x++)art.setRGB(x,y,HudRaster.swapRedBlue(cache.raster.pixelsABGR()[y*art.getWidth()+x]));
   ImageIO.write(art,"png",dir.resolve(style.name().toLowerCase()+"-artwork.png").toFile());
   BufferedImage panel=new BufferedImage(2304,512,BufferedImage.TYPE_INT_ARGB);Graphics2D g=panel.createGraphics();g.setColor(new Color(0x202832));g.fillRect(0,0,2304,512);
   RenderPreview.hotbar((x,y,w,h,c)->{g.setColor(new Color(c,true));g.fillRect((x+88)*4,y*4,w*4,h*4);},128);g.drawImage(art,0,0,null);
   g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
   HudPainter.paintText((str,x,y,scale,maxWidth,c)->{g.setFont(new Font("Segoe UI",Font.PLAIN,(int)(9*scale*4)));double shrink=Math.min(1,maxWidth*4/g.getFontMetrics().stringWidth(str));g.setFont(g.getFont().deriveFont((float)(g.getFont().getSize()*shrink)));int left=(int)(x*4-g.getFontMetrics().stringWidth(str)/2d),base=(int)(y*4)+g.getFontMetrics().getAscent();g.setColor(new Color(0x90000000,true));g.drawString(str,left+1,base+1);g.setColor(new Color(c,true));g.drawString(str,left,base);},576,128,1,true,data,style);
   g.dispose();board.drawImage(panel,0,top+15,null);ImageIO.write(panel,"png",dir.resolve(style.name().toLowerCase()+"-preview.png").toFile());
  }
  board.dispose();ImageIO.write(sheet,"png",dir.resolve("hud-redesign-v0.6.1.png").toFile());
 }
}

