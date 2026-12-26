# Shard 合成性价比 API 对接提示词

可直接将下方全文复制给后续开发会话或其他模块，用于在 **Lunaciia's Useless Stuffs (LUS)** 中对接已实现的纯 Java Shard 合成路径与性价比 API。

---

```markdown
请在 LUS（`C:\Users\33550\Documents\ChatGPT\skyblock`，分支 `mc/26.3`，MC 26.3 / Java 25）中对接已完成的纯 Java Shard 合成性价比 API，包名为 `dev.sanctuaryorbs.shards`。

约束：
- 不要重复抓取或自行解析 `fusion-data.json` 与 Bazaar 行情。
- 不要在 `dev.sanctuaryorbs.shards.*` 中引入任何 `net.minecraft.*` 或 `com.mojang.*` 客户端类，确保纯逻辑可被 JUnit 5 无头单测直接验证。
- `dev.sanctuaryorbs.shards` 为 Cheat / Legit 双版本通用代码，不要放入 `gradle/editions.gradle` 的 `cheatFiles`，也不要在共享文案或 `SettingsSearch` 中写入 Legit 禁用词。

## 1. 数据源与依赖

- 内置数据：`src/main/resources/assets/sanctuary_orbs/data/shard-fusion-data.json.gz`（压缩后 369,673 bytes，解压 3,212,808 bytes，包含 **325** 种 Shard、**131,748** 条合成配方）。
- 上游来源：`Campionnn/SkyShards`（MIT License，commit `dee7f05909cc1438b4899408fd5e6c024c192701`），授权见 `licenses/SkyShards-MIT.txt`。
- 行情复用：`dev.sanctuaryorbs.itemlist.MarketPriceService` / `MarketPrices.BazaarEntry`（自动同步 `instaBuy` / `instaSell` / `buyPrice` / `sellPrice` / `buyVolumeWeek` / `sellVolumeWeek`）。

## 2. 运行时门面：`ShardFusionService`

- `ShardFusionService.catalog()` -> `ShardCatalog`（懒加载内置 `shard-fusion-data.json.gz`）
- `ShardFusionService.hasMarketPrices()` -> `boolean`
- `ShardFusionService.marketPriceRevision()` -> `long`（行情版本计数器，适合用作 UI 缓存失效键）
- `ShardFusionService.needsMarketSync()` -> `boolean`（调用任意 API 后 10 分钟内返回 `true`；`ItemListFeature.tick()` 已接入此条件自动保活 `MarketPriceService.tick(true)`，即使关闭物品百科和 Tooltip 价格也能同步）
- `ShardFusionService.solveAll()` -> `ShardFusionSolver.SolveTable`
- `ShardFusionService.solveAll(ShardFusionParams params)` -> `ShardFusionSolver.SolveTable`（内置最多 16 项的 LRU 缓存，键为 `(catalogRevision, MarketPriceService.revision(), params)`）
- `ShardFusionService.cheapestPath(String query)` -> `Optional<ShardFusionSolver.FusionPlan>`
- `ShardFusionService.cheapestPath(String query, int quantity)` -> `Optional<ShardFusionSolver.FusionPlan>`
- `ShardFusionService.cheapestPath(String query, int quantity, ShardFusionParams params)` -> `Optional<ShardFusionSolver.FusionPlan>`
- `ShardFusionService.alternatives(String query, int limit, ShardFusionParams params)` -> `List<ShardFusionSolver.AlternativeRoute>`
- `ShardFusionService.topFlips(int limit, double minWeeklyVolume, ShardFusionParams params)` -> `List<ShardFusionSolver.ShardFlipOpportunity>`
- `ShardFusionService.refreshCatalogAsync()` -> `CompletableFuture<ShardCatalog>`（异步刷新远端 `fusion-data.json`，失败保留旧目录）

`query` 自动兼容以下格式：
1. Shard 代码（如 `"L33"`，大小写不敏感）
2. Bazaar 内部 ID（如 `"SHARD_APEX_DRAGON"`）
3. 英文名（如 `"Apex Dragon"` 或 `"Apex Dragon Shard"`）
4. 前缀/包含模糊匹配

如果调用方持有的是 NEU ID（如 `"ATTRIBUTE_SHARD_..."`），请先使用：
`ShardFusionService.catalog().findByNeuId(neuId, neuData)`。

## 3. 参数构造：`ShardFusionParams`

### `ShardFusionParams.PriceMode`
- `INSTANT_BUY`（默认买入模式）：读 `instaBuy`，若 `<= 0` 回退 `buyPrice`
- `BUY_ORDER`：读 `instaSell`，若 `<= 0` 回退 `sellPrice`
- `SELL_OFFER`（默认卖出模式）：读 `instaBuy`，若 `<= 0` 回退 `buyPrice`
- `INSTANT_SELL`：读 `instaSell`，若 `<= 0` 回退 `sellPrice`

### 默认值 `ShardFusionParams.DEFAULT`
- `buyMode = PriceMode.INSTANT_BUY`
- `sellMode = PriceMode.SELL_OFFER`
- `crocodileLevel = 0`（范围 `0..10`，Reptile 配方期望产出 `outputQuantity * (1 + 0.02 * lvl)`）
- `craftPenaltyCoins = 0.0`（每次合成的额外时间/机会成本折价）
- `bazaarTaxRate = 0.0125`（范围 `0..0.5`）
- `excludeChameleon = false`（为 `true` 时排除 `L4` / `SHARD_CHAMELEON`）
- `customPrices = Map.of()`
- `recipeOverrides = Map.of()`

### Builder 方法
```java
var params = ShardFusionParams.builder()
    .buyMode(ShardFusionParams.PriceMode.BUY_ORDER)
    .sellMode(ShardFusionParams.PriceMode.SELL_OFFER)
    .crocodileLevel(10)
    .craftPenaltyCoins(0.0)
    .bazaarTaxRate(0.0125)
    .excludeChameleon(false)
    .customPrice("SHARD_CHAMELEON", 500_000.0) // 支持 shard id 或 internalId
    .recipeOverride("L33", null)              // null 表示强制直购；也可传入指定 FusionRecipe
    .build();
