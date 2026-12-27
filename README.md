# Lunaciia's Useless Stuffs

注意此项目是纯正的AI SLOP，谨慎使用！

面向 Minecraft 26.3 (Fabric) 的 Hypixel SkyBlock 辅助模组，在编译期拆分 `Cheat` 与 `Legit` 双版本。

| 功能 | Cheat | Legit |
|---|---|---|
| 更好的快捷栏 / Better Hotbar（分页与折叠分类布局） | 支持 | 支持 |
| 组件位置编辑 / HUD Editor | 支持 | 支持 |
| 背包、盔甲、Equipment 与 Pet 显示 / Inventory HUD | 支持 | 支持 |
| Pet 成长 HUD / Pet Growth HUD | 支持 | 支持 |
| 聊天历史 / Chat History（含稀有掉落自动星标） | 支持 | 支持 |
| 物品百科 / Item list（联动行情、库存数量与 Shard 合成配方/Crocodile/买单切换） | 支持 | 支持 |
| 物品外观自定义 / Item Customize（`/luscustomize` / `/lusrename`，含 `.bbmodel` 3D 武器模型与骨骼动画） | 支持 | 支持 |
| 更好的输入 / Better Input 2.0（全场景木牌快捷按钮、Bazaar 64/160/1024、Bank Keep 1B） | 支持 | 支持 |
| 储物覆盖界面 / Storage Overlay（含估值与高价值高亮） | 支持 | 支持 |
| 背包快捷按钮 / Inventory Buttons（文件夹悬停展开与分享码） | 支持 | 支持 |
| 背包搜索与快速计算 / Inventory Search | 支持 | 支持 |
| 狼猎手帮手 / Wolf Slayer Helper | 支持 | 支持 |
| Hoppity 彩蛋定位 / Hoppity Eggs | 支持，含预设与射线 | 支持，仅无遮挡实蛋 |
| 左键 / 右键连点器 / Left / Right AutoClicker | 支持 | 不包含 |
| 自动钓鱼 / AutoFish（含收竿后动作编辑器） | 支持 | 不包含 |
| 自动附魔桌 / AutoExperiments（分页与折叠分类布局） | 支持 | 不包含 |
| 自定义高亮 / Custom ESP（含 mobtype、模板与分享码） | 支持，可选穿墙 | 支持，不提供穿墙 |
| 快捷 Leap / Quick Leap | 支持 | 不包含 |
| 自动关箱 / Auto Close Chest（含稀有物品 Title 与音效提示） | 支持 | 不包含 |
| 钓鱼热点显示 / Fishing Hotspots | 支持 | 支持 |
| 水晶洞窟辅助 / Crystal Hollows Helper（含发现汇总 HUD） | 支持 | 不包含 |
| Mineshaft 尸体定位 / Mineshaft Corpses | 支持，含最短巡航连线 | 目标进入视野且无遮挡才报告 |
| 界面优化 / Optimizations | 支持 | 支持 |
| 计分板 / Scoreboard | 隐藏日期、服务器 ID，修改服务器 IP | 隐藏日期、服务器 ID，修改服务器 IP |
| 动态模糊 / Motion Blur | 支持 | 支持 |
| ClickGUI | 支持 | 支持 |
| 温室模拟 / Greenhouse（种植编辑器、本地预设、投影） | 支持 | 支持 |

## 文档

- [容器功能说明](docs/CONTAINER_FEATURES.md)
- [温室说明](docs/GREENHOUSE.md)
- [美术资源说明](docs/ARTWORK.md)
- [性能说明](docs/PERFORMANCE.txt)
- [参考与致谢](docs/REFERENCES.md)
- [SkyDiao 移植说明](docs/SKYDIAO_PORT.md)
- [验证记录](docs/VALIDATION.md)

## 构建与测试（需要 JDK 25）

```powershell
# Cheat 版本
.\gradlew.bat test build -Pedition=cheat --no-daemon

# Legit 版本
.\gradlew.bat test build -Pedition=legit --no-daemon
```

构建产物位于 `build\cheat\libs\` 与 `build\legit\libs\`。
