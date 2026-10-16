package dev.sanctuaryorbs;

import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;

/** Synthetic native menu integration. These are not captures of a Hypixel session. */
public final class ExperimentsSmoke {
    static ItemStack named(Item item,String name,String...lore){var s=new ItemStack(item);s.set(DataComponents.CUSTOM_NAME,Component.literal(name));s.set(DataComponents.LORE,new ItemLore(Arrays.stream(lore).<Component>map(Component::literal).toList()));return s;}
    public static void run(VisualSmoke s)throws Exception{
        var old=s.mc.gameMode;var spy=new ContainerSmoke.InputSpy(s);s.mc.gameMode=spy;
        try{
            OrbHudClient.config=new OrbConfig();var config=OrbHudClient.config.experiments;config.enabled=true;config.memoryOnly=true;
            var menu=ChestMenu.sixRows(93,s.mc.player.getInventory());s.mc.player.containerMenu=menu;
            var slots=new ArrayList<Integer>();for(int row=1;row<=4;row++)for(int col=1;col<=7;col++){int slot=row*9+col;slots.add(slot);menu.getSlot(slot).set(named(Items.WHITE_STAINED_GLASS_PANE,"Click any button!"));}
            menu.getSlot(4).set(named(Items.DIAMOND,"Remaining Clicks: 30"));menu.getSlot(49).set(named(Items.CLOCK,"Timer: 60"));
            s.mc.setScreen(new ContainerScreen(menu,s.mc.player.getInventory(),Component.literal("Superpairs (Metaphysical)")));
            AutoExperiments.screenChanged();var observe=AutoExperiments.class.getDeclaredMethod("observe",long.class);observe.setAccessible(true);observe.invoke(null,1000L);
            var handler=(SuperpairsHandler)VisualSmoke.staticField(AutoExperiments.class,"pairs");s.check(handler.cards().size()==28,"native covered labels discover exact Superpairs board");
            var ultra=named(Items.ENCHANTED_BOOK,"Enchanted Book","§5ULTRA-RARE BOOK!","Protection VII");
            var rare=named(Items.ENCHANTED_BOOK,"Enchanted Book","§bRARE BOOK!","Protection VI");
            var bottle=named(Items.EXPERIENCE_BOTTLE,"Titanic Experience Bottle");
            s.check(ExperimentRewards.reward(ultra).tier()==SuperpairsHandler.Tier.ULTRA_RARE,"native lore recognizes ultra rare hyphen marker");
            s.check(!ExperimentRewards.reward(ultra).identity().equals(ExperimentRewards.reward(rare).identity()),"native book lore keeps enchant levels separate");
            s.check(ExperimentRewards.reward(rare).name().contains("vi"),"rare picker label exposes actual enchant level");
            s.check(ExperimentRewards.reward(bottle).kind()==SuperpairsHandler.RewardKind.BOTTLE,"native XP bottle name classification");
            menu.getSlot(10).set(ultra);menu.getSlot(11).set(rare);observe.invoke(null,1100L);
            menu.getSlot(10).set(named(Items.WHITE_STAINED_GLASS_PANE,"Click any button!"));menu.getSlot(11).set(named(Items.WHITE_STAINED_GLASS_PANE,"Click any button!"));observe.invoke(null,1200L);
            s.check(handler.cards().stream().filter(c->c.state()==SuperpairsHandler.State.HIDDEN_KNOWN).count()==2,"actual ItemStack cover update retains memory");
            s.check(!AutoExperiments.rareRewards().isEmpty(),"rare selector obtains observed exact identities");
            AutoExperiments.tick(s.mc);s.check(spy.clicks==0,"default memory mode never clicks real screen");
            config.memoryOnly=false;s.check(!handler.running(),"automatic Superpairs still waits for per-game start");
            AutoExperiments.startOrPause();s.check(handler.running(),"explicit game start arms handler");AutoExperiments.manualSlot(12,0,net.minecraft.world.inventory.ContainerInput.PICKUP);s.check(!handler.running(),"manual operation cancels automation immediately");
            menu.getSlot(12).set(named(Items.BLAZE_POWDER,"Unrecognized server effect"));observe.invoke(null,1300L);
            AutoExperiments.reset();s.check(handler.cards().isEmpty(),"exit discards all game memory");
            var focus=s.mc.getWindow().getClass().getDeclaredField("focused");focus.setAccessible(true);boolean wasFocused=focus.getBoolean(s.mc.getWindow());
            try{
                focus.setBoolean(s.mc.getWindow(),true);var ac=OrbHudClient.config.leftClicker;ac.enabled=ac.toggleMode=ac.gui=true;
                int clicks=spy.clicks;AutoClicker.tick(s.mc);s.check(spy.clicks==clicks,"GUI AutoClicker refuses recognized experiment even if automatic experiments are idle");
                s.mc.setScreen(new ContainerScreen(menu,s.mc.player.getInventory(),Component.literal("Ordinary container")));AutoClicker.reset();
                ac.gui=false;AutoClicker.tick(s.mc);s.check(spy.clicks==clicks,"GUI clicking defaults to disabled");
                var mouse=s.mc.mouseHandler;var xf=mouse.getClass().getDeclaredField("xpos");var yf=mouse.getClass().getDeclaredField("ypos");xf.setAccessible(true);yf.setAccessible(true);double px=xf.getDouble(mouse),py=yf.getDouble(mouse);
                try{
                    var screen=(ContainerScreen)s.mc.screen;var a=(dev.sanctuaryorbs.mixin.ContainerAccess)screen;var target=menu.getSlot(10);
                    xf.setDouble(mouse,(a.lus$left()+target.x+8)*s.mc.getWindow().getScreenWidth()/(double)screen.width);yf.setDouble(mouse,(a.lus$top()+target.y+8)*s.mc.getWindow().getScreenHeight()/(double)screen.height);
                    ac.gui=true;AutoClicker.reset();AutoClicker.tick(s.mc);s.check(spy.clicks==clicks+1,"GUI scheduler clicks exactly one valid native container slot");
                    AutoClicker.tick(s.mc);s.check(spy.clicks==clicks+1,"same scheduling window never emits a second click");
                    var due=(long[])VisualSmoke.staticField(AutoClicker.class,"next");due[0]=System.nanoTime()/1_000_000-10000;AutoClicker.tick(s.mc);s.check(spy.clicks==clicks+2,"ten-second overdue schedule emits one click without catch-up burst");
                    ac.enabled=false;due[0]=0;AutoClicker.tick(s.mc);s.check(spy.clicks==clicks+2,"disabled button cannot retain pending input");clicks=spy.clicks;ac.enabled=true;
                }finally{xf.setDouble(mouse,px);yf.setDouble(mouse,py);menu.setCarried(ItemStack.EMPTY);}
                ac.gui=true;focus.setBoolean(s.mc.getWindow(),false);AutoClicker.tick(s.mc);s.check(spy.clicks==clicks,"focus loss suppresses GUI automation");
                var next=(long[])VisualSmoke.staticField(AutoClicker.class,"next");s.check(next[0]==0&&next[1]==0,"focus loss drops both button schedules");
            }finally{focus.setBoolean(s.mc.getWindow(),wasFocused);AutoClicker.reset();}
        }finally{AutoExperiments.reset();s.mc.gameMode=old;s.mc.setScreen(null);s.mc.player.containerMenu=s.mc.player.inventoryMenu;OrbHudClient.config=new OrbConfig();}
    }
}