```
支持 `.toBuilder()` 与完整 `equals` / `hashCode`（可直接作为缓存键）。

## 4. 核心数据模型（全部不可变）

### `ShardDefinition`
```java
record ShardDefinition(
    String id,         // e.g. "L33"
    String name,       // e.g. "Apex Dragon"
    String family,     // e.g. "Dragon" / "Reptile"
    String type,
    String rarity,
    int fuseAmount,
    String internalId  // e.g. "SHARD_APEX_DRAGON"
) {
    boolean isReptile();
}
```

### `FusionRecipe`
```java
record FusionRecipe(
    String outputId,
    String input1,
    String input2,
    int outputQuantity,
    boolean reptile
) {
    double effectiveOutput(double crocodileMultiplier);
    boolean sameRecipe(FusionRecipe other);
}
```

### `ShardFusionSolver` 核心返回结构
- `SolveTable`
  - `catalog()`, `prices()`, `params()`
  - `double minUnitCost(String shardId)`
  - `Optional<FusionRecipe> bestChoice(String shardId)`
  - `double directUnitCost(String shardId)`
  - `List<List<String>> cycles()`
  - `boolean isCraftCheaper(String shardId)`
- `FusionPlan`
  ```java
  record FusionPlan(
      ShardDefinition target,
      int requestedQuantity,
      double producedQuantity,
      double unitCost,
      double totalCost,
      double directMarketUnitPrice,
      double directMarketTotalPrice,
      double savingsCoins,
      double savingsPercent,
      int totalFusions,
      double craftPenaltyTotal,
      boolean direct,
      FusionNode tree,
      List<ShoppingItem> shoppingList
  )
  ```
- `sealed interface FusionNode permits DirectNode, RecipeNode, CycleNode`（提供 `shard()`, `quantity()`, `totalCost()`）
  - `DirectNode(ShardDefinition shard, int quantity, double unitPrice, double totalPrice)`
  - `RecipeNode(ShardDefinition shard, int quantity, int craftsNeeded, FusionRecipe recipe, FusionNode input1, FusionNode input2, double unitCost, double totalCost)`
  - `CycleStep(ShardDefinition outputShard, FusionRecipe recipe)`
  - `CycleNode(ShardDefinition shard, int quantity, int craftsNeeded, double multiplier, List<CycleStep> steps, FusionNode entryTree, List<FusionNode> externalInputs, double unitCost, double totalCost)`
- `ShoppingItem(ShardDefinition shard, int quantity, double unitPrice, double totalPrice)`
- `AlternativeRoute(FusionRecipe recipe, boolean direct, boolean optimal, double unitCost, double savingsVsDirectCoins, double savingsVsDirectPercent)`（`direct == true` 时 `recipe == null`）
- `ShardFlipOpportunity(ShardDefinition shard, double craftUnitCost, double grossSellPrice, double netSellPrice, double profitPerUnit, double profitPerFusion, double roiPercent, double weeklyBuyVolume, double weeklySellVolume, FusionPlan plan)`

## 5. 底层直调工具类

- `ShardCatalog`：`loadBundled()`、`parse(InputStream)`、`parseJson(JsonObject)`、`shard(id)`、`find(query)`、`findByNeuId(neuId, neuData)`、`recipesFor(shardId)`、`dependentsOf(shardId)`、`allShards()`、`shardCount()`、`recipeCount()`。
- `ShardPriceAdapter`：`buyUnitPrice(...)`、`sellUnitPrice(...)`、`weeklyBuyVolume(...)`、`weeklySellVolume(...)`、`isChameleon(shard)`。
- `ShardFusionSolver`：`snapToInteger(double)`、`craftsForQuantity(double, double)`、`solveAll(catalog, prices, params)`、`plan(table, shardId, quantity)`、`alternatives(table, shardId, limit)`、`topFlips(table, limit, minWeeklyVolume)`。

## 6. 推荐调用示例

```java
import dev.sanctuaryorbs.shards.*;

