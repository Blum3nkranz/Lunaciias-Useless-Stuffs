package dev.lussmoke;

import dev.sanctuaryorbs.*;
import dev.sanctuaryorbs.fontengine.text.*;
import dev.sanctuaryorbs.fontengine.text.mixin.AccessFontManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.*;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import net.minecraft.client.gui.font.glyphs.*;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Native production-JAR verification. No online server, account or user world is used. */
public final class Smoke implements ClientModInitializer {
    interface Step { boolean run() throws Exception; }
    interface Action { void run() throws Exception; }
    final ArrayDeque<Step> steps=new ArrayDeque<>();
    Minecraft mc;int tick,step;boolean applied;String error;
    final Map<Integer,Float> baseAdvance=new HashMap<>(),baseInk=new HashMap<>();
    final Map<String,Float> baseLayout=new HashMap<>();
    final Map<Integer,Float> baseWorldInk=new HashMap<>();
    final boolean devonian=FabricLoader.getInstance().isModLoaded("devonian");
    final Path out=Path.of("../screenshots-v083-"+(devonian?"devonian":"standalone"));
    CompletableFuture<?> reload;Object oldLayout;
    void action(Action a){steps.add(()->{a.run();return true;});}
    void waitFor(Step s){steps.add(s);}
    void apply(String han,String roman,double h,double l){
        action(()->{applied=false;error=null;GlobalFonts.apply(han,roman,h,l,e->{error=e;applied=true;});});
        waitFor(()->{if(!applied)return false;check(error.isEmpty(),"apply "+han+" / "+roman+" "+h+" / "+l+": "+error);return true;});
    }
    public void onInitializeClient(){
        action(()->{Files.createDirectories(out);mc.options.guiScale().set(2);mc.options.forceUnicodeFont().set(false);mc.resizeGui();OrbHudClient.config=new OrbConfig();OrbHudClient.config.language=UiLanguage.ZH_CN;mc.setScreen(new SampleScreen());});
        apply("宋体","Consolas",1,1);
        action(()->{snapshot();verify(1,1);shot("01-100.png");});
        for(var sizes:new double[][]{{.5,.5},{1.5,1.5},{2,2},{2,.5},{.5,2},{1.51,.73}}){
            apply("宋体","Consolas",sizes[0],sizes[1]);
            action(()->{verify(sizes[0],sizes[1]);shot("02-size-"+sizes[0]+"-"+sizes[1]+".png");});
        }
        action(()->{oldLayout=engine().lookupVanillaLayout("中W8");applied=false;GlobalFonts.apply("LUS nonexistent font 94821","Consolas",2,2,e->{error=e;applied=true;});});
        waitFor(()->{if(!applied)return false;check(!error.isEmpty(),"missing font reports failure");check(OrbHudClient.config.fonts.chineseScale==1.51&&OrbHudClient.config.fonts.latinScale==.73,"failed apply retains previous saved sizes");check(oldLayout==engine().lookupVanillaLayout("中W8"),"failed apply retains active layout");return true;});
        apply("","",1,1);
        action(this::snapshot);
        apply("","",2,1.5);
        action(()->{verify(2,1.5);shot("03-default-font-scaling.png");OrbHudClient.config=OrbConfig.load();GlobalFonts.reload();verify(2,1.5);});
        apply("宋体","Consolas",2,2);
        action(()->mc.setScreen(new LusScreen("fonts",null,false,"ui.fonts.chinese_size")));
        action(()->{shot("04-fonts-200.png");var slider=rowButton("ui.fonts.chinese_size");press(slider);check((double)field(mc.screen,"draftChineseScale")==1.25,"real Chinese slider sets draft 125 percent");slider.setFocused(true);if(!(boolean)field(slider,"canChangeValue"))slider.keyPressed(new KeyEvent(257,0,0));slider.keyPressed(new KeyEvent(262,0,0));check((double)field(mc.screen,"draftChineseScale")==1.26,"keyboard size step is exactly 1 percent");slider.keyPressed(new KeyEvent(263,0,0));check((double)field(mc.screen,"draftChineseScale")==1.25,"keyboard size step reverses exactly");check(OrbHudClient.config.fonts.chineseScale==2,"draft has not applied yet");reveal("ui.fonts.latin_size");});
        action(()->{press(rowButton("ui.fonts.latin_size"));reveal("ui.fonts.apply");});
        action(()->press(rowButton("ui.fonts.apply")));
        waitFor(()->{if((boolean)field(mc.screen,"applyingFonts"))return false;check(OrbHudClient.config.fonts.chineseScale==1.25&&OrbHudClient.config.fonts.latinScale==1.25,"UI applies both sizes together");check(OrbConfig.load().fonts.chineseScale==1.25,"UI saves sizes");reveal("ui.fonts.reset_sizes");return true;});
        action(()->{press(rowButton("ui.fonts.reset_sizes"));check((double)field(mc.screen,"draftChineseScale")==1&&(double)field(mc.screen,"draftLatinScale")==1,"reset button sets both drafts to 100 percent");reveal("ui.fonts.apply");});
        action(()->press(rowButton("ui.fonts.apply")));
        waitFor(()->{if((boolean)field(mc.screen,"applyingFonts"))return false;check(OrbConfig.load().fonts.latinScale==1,"reset saves on Apply");return true;});
        apply("宋体","Consolas",2,2);
        action(()->mc.setScreen(new LusScreen("hud",null,false,"hud.reduction")));
        action(()->{shot("05-hud-list-200.png");((EditBox)field(mc.screen,"search")).setValue("溢出魔力 字号");});
        action(()->{check(list().children().size()==1,"Chinese alias finds English Overflow Mana label");shot("06-alias-search-200.png");mc.options.guiScale().set(3);mc.resizeGui();mc.setScreen(new LusScreen("hud",null,false,"hud.text.reduction"));});
        action(()->{shot("07-small-window-200.png");mc.setScreen(new FontPickerScreen(mc.screen,true,s->{}));});
        action(()->{shot("08-font-picker-200.png");mc.options.guiScale().set(2);mc.resizeGui();mc.setScreen(new SampleScreen());oldLayout=engine().lookupVanillaLayout("中W8");mc.options.forceUnicodeFont().set(true);GlobalFonts.reload();});
        action(()->{check(oldLayout!=engine().lookupVanillaLayout("中W8"),"Unicode reload clears layouts");check(FontSizing.scale('中')==2&&FontSizing.scale('8')==2,"Unicode keeps sizes");reload=mc.reloadResourcePacks();});
        waitFor(()->reload.isDone());
        action(()->{check(FontSizing.scale('中')==2,"resource reload retains sizes");mc.options.forceUnicodeFont().set(false);GlobalFonts.reload();mc.options.renderDistance().set(2);mc.options.simulationDistance().set(5);mc.createWorldOpenFlows().createFreshLevel("lus-font-size-"+System.currentTimeMillis(),new LevelSettings("LUS font size fixture",GameType.CREATIVE,new LevelSettings.DifficultySettings(Difficulty.PEACEFUL,false,false),true,WorldDataConfiguration.DEFAULT),new WorldOptions(1,false,false),WorldPresets::createFlatWorldDimensions,new TitleScreen());});
        waitFor(()->mc.level!=null&&mc.player!=null);
        for(var sizes:new double[][]{{1,1},{.5,.5},{1.5,1.5},{2,2},{2,.5},{.5,2}}){
            apply("宋体","Consolas",sizes[0],sizes[1]);
            action(this::setupChat);
            action(this::checkChat);
            action(()->{shot("09-chat-"+sizes[0]+"-"+sizes[1]+".png");mc.setScreen(new TooltipScreen());});
            action(()->shot("10-tooltip-"+sizes[0]+"-"+sizes[1]+".png"));
        }
        apply("宋体","Consolas",2,2);
        action(()->{mc.setScreen(new HudScreen());OrbHudClient.config.hudText.life=1.5;OrbHudClient.config.hudText.lifeMax=1.5;OrbHudClient.config.hudText.mana=2;OrbHudClient.config.hudText.level=2;});
        action(()->{shot("11-hud-multiplied.png");mc.disconnectFromWorld(Component.empty());System.out.println("LUS_V083_COMPLETE devonian="+devonian+" steps="+step);mc.stop();});
        ClientTickEvents.END_CLIENT_TICK.register(client->{mc=client;if(mc.getOverlay()!=null)return;if(++tick%10!=0)return;
            try{if(!steps.isEmpty()&&steps.peek().run()){steps.remove();step++;}if(tick>9000)throw new AssertionError("timeout step "+step);}
            catch(Throwable e){System.err.println("LUS_V083_FAILED step="+step);e.printStackTrace();mc.stop();}
        });
    }
    void snapshot()throws Exception{
        baseAdvance.clear();baseInk.clear();baseLayout.clear();baseWorldInk.clear();
        for(int cp:new int[]{'中','W','8','♥','Ж'}){var glyph=set().getGlyph(cp);baseAdvance.put(cp,glyph.info().getAdvance());if(glyph instanceof BakedSheetGlyph)baseInk.put(cp,(float)field(glyph,"down")-(float)field(glyph,"up"));baseWorldInk.put(cp,worldHeight(cp));}
        for(String s:List.of("中","W8","♥","Ж","e\u0301","😀"))baseLayout.put(s,engine().lookupVanillaLayout(s).getTotalAdvance());
    }
    void verify(double han,double latin)throws Exception{
        for(var e:baseAdvance.entrySet()){
            int cp=e.getKey();double size=FontSettings.script(cp)==1?han:FontSettings.script(cp)==2?latin:1;var glyph=set().getGlyph(cp);
            check(Math.abs(glyph.info().getAdvance()-e.getValue()*size)<.002,"baked advance "+Character.toString(cp)+" x"+size);
            if(baseInk.containsKey(cp))check(Math.abs(((float)field(glyph,"down")-(float)field(glyph,"up"))-baseInk.get(cp)*size)<1.51,"actual baked ink height "+Character.toString(cp));
            check(Math.abs(worldHeight(cp)-baseWorldInk.get(cp)*size)<1.51,"world text vertex height "+Character.toString(cp));
        }
        for(var e:baseLayout.entrySet()){
            double size=e.getKey().equals("中")?han:e.getKey().equals("W8")||e.getKey().startsWith("e")?latin:1;
            check(Math.abs(engine().lookupVanillaLayout(e.getKey()).getTotalAdvance()-e.getValue()*size)<.015,"shaped advance "+e.getKey()+" x"+size);
        }
        var layout=engine().lookupVanillaLayout("中W8");check(Math.abs(layout.getTotalAdvance()-(baseLayout.get("中")*han+baseLayout.get("W8")*latin))<.02,"mixed-script measured width");
        var prepared=layout.prepareTextWithDensity(10,10,0xffffffff,false,TextRenderType.MODE_NORMAL,1,0,0,0);check(prepared.bounds()!=null&&prepared.bounds().height()>0,"shaped GUI actual glyph bounds");
        var nativePrepared=mc.font.prepareText("中W8",10,10,0xffffffff,false,0);check(nativePrepared.bounds()!=null&&nativePrepared.bounds().height()>0,"compatibility GUI actual glyph bounds");
        check(new ClientTextTooltip(Component.literal("提示 Tooltip").getVisualOrderText()).getHeight(mc.font)==FontSizing.height(10),"tooltip line height follows largest size");
        var glyph=set().getGlyph('中');for(int i=0;i<1000;i++)if(layout!=engine().lookupVanillaLayout("中W8")||glyph!=set().getGlyph('中'))throw new AssertionError("cache miss");
        check(true,"1000 repeated layout and glyph cache hits");
    }
    float worldHeight(int cp){
        var vertices=new Vertices();boolean old=TextLayoutEngine.sCurrentInWorldRendering;TextLayoutEngine.sCurrentInWorldRendering=true;
        try{mc.font.drawInBatch(Character.toString(cp),0,0,0xffffffff,false,new org.joml.Matrix4f(),type->vertices,Font.DisplayMode.NORMAL,0,0xf000f0);}
        finally{TextLayoutEngine.sCurrentInWorldRendering=old;}
        check(vertices.count>0,"world API emits vertices "+Character.toString(cp));return vertices.high-vertices.low;
    }
    static class Vertices implements com.mojang.blaze3d.vertex.VertexConsumer{
        float low=Float.POSITIVE_INFINITY,high=Float.NEGATIVE_INFINITY;int count;
        public Vertices addVertex(float x,float y,float z){low=Math.min(low,y);high=Math.max(high,y);count++;return this;}
        public Vertices setColor(int r,int g,int b,int a){return this;}public Vertices setColor(int argb){return this;}
        public Vertices setUv(float u,float v){return this;}public Vertices setUv1(int u,int v){return this;}public Vertices setUv2(int u,int v){return this;}
        public Vertices setNormal(float x,float y,float z){return this;}public Vertices setLineWidth(float v){return this;}
    }
    void setupChat(){
        var chat=mc.gui.getChat();chat.clearMessages(true);mc.options.chatWidth().set(.3);chat.rescaleChat();
        chat.addClientSystemMessage(Component.literal("混合文字 Mixed chat 12345 中英文换行验证 ".repeat(4)));
        chat.addClientSystemMessage(Component.literal("点击测试 Link 12345").withStyle(s->s.withClickEvent(new ClickEvent.SuggestCommand("LUS clicked"))));
        mc.setScreen(new ChatScreen("中文 ABC 123",false));
    }
    void checkChat()throws Exception{
        var chat=mc.gui.getChat();var lines=(List<?>)field(chat,"trimmedMessages");int lineHeight=(int)invoke(chat,"getLineHeight");
        check(lineHeight==FontSizing.height(9),"chat rendering/scroll line height "+lineHeight);check(lines.size()>=2,"mixed chat wraps: "+lines.size()+" lines");
        var input=(EditBox)field(mc.screen,"input");check(input.getHeight()==FontSizing.height(12),"chat input hit region grows with font");
        int idx=3;int pos=input.getX()+mc.font.width(input.getValue().substring(0,idx));input.mouseClicked(click(pos+.1,input.getY()+input.getHeight()/2),false);
        check(input.getCursorPosition()==idx,"input click matches measured width");input.setCursorPosition(1);input.setHighlightPos(6);
        check(input.getHighlighted().equals("文 ABC"),"input selection offsets align");
        var probe=new ChatProbe();chat.captureClickableText(probe,mc.getWindow().getGuiScaledHeight(),mc.gui.getGuiTicks(),ChatComponent.DisplayMode.FOREGROUND);
        check(probe.point!=null,"chat captured a visible link glyph");
        int px=(int)probe.point.x,py=(int)probe.point.y;
        var finder=new ActiveTextCollector.ClickableStyleFinder(mc.font,px,py);
        chat.captureClickableText(finder,mc.getWindow().getGuiScaledHeight(),mc.gui.getGuiTicks(),ChatComponent.DisplayMode.FOREGROUND);
        check(finder.result()!=null&&finder.result().getClickEvent() instanceof ClickEvent.SuggestCommand,"chat link hit region finds link");
        mc.screen.mouseClicked(click(px,py),false);
        check(input.getValue().equals("LUS clicked"),"actual chat link click inserts suggestion");input.setValue("中文 ABC 123");input.setCursorPosition(1);input.setHighlightPos(6);
        chat.scrollChat(2);check((int)field(chat,"chatScrollbarPos")<=Math.max(0,lines.size()-chat.getLinesPerPage()),"chat scroll bound uses new height");chat.resetChatScroll();
    }
    class ChatProbe implements ActiveTextCollector{
        Parameters parameters=new ActiveTextCollector.ClickableStyleFinder(mc.font,0,0).defaultParameters();org.joml.Vector2f point;
        public Parameters defaultParameters(){return parameters;}public void defaultParameters(Parameters p){parameters=p;}
        public void accept(TextAlignment alignment,int x,int y,Parameters p,net.minecraft.util.FormattedCharSequence text){
            if(point!=null)return;
            var state=new net.minecraft.client.renderer.state.gui.GuiTextRenderState(mc.font,text,p.pose(),x,y,0xffffffff,0,false,true,p.scissor());
            var prepared=state.ensurePrepared();
            prepared.visit(new Font.GlyphVisitor(){public void acceptGlyph(net.minecraft.client.gui.font.TextRenderable.Styled glyph){if(point==null&&glyph.style().getClickEvent()!=null)point=p.pose().transformPosition(new org.joml.Vector2f((glyph.activeLeft()+glyph.activeRight())/2,(glyph.activeTop()+glyph.activeBottom())/2));}});
            if(point==null&&prepared instanceof ModernPreparedText){var bounds=state.bounds();if(bounds!=null){boolean[] link={false};text.accept((i,s,cp)->{link[0]|=s.getClickEvent()!=null;return true;});if(link[0])point=new org.joml.Vector2f(bounds.left()+bounds.width()/2f,bounds.top()+bounds.height()/2f);}}
        }
        public void acceptScrolling(Component text,int x,int y,int w,int h,int speed,Parameters p){}
    }
    class SampleScreen extends Screen{
        SampleScreen(){super(Component.literal("LUS font sizes"));}
        public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt){g.fill(0,0,width,height,0xff15171d);int y=18;
            for(String s:List.of("字号验证 / Size verification","中文：天地玄黄，宇宙洪荒。","Latin ABC abc 0123456789","组合音标 e\u0301 a\u0308 / symbols ♥ ✎ / Ж 😀")){g.text(mc.font,s,18,y,0xffeeeeee,false);y+=FontSizing.height(22);}
            g.setTooltipForNextFrame(mc.font,List.of(Component.literal("提示框 Tooltip 123"),Component.literal("Health 5,647 / Mana 781"),Component.literal("中英独立字号 / separate sizes")),Optional.empty(),30,y+14);
        }
    }
    class TooltipScreen extends Screen{
        TooltipScreen(){super(Component.literal("Item tooltip"));}public boolean isPauseScreen(){return false;}
        public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt){g.fill(15,15,Math.min(width-15,470),Math.min(height-15,220),0xdd15171d);g.text(mc.font,"物品提示 / Item tooltip",25,25,0xffffffff,false);
            var stack=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD);stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.literal("钻石剑 Diamond Sword 123"));g.item(stack,30,58);g.setTooltipForNextFrame(mc.font,stack,55,58);
        }
    }
    class HudScreen extends Screen{
        HudScreen(){super(Component.literal("HUD font sizes"));}public boolean isPauseScreen(){return false;}
        public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt){g.fill(0,0,width,height,0xff252832);g.text(mc.font,"Global 200% + HUD 150% / 200%",15,15,0xffffffff,false);OrbRenderer.render(g,true);}
    }
    static TextLayoutEngine engine(){return TextLayoutEngine.getInstance();}
    static StandardFontSet set()throws Exception{return (StandardFontSet)((AccessFontManager)field(engine(),"mVanillaFontManager")).getFontSets().get(Minecraft.DEFAULT_FONT);}
    static Object field(Object o,String name)throws Exception{for(Class<?> type=o.getClass();type!=null;type=type.getSuperclass())try{var f=type.getDeclaredField(name);f.setAccessible(true);return f.get(o);}catch(NoSuchFieldException ignored){}throw new NoSuchFieldException(name);}
    static Object invoke(Object o,String name)throws Exception{var m=o.getClass().getDeclaredMethod(name);m.setAccessible(true);return m.invoke(o);}
    AbstractSelectionList<?> list()throws Exception{return (AbstractSelectionList<?>)field(mc.screen,"rows");}
    @SuppressWarnings("unchecked") AbstractWidget rowButton(String key)throws Exception{for(Object row:list().children())if(field(row,"key").equals(key))return ((List<AbstractWidget>)field(row,"widgets")).getFirst();throw new AssertionError(key);}
    void reveal(String key)throws Exception{var rows=list();var m=rows.getClass().getDeclaredMethod("reveal",String.class);m.setAccessible(true);m.invoke(rows,key);}
    static MouseButtonEvent click(double x,double y){return new MouseButtonEvent(x,y,new MouseButtonInfo(0,0));}
    static void press(AbstractWidget w){check(w.active,"control active");w.mouseClicked(click(w.getX()+w.getWidth()/2d,w.getY()+w.getHeight()/2d),false);}
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);System.out.println("LUS_V083_CHECK "+msg);}
    void shot(String file){Screenshot.takeScreenshot(mc.getMainRenderTarget(),image->{try(image){image.writeToFile(out.resolve(file));}catch(Exception e){throw new RuntimeException(e);}});}
}
