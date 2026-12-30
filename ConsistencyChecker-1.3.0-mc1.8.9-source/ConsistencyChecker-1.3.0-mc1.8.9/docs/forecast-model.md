# 预测模型与统计口径说明（Minecraft 1.8.9 / Forge）

本文档对应 `dev.submergedparkour.model.StatsCalculator`、`MapState`、`StatsTracker` 和 `dev.submergedparkour.importer.MapImporter`，并说明为什么表格里的数字这样计算。1.2.0 起统计面板可同时保存多张地图；1.3.0 起可编辑导入地图的跳跃并删除导入地图。所有公式不变，但**一张地图就是一个独立统计域**。

## 1. 一次手动输入怎样变成计数

设当前地图的当前存档点有 `n` 跳，编号 `1..n`。一次尝试从第 1 跳开始；到达第 `k` 跳意味着前 `k-1` 跳已经通过。尝试/成功计数、当前 CP、逐跳难度和撤销槽都归属于选中的地图；在下拉栏切换地图只改变 `selectedMapId`，不会清空或混合任何地图的计数。

- 手动记录「死在第 k 跳」：
  - 第 `1..k-1` 跳：`attempts += 1`，`successes += 1`
  - 第 `k` 跳：`attempts += 1`，`successes` 不变
  - 第 `k+1..n` 跳：本次没有到达，不改变
- 手动记录「通关本存档点」：
  - 每一跳：`attempts += 1`，`successes += 1`

因此每跳的 `attempts` 是到达次数（= 该跳被尝试的次数），`successes` 是通过次数，`successes <= attempts`。对第 1 跳来说，如果每次都点击「死于此处」或「已通关」，它的尝试数等于本次存档点尝试总数（误点或漏记除外，模组不做自动校验）。

撤销保存的最近一个动作：

- `DEATH(k)` 逐项减回本次加的尝试与成功。
- `CLEAR` 每跳都减 1。
- 当前地图只保留**一个**撤销槽（`MapState.lastAction`）；再记录一个新动作后，旧动作不能再撤销。切换地图后 Ctrl+Z 只作用于当前地图的最近成绩。
- 重置当前地图的当前存档点时，如撤销槽属于该存档点就清空；其它 CP 和地图不受影响。
- 难度调整是设置，不占用也不改变撤销槽；重置统计时保留难度调整。
- 1.3.0 起，新增/删除跳是结构性编辑：旧 `LastAction` 的跳编号已不再对应编辑后的课程，因此编辑会把当前地图的 `lastAction` 清空；之后需要记录新的成绩才会有可撤销项。

## 2. 四档难度、参考值与玩家调整到十六类

`DifficultyTier` = `NO / EASY / MEDIUM / HARD`（显示为 No / Easy / Medium / Hard），`DifficultyClass` = Strat 实际档 × Turn 实际档（`4 × 4 = 16` 种）。

**参考档位**（`CourseData` 中 `JumpDefinition` 的不可变初始值）使用文本分词，`wad` 等只在作为独立词时命中；这避免把 `no` 误匹配到 `noturn` 等其它词：

- Strat（第 7 列 G）：`wad`/`wdwa`/`wawd` → `MEDIUM`；否则 `no` → `NO`；其余 → `EASY`。
- Turn（第 8 列 H）：`no` → `NO`；`easy`/`free` → `EASY`；其余 → `MEDIUM`；空白格属于「其余」。
- 旧三档名映射：Lowest → No，Medium → Easy，Highest/Higher → Medium。参考档位不会产生 Hard。

内置 Submerged 的参考类别：`NO×NO 12`、`NO×MEDIUM 6`、`EASY×NO 20`、`EASY×MEDIUM 48`、`MEDIUM×NO 9`、`MEDIUM×EASY 1`、`MEDIUM×MEDIUM 26`；其余九类参考计数为 0（含全部 Hard 类）。Hard 只由玩家点击选择。导入的样例 `HPK Microcosms` 为 8 CP、54 跳，参考类别 `NO×NO 6`、`NO×EASY 1`、`NO×MEDIUM 1`、`EASY×NO 9`、`EASY×EASY 1`、`EASY×MEDIUM 25`、`MEDIUM×NO 1`、`MEDIUM×MEDIUM 10`。

