"""Maintain the three helper pages' bilingual labels without replacing older settings."""
import json
from pathlib import Path
root = Path(__file__).resolve().parents[1]
pairs = {
 'adventure.notice':('LUS · Notice','LUS · 提示'),
 'adventure.disabled':('Disabled','已关闭'),
 'adventure.wrong_area':('Waiting for matching server location','等待服务器确认所在地图'),
 'fishing.title':('Fishing Helpers','钓鱼辅助'), 'fishing.enabled':('Fishing Helpers','钓鱼辅助'),
 'fishing.binding':('Toggle key','开关快捷键'), 'fishing.auto':('Auto reel and recast','自动收杆和重新抛竿'),
 'fishing.status':('Fishing status','钓鱼状态'),
 'fishing.reel_delay':('Minimum time before reeling','抛竿后的最短收杆间隔'),
 'fishing.recast_delay':('Additional recast delay','重新抛竿额外延迟'),
 'fishing.hotspots':('Show HOTSPOT','显示 HOTSPOT'), 'fishing.hotspot_color':('HOTSPOT color','HOTSPOT 颜色'),
 'fishing.big_mobs':('Highlight large sea creatures','高亮大型海怪'),
 'fishing.big_alerts':('Large sea creature alerts','大型海怪提示'), 'fishing.big_color':('Sea creature color','海怪颜色'),
 'fishing.lotus_jumpers':('Lotus Atoll Jumper highlights','Lotus Atoll Jumper 高亮'),
 'fishing.jumper_color':('Jumper color','Jumper 颜色'),
 'fishing.jump':('Optional jumping','自动跳跃'), 'fishing.move':('Optional sideways movement','自动左右移动'),
 'fishing.rotate':('Optional small turns','自动小幅转向'), 'fishing.lotus_keep_jump':('Keep jumping in Lotus Atoll','在 Lotus Atoll 保持跳跃'),
 'fishing.paused':('Paused · cast manually to resume','已暂停 · 手动重新抛竿后恢复'),
 'fishing.phase.observing':('Waiting for a fresh cast / bite signal','等待新的抛竿或咬钩信号'),
 'fishing.phase.reel_pending':('Waiting to reel','等待收杆'), 'fishing.phase.wait_removal':('Waiting for bobber removal','等待服务器收回鱼漂'),
 'fishing.phase.cast_pending':('Waiting to recast','等待重新抛竿'), 'fishing.phase.wait_hook':('Waiting for new bobber','等待新的鱼漂'),
 'fishing.phase.stopped':('Stopped · cast manually to resume','已急停 · 手动重新抛竿后恢复'),
 'fishing.timeout':('Fishing timed out; cast manually to resume','钓鱼操作超时，请手动重新抛竿'),
 'fishing.ground_stop':('Bobber repeatedly landed on ground; stopped','鱼漂多次落地，已停止操作'),
 'fishing.carrier_stop':('Unresolved hooked entity outside liquid; stopped','液体外的挂钩实体无法确认，已停止操作'),
 'fishing.big_found':('Large sea creature: %s','大型海怪：%s'), 'fishing.hotspot_moved':('HOTSPOT moved or unloaded','HOTSPOT 已移动或不再加载'),
 'hollows.title':('Crystal Hollows','水晶洞窟辅助'), 'hollows.enabled':('Crystal Hollows helpers','水晶洞窟辅助'),
 'hollows.binding':('Toggle key','开关快捷键'), 'hollows.tracers':('Waypoint tracers','地点指引线'),
 'hollows.distance':('Show distance','显示距离'), 'hollows.coordinates':('Show coordinates','显示坐标'),
 'hollows.repeat_lobby':('Repeated lobby alert','重复大厅提示'), 'hollows.rescan':('Restart loaded-chunk search','重新扫描已加载区块'),
 'hollows.revisited':('Visited %s %s minutes ago','%s：约 %s 分钟前来过'), 'hollows.found':('Located: %s','发现：%s'),
 'scan.scanning':('Scanning client-loaded chunks','正在扫描客户端已加载区块'),
 'scan.waiting':('Loaded portion searched · waiting for chunks','已扫描当前区块 · 等待其他区块加载'),
 'scan.not_found':('Search complete · no pattern match in source region','原规则范围扫描完成 · 未匹配'),
 'scan.found':('Located · local waypoint active','已定位 · 本地路标已显示'),
 'corpses.title':('Mineshaft Corpses','Mineshaft 尸体定位'), 'corpses.enabled':('Mineshaft corpse locator','Mineshaft 尸体定位'),
 'corpses.binding':('Toggle key','开关快捷键'), 'corpses.status':('Corpse observations','尸体观察状态'),
 'corpses.tracers':('Corpse tracers','尸体指引线'), 'corpses.distance':('Show distance','显示距离'),
 'corpses.found':('Located: %s','发现：%s'),
 'fishing.position_pause':('Server position changed; cast manually to resume','服务器调整了位置，请手动重新抛竿'),
 'corpses.not_found':('Not observed · unloaded areas remain unknown','尚未发现 · 未加载区域情况未知'),
 'corpses.count':('%s loaded / %s observed; claim status unknown','当前加载 %s / 曾观察 %s · 领取状态未知'),
 'corpses.unknown_state':('Claim: unknown','领取状态未知'), 'corpses.unloaded':('Not currently loaded · last seen location','当前未加载 · 上次观察位置'),
 'corpses.not_observed':('Entity no longer observed · last seen location','实体不再可见 · 上次观察位置'),
 'dropdown.dungeon':('SkyBlock','SkyBlock'),
}
targets={'blue':'Lost Precursor City','purple':'Jungle Temple','yellow':'Khazad-dûm','orange':"Goblin Queen's Den",'green':'Mines of Divan','goblin_king':'Goblin King / King Yolkar','dragon_lair':"Dragon's Lair",'worm_fish_spot':'Worm fishing spot','corleone':'Corleone','fairy_grotto':'Fairy Grotto','bear3':'Bear structure'}
for name,text in targets.items():
    key='hollows.target.'+name
    pairs[key]=(text,{'worm_fish_spot':'虫钓点','bear3':'熊相关结构'}.get(name,text))
    pairs[key+'.enabled']=('Scan '+text,'扫描 '+pairs[key][1])
    pairs[key+'.color']=(text+' color',pairs[key][1]+' 颜色')
    pairs[key+'.status']=(text+' search status',pairs[key][1]+' 扫描状态')
for name in ['lapis','umber','tungsten','vanguard']:
    text=name.title()+' Corpse';key='corpses.type.'+name
    pairs[key]=(text,text);pairs[key+'.enabled']=('Show '+text,'显示 '+text);pairs[key+'.color']=(text+' color',text+' 颜色')
for name in ['fishing','hollows','corpses']:pairs['key.sanctuary_orbs.'+name]=pairs[name+'.title']
for i,lang in enumerate(['en_us','zh_cn']):
    path=root/'src/main/resources/assets/sanctuary_orbs/lang'/f'{lang}.json'
    data=json.loads(path.read_text(encoding='utf-8-sig'))
    data.update({key:value[i] for key,value in pairs.items()})
    path.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
