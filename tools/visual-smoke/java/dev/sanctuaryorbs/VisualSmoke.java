package dev.sanctuaryorbs;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.components.events.*;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
public final class VisualSmoke implements ClientModInitializer {
    interface Action{void run() throws Exception;}
    final ArrayDeque<Action> steps=new ArrayDeque<>();Minecraft mc;int ticks,checks;
    final Path out=Path.of("../screenshots");final Map<String,Integer> ink=new HashMap<>();
    TextureTarget target;volatile int pixel;net.minecraft.world.scores.Objective objective;java.util.concurrent.CompletableFuture<Void> reload;
    void check(boolean ok,String label){if(!ok)throw new AssertionError(label);checks++;System.out.println("VISUAL_CHECK "+label);}
    static Object staticField(Class<?> type,String name)throws Exception{var f=type.getDeclaredField(name);f.setAccessible(true);return f.get(null);}
    void waitUntil(java.util.function.BooleanSupplier ready){steps.add(new Action(){public void run(){if(!ready.getAsBoolean())steps.addFirst(this);}});}
    static Object field(Object o,String name)throws Exception{var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    void shot(String name){Screenshot.takeScreenshot(mc.getMainRenderTarget(),image->{try(image){int count=0;for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++)if((image.getPixel(x,y)&0xffffff)==0xffe5dc)count++;ink.put(name,count);image.writeToFile(out.resolve(name+".png"));}catch(Exception e){throw new RuntimeException(e);}});}
    void sample(){Screenshot.takeScreenshot(target,image->{try(image){pixel=image.getPixel(8,8);}});}
    void size(double value){var h=OrbHudClient.config.hudText;h.life=value;h.lifeMax=value;h.mana=value;h.manaMax=value;h.shield=value;h.overflow=value;h.vitality=value;h.vitalityMax=value;h.level=value;h.defense=value;h.reduction=value;}
    @Override public void onInitializeClient(){
        steps.add(()->{Files.createDirectories(out);OrbHudClient.config=new OrbConfig();OrbHudClient.config.animate=false;mc.options.guiScale().set(2);mc.resizeGui();mc.setScreen(new HudScreen());});
        for(double size:new double[]{.5,1,2}){steps.add(()->size(size));steps.add(()->shot("hud-"+size));}
        steps.add(()->{System.out.println("HUD_INK "+ink);check(ink.get("hud-2.0")>ink.get("hud-0.5")*2,"HUD actual glyph pixels grow between 50 and 200 percent");});
        for(var style:ClickGuiConfig.Style.values())for(var lang:List.of(UiLanguage.ZH_CN,UiLanguage.EN_US))for(String section:List.of("scoreboard","motionblur")){
            steps.add(()->{OrbHudClient.config.clickGui.style=style;OrbHudClient.config.language=lang;mc.setScreen(new LusScreen(section,null,false,""));});
            steps.add(()->{AbstractSelectionList<?> rows=(AbstractSelectionList<?>)field(mc.screen,"rows");if(style==ClickGuiConfig.Style.DROPDOWN)rows=(AbstractSelectionList<?>)field(((List<?>)field(mc.screen,"windows")).getFirst(),"list");var keys=new HashSet<String>();for(Object row:rows.children())keys.add((String)field(row,"key"));check(keys.contains(section+".enabled"),section+" controls "+style+" "+lang);
                var entry=((List<?>)rows.children()).stream().filter(r->{try{return field(r,"key").equals(section+".enabled");}catch(Exception e){throw new RuntimeException(e);}}).findFirst().orElseThrow();
                var button=(AbstractWidget)((List<?>)field(entry,"widgets")).getFirst();
                boolean before=section.equals("scoreboard")?OrbHudClient.config.scoreboard.enabled:OrbHudClient.config.motionBlur.enabled;
                var event=new net.minecraft.client.input.MouseButtonEvent(button.getX()+button.getWidth()/2d,button.getY()+button.getHeight()/2d,new net.minecraft.client.input.MouseButtonInfo(0,0));
                mc.screen.mouseClicked(event,false);mc.screen.mouseReleased(event);
                check(before!=(section.equals("scoreboard")?OrbHudClient.config.scoreboard.enabled:OrbHudClient.config.motionBlur.enabled),section+" toggle responds "+style+" "+lang);
                shot(section+"-"+style+"-"+lang);});
        }
        steps.add(()->{MotionBlur.reset();target=new TextureTarget("LUS GPU test",16,16,false);RenderSystem.getDevice().createCommandEncoder().clearColorTexture(target.getColorTexture(),0xffff0000);MotionBlur.apply(target,.5f);sample();});
        steps.add(()->{System.out.println("BLUR_SEED "+Integer.toHexString(pixel));check((pixel&0xffffff)==0xff0000,"first frame keeps scene without black smear");MotionBlur.reset();RenderSystem.getDevice().createCommandEncoder().clearColorTexture(target.getColorTexture(),0xffff0000);MotionBlur.apply(target,.5f);RenderSystem.getDevice().createCommandEncoder().clearColorTexture(target.getColorTexture(),0xff0000ff);MotionBlur.apply(target,.5f);sample();});
        steps.add(()->{System.out.println("BLUR_MIX "+Integer.toHexString(pixel));check(Math.abs(((pixel>>16)&255)-128)<=1&&Math.abs((pixel&255)-128)<=1,"GPU blends current blue with previous red at 50 percent");MotionBlur.reset();RenderSystem.getDevice().createCommandEncoder().clearColorTexture(target.getColorTexture(),0xff00ff00);MotionBlur.apply(target,.9f);sample();});
        steps.add(()->{check((pixel&0xffffff)==0x00ff00,"reset discards prior history");target.resize(20,20);RenderSystem.getDevice().createCommandEncoder().clearColorTexture(target.getColorTexture(),0xffff0000);MotionBlur.apply(target,.9f);sample();});
        steps.add(()->{check((pixel&0xffffff)==0xff0000,"resize seeds a fresh history");MotionBlur.reset();target.destroyBuffers();});
        steps.add(()->mc.createWorldOpenFlows().createFreshLevel("lus-visual-"+System.currentTimeMillis(),
            new net.minecraft.world.level.LevelSettings("LUS visual fixture",net.minecraft.world.level.GameType.CREATIVE,new net.minecraft.world.level.LevelSettings.DifficultySettings(net.minecraft.world.Difficulty.PEACEFUL,false,false),true,net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
            new net.minecraft.world.level.levelgen.WorldOptions(1,false,false),net.minecraft.world.level.levelgen.presets.WorldPresets::createFlatWorldDimensions,new net.minecraft.client.gui.screens.TitleScreen()));
        waitUntil(()->mc.level!=null&&mc.player!=null&&mc.screen==null&&mc.getOverlay()==null);
        steps.add(()->{
            var board=mc.level.getScoreboard();objective=board.addObjective("lus_fixture",net.minecraft.world.scores.criteria.ObjectiveCriteria.DUMMY,Component.literal("SKYBLOCK"),net.minecraft.world.scores.criteria.ObjectiveCriteria.RenderType.INTEGER,false,net.minecraft.network.chat.numbers.BlankFormat.INSTANCE);
            String[] lines={"10/15/26 m127DA"," ","Late Spring 27th","11:40am","Your Island","  ","Purse: 1,224,919.007","Bits: 4,981","   ","www.hypixel.net"};
            for(int i=0;i<lines.length;i++){var score=board.getOrCreatePlayerScore(net.minecraft.world.scores.ScoreHolder.forNameOnly("lus_row_"+i),objective);score.set(lines.length-i);score.display(Component.literal(lines[i]));}
            board.setDisplayObjective(net.minecraft.world.scores.DisplaySlot.SIDEBAR,objective);
            var config=OrbHudClient.config.scoreboard;config.enabled=true;config.hideDate=true;config.hideServerId=true;config.replaceIp=true;config.serverIp="Lunaciia's Useless Stuffs";
            var state=new net.minecraft.client.renderer.state.gui.GuiRenderState();var g=new GuiGraphicsExtractor(mc,state,0,0);
            var method=net.minecraft.client.gui.Gui.class.getDeclaredMethod("displayScoreboardSidebar",GuiGraphicsExtractor.class,net.minecraft.world.scores.Objective.class);method.setAccessible(true);method.invoke(mc.gui,g,objective);
            var texts=new ArrayList<String>();state.forEachText(t->{var b=new StringBuilder();t.text.accept((i,style,cp)->{b.appendCodePoint(cp);return true;});texts.add(b.toString());});
            check(texts.stream().noneMatch(t->t.contains("10/15/26")||t.contains("m127DA")||t.contains("www.hypixel.net")),"sidebar mixin filters date/id and original footer");
            check(texts.contains(config.serverIp)&&texts.contains("Purse: 1,224,919.007"),"sidebar mixin retains stats and renders replacement");
            check(board.listPlayerScores(objective).stream().anyMatch(e->e.ownerName().getString().equals("10/15/26 m127DA")),"server scoreboard data remains unchanged");
            config.enabled=false;check(ScoreboardDisplay.rows(objective,config).size()==10,"disabling restores all original rows");config.enabled=true;
            OrbHudClient.config.motionBlur.enabled=true;
        });
        steps.add(()->{shot("world-scoreboard-blur");check(staticField(MotionBlur.class,"history")!=null&&(boolean)staticField(MotionBlur.class,"seeded"),"world render hook accumulates blur before HUD");mc.setScreen(new LusScreen("motionblur",null,false,""));});
        steps.add(()->{check(staticField(MotionBlur.class,"history")==null,"opening GUI releases world history");mc.setScreen(null);});
        steps.add(()->{check(staticField(MotionBlur.class,"history")!=null,"closing GUI starts fresh history");OrbHudClient.config.motionBlur.strength=0;});
        steps.add(()->{check(staticField(MotionBlur.class,"history")==null,"zero strength frees GPU targets");OrbHudClient.config.motionBlur.strength=75;reload=mc.reloadResourcePacks();});
        waitUntil(()->reload.isDone()&&mc.getOverlay()==null);
        steps.add(()->{check(staticField(MotionBlur.class,"history")!=null,"motion blur resumes after resource reload");OrbHudClient.config.motionBlur.enabled=false;});
        steps.add(()->{check(staticField(MotionBlur.class,"history")==null,"disabling module frees GPU targets");mc.disconnectFromWorld(Component.empty());});
        steps.add(()->{check(staticField(MotionBlur.class,"history")==null,"disconnect has no retained history");Files.writeString(out.resolve("result.txt"),"PASS "+checks);System.out.println("LUS_VISUAL_SMOKE_COMPLETE checks="+checks);mc.stop();});
        ClientTickEvents.END_CLIENT_TICK.register(client->{mc=client;if(mc.getOverlay()!=null||++ticks%12!=0)return;try{if(!steps.isEmpty())steps.remove().run();}catch(Throwable e){System.err.println("LUS_VISUAL_SMOKE_FAILED");e.printStackTrace();mc.stop();}});
    }
    static final class HudScreen extends Screen{
        HudScreen(){super(Component.literal("HUD scale fixture"));}
        @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){g.fill(0,0,width,height,0xff101014);OrbRenderer.render(g,true);}
    }
}