**玩家调整**：每个 `JumpStats` 保存生效的 `strafeTier`、`turnTier`；点击格子按 `NO → EASY → MEDIUM → HARD → NO` 循环，立即写盘。`MapState.normalize` 对 1.0.0 旧文件（没有这两个字段）填参考值，已有合法调整则保留。预测时 `StatsCalculator` 汇总和预测都用 `JumpStats.difficultyClass()`（生效档位），不使用 `JumpDefinition.difficultyClass()` 作为当前类别；因此一个格子的调整会立刻改变这一跳及其它同新类别跳跃的预测。重置统计保留这两个字段。

### 地图导入（1.2.0）

`MapImporter.importFile(File)` 用 JDK 的 ZIP + DOM 解析 `.xlsx`（`xl/workbook.xml`、关系文件、`xl/sharedStrings.xml`、第一个 worksheet XML），不依赖第三方库。只读 A（CP）、B（跳跃名）、G（Strat 原始文本）、H（Turn 原始文本）：

- 工作表名经 `mapNameFromSheet` 去掉第一个空格及之前的服务器名，例如 `HPK Microcosms` → `Microcosms`，`LC Realm of Champions` → `Realm of Champions`；无空格则整个标题作为地图名。
- 第 2 行起读数据。A 列数字是 CP 标记，必须从 1 连续；B 列每个非空单元格开启该 CP 下的新跳跃；B 列为空的行只是额外路线说明。文本区分类别前去掉首尾空白，再按与 Submerged 相同的分词规则得到参考档位。参考值只产生 `NO / EASY / MEDIUM`。
- 解析结果构造成 `CourseData` 再放进 `MapState.course`。每张地图有自己的 CP 数、跳数、参考难度和原始标签，所以 1.2.0 不再假设 16 CP / 122 跳 / 名为 Submerged。
- 导入同名地图（不区分大小写）时，`StatsTracker.prepareImport` 只返回一个带 `existing=true` 的预览，不改变状态；界面必须显示 Overwrite / Cancel。只有玩家选 Overwrite 后 `applyImport(preview, true)` 才更新该地图的 `course`，保留 `CP 编号 + 跳编号` 相同位置的记录和自定义难度；新增位置从零计数并使用新参考值，缺失位置丢弃；`currentCheckpoint` 夹到有效范围，失效撤销槽清空。`applyImport(preview, false)` 对已存在的名字抛出 `IllegalStateException`，不能绕过确认。
- 校验失败抛出 `MapImportException`，界面在状态行显示 `Import failed: ...`，不改状态文件。样例 `test_sheet.xlsx` 解析为 Microcosms：8 CP、54 跳；各 CP 跳数 `[5,6,8,7,7,8,10,3]`。

### 地图删除与跳跃编辑（1.3.0）

这些编辑只允许在非 `builtin` 的导入地图上进行；`StatsTracker.deleteSelectedMap`、`deleteJump`、`insertJumpAfter` 对内置 Submerged 都会抛出 `IllegalStateException`。

- **删除地图**：`deleteSelectedMap` 从 `maps` 移除当前导入地图并选择内置 `Submerged`，整张地图的课程、计数和撤销槽一并移除。界面上的 `Delete map` 需要二次确认（`Confirm delete`）；确认期间点击其它按钮、切换地图或 Esc 都会取消。
- **删除某一跳**：`deleteJump(jumpIndex)` 从当前 CP 移除该跳及其 `JumpStats`；后面的跳前移一位并重新编号，保留各自的原计数、参考档位和生效档位。若该 CP 只有一跳则拒绝（每个 CP 至少要有 1 跳）。`lastAction` 清空，`MapState.normalize` 重算 `jumpCount` 并保存。
- **编辑后的排序与统计**：`deleteJump` / `insertJumpAfter` 重建当前 CP 的 `CheckpointDefinition` 和对应 `CheckpointStats`，剩余跳按新顺序复制（`attempts`、`successes`、`strafeTier`、`turnTier` 原样随跳移动）。预测重新计算时，这些跳按它们的新位置参与 `A_j` 乘积；删除的跳不再贡献任何 `S_c/N_c`。
- **新增某一跳后**：`insertJumpAfter(jumpIndex, name)` 在 `jumpIndex` 之后、原下一跳之前插入（对最后一行则追加到 CP 末尾）。名称去首尾空白、内部连续空白合并为一个空格，非空且最多 64 个字符。新 `JumpDefinition` 的参考档位与 `JumpStats` 的生效档位都为 `EASY/EASY`，`strafeRaw`/`turnRaw` 为空，`sourceRow=0`，`attempts=successes=0`。新跳没有自己的观测，不会改变 `S_c/N_c` 的其他记录，但它会增加 CP 长度并参与 `A_j` 的连乘。编辑同样清空 `lastAction`。
- **UI 对应**：导入地图的每行在 `#` 左侧显示 `X`（删除）和其右侧的 `+`（在该行后新增），表头 `Edit`；新增时先弹出带 `GuiTextField` 的命名窗口（`Add jump` / `Cancel`，Enter/Esc 可用）。内置地图不生成这些按钮，`Delete map` 禁用。
- **滚动**：当前 CP 超过 15 跳（或窗口过小放不下）时，`StatsScreen.Layout` 固定可见行数并启用垂直滚动条；建模与数据格式不受滚动影响。测试夹具 `HPK Tall Test.xlsx` 为 2 CP、23 跳（CP1 20 跳、CP2 3 跳），文件在 `src/test/resources/workbooks/`。

