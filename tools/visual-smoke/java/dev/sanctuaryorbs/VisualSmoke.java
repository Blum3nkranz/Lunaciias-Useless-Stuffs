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
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.hud.NotificationConfig;
import dev.sanctuaryorbs.hud.NotificationHud;
import dev.sanctuaryorbs.hud.NotificationStack;
import dev.sanctuaryorbs.hud.OrbRenderer;
import dev.sanctuaryorbs.ui.ClickGuiConfig;
import dev.sanctuaryorbs.ui.LusScreen;
import dev.sanctuaryorbs.ui.MotionBlur;
import dev.sanctuaryorbs.ui.UiLanguage;
public final class VisualSmoke implements ClientModInitializer {
    interface Action{void run() throws Exception;}
    final ArrayDeque<Action> steps=new ArrayDeque<>();Minecraft mc;int ticks,checks;
    final Path out=Path.of("../screenshots");final Map<String,Integer> ink=new HashMap<>();
    final Map<String,List<Integer>> colors=new HashMap<>();
    TextureTarget target;volatile int pixel;net.minecraft.world.scores.Objective objective;java.util.concurrent.CompletableFuture<Void> reload;
    void check(boolean ok,String label){if(!ok)throw new AssertionError(label);checks++;System.out.println("VISUAL_CHECK "+label);}
    static Object staticField(Class<?> type,String name)throws Exception{var f=type.getDeclaredField(name);f.setAccessible(true);return f.get(null);}
    void waitUntil(java.util.function.BooleanSupplier ready){steps.add(new Action(){public void run(){if(!ready.getAsBoolean())steps.addFirst(this);}});}
    static Object field(Object o,String name)throws Exception{var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    void shot(String name){Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(),image->{try(image){int count=0;for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++)if((image.getPixel(x,y)&0xffffff)==0xffe5dc)count++;ink.put(name,count);image.writeToFile(out.resolve(name+".png"));}catch(Exception e){throw new RuntimeException(e);}});}
    void sample(){Screenshot.takeScreenshot(target,image->{try(image){pixel=image.getPixel(8,8);}});}
    void size(double value){var h=OrbHudClient.config.hudText;h.life=value;h.lifeMax=value;h.mana=value;h.manaMax=value;h.shield=value;h.overflow=value;h.vitality=value;h.vitalityMax=value;h.level=value;h.defense=value;h.reduction=value;}
    @Override public void onInitializeClient(){
        steps.add(()->{Files.createDirectories(out);OrbHudClient.config=new OrbConfig();OrbHudClient.config.animate=false;mc.options.guiScale().set(2);mc.resizeGui();mc.gui.setScreen(new HudScreen());});
        for(double size:new double[]{.5,1,2}){steps.add(()->size(size));steps.add(()->shot("hud-"+size));}
        steps.add(()->{System.out.println("HUD_INK "+ink);check(ink.get("hud-2.0")>ink.get("hud-0.5")*2,"HUD actual glyph pixels grow between 50 and 200 percent");});
        for(var style:ClickGuiConfig.Style.values())for(var lang:List.of(UiLanguage.ZH_CN,UiLanguage.EN_US))for(String section:List.of("scoreboard","motionblur")){
            steps.add(()->{OrbHudClient.config.clickGui.style=style;OrbHudClient.config.language=lang;mc.gui.setScreen(new LusScreen(section,null,false,""));});
            steps.add(()->{AbstractSelectionList<?> rows=(AbstractSelectionList<?>)field(mc.gui.screen(),"rows");if(style==ClickGuiConfig.Style.DROPDOWN)rows=(AbstractSelectionList<?>)field(((List<?>)field(mc.gui.screen(),"windows")).getFirst(),"list");var keys=new HashSet<String>();for(Object row:rows.children())keys.add((String)field(row,"key"));check(keys.contains(section+".enabled"),section+" controls "+style+" "+lang);
                check(keys.stream().noneMatch(k->k.startsWith("notifications.duration.")),"no module duration row "+section+" "+style);
                if(section.equals("scoreboard"))check(keys.contains("scoreboard.replace_title")&&keys.contains("scoreboard.custom_title"),"title controls "+style+" "+lang);
                var entry=((List<?>)rows.children()).stream().filter(r->{try{return field(r,"key").equals(section+".enabled");}catch(Exception e){throw new RuntimeException(e);}}).findFirst().orElseThrow();
                var button=(AbstractWidget)((List<?>)field(entry,"widgets")).getFirst();
                boolean before=section.equals("scoreboard")?OrbHudClient.config.scoreboard.enabled:OrbHudClient.config.motionBlur.enabled;
                var event=new net.minecraft.client.input.MouseButtonEvent(button.getX()+button.getWidth()/2d,button.getY()+button.getHeight()/2d,new net.minecraft.client.input.MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,0));
                mc.gui.screen().mouseClicked(event,false);mc.gui.screen().mouseReleased(event);
                check(before!=(section.equals("scoreboard")?OrbHudClient.config.scoreboard.enabled:OrbHudClient.config.motionBlur.enabled),section+" toggle responds "+style+" "+lang);
                shot(section+"-"+style+"-"+lang);});
        }
        for(var style:ClickGuiConfig.Style.values()){
            steps.add(()->{OrbHudClient.config.clickGui.style=style;mc.gui.setScreen(new LusScreen("clickgui",null,false,"notifications.duration.clickgui"));});
            steps.add(()->{
                AbstractSelectionList<?> rows=(AbstractSelectionList<?>)field(mc.gui.screen(),"rows");if(style==ClickGuiConfig.Style.DROPDOWN)rows=(AbstractSelectionList<?>)field(((List<?>)field(mc.gui.screen(),"windows")).getFirst(),"list");
                var row=((List<?>)rows.children()).stream().filter(r->{try{return field(r,"key").equals("notifications.duration.clickgui");}catch(Exception e){throw new RuntimeException(e);}}).findFirst().orElseThrow();
                var slider=(AbstractWidget)((List<?>)field(row,"widgets")).getFirst();
                var set=AbstractSliderButton.class.getDeclaredMethod("setValue",double.class);set.setAccessible(true);set.invoke(slider,3d/59);
                check(NotificationConfig.MODULES.stream().allMatch(id->OrbHudClient.config.notifications.duration(id)==4),"ClickGUI slider applies four seconds globally "+style);
                NotificationHud.clear();NotificationHud.message("fishing","fixture message");NotificationHud.showNamed("fixture toggle",true);
                long now=System.nanoTime();var stack=(NotificationStack)staticField(NotificationHud.class,"STACK");
                check(stack.frames(now+2_100_000_000L).size()==1,"toggle expires while four second message remains "+style);
                check(stack.frames(now+4_100_000_000L).isEmpty(),"message expires at configured global duration "+style);
                NotificationHud.clear();
            });
        }
        steps.add(()->{MotionBlur.reset();target=new TextureTarget("LUS GPU test",16,16,com.mojang.renderpearl.api.GpuFormat.RGBA8_UNORM,null);RenderSystem.getDevice().createCommandEncoder().clearColorTexture(target.getColorTexture(),new org.joml.Vector4f(1,0,0,1));MotionBlur.apply(target,.5f);sample();});
        steps.add(()->{System.out.println("BLUR_SEED "+Integer.toHexString(pixel));check((pixel&0xffffff)==0xff0000,"first frame keeps scene without black smear");MotionBlur.reset();RenderSystem.getDevice().createCommandEncoder().clearColorTexture(target.getColorTexture(),new org.joml.Vector4f(1,0,0,1));MotionBlur.apply(target,.5f);RenderSystem.getDevice().createCommandEncoder().clearColorTexture(target.getColorTexture(),new org.joml.Vector4f(0,0,1,1));MotionBlur.apply(target,.5f);sample();});
        steps.add(()->{System.out.println("BLUR_MIX "+Integer.toHexString(pixel));check(Math.abs(((pixel>>16)&255)-128)<=1&&Math.abs((pixel&255)-128)<=1,"GPU blends current blue with previous red at 50 percent");MotionBlur.reset();RenderSystem.getDevice().createCommandEncoder().clearColorTexture(target.getColorTexture(),new org.joml.Vector4f(0,1,0,1));MotionBlur.apply(target,.9f);sample();});
        steps.add(()->{check((pixel&0xffffff)==0x00ff00,"reset discards prior history");target.resize(20,20);RenderSystem.getDevice().createCommandEncoder().clearColorTexture(target.getColorTexture(),new org.joml.Vector4f(1,0,0,1));MotionBlur.apply(target,.9f);sample();});
        steps.add(()->{check((pixel&0xffffff)==0xff0000,"resize seeds a fresh history");MotionBlur.reset();target.destroyBuffers();});
        steps.add(()->mc.createWorldOpenFlows().createFreshLevel("lus-visual-"+System.currentTimeMillis(),
            new net.minecraft.world.level.LevelSettings("LUS visual fixture",net.minecraft.world.level.GameType.CREATIVE,new net.minecraft.world.level.LevelSettings.DifficultySettings(net.minecraft.world.Difficulty.PEACEFUL,false,false),true,net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
            new net.minecraft.world.level.levelgen.WorldOptions(1,false,false),net.minecraft.world.level.levelgen.presets.WorldPresets::createTestWorldDimensions,new net.minecraft.client.gui.screens.TitleScreen()));
        waitUntil(()->mc.level!=null&&mc.player!=null&&mc.gui.screen()==null&&mc.gui.overlay()==null);
        steps.add(()->{
            var board=mc.level.getScoreboard();objective=board.addObjective("lus_fixture",net.minecraft.world.scores.criteria.ObjectiveCriteria.DUMMY,Component.literal("§e§lSKY§fBLOCK"),net.minecraft.world.scores.criteria.ObjectiveCriteria.RenderType.INTEGER,false,net.minecraft.network.chat.numbers.BlankFormat.INSTANCE);
            String[] lines={"", "§710/15/26\u00a0§8m127DA"," ","Late Spring 27th","11:40am","Your Island","  ","Purse: 1,224,919.007","Bits: 4,981","   ","§eＷＷＷ．ＨＹＰＩＸＥＬ．ＮＥＴ", ""};
            for(int i=0;i<lines.length;i++){
                // Prefix + invisible entry key + suffix is the network team representation,
                // unlike the prior fixture's direct display-name-only scores.
                String owner="§"+Integer.toHexString(i)+"\u200b";
                var score=board.getOrCreatePlayerScore(net.minecraft.world.scores.ScoreHolder.forNameOnly(owner),objective);score.set(lines.length-i);
                var team=board.addPlayerTeam("lus_team_"+i);int cut=lines[i].length()/2;
                team.setPlayerPrefix(Component.literal(lines[i].substring(0,cut)));team.setPlayerSuffix(Component.literal(lines[i].substring(cut)));
                board.addPlayerToTeam(owner,team);
            }
            board.setDisplayObjective(net.minecraft.world.scores.DisplaySlot.SIDEBAR,objective);
            var config=OrbHudClient.config.scoreboard;config.enabled=true;config.hideDate=true;config.hideServerId=true;config.replaceIp=true;config.serverIp="&dLunaciia &fmcjzy.net";
            config.replaceTitle=true;config.customTitle="&a&lLUS &fTEST";
            var texts=sidebarText();
            check(texts.keySet().stream().noneMatch(t->t.contains("10/15/26")||t.contains("m127DA")||t.contains("ＨＹＰＩＸＥＬ")),"team-based sidebar filters date/id and original footer despite blank outer rows");
            check(texts.containsKey("Lunaciia mcjzy.net")&&texts.containsKey("Purse: 1,224,919.007"),"sidebar retains stats and renders replacement");
            check(texts.containsKey("LUS TEST"),"production sidebar replaces colored title");
            var titleColors=List.copyOf(colors.get("LUS TEST"));
            check(titleColors.getFirst()==0x55ff55&&titleColors.getLast()==0xffffff,"custom title color codes reach actual glyphs");
            check(colors.get("Lunaciia mcjzy.net").getFirst()==0xff55ff&&colors.get("Lunaciia mcjzy.net").getLast()==0xffffff,"footer color codes reach actual glyphs");
            objective.setDisplayName(Component.literal("§c§lS§eK§aY§bB§dLOCK"));
            check(sidebarText().containsKey("LUS TEST"),"animated per-letter title colors still match");
            check(colors.get("LUS TEST").equals(titleColors),"server color updates cannot alter custom title colors");
            config.customTitle="<gradient:#23B3CA:#1EA6D9:#0F8BE0>江中缘</gradient>";
            config.serverIp="<gradient:#23B3CA:#0F8BE0>mcjzy.net</gradient>";sidebarText();
            check(colors.get("江中缘").equals(List.of(0x23b3ca,0x1ea6d9,0x0f8be0)),"reference gradient colors reach Chinese title glyphs");
            check(colors.get("mcjzy.net").getFirst()==0x23b3ca&&colors.get("mcjzy.net").getLast()==0x0f8be0,"gradient reaches footer glyphs");
            check(board.listPlayerScores(objective).size()==12&&objective.getDisplayName().getString().contains("§c"),"server scoreboard data remains unchanged");
            config.hideDate=config.hideServerId=config.replaceIp=config.replaceTitle=false;
            config.enabled=false;var before=sidebarText();config.enabled=true;var after=sidebarText();
            check(before.equals(after),"enabled passthrough retains vanilla row positions");
            config.hideDate=config.hideServerId=config.replaceIp=config.replaceTitle=true;
            OrbHudClient.config.motionBlur.enabled=true;
        });
        steps.add(()->{shot("world-scoreboard-blur");check(staticField(MotionBlur.class,"history")!=null&&(boolean)staticField(MotionBlur.class,"seeded"),"world render hook accumulates blur before HUD");mc.gui.setScreen(new LusScreen("motionblur",null,false,""));});
        steps.add(()->{check(staticField(MotionBlur.class,"history")!=null&&!(boolean)staticField(MotionBlur.class,"seeded"),"opening GUI retains buffers and invalidates old history");mc.gui.setScreen(null);});
        steps.add(()->{check(staticField(MotionBlur.class,"history")!=null,"closing GUI starts fresh history");OrbHudClient.config.motionBlur.strength=0;});
        steps.add(()->{check(staticField(MotionBlur.class,"history")==null,"zero strength frees GPU targets");OrbHudClient.config.motionBlur.strength=75;reload=mc.reloadResourcePacks();});
        waitUntil(()->reload.isDone()&&mc.gui.overlay()==null);
        steps.add(()->{check(staticField(MotionBlur.class,"history")!=null,"motion blur resumes after resource reload");OrbHudClient.config.motionBlur.enabled=false;});
        steps.add(()->check(staticField(MotionBlur.class,"history")==null,"disabling module frees GPU targets"));
        HudMoveSmoke.enqueue(this);
        HudMessagesSmoke.enqueue(this);
        OptimizationSmoke.enqueue(this);ContainerSmoke.enqueue(this);InvButtonsSmoke.enqueue(this);PerformanceRevisionSmoke.enqueue(this);
        steps.add(()->mc.disconnectFromWorld(Component.empty()));
        steps.add(()->{check(staticField(MotionBlur.class,"history")==null,"disconnect has no retained history");Files.writeString(out.resolve("result.txt"),"PASS "+checks);System.out.println("LUS_VISUAL_SMOKE_COMPLETE checks="+checks);mc.stop();});
        if(Boolean.getBoolean("lus.smoke.containersOnly")||Boolean.getBoolean("lus.smoke.libraryOnly")||Boolean.getBoolean("lus.smoke.itemListOnly")||Boolean.getBoolean("lus.smoke.startupItemList")){
            steps.clear();
            steps.add(()->{Files.createDirectories(out);OrbHudClient.config=new OrbConfig();mc.options.guiScale().set(2);mc.resizeGui();mc.createWorldOpenFlows().createFreshLevel("lus-containers-"+System.currentTimeMillis(),new net.minecraft.world.level.LevelSettings("LUS container fixture",net.minecraft.world.level.GameType.CREATIVE,new net.minecraft.world.level.LevelSettings.DifficultySettings(net.minecraft.world.Difficulty.PEACEFUL,false,false),true,net.minecraft.world.level.WorldDataConfiguration.DEFAULT),new net.minecraft.world.level.levelgen.WorldOptions(1,false,false),net.minecraft.world.level.levelgen.presets.WorldPresets::createTestWorldDimensions,new net.minecraft.client.gui.screens.TitleScreen());});
            waitUntil(()->mc.level!=null&&mc.player!=null&&mc.gui.screen()==null&&mc.gui.overlay()==null);
            steps.add(()->{var board=mc.level.getScoreboard();var objective=board.addObjective("lus_fixture",net.minecraft.world.scores.criteria.ObjectiveCriteria.DUMMY,Component.literal("SKYBLOCK"),net.minecraft.world.scores.criteria.ObjectiveCriteria.RenderType.INTEGER,false,net.minecraft.network.chat.numbers.BlankFormat.INSTANCE);board.setDisplayObjective(net.minecraft.world.scores.DisplaySlot.SIDEBAR,objective);mc.player.getInventory().setItem(9,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND,12));});
            if(Boolean.getBoolean("lus.smoke.startupItemList")){
                ItemListStartupSmoke.enqueue(this);
            }else if(Boolean.getBoolean("lus.smoke.itemListOnly")){
                ItemListSmoke.enqueue(this);
            }else if(Boolean.getBoolean("lus.smoke.libraryOnly")){
                PetGrowthSmoke.enqueue(this);ChatHistorySmoke.enqueue(this);ItemListSmoke.enqueue(this);DirectFeatureSmoke.enqueue(this);
            }else{ContainerSmoke.enqueue(this);InvButtonsSmoke.enqueue(this);PerformanceRevisionSmoke.enqueue(this);}
            steps.add(()->mc.disconnectFromWorld(Component.empty()));
            steps.add(()->{Files.writeString(out.resolve("container-result.txt"),"PASS "+checks);System.out.println("LUS_VISUAL_SMOKE_COMPLETE checks="+checks);mc.stop();});
        }
        if(Boolean.getBoolean("lus.smoke.greenhouseOnly")){steps.clear();GreenhouseSmoke.enqueue(this);}
        ClientTickEvents.END_CLIENT_TICK.register(client->{mc=client;if(mc.gui.overlay()!=null||++ticks%12!=0)return;try{if(!steps.isEmpty())steps.remove().run();}catch(Throwable e){System.err.println("LUS_VISUAL_SMOKE_FAILED");e.printStackTrace();mc.stop();}});
    }
    static void visitText(net.minecraft.util.FormattedCharSequence seq, net.minecraft.util.FormattedCharSink sink){
        if(seq.getClass().getName().equals("xyz.flirora.caxton.render.Voepfxo$SneakyBoi")){
            try{
                Object caxtonText=seq.getClass().getMethod("caxtonText").invoke(seq);
                for(Object group:(List<?>)caxtonText.getClass().getMethod("runGroups").invoke(caxtonText))
                    group.getClass().getMethod("accept",net.minecraft.util.FormattedCharSink.class).invoke(group,sink);
                return;
            }catch(Exception e){throw new RuntimeException(e);}
        }
        seq.accept(sink);
    }
    Map<String,Integer> sidebarText()throws Exception{
        var state=new net.minecraft.client.renderer.state.gui.GuiRenderState();var g=new GuiGraphicsExtractor(mc,state,0,0);
        var method=net.minecraft.client.gui.Hud.class.getDeclaredMethod("displayScoreboardSidebar",GuiGraphicsExtractor.class,net.minecraft.world.scores.Objective.class);method.setAccessible(true);method.invoke(mc.gui.hud,g,objective);
        var texts=new LinkedHashMap<String,Integer>();colors.clear();state.forEachText(t->{try{var b=new StringBuilder();var glyphColors=new ArrayList<Integer>();visitText((net.minecraft.util.FormattedCharSequence)field(t,"text"),(i,style,cp)->{if(Character.getType(cp)!=Character.FORMAT){b.appendCodePoint(cp);glyphColors.add(style.getColor()==null?0xffffff:style.getColor().getValue());}return true;});texts.put(b.toString(),(int)field(t,"y"));colors.put(b.toString(),glyphColors);}catch(Exception e){throw new RuntimeException(e);}});
        return texts;
    }
    static final class HudScreen extends Screen{
        HudScreen(){super(Component.literal("HUD scale fixture"));}
        @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){g.fill(0,0,width,height,0xff101014);OrbRenderer.render(g,true);}
    }
}
