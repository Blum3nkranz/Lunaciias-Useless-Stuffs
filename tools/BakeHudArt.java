import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.nio.file.*;

/** Bakes original four-times-resolution HUD materials. No runtime Java2D rendering. */
public class BakeHudArt {
 static final int Q=4,W=384,H=288;
 static Graphics2D g;static int style;
 public static void main(String[] args)throws Exception{
  Path out=Path.of(args[0]);Files.createDirectories(out);
  for(style=0;style<4;style++){
   String id=new String[]{"gothic","vanilla","pink","silver_lace"}[style];
   BufferedImage glass=new BufferedImage(W,H,BufferedImage.TYPE_INT_ARGB);g=glass.createGraphics();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.scale(Q,Q);g.translate(48,38);
   g.setClip(new Ellipse2D.Double(-27.7,-27.7,55.4,55.4));
   g.setPaint(new RadialGradientPaint(new Point2D.Float(-12,-16),18,new float[]{0,.3f,1},new Color[]{new Color(255,255,255,36),new Color(221,243,255,14),new Color(200,230,255,0)}));g.fill(new Ellipse2D.Double(-30,-34,40,40));
   line(new Arc2D.Double(-24.8,-24.8,49.6,49.6,105,54,Arc2D.OPEN),1.0,0x68e8f7fa);
   line(new Arc2D.Double(-22.5,-22.5,45,45,112,27,Arc2D.OPEN),.4,0x78ffffff);
   line(new Arc2D.Double(-25.6,-25.6,51.2,51.2,273,46,Arc2D.OPEN),.4,0x38e4eff9);
   fill(new Ellipse2D.Double(-16.8,-20.2,4.2,1.6),0x98ffffff);g.dispose();ImageIO.write(glass,"png",out.resolve(id+"-glass.png").toFile());
   BufferedImage liquid=new BufferedImage(224*6,224,BufferedImage.TYPE_INT_ARGB);
   int[] colors={0xe92743,0x347be7,0x20ddd7,0xebf4fa,0x700f24,style==2?0x1d1727:0x09141e};
   for(int k=0;k<6;k++)for(int yy=0;yy<224;yy++)for(int xx=0;xx<224;xx++){
    double x=(xx+.5)/4-28,y=(yy+.5)/4-28,r2=(x*x+y*y)/(28*28d);
    if(r2>1)continue;
    double z=Math.sqrt(1-r2),light=.23+.60*z+.18*(-x-y)/56;
    double veins=Math.sin(x*.45+Math.sin(y*.28)*1.5)*Math.sin(y*.34-x*.11);
    if(style==0)light+=.065*veins;else if(style==1)light+=.025*Math.sin(Math.floor(x/3)*1.7+Math.floor(y/3)*2.5);else light+=.025*veins;
    double glow=Math.exp(-((x+5)*(x+5)+(y-8)*(y-8))/190);
    if(k==3)light=.82+.18*light;if(k==5)light=.5+.5*z;
    int c=colors[k],r=(int)((c>>16&255)*light),b=(int)((c&255)*light),gr=(int)((c>>8&255)*light);
    if(k!=3&&k!=5){r+=(int)(glow*12);gr+=(int)(glow*7);b+=(int)(glow*8);}
    liquid.setRGB(k*224+xx,yy,0xff000000|Math.clamp(r,0,255)<<16|Math.clamp(gr,0,255)<<8|Math.clamp(b,0,255));
   }
   ImageIO.write(liquid,"png",out.resolve(id+"-liquid.png").toFile());
  }
 }
 static void fill(Shape s,int color){g.setColor(new Color(color,true));g.fill(s);}
 static void line(Shape s,double width,int color){g.setColor(new Color(color,true));g.setStroke(new BasicStroke((float)width,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.draw(s);}
}