## 3. 先验

```
base = 0.985
stratFactor: NO=0.985, EASY=0.88, MEDIUM=0.64, HARD=0.45
turnFactor:  NO=0.985, EASY=0.88, MEDIUM=0.66, HARD=0.45
μ(c) = base × stratFactor(Strat实际档) × turnFactor(Turn实际档)
```

前三档沿用 1.0.0 的因子数值，只是换成新档位名，以减小先验改动。新 `Hard` 档没有源表/历史依据，两侧都用透明的 `0.45`，保证同档位上 Hard 的预测低于 Medium；这是可修改的启发式权重，不是声称来自用户历史。对应先验见 README 的 4×4 表（No×No 95.6%，Medium×Medium 41.6%，Hard×Hard 19.9%）。这些数只是没有历史成绩时的初始猜测，真实数据进入后按下一节的层次模型收缩。

## 4. 同类历史校准（两层 Beta/二项）

类别 `c` 的初始均值 `μ(c)` 看成 `m=12` 次伪尝试的 Beta 先验均值（即先验成功伪计数 `m·μ`，失败伪计数 `m·(1-μ)`）。对要预测的跳跃 `i`：

1. 统计**当前地图**（这张地图的全部 CP，不包含其它已导入地图）中同类别的全部记录 `S_c, N_c`；
2. 扣除跳跃 `i` 自己的 `s_i, n_i`，得到其它同类跳跃的记录；
3. 第一层（类别均值）后验：

```
θ_c(i) = (m·μ(c) + S_c - s_i) / (m + N_c - n_i)
```

4. 第二层（该跳自身）把 `θ_c(i)` 当作 `λ=4` 次伪尝试的均值：

```
p_i = (λ·θ_c(i) + s_i) / (λ + n_i)
```

扣除自身记录确保第 `i` 跳的成功/失败只通过 `s_i,n_i` 进入第二层一次。当前地图的其它 CP 中**当前实际类别相同**的跳跃都会通过 `S_c-s_i` / `N_c-n_i` 影响 `θ_c(i)`；不同类别、其它地图的记录不参与。对于当前地图只有一个跳跃的类别（例如内置 Submerged 参考分布中的 `MEDIUM×EASY`），`S_c-s_i=N_c-n_i=0`，所以它不会从别的类别「借」数据，只有自身记录和先验；把同一地图的另一个跳跃调整为同类后，它才会参与该类池化。切换地图后预测改用该地图自己的同类计数和参考先验，不继承上一张地图的观测。

性质：

- 无记录时 `p_i = μ(c)`。
- 其它同类记录越充分，`θ_c(i)` 越接近这些同类跳跃的合计成功率。
- 本跳记录很多时，`p_i` 越接近本跳自身的实测成功率（同时仍向类别均值收缩）。
- `p_i` 始终在 `(0,1)`，不会因零样本或全成功而产生 0/1 的极端预测。
- 常数 `m=12`、`λ=4` 是人为选择的收缩强度，没有根据用户历史调参；修改它们只需改 `StatsCalculator` 的常量并重跑测试/构建。

## 5. 到达概率、下一跳与通关

`JumpForecast` 同时输出：

- `nextSuccess = p_i`：已到达第 `i` 跳时，通过它的预测概率。
- `arrivalBefore = A_i`：下一次从该存档点开头出发，到达第 `i` 跳（即前 `i-1` 跳都通过）的预测概率。
- `arrivalAfter = A_i·p_i`：通过第 `i` 跳的预测概率。

递推：`A_1=1`，`A_{i+1}=A_i·p_i`，最终 `nextClearProbability = A_n·p_n = ∏p_i`。

图表的纵坐标是 `arrivalBefore`；表格「下一跳」是 `p_i`；顶部「通关预期」是 `nextClearProbability`。三者不同是刻意设计，避免把「到达第 j 跳」误读为「通过第 j 跳」。

