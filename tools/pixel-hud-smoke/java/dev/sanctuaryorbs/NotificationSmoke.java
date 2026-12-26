package dev.sanctuaryorbs;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import dev.sanctuaryorbs.esp.CustomEsp;
import dev.sanctuaryorbs.esp.EspConfig;
import dev.sanctuaryorbs.hud.NotificationHud;
import dev.sanctuaryorbs.hud.NotificationStack;
import dev.sanctuaryorbs.ui.UiLanguage;
// #if CHEAT
import dev.sanctuaryorbs.mining.HollowsPatterns;
import dev.sanctuaryorbs.mining.HollowsScanner;
// #endif

/** Real client adapters against offline synthetic data. Not part of the runtime mod. */
public final class NotificationSmoke {
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);System.out.println("NOTICE_CHECK "+name);}
    private static NotificationStack stack()throws Exception{var f=NotificationHud.class.getDeclaredField("STACK");f.setAccessible(true);return (NotificationStack)f.get(null);}
    public static int grotto(Minecraft mc){
        var c=OrbHudClient.config;c.language=UiLanguage.ZH_CN;c.hollows.targets.forEach((key,value)->value.enabled=key.equals("FAIRY_GROTTO"));HollowsScanner.reset();
        // First finish an empty loaded chunk, then deliver a real block-update packet.
        for(int i=0;i<100;i++)HollowsScanner.tick();
        check(HollowsScanner.waypoints().isEmpty(),"empty loaded Grotto scan has no invented result");
        mc.getConnection().handleBlockUpdate(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(new BlockPos(600,64,600),Blocks.MAGENTA_STAINED_GLASS_PANE.defaultBlockState()));
        for(int i=0;i<3;i++)mc.level.setBlock(new BlockPos(600+i,64,600),Blocks.MAGENTA_STAINED_GLASS_PANE.defaultBlockState(),3);
        mc.level.setBlock(new BlockPos(603,64,600),Blocks.MAGENTA_STAINED_GLASS.defaultBlockState(),3);
        mc.level.setBlock(new BlockPos(604,64,600),Blocks.PINK_STAINED_GLASS_PANE.defaultBlockState(),3);
        for(int i=0;i<1000;i++){
            HollowsScanner.tick();var current=HollowsScanner.waypoints();
            if(!current.isEmpty()&&current.getFirst().label().contains("：4 ·")&&!current.getFirst().label().contains("统计中"))break;
        }
        var marks=HollowsScanner.waypoints();check(marks.size()==1,"real Grotto adapter finds magenta sample: "+HollowsScanner.status(HollowsPatterns.Type.FAIRY_GROTTO));
        check(marks.getFirst().label().contains("：4 ·"),"Grotto counts three panes plus one full glass block, excluding different-colour panes");
        check(marks.getFirst().label().contains("64")&&(marks.getFirst().label().contains("部分区块未加载")||marks.getFirst().label().contains("范围统计完成")),"count label states scope and actual chunk coverage");
        c.hollows.targets.get("BLUE").enabled=false;check(HollowsScanner.status(HollowsPatterns.Type.BLUE).equals("此目标的扫描未开启"),"individual scan off is explicit");
        c.hollows.enabled=false;check(HollowsScanner.status(HollowsPatterns.Type.BLUE).equals("水晶洞窟辅助未开启"),"master off is explicit");c.hollows.enabled=true;
        mc.player.setYRot(0);mc.player.setXRot(85);return 6;
    }
    public static int esp(Minecraft mc)throws Exception{
        mc.player.setXRot(0);NotificationHud.clear();var c=OrbHudClient.config;c.esp=new EspConfig();c.esp.enabled=true;c.notifications.maxVisible=3;c.notifications.seconds.put("fishing",13);
        for(String text:List.of("Notification sample","Zombie")){var rule=new EspConfig.Rule();rule.name=text.equals("Zombie")?"很长的筛选名称用于验证中英文混排自动换行，保证所有筛选名称和数量都完整显示 Zombie group":text;rule.nameContains=text;c.esp.rules.add(rule);}
        var center=mc.player.position().add(mc.player.getLookAngle().multiply(1,0,1).normalize().scale(5));
        for(int i=0;i<2;i++){var e=new ArmorStand(mc.level,center.x+i,center.y,center.z);e.setId(-29000-i);e.setCustomName(Component.literal("Notification sample Zombie"));mc.level.addEntity(e);}
        CustomEsp.invalidate();for(int i=0;i<5;i++)CustomEsp.tick();
        var frame=stack().frames(System.nanoTime()).getLast();check(frame.pinned()&&frame.body().contains("Notification sample × 2")&&frame.body().contains("Zombie group × 2"),"ESP counts overlapping filters with one stable bottom card");
        NotificationHud.message("fishing","新的普通消息默认 10 秒，可按模块修改；此消息测试 13 秒。 A wrapped notification example.");NotificationHud.show("hollows.title",true);
        var frames=stack().frames(System.nanoTime());check(frames.size()==3&&frames.getLast().pinned(),"two notices coexist above pinned counts");
        long now=System.nanoTime();check(frames.getLast().id()==frame.id(),"count update preserves notification identity");
        check(stack().frames(now+11_000_000_000L).stream().anyMatch(f->!f.pinned()),"module duration keeps message beyond ten seconds");
        // Rebuild real-time cards after advancing only the test stack's lifetime query.
        NotificationHud.clear();CustomEsp.invalidate();for(int i=0;i<5;i++)CustomEsp.tick();
        NotificationHud.message("fishing","新的普通消息支持换行，默认十秒。 New notices appear above the persistent ESP statistics.");NotificationHud.show("hollows.title",true);
        check(NotificationHud.cardWidth(40,550)==154&&NotificationHud.cardWidth(500,550)==220,"short notices stay compact; long notices wrap at 220");
        return 5;
    }
    public static int removeTargets(Minecraft mc)throws Exception{
        for(int i=0;i<2;i++)mc.level.getEntity(-29000-i).setPos(mc.player.getX()+41+i,mc.player.getY(),mc.player.getZ());
        for(int i=0;i<5;i++)CustomEsp.tick();
        var frame=stack().frames(System.nanoTime()).getLast();check(frame.pinned()&&frame.body().isEmpty(),"leaving forty-block range clears old counts immediately during grace");
        for(int i=0;i<2;i++)mc.level.removeEntity(-29000-i,Entity.RemovalReason.DISCARDED);
        return 1;
    }
    public static boolean noPin()throws Exception{return stack().frames(System.nanoTime()).stream().noneMatch(NotificationStack.Frame::pinned);}
    public static int finish(Minecraft mc)throws Exception{
        check(noPin(),"persistent ESP card clears after empty grace");
        OrbHudClient.config.esp.enabled=false;CustomEsp.tick();NotificationHud.clear();return 1;
    }
}