var params = ShardFusionParams.builder()
    .buyMode(ShardFusionParams.PriceMode.BUY_ORDER)
    .sellMode(ShardFusionParams.PriceMode.SELL_OFFER)
    .crocodileLevel(10)
    .bazaarTaxRate(0.0125)
    .build();

if (!ShardFusionService.hasMarketPrices()) {
    // 触发 needsMarketSync() 保活窗口，等待下一轮 Bazaar 同步后再计算
    ShardFusionService.solveAll(params);
    return;
}

ShardFusionService.cheapestPath("Apex Dragon", 1, params).ifPresent(plan -> {
    double unitCost = plan.unitCost();
    double marketPrice = plan.directMarketUnitPrice();
    double savePct = plan.savingsPercent();
    var shopping = plan.shoppingList();

    switch (plan.tree()) {
        case ShardFusionSolver.DirectNode direct -> { /* 直接购买 */ }
        case ShardFusionSolver.RecipeNode recipe -> { /* 递归展开 recipe.input1() / input2() */ }
        case ShardFusionSolver.CycleNode cycle -> { /* 展示循环 steps 与 externalInputs */ }
    }
});

// 扣税利润与流动性过滤后的套利榜单（例如周成交量 >= 50）
List<ShardFusionSolver.ShardFlipOpportunity> flips =
    ShardFusionService.topFlips(10, 50.0, params);

// 查询某个 Shard 的前 5 种备选路径（含直购对比）
List<ShardFusionSolver.AlternativeRoute> alts =
    ShardFusionService.alternatives("L33", 5, params);
```

## 7. 性能、线程与测试注意事项

- **行情未就绪**：首次启动尚未拉取 Bazaar 时 `hasMarketPrices()` 为 `false`，UI 应展示“行情加载中”，并监听 `marketPriceRevision()` 变化后重新读取。
- **渲染缓存**：不要在每帧 `render` 里调用 `topFlips(...)` 或 `alternatives(...)`；请以 `(ShardFusionService.marketPriceRevision(), params)` 为键缓存展示数据。
- **无头单测**：直接使用 `ShardCatalog.loadBundled()` 搭配手动构造的 `MarketPrices` 实例调用 `ShardFusionSolver.solveAll(...)`，可参照 `src/test/java/dev/sanctuaryorbs/shards/ShardFusionSolverTest.java`。
```