乘积严格依赖条件独立假设。若你容易在长存档点后半段因为紧张而失手，真实通关概率可能比模型乘积更低；若各跳实际高度相关，同理。这里不做自动相关性学习，因为没有足够的每轮序列数据（模组只记录你死亡的跳，不保存整轮通过/失败的完整序列）。

## 6. 初始先验下的参考值（仅供核对，不含任何实际成绩）

下表只针对**内置 Submerged 的参考难度**：当内置 Submerged 自身无记录、各跳均为参考档位时，由该 CP 自己的先验乘积得到的默认输出。导入地图有没有记录都不影响它；导入地图的零记录默认值由它自己的 CP 跳数/参考档位按同一公式计算，不使用下表。

| CP | 跳数 | 全部零记录时的通关预期 |
|---:|---:|---:|
| 1 | 9 | 0.6104% |
| 2 | 7 | 1.8651% |
| 3 | 9 | 18.0825% |
| 4 | 9 | 5.9043% |
| 5 | 7 | 1.1874% |
| 6 | 6 | 4.7673% |
| 7 | 8 | 4.7784% |
| 8 | 10 | 1.4998% |
| 9 | 4 | 26.7048% |
| 10 | 8 | 1.4963% |
| 11 | 8 | 0.5200% |
| 12 | 8 | 2.2580% |
| 13 | 8 | 0.6793% |
| 14 | 6 | 1.8543% |
| 15 | 7 | 1.7721% |
| 16 | 8 | 0.7150% |

这些数字是「没有你的历史记录时模型的默认输出」，不是对你的真实能力或源表作者成绩的陈述。1.2.0 的回归测试仍验证内置 Submerged 的这些模型值与 1.1.0 相同。

## 7. 持久化与失败处理

`StatsStore` 先把所有状态写为同目录 `.tmp`，再用 `ATOMIC_MOVE + REPLACE_EXISTING` 覆盖正式 JSON；不支持的平台回退到普通替换。每次计数变化、难度循环、增删跳、切换 CP、切换地图、导入/覆盖/删除地图、切换图表显示都调用保存。若写失败，界面状态行会用红色显示保存失败，内存计数仍可用于当前会话。

当前顶层状态为 `schemaVersion: 3`：`selectedMapId`、`chartVisible`、`maps[]`。每个 `MapState` 保存 `id`、`name`、`sourceSheet`、`sourceFileName`、`builtin`、`jumpCount`、`currentCheckpoint`、`lastAction`、`course`（CP/跳定义、参考档位、原始 G/H、源行号）和 `checkpoints`（每跳 `attempts`、`successes`、`strafeTier`、`turnTier`）。**课程与统计全部保存在这个 JSON 中**，导入的原 `.xlsx` 不须继续存在。内置 Submerged 的 `id` 固定为 `submerged`，`StatsState.normalize` 始终保证它存在；导入地图使用唯一 slug id。

`StatsStore.load` 会先看 JSON 的 `schemaVersion`：`1` 或 `2` 的旧文件把 `checkpoints`、`currentCheckpoint`、`lastAction`、`chartVisible` 通过 `LegacyStatsState` 放入内置 `Submerged` 地图，缺失档位按参考值补齐，然后 `StatsState.normalize` 升级为 schema 3；`3` 直接读取多地图状态。旧文件不需要手工迁移。保存后旧版顶层 `checkpoints` 等字段被新的 `maps` 表示取代，下一次保存写 schema 3。

`StatsState.normalize` / `MapState.normalize` 修复无效地图/缺行、负数、成功数大于尝试数、越界当前 CP、失效撤销槽，并给缺失难度填参考值。`StatsStore.load` 对读取/解析异常备份 `.broken-<epochMillis>` 并返回空状态（仍有内置 Submerged）；测试覆盖了这些路径。测试夹具使用真实样例 `test_sheet.xlsx`、两个小型 `.xlsx` 同地图更新用例和 20 跳的 `HPK Tall Test.xlsx`；增删跳另以样例地图的 CP1 做持久化/统计迁移断言。

对应实现位于 `src/main/java/dev/submergedparkour/model/`、`importer/` 与 `storage/`，全部为 Java 8 兼容代码；40 个 JUnit 4 测试在 1.8.9 项目的 `gradlew test` 中运行。界面绘制、地图下拉栏、文件浏览器入口、删除/新增跳控件与命名/覆盖确认窗口、难度按钮、滚动条、按键和 HUD 叠层的 1.8.9 适配位于 `client/`，不改变上面的预测公式。
