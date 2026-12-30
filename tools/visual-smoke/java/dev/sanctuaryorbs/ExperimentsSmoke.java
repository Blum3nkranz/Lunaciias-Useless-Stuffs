package dev.sanctuaryorbs;

import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import dev.sanctuaryorbs.core.OrbConfig;
// #if CHEAT
import dev.sanctuaryorbs.automation.AutoClickSchedule;
import dev.sanctuaryorbs.automation.AutoClicker;
import dev.sanctuaryorbs.automation.AutoExperiments;
import dev.sanctuaryorbs.automation.ExperimentRewards;
import dev.sanctuaryorbs.automation.RareRewardScreen;
import dev.sanctuaryorbs.automation.SequenceExperiment;
import dev.sanctuaryorbs.automation.SuperpairsHandler;
// #endif

/** Synthetic native menu integration. These are not captures of a Hypixel session. */
public final class ExperimentsSmoke {
    static ItemStack named(Item item,String name,String...lore){var s=new ItemStack(item);s.set(DataComponents.CUSTOM_NAME,Component.literal(name));s.set(DataComponents.LORE,new ItemLore(Arrays.stream(lore).<Component>map(Component::literal).toList()));return s;}
    public static void run(VisualSmoke s)throws Exception{
        var old=s.mc.gameMode;var spy=new ContainerSmoke.InputSpy(s);s.mc.gameMode=spy;
        try{
            replaySecondCard(s,spy);replayMatchedPair(s,spy);instantFindPriority(s,spy);spy.clicks=0;
            OrbHudClient.config=new OrbConfig();var config=OrbHudClient.config.experiments;config.enabled=true;
            var menu=ChestMenu.sixRows(93,s.mc.player.getInventory());s.mc.player.containerMenu=menu;
            var slots=new ArrayList<Integer>();for(int row=1;row<=4;row++)for(int col=1;col<=7;col++){int slot=row*9+col;slots.add(slot);menu.getSlot(slot).set(named(Items.STAINED_GLASS_PANE.white(),"Click any button!"));}
            menu.getSlot(4).set(named(Items.DIAMOND,"Remaining Clicks: 30"));menu.getSlot(49).set(named(Items.CLOCK,"Timer: 60"));
            s.mc.gui.setScreen(new ContainerScreen(menu,s.mc.player.getInventory(),Component.literal("Superpairs (Metaphysical)")));
            AutoExperiments.screenChanged();var observe=AutoExperiments.class.getDeclaredMethod("observe",long.class);observe.setAccessible(true);observe.invoke(null,1000L);
            var handler=(SuperpairsHandler)VisualSmoke.staticField(AutoExperiments.class,"pairs");s.check(handler.cards().size()==28,"native covered labels discover exact Superpairs board");
            var ultra=named(Items.ENCHANTED_BOOK,"Enchanted Book","§5ULTRA-RARE BOOK!","Protection VII");
            var rare=named(Items.ENCHANTED_BOOK,"Enchanted Book","§bRARE BOOK!","Protection VI");
            var bottle=named(Items.EXPERIENCE_BOTTLE,"Titanic Experience Bottle");
            s.check(ExperimentRewards.reward(ultra).tier()==SuperpairsHandler.Tier.ULTRA_RARE,"native lore recognizes ultra rare hyphen marker");
            s.check(!ExperimentRewards.reward(ultra).identity().equals(ExperimentRewards.reward(rare).identity()),"native book lore keeps enchant levels separate");
            s.check(ExperimentRewards.reward(rare).name().contains("vi"),"rare picker label exposes actual enchant level");
            rare.setCount(6);var counted=ExperimentRewards.reward(rare);
            s.check(RareRewardScreen.displayName(counted.name()).equals("protection vi"),"rare whitelist omits quantity while retaining enchantment level");
            s.check(counted.identity().endsWith(":6"),"rare display formatting does not change matching quantity or saved identity");
            rare.setCount(1);
            s.check(ExperimentRewards.reward(bottle).kind()==SuperpairsHandler.RewardKind.BOTTLE,"native XP bottle name classification");
            menu.getSlot(10).set(ultra);menu.getSlot(11).set(rare);observe.invoke(null,1100L);
            menu.getSlot(10).set(named(Items.STAINED_GLASS_PANE.white(),"Click any button!"));menu.getSlot(11).set(named(Items.STAINED_GLASS_PANE.white(),"Click any button!"));observe.invoke(null,1200L);
            s.check(handler.cards().stream().filter(c->c.state()==SuperpairsHandler.State.HIDDEN_KNOWN).count()==2,"actual ItemStack cover update retains memory");
            s.check(!AutoExperiments.rareRewards().isEmpty(),"rare selector obtains observed exact identities");
            var startFocus=s.mc.getWindow().getClass().getDeclaredField("focused");startFocus.setAccessible(true);boolean initialFocus=startFocus.getBoolean(s.mc.getWindow());
            try{startFocus.setBoolean(s.mc.getWindow(),true);var dirty=AutoExperiments.class.getDeclaredField("dirty");dirty.setAccessible(true);dirty.setBoolean(null,false);
                AutoExperiments.tick();s.check(spy.clicks==1&&handler.running(),"Superpairs automatically starts without memory-only mode or a start key");
                AutoExperiments.manualSlot(12,0,net.minecraft.world.inventory.ContainerInput.PICKUP);s.check(!handler.running(),"manual operation cancels automation immediately");
                AutoExperiments.tick();s.check(!handler.running()&&spy.clicks==1,"manual pause cannot be automatically rearmed on the next tick");
            }finally{startFocus.setBoolean(s.mc.getWindow(),initialFocus);}
            menu.getSlot(12).set(named(Items.BLAZE_POWDER,"Unrecognized server effect"));observe.invoke(null,1300L);
            AutoExperiments.reset();s.check(handler.cards().isEmpty(),"exit discards all game memory");
            var lapisPowerup=named(Items.LAPIS_BLOCK,"+479,095 XP"," +1 Click","Instant powerup!");lapisPowerup.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);
            s.check(ExperimentRewards.powerup(lapisPowerup)&&ExperimentRewards.reward(lapisPowerup)==null,"lore-tagged instant XP powerup is recognized as POWERUP");
            var powerHandler=new SuperpairsHandler(bound->0);
            powerHandler.observe(List.of(new SuperpairsHandler.Observation(10,SuperpairsHandler.Kind.POWERUP,null,"+479,095 XP|1|[ +1 Click, Instant powerup!]"),new SuperpairsHandler.Observation(11,SuperpairsHandler.Kind.REWARD,counted,"Enchanted Book|1|[]"),new SuperpairsHandler.Observation(12,SuperpairsHandler.Kind.BACK,null,"Click a second button!")),3,false,SuperpairsHandler.Turn.SECOND,1210L);
            powerHandler.start();
            s.check(powerHandler.running()&&powerHandler.cards().stream().anyMatch(c->c.slot()==10&&c.state()==SuperpairsHandler.State.MATCHED)&&powerHandler.next(1500L,200)==12,"instant powerup does not stall flipping the next unknown slot");
            var rareScreen=new RareRewardScreen(null);s.mc.gui.setScreen(rareScreen);
            var rareSearch=(net.minecraft.client.gui.components.EditBox)VisualSmoke.field(rareScreen,"search");
            rareSearch.setValue("Power VI");rareScreen.addCustom();
            s.check(config.rareRewards.contains("custom:power 6")&&"Power VI".equals(config.rareCatalog.get("custom:power 6")),"manual rare whitelist entry saves normalized custom key");
            var power6Book=ExperimentRewards.reward(named(Items.ENCHANTED_BOOK,"Enchanted Book","Rare Book!","Power VI"));
            s.check(power6Book!=null&&power6Book.priority(Set.copyOf(config.rareRewards))==1,"manual custom rare entry elevates matching Superpairs reward to rare priority");
            var focus=s.mc.getWindow().getClass().getDeclaredField("focused");focus.setAccessible(true);boolean wasFocused=focus.getBoolean(s.mc.getWindow());
            try{
                focus.setBoolean(s.mc.getWindow(),true);
                for(String type:List.of("Chronomatron","Ultrasequencer")){
                    var sequenceMenu=ChestMenu.sixRows(95,s.mc.player.getInventory());s.mc.player.containerMenu=sequenceMenu;
                    s.mc.gui.setScreen(new ContainerScreen(sequenceMenu,s.mc.player.getInventory(),Component.literal(type+" (Metaphysical)")));AutoExperiments.screenChanged();observe.invoke(null,2000L);
                    var sequence=(SequenceExperiment)VisualSmoke.staticField(AutoExperiments.class,"sequence");s.check(sequence.running(),type+" empty opening packet waits without permanent pause");
                    sequenceMenu.getSlot(4).set(named(Items.PAPER,"Round: 1"));sequenceMenu.getSlot(49).set(new ItemStack(Items.GLOWSTONE));
                    sequenceMenu.getSlot(13).set(named(Items.DYED_TERRACOTTA.red(),type.equals("Ultrasequencer")?"1":"Red"));observe.invoke(null,2100L);
                    sequenceMenu.getSlot(49).set(new ItemStack(Items.CLOCK));sequenceMenu.getSlot(13).getItem().set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);if(type.equals("Chronomatron")){sequenceMenu.getSlot(22).set(sequenceMenu.getSlot(13).getItem().copy());}
                    observe.invoke(null,2200L);
                    var dirty=AutoExperiments.class.getDeclaredField("dirty");dirty.setAccessible(true);dirty.setBoolean(null,false);
                    AutoExperiments.updated();long first=(long)VisualSmoke.staticField(AutoExperiments.class,"lastUpdate");AutoExperiments.updated();
                    s.check(first==(long)VisualSmoke.staticField(AutoExperiments.class,"lastUpdate"),type+" continuous timer packets cannot restart coalescing deadline");
                    dirty.setBoolean(null,false);int before=spy.clicks;focus.setBoolean(s.mc.getWindow(),false);AutoExperiments.tick();s.check(spy.clicks==before&&sequence.running(),type+" background focus blocks clicks without permanent manual pause");focus.setBoolean(s.mc.getWindow(),true);AutoExperiments.tick();
                    s.check(spy.clicks==before+1&&spy.slot==13&&spy.action==net.minecraft.world.inventory.ContainerInput.CLONE,type+" automatically sends Odin CLONE to observed first slot");
                    AutoExperiments.tick();s.check(spy.clicks==before+1,type+" waits for server acknowledgement before next operation");
                    AutoExperiments.reset();sequenceMenu.setCarried(ItemStack.EMPTY);
                }
                s.mc.player.containerMenu=menu;s.mc.gui.setScreen(new ContainerScreen(menu,s.mc.player.getInventory(),Component.literal("Superpairs (Metaphysical)")));
                var ac=OrbHudClient.config.leftClicker;ac.enabled=ac.toggleMode=ac.gui=true;
                int clicks=spy.clicks;AutoClicker.tick();s.check(spy.clicks==clicks,"GUI AutoClicker refuses recognized experiment even if automatic experiments are idle");
                s.mc.gui.setScreen(new ContainerScreen(menu,s.mc.player.getInventory(),Component.literal("Ordinary container")));AutoClicker.reset();
                ac.gui=false;AutoClicker.tick();s.check(spy.clicks==clicks,"GUI clicking defaults to disabled");
                var mouse=s.mc.mouseHandler;var xf=mouse.getClass().getDeclaredField("xpos");var yf=mouse.getClass().getDeclaredField("ypos");xf.setAccessible(true);yf.setAccessible(true);double px=xf.getDouble(mouse),py=yf.getDouble(mouse);
                try{
                    var screen=(ContainerScreen)s.mc.gui.screen();var a=(dev.sanctuaryorbs.mixin.AbstractContainerScreenAccessor)screen;var target=menu.getSlot(10);
                    xf.setDouble(mouse,(a.lus$left()+target.x+8)*s.mc.getWindow().getScreenWidth()/(double)screen.width);yf.setDouble(mouse,(a.lus$top()+target.y+8)*s.mc.getWindow().getScreenHeight()/(double)screen.height);
                    ac.gui=true;AutoClicker.reset();AutoClicker.tick();s.check(spy.clicks==clicks+1,"GUI scheduler clicks exactly one valid native container slot");
                    AutoClicker.tick();s.check(spy.clicks==clicks+1,"same scheduling window never emits a second click");
                    s.mc.player.tickCount+=200;ac.minCps=ac.maxCps=20;AutoClicker.tick();s.check(spy.clicks==clicks+2,"ten-second tick gap emits one click without catch-up burst");
                    ac.enabled=false;AutoClicker.tick();s.check(spy.clicks==clicks+2,"disabled button cannot retain pending input");clicks=spy.clicks;ac.enabled=true;
                }finally{xf.setDouble(mouse,px);yf.setDouble(mouse,py);menu.setCarried(ItemStack.EMPTY);}
                s.mc.gui.setScreen(null);s.mc.player.containerMenu=s.mc.player.inventoryMenu;spy.setLocalMode(net.minecraft.world.level.GameType.SURVIVAL);
                var oldHit=s.mc.hitResult;
                try{
                    s.mc.hitResult=net.minecraft.world.phys.BlockHitResult.miss(net.minecraft.world.phys.Vec3.ZERO,net.minecraft.core.Direction.UP,net.minecraft.core.BlockPos.ZERO);
                    ac.enabled=ac.toggleMode=true;AutoClicker.reset();s.mc.player.tickCount++;s.mc.missTime=7;AutoClicker.tick();
                    s.check(s.mc.missTime==10,"left clicker performs an air attack despite previous vanilla miss cooldown");
                    s.mc.player.tickCount++;s.mc.missTime=8;AutoClicker.tick();
                    s.check(s.mc.missTime==10,"next scheduled air click runs at configured rate, not once per miss cooldown");
                    ac.enabled=false;AutoClicker.tick();s.check(s.mc.missTime==10,"disabled clicker leaves vanilla miss cooldown unchanged");
                }finally{s.mc.hitResult=oldHit;s.mc.missTime=0;spy.setLocalMode(net.minecraft.world.level.GameType.CREATIVE);}
                ac.enabled=true;ac.gui=true;focus.setBoolean(s.mc.getWindow(),false);AutoClicker.tick();s.check(spy.clicks==clicks,"focus loss suppresses GUI automation");
                var clocks=(AutoClickSchedule[])VisualSmoke.staticField(AutoClicker.class,"schedules");s.check((int)VisualSmoke.field(clocks[0],"credit")==0&&(int)VisualSmoke.field(clocks[1],"credit")==0&&!(boolean)VisualSmoke.field(clocks[0],"active")&&!(boolean)VisualSmoke.field(clocks[1],"active"),"focus loss drops both button schedules");
                focus.setBoolean(s.mc.getWindow(),true);AutoClickerWhitelistSmoke.run(s,spy);
            }finally{focus.setBoolean(s.mc.getWindow(),wasFocused);AutoClicker.reset();}
        }finally{AutoExperiments.reset();s.mc.gameMode=old;s.mc.gui.setScreen(null);s.mc.player.containerMenu=s.mc.player.inventoryMenu;OrbHudClient.config=new OrbConfig();}
    }
    /** Actual menu observation replay from 2026-10-17, followed by explicit synthetic packet tests. */
    private static void replaySecondCard(VisualSmoke s,ContainerSmoke.InputSpy spy)throws Exception{
        var focus=s.mc.getWindow().getClass().getDeclaredField("focused");focus.setAccessible(true);boolean wasFocus=focus.getBoolean(s.mc.getWindow());
        try(var in=ExperimentsSmoke.class.getResourceAsStream("/experiments/superpairs-second-card.json")){
            focus.setBoolean(s.mc.getWindow(),true);OrbHudClient.config=new OrbConfig();OrbHudClient.config.experiments.enabled=true;
            var menu=ChestMenu.sixRows(92,s.mc.player.getInventory());s.mc.player.containerMenu=menu;
            s.mc.gui.setScreen(new ContainerScreen(menu,s.mc.player.getInventory(),Component.literal("Superpairs (Metaphysical)")));AutoExperiments.screenChanged();
            var frames=com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonArray();
            var observe=AutoExperiments.class.getDeclaredMethod("observe",long.class);observe.setAccessible(true);
            var dirty=AutoExperiments.class.getDeclaredField("dirty");dirty.setAccessible(true);
            var handler=(SuperpairsHandler)VisualSmoke.staticField(AutoExperiments.class,"pairs");
            long now=System.nanoTime()/1_000_000;
            var initial=stacks(frames.get(0).getAsJsonObject());for(int i=0;i<54;i++)menu.getSlot(i).set(initial.get(i).copy());
            s.mc.getConnection().handleContainerContent(new net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket(92,1,initial,ItemStack.EMPTY));
            observe.invoke(null,now);
            // Recorded input follows fixed slots; pin only this fixture's shuffle to replay it.
            var orderField=SuperpairsHandler.class.getDeclaredField("explorationOrder");orderField.setAccessible(true);((List<Integer>)orderField.get(handler)).sort(Integer::compareTo);
            dirty.setBoolean(null,false);AutoExperiments.tick();
            s.check(spy.clicks==1&&spy.slot==10,"captured Superpairs board auto-clicks first unknown card");
            var previous=initial;
            for(int f=1;f<3;f++){
                var next=stacks(frames.get(f).getAsJsonObject());
                for(int i=0;i<54;i++)if(!ItemStack.matches(previous.get(i),next.get(i)))s.mc.getConnection().handleContainerSetSlot(new net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket(92,f+1,i,next.get(i)));
                observe.invoke(null,now+f*300);previous=next;
                if(f==1)s.check(handler.waiting(),"duplicate acknowledgement cannot advance first flip");
            }
            s.check(handler.running()&&!handler.waiting(),"server Click a second button label remains a covered card");
            s.check(handler.next(now+700,200)==11,"actual first-flip response recommends second unknown slot");
            // Use the normal click path with an elapsed schedule, without sleeping the render thread.
            var last=SuperpairsHandler.class.getDeclaredField("lastClick");last.setAccessible(true);last.setLong(handler,System.nanoTime()/1_000_000-500);
            dirty.setBoolean(null,false);AutoExperiments.tick();s.check(spy.clicks==2&&spy.slot==11,"automatic path submits the second flip, not only a recommendation");
            var second=named(Items.DYE.magenta(),"139k Enchanting Exp","Skill Exp Reward");
            s.mc.getConnection().handleContainerSetSlot(new net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket(92,5,11,second));observe.invoke(null,now+800);
            s.check(handler.next(now+900,200)==-1,"two revealed rewards wait for cover or match confirmation");
            // A memory overlay leaves rewards visible, while the actual packets cover them.
            for(int i:List.of(10,11)){
                var cover=named(Items.STAINED_GLASS.cyan(),"Click any button!");
                s.mc.getConnection().handleContainerSetSlot(new net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket(92,6,i,cover));
                menu.getSlot(i).set(i==10?previous.get(10):second);
            }
            observe.invoke(null,now+1000);s.check(handler.cards().stream().filter(c->c.slot()==10||c.slot()==11).allMatch(c->c.state()==SuperpairsHandler.State.HIDDEN_KNOWN),"server cover survives third-party remembered reward replacement");
            s.check(handler.next(now+1100,200)==12,"after server cover automation continues with third unknown card");
            AutoExperiments.screenChanged();s.check(handler.cards().size()==28,"tick screen tracking cannot discard a packet-initialized game");
            var instant=named(Items.STAINED_GLASS.cyan(),"Next button is instantly rewarded!");
            s.check(ExperimentRewards.back(instant)&&ExperimentRewards.instantBack(instant),"captured Instant Find instruction is a covered selectable card");
            AutoExperiments.reset();s.check(VisualSmoke.staticField(AutoExperiments.class,"serverItems")==null,"game exit clears server snapshot together with decision memory");
        }finally{focus.setBoolean(s.mc.getWindow(),wasFocus);AutoExperiments.reset();}
    }
    private static List<ItemStack> stacks(com.google.gson.JsonObject frame){
        var result=new ArrayList<ItemStack>();for(var value:frame.getAsJsonArray("slots")){
            var o=value.getAsJsonObject();var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(o.get("item").getAsString()));
            var lore=new ArrayList<String>();for(var line:o.getAsJsonArray("lore"))lore.add(line.getAsString());
            var stack=named(item,o.get("name").getAsString(),lore.toArray(String[]::new));stack.setCount(o.get("count").getAsInt());stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,o.get("foil").getAsBoolean());result.add(stack);
        }return result;
    }
    private static void replayMatchedPair(VisualSmoke s,ContainerSmoke.InputSpy spy)throws Exception{
        var focus=s.mc.getWindow().getClass().getDeclaredField("focused");focus.setAccessible(true);boolean wasFocus=focus.getBoolean(s.mc.getWindow());
        try(var in=ExperimentsSmoke.class.getResourceAsStream("/experiments/superpairs-matched-pair.json")){
            focus.setBoolean(s.mc.getWindow(),true);OrbHudClient.config=new OrbConfig();OrbHudClient.config.experiments.enabled=true;
            var menu=ChestMenu.sixRows(94,s.mc.player.getInventory());s.mc.player.containerMenu=menu;s.mc.gui.setScreen(new ContainerScreen(menu,s.mc.player.getInventory(),Component.literal("Superpairs (Metaphysical)")));AutoExperiments.screenChanged();
            var handler=(SuperpairsHandler)VisualSmoke.staticField(AutoExperiments.class,"pairs");var observe=AutoExperiments.class.getDeclaredMethod("observe",long.class);observe.setAccessible(true);
            var frames=com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonArray();
            for(var value:frames){var frame=value.getAsJsonObject();AutoExperiments.receivedContent(94,stacks(frame));observe.invoke(null,frame.get("time").getAsLong());}
            s.check(handler.cards().stream().filter(c->c.slot()==13||c.slot()==14).allMatch(c->c.state()==SuperpairsHandler.State.MATCHED),"recorded successful pair is matched by next-turn prompt despite unchanged reward names");
            var dirty=AutoExperiments.class.getDeclaredField("dirty");dirty.setAccessible(true);dirty.setBoolean(null,false);int before=spy.clicks;AutoExperiments.tick();
            s.check(handler.running()&&spy.clicks==before+1&&spy.slot!=13&&spy.slot!=14,"actual automatic path continues with another card after captured successful pair");
            s.check(handler.cards().stream().filter(c->c.slot()==spy.slot).allMatch(c->c.state()==SuperpairsHandler.State.UNKNOWN),"random exploration after the pair selects an unknown card");
        }finally{focus.setBoolean(s.mc.getWindow(),wasFocus);AutoExperiments.reset();}
    }
    private static void instantFindPriority(VisualSmoke s,ContainerSmoke.InputSpy spy)throws Exception{
        var focus=s.mc.getWindow().getClass().getDeclaredField("focused");focus.setAccessible(true);boolean wasFocus=focus.getBoolean(s.mc.getWindow());
        try{
            focus.setBoolean(s.mc.getWindow(),true);OrbHudClient.config=new OrbConfig();OrbHudClient.config.experiments.enabled=true;
            var menu=ChestMenu.sixRows(94,s.mc.player.getInventory());s.mc.player.containerMenu=menu;s.mc.gui.setScreen(new ContainerScreen(menu,s.mc.player.getInventory(),Component.literal("Superpairs (Metaphysical)")));AutoExperiments.screenChanged();
            var items=new ArrayList<ItemStack>();for(int i=0;i<54;i++)items.add(named(Items.STAINED_GLASS_PANE.black(),""));var board=new ArrayList<Integer>();
            for(int row=1;row<=4;row++)for(int col=1;col<=7;col++){int i=row*9+col;board.add(i);items.set(i,named(Items.STAINED_GLASS.cyan(),"Click any button!"));}
            items.set(4,named(Items.BOOKSHELF,"Remaining Clicks: 12"));items.set(49,named(Items.CLOCK,"Timer: 80s"));
            var observe=AutoExperiments.class.getDeclaredMethod("observe",long.class);observe.setAccessible(true);long now=System.nanoTime()/1_000_000;
            AutoExperiments.receivedContent(94,items);observe.invoke(null,now);
            var ultra=named(Items.ENCHANTED_BOOK,"Enchanted Book","ULTRA-RARE BOOK!","Protection VII");var xp=named(Items.DYE.yellow(),"148k Enchanting Exp","Skill Exp Reward");
            items.set(13,ultra);items.set(10,xp);items.set(11,xp);AutoExperiments.receivedContent(94,items);observe.invoke(null,now+10);
            for(int i:board)items.set(i,named(Items.STAINED_GLASS.cyan(),"Next button is instantly rewarded!"));
            items.set(20,named(Items.DIAMOND,"Instant Find"," +1 Click","Powerup for next click!"));AutoExperiments.receivedContent(94,items);observe.invoke(null,now+20);
            var handler=(SuperpairsHandler)VisualSmoke.staticField(AutoExperiments.class,"pairs");var dirty=AutoExperiments.class.getDeclaredField("dirty");dirty.setAccessible(true);dirty.setBoolean(null,false);
            int before=spy.clicks;AutoExperiments.tick();s.check(spy.clicks==before+1&&spy.slot==13,"diamond effect automatically selects known single ultra book before a known XP pair");
            items.set(13,ultra);AutoExperiments.receivedContent(94,items);observe.invoke(null,now+30);dirty.setBoolean(null,false);AutoExperiments.tick();
            s.check(spy.clicks==before+1&&handler.waiting(),"Instant Find first reward packet cannot release another automatic click");
            for(int i:board)if(i!=13&&i!=20)items.set(i,named(Items.STAINED_GLASS.cyan(),"Click any button!"));items.set(22,ultra);AutoExperiments.receivedContent(94,items);observe.invoke(null,now+40);
            s.check(!handler.waiting()&&handler.cards().stream().filter(c->c.slot()==13||c.slot()==22).allMatch(c->c.state()==SuperpairsHandler.State.MATCHED),"separate mate packet completes Instant Find and clears the pending operation");
            var last=SuperpairsHandler.class.getDeclaredField("lastClick");last.setAccessible(true);last.setLong(handler,System.nanoTime()/1_000_000-500);dirty.setBoolean(null,false);AutoExperiments.tick();
            s.check(spy.clicks==before+2&&spy.slot!=13&&spy.slot!=22&&spy.slot!=20,"automation continues after Instant Find without clicking the consumed pair or powerup");
        }finally{focus.setBoolean(s.mc.getWindow(),wasFocus);AutoExperiments.reset();}
    }
}
