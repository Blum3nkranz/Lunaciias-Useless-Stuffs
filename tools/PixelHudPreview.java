import dev.sanctuaryorbs.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;

/** Offline composition using the same raster and layout as the game; hotbar/text are illustrative. */
public class PixelHudPreview {
 public static void main(String[] args)throws Exception{
  Path out=Path.of(args[0]);Files.createDirectories(out);
  int w=HudFrameCache.WIDTH,h=HudFrameCache.HEIGHT,q=3;
  var data=new HudPainter.Data(new ActionBarParser.Resource(5647,5647),1400,new ActionBarParser.Resource(863,1342),600,new ActionBarParser.Resource(74,124),1047,398,.67);
  var sheet=new BufferedImage(w*q,4*340+70,BufferedImage.TYPE_INT_RGB);var board=sheet.createGraphics();
  board.setColor(new Color(0x141923));board.fillRect(0,0,sheet.getWidth(),sheet.getHeight());
  board.setColor(new Color(0xd3d5e3));board.setFont(new Font("Segoe UI",Font.PLAIN,24));board.drawString("LUS 0.8.8  /  PIXEL RESOURCE ORBS",30,39);
  for(var style:HudStyle.values()){
   var cache=new HudFrameCache();cache.update(0,1,true,false,data.xp(),HudPainter.Fills.of(data),style);
   var art=new BufferedImage(cache.raster.width,cache.raster.height,BufferedImage.TYPE_INT_ARGB);
   for(int y=0;y<art.getHeight();y++)for(int x=0;x<art.getWidth();x++)art.setRGB(x,y,HudRaster.swapRedBlue(cache.raster.pixelsABGR()[y*art.getWidth()+x]));
   var panel=new BufferedImage(w*q,h*q,BufferedImage.TYPE_INT_ARGB);var g=panel.createGraphics();
   g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
   g.setColor(new Color(0x202832));g.fillRect(0,0,w*q,h*q);
   int x=w/2-91,y=h-22;g.setColor(new Color(0x737580));g.fillRect(x*q,y*q,182*q,22*q);
   for(int i=0;i<9;i++){g.setColor(new Color(0x15191f));g.fillRect((x+2+20*i)*q,(y+2)*q,18*q,18*q);g.setColor(new Color(0x393f4a));g.fillRect((x+3+20*i)*q,(y+3)*q,16*q,2*q);}
   g.drawImage(art,0,0,w*q,h*q,null);
   HudPainter.paintText((str,tx,ty,scale,maxWidth,color)->{
    g.setFont(new Font("Consolas",Font.PLAIN,Math.max(1,(int)(9*scale*q))));
    double fit=Math.min(1,maxWidth*q/Math.max(1,g.getFontMetrics().stringWidth(str)));
    g.setFont(g.getFont().deriveFont((float)(g.getFont().getSize()*fit)));
    int left=(int)(tx*q-g.getFontMetrics().stringWidth(str)/2d),base=(int)(ty*q)+g.getFontMetrics().getAscent();
    g.setColor(new Color(0x80000000,true));g.drawString(str,left+1,base+1);g.setColor(new Color(color,true));g.drawString(str,left,base);
   },w,h,1,true,data,style);g.dispose();
   ImageIO.write(panel,"png",out.resolve(style.name().toLowerCase()+"-preview.png").toFile());
   int top=70+style.ordinal()*340;
   board.drawImage(panel,0,top,w*q,top+330,0,18*q,w*q,h*q,null);
   board.setFont(new Font("Segoe UI",Font.PLAIN,20));board.setColor(new Color(0xd3d5e3));board.drawString("STYLE "+(style.ordinal()+1),28,top+27);
  }
  board.dispose();ImageIO.write(sheet,"png",out.resolve("four-pixel-styles.png").toFile());
 }
}

