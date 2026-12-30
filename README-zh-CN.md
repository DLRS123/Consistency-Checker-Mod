# ConsistencyChecker — Minecraft 1.8.9 / Forge

[English](README.md) | 中文

下载 [模组 JAR](ConsistencyChecker-1.3.0-mc1.8.9.jar) · [源码压缩包](ConsistencyChecker-1.3.0-mc1.8.9-source.zip)

适用于 **Minecraft 1.8.9 + Forge** 的客户端模组。内置 Submerged（16 个存档点、122 个跳跃），并可从 `.xlsx` 导入其它同格式跑酷地图；用英文界面完成选图、手动记成绩、逐跳调整难度、编辑导入地图与长表格滚动和预测下一次通关概率。

![ConsistencyChecker 1.3.0：Microcosms 地图](ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9/docs/screenshots/stats-panel.png)

> 截图为测试世界：从样例工作簿 `HPK Microcosms` 导入的 **Microcosms**（8 存档点、54 跳）。里面是手动录入的演示数据（CP1 第 4 跳失败一次，Strat 手动设为 `Hard*`），不是你的存档或真实成绩。

## 版本、安装与兼容性

- **当前版本**：`1.3.0`，模组显示名 **ConsistencyChecker**。
- **模组目标**：Minecraft **1.8.9**，Forge **11.15.1.2318**（`clientSideOnly = true`）。
- **运行环境**：Java 8；仅客户端安装即可。不需要 Fabric、NeoForge 或其它 API 模组，也不需要额外安装 Apache POI。
- **安装**：把 [ConsistencyChecker-1.3.0-mc1.8.9.jar](ConsistencyChecker-1.3.0-mc1.8.9.jar) 复制到 **1.8.9 Forge 实例**的 `mods` 文件夹。如果 `mods` 里还留着旧版 jar，请先移除旧 jar，再用带 Forge 的 1.8.9 配置启动。
- **界面语言**：英文；`+` 按钮打开的是操作系统自带的文件选择窗口，所以窗口按钮会跟随你的系统语言。

Mod List 中显示 `ConsistencyChecker 1.3.0`（见 [Mod List 截图](ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9/docs/screenshots/title-forge-1.8.9.png)）。内部 mod id、快捷键分类和配置文件名保持兼容，1.0.0 / 1.1.0 / 1.2.0 的记录会自动保留。

## 多地图与 `.xlsx` 导入

### 面板顶部的新控件

面板左上角现在有一排地图工具：

- **地图下拉栏**：显示当前地图名，点击展开所有已存在的地图（内置的 `Submerged` 和所有成功导入的地图），点击名字即可切换。地图较多放不下时可用鼠标滚轮滚动列表。
- **`+` 按钮**：打开系统文件浏览器（原生打开文件对话框），选择一个 `.xlsx` 文件即可导入。新地图成功后会自动加入下拉栏并被选中；取消或出错不会改变当前地图和已有统计。
- **`Delete map` 按钮**：位于 `+` 右侧，只有导入的地图才能删除；点击一次变为 `Confirm delete`，再点一次才会真正删除。

![地图下拉栏](ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9/docs/screenshots/map-dropdown.png)

每张地图有**自己的**：课程（CP 与跳跃定义）、尝试/成功计数、逐跳 Strat/Turn 难度、当前 CP、最近一条可撤销成绩。切换地图不会把一张图的数据带到另一张图；预测只汇总**当前地图**内同类别的历史，不跨地图借数据。

### 工作簿要求与解析规则

用户保证每个文件只有一张工作表，格式与 Submerged 相同。本版按以下方式读取（只用 JDK 自带的 ZIP + XML 解析，不依赖 Excel 安装或第三方库）：

1. **只读第一个工作表**。文件名必须是 `.xlsx`（不是旧式 `.xls`）。
2. 第 1 行为表头，从第 2 行开始读数据。只读取 **A、B、G、H** 列：A = CP 编号，B = 跳跃名，G = Strat 原始标签，H = Turn 原始标签。C–F、I 以后及额外工作表不进入模组。
3. **CP**：A 列非空数字是 CP 标记；必须从 `1` 开始连续递增。每个 CP 至少要有一个跳跃。
4. **跳跃名**：在当前 CP 下，B 列每个非空单元格开启一个新跳跃（去掉首尾空白），一个 CP 内从 1 连续编号并沿用该 CP 编号。B 列为空的行是上一跳的额外路线/设置说明，不重复算新跳；G/H 原始难度取带跳跃名的那一行。合并单元格按 Excel 保存后的值读取。
5. **参考难度**：G/H 文本转小写、按非字母数字切词后套用与 Submerged 完全相同的规则（见下面「参考难度」）；空白 G 归 `Easy`，空白 H 归 `Medium`；参考值不会生成 `Hard`。
6. CP 编号或列 A 无法解析、没有跳跃、空工作表等情况会在面板底部以 `Import failed: ...` 显示原因，不写入状态文件。

### 工作表标题 → 地图名

工作表标题形如 **服务器名 + 空格 + 地图名**。导入时去掉第一个空格前的服务器名：

| 工作表标题 | 导入后的地图名 | 面板标题 / 副标题 |
|---|---|---|
| `HPK Submerged` | `Submerged` | `Submerged Consistency Stats` / `Submerged - 122 jumps` |
| `HPK Microcosms` | `Microcosms` | `Microcosms Consistency Stats` / `Microcosms - 54 jumps` |
| `LC Realm of Champions` | `Realm of Champions` | `Realm of Champions Consistency Stats` / `Realm of Champions - <总跳数> jumps` |
| 只有地图名、没有空格 | 整个标题 | 无需去掉服务器名 |

即：面板左上角标题是 **`<地图名> Consistency Stats`**，旁边元信息是 **`<地图名> - <总跳跃数> jumps`**，均不含服务器名。

### 样例验证：`test_sheet.xlsx`

本次用到的 [test_sheet.xlsx](ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9/src/test/resources/workbooks/test_sheet.xlsx)（测试资源，不随运行时 jar 分发）实际内容：

- 唯一工作表标题：`HPK Microcosms` → 地图名 **`Microcosms`**。
- **8 个 CP、54 个跳跃**；各 CP 跳数：`5, 6, 8, 7, 7, 8, 10, 3`。
- 工作簿含合并单元格/多路线行；模组正确合并为 54 跳，例如 CP1 的跳跃名是 `first jump, b2f, chain, td2slime, last jump`。
- 参考类别计数（Strat × Turn）：`NO×NO 6`、`NO×EASY 1`、`NO×MEDIUM 1`、`EASY×NO 9`、`EASY×EASY 1`、`EASY×MEDIUM 25`、`MEDIUM×NO 1`、`MEDIUM×MEDIUM 10`，总计 54；没有参考 `Hard`。

### 同名导入：覆盖或取消

如果选中的工作簿地图名已存在（不区分大小写；包括与内置 `Submerged` 同名），模组**不会直接覆盖**，而是弹出 `Overwrite existing map?` 窗口，列出已有地图名和两个明确选项：

- **`Overwrite`**：更新该地图的课程定义和参考难度，不会多出一个重复名字。
- **`Cancel import`**（或 `Esc`）：取消这次导入，当前地图、统计和配置都不变。

![同名地图覆盖/取消提示](ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9/docs/screenshots/overwrite-map-prompt.png)

覆盖时已有记录按 `CP 编号 + 跳编号` 保留：仍存在的位置保留尝试/成功与自定义难度；新增加的跳从 0 开始并用新参考难度；新课程里已不存在的位置被丢弃；当前 CP 自动夹到有效范围；失效的撤销槽自动清空。课程定义和参考难度以新工作簿为准（之前在面板中对该地图做过的增删跳编辑会被工作簿课程替换）。

## 编辑导入的地图

内置的 `Submerged` 是只读参考地图：不显示每跳编辑按钮，`Delete map` 为灰色不可用。下面这些编辑操作只对导入的地图开放。

### 删除和新增跳跃

导入地图的每一行都有编辑按钮，位于 `#` 左边、表头标为 `Edit`：

- 左边的 `X` 是**删除该跳**。
- `X` 右边的 `+` 是**在该跳之后、下一跳之前新增一跳**；在最后一行点击则追加到该 CP 末尾。
- 删除或新增后，该 CP 的跳跃重新连续编号（`#` 列更新），表格、`Next` 和顶部通关预测立即重算并写盘。

![在某一跳后新增：输入名称窗口](ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9/docs/screenshots/add-jump-dialog.png)

**新增跳跃**会打开 `Add jump` 窗口：标题显示当前 CP、在哪一跳之后新增以及原跳名称；在 `Jump name` 输入框写入名称（去首尾空白、内部连续空白合并为一个空格，最多 64 个字符），点击 `Add jump` 或按 `Enter` 确认；`Cancel` / `Esc` 取消。新跳的参考档位和初始生效档位都是 **Strat `Easy`、Turn `Easy`**，尝试/成功为 0，原始 G/H 为空。新行会出现在指定位置，若它在当前滚动视图以外会自动滚到可见位置。

**删除跳跃**立即生效（没有单独的二次确认）：被删跳自己的尝试/成功一并移除；后面的跳前移一位，并各自保留原来的尝试/成功、参考档位和自定义难度。每个 CP 至少要保留一个跳跃，因此某个 CP 只剩一跳时删除会被拒绝并提示。

**结构编辑会清空当前地图的撤销槽**：旧的撤销动作按编辑前的跳编号记录，继续撤销会减错计数，所以增删跳后 `Undo last` / `Ctrl+Z` 不再可用，直到记录下一条新成绩。CP 的当前选择、其它 CP 和其它地图不受影响。新增跳的源行号为 0（不是来自工作簿）。

### 删除导入的地图

选择一张导入的地图后，顶部工具栏的 `Delete map` 可用：

1. 点击 `Delete map`：按钮和状态栏变成 `Confirm delete` 确认提示，列出将删除的地图名。
2. 再点 `Confirm delete`：删除这张地图的**整个课程、所有 CP 的统计、难度和撤销记录**；当前选择自动切回内置 `Submerged`。
3. 点击其它按钮、切换地图或按 `Esc` 会取消这次删除确认。

![删除导入地图的两步确认](ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9/docs/screenshots/delete-map-confirm.png)

内置 `Submerged` 的 `Delete map` 始终禁用，不能通过 UI 删除；没有重命名地图的入口。删除地图立即写盘，不可撤销。

### 超过 15 跳的 CP：垂直滚动

当当前 CP 的跳跃数**超过 15**，面板不再试图把所有行压进屏幕，而是在表格区域显示滚动条（位于 `Record` 列右侧的面板边缘）：可见区域最多容纳 15 行，窗口较小时可见行数会自动减少，表格区高度固定；标题、摘要和底部按钮保持固定。

- 鼠标位于面板上时滚动**滚轮**即可上下滚动。
- `↑` / `↓` 逐行滚动；`Page Up` / `Page Down` 翻页；`Home` / `End` 直达顶部/底部。
- 也可点击滚动条轨道或拖动滑块；滑块位置和行号（`#`）始终反映完整 CP 中的真实编号。
- 切换 CP 或地图后滚动位置回到顶部。新增的跳会自动进入视野；删除后滚动位置自动夹到有效范围。
- 15 跳及以内（在 1200×720 等足够大的窗口中）仍完整显示、无滚动条；窗口过小、连 15 行都放不下时也会按可用高度减少可见行并滚动。表格编辑按钮在滚动视图中跟随对应行。

测试用工作簿 [HPK Tall Test.xlsx](ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9/src/test/resources/workbooks/HPK%20Tall%20Test.xlsx)（测试资源，不在运行时 jar 中）包含 **2 个 CP、23 跳**：CP1 有 20 跳（`Jump 01` … `Jump 20`），CP2 有 3 跳。用它导入后可在 1200×720 窗口实际验证首屏 15 行、滚轮/`End`/`Page Down`、滚动条，以及滚动到末尾后新增 `Tail Insert` 并自动显示第 21 行。

![20 跳 CP 顶部（显示 1-15 行与滚动条）](ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9/docs/screenshots/long-checkpoint-top.png)

![滚轮下滚后显示后面的行与滑块位置变化](ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9/docs/screenshots/long-checkpoint-scroll.png)

## 操作

| 操作 | 默认按键 / 位置 |
|---|---|
| 打开/关闭手动统计面板 | `K`（可在「选项 → 控制 → 按键绑定 → Submerged Parkour」中修改分类里的绑定） |
| 游戏内显示/隐藏到达概率图表 | `J` |
| **选择地图** | 点击面板左上角地图下拉栏，再点地图名 |
| **导入 `.xlsx` 地图** | 点击下拉栏右侧的 `+`，在系统文件浏览器里选文件 |
| **删除当前导入地图** | `Delete map` → `Confirm delete`（两步确认；内置 Submerged 不可用） |
| **删除某一跳（仅导入地图）** | 点击该行 `#` 左边的 `X` |
| **在某一跳后新增（仅导入地图）** | 点击该行 `X` 右边的 `+`，在 `Jump name` 输入名称，再点 `Add jump` 或按 `Enter` |
| **滚动长 CP 表格** | 超过 15 跳时：鼠标滚轮、`↑` / `↓`、`Page Up` / `Page Down`、`Home` / `End`，或拖动右侧滚动条 |
| **调整某一跳的 Strat / Turn 难度** | 点击该行难度格；按 `No → Easy → Medium → Hard → No` 循环 |
| 记录「我死在这一跳」 | 点击对应行的 **Died here** |
| 记录「我通关了这个存档点」 | 点击底部 **Cleared CP** |
| 切换当前地图的当前存档点 | 面板顶部 `<` / `>`，或面板内 `←` / `→`；范围随当前地图的 CP 数而定 |
| 撤销当前地图上一条成绩 | **Undo last**，或 `Ctrl+Z` |
| 清空当前地图、当前 CP 的统计 | **Reset CP** → **Confirm**（两步确认；保留难度调整；其它地图不受影响） |
| 从面板打开当前地图的图表 | **Open chart**，或回游戏按 `J` |
| 关闭/取消 | `Esc`（按层级先取消编辑/覆盖窗口、地图下拉栏、重置或删除地图确认） |

点击 Strat 或 Turn 难度格后，表格、每跳 `Next`、顶部通关预期和图表会立即按新难度重算并保存。带 `*` 的标签（如 `Hard*`）表示该格当前难度与参考难度不同；循环回到参考档位时 `*` 自动消失。撤销只撤销 Died here / Cleared CP 成绩，不撤销难度调整；增删跳会清空撤销槽（见上文）。

### 四档难度与颜色（未变）

| 档位 | 颜色 | 参考来源 |
|---|---|---|
| `No` | 蓝色 | 旧 `Lowest` |
| `Easy` | 绿色 | 旧 `Medium` |
| `Medium` | 黄色 | 旧 `Highest` / `Higher` |
| `Hard` | 红色 | **只由玩家选择**；表格参考值不会产生 Hard |

### 成绩标记规则（未变）

设当前 CP 有 `n` 跳：

- 第 `k` 行 **Died here**：第 `1..k-1` 跳各 `+1 尝试、+1 成功`；第 `k` 跳 `+1 尝试、+0 成功`；后面不记。
- **Cleared CP**：该 CP 每跳各 `+1 尝试、+1 成功`。
- 尝试 = 到达该跳的次数；成功 = 其中通过它的次数；`Actual = 成功 ÷ 尝试`（无记录显示 `-`）。
- 每次点击立即刷新并写盘；撤销回退直接失败和隐含补记的前跳成功。
- **Reset CP → Confirm** 只清空当前地图当前 CP 的计数和属于它的撤销槽；保留本 CP 的自定义难度，其它 CP / 地图不受影响。

## 面板怎么看

| 列 / 区域 | 含义 |
|---|---|
| 左上角下拉栏 | 当前地图；展开可选所有地图 |
| `Delete map` | 当前地图是导入地图时可删除；内置 `Submerged` 时禁用 |
| 标题 | `<地图名> Consistency Stats`，不含服务器前缀 |
| 标题旁 | `<地图名> - <总跳跃数> jumps` |
| `Edit` / `#` / Jump name | 导入地图：`X`（删除该跳）在 `+`（在该跳后新增）左侧，`#` 在按钮右侧；内置地图没有编辑按钮 |
| Strat / Turn | 当前生效的难度，点击调整，`*` 为自定义 |
| Tries / Wins | 到达该跳的总尝试次数 / 通过次数 |
| Actual | 成功 ÷ 尝试；无记录 `-` |
| Next | 到达该跳后，下一次通过它的预测概率 `p_i` |
| 顶部数字 | 下一次尝试通关当前地图当前 CP 的预期概率 |
| 图表 | 到达第 j 跳的概率 `A_j`（不是通过率）；标题里的 `/ N` 使用当前地图的总 CP 数 |
| 右侧滚动条 | 当前 CP 超过 15 跳（或窗口过小）时出现；表示还有更多行可上下滚动 |

概率数字的辅助色（≥75% 绿、≥50% 黄、≥25% 橙、更低红）与难度格子的四色是两套含义。CP8 的 10 行在 1200×720 窗口下仍完整显示，见 [十行布局](ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9/docs/screenshots/checkpoint-8-ten-jumps.png)。调整后的当前地图图表见 [图表浮层](ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9/docs/screenshots/chart-overlay.png)。超过 15 跳时见上面的[滚动说明](#超过-15-跳的-cp垂直滚动)。

## 内置 Submerged 数据

源工作簿工作表为 `HPK Submerged`；只读 A、B、G、H 列。内置 16 CP、122 跳；导入脚本和审计 [docs/submerged_jumps.csv](ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9/docs/submerged_jumps.csv) 保持可重跑：[tools/import_submerged.py](ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9/tools/import_submerged.py)。

| CP | 跳数 | CP | 跳数 | CP | 跳数 | CP | 跳数 |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 1 | 9 | 5 | 7 | 9 | 4 | 13 | 8 |
| 2 | 7 | 6 | 6 | 10 | 8 | 14 | 6 |
| 3 | 9 | 7 | 8 | 11 | 8 | 15 | 7 |
| 4 | 9 | 8 | 10 | 12 | 8 | 16 | 8 |

参考分类规则（导入样例也使用同一规则）：

- **Strat (G)**：独立词 `wad`、`wdwa`、`wawd` → `Medium`；否则 `no` → `No`；其余 → `Easy`。
- **Turn (H)**：`no` → `No`；否则 `easy` / `free` → `Easy`；其余 → `Medium`。
- 空白格按「其余」处理：G 空白 → `Easy`，H 空白 → `Medium`。
- 旧名映射 Lowest→No、Medium→Easy、Highest/Higher→Medium；参考值不产生 `Hard`。

内置 Submerged 的参考类别计数：

| Strat \ Turn | No | Easy | Medium | Hard |
|---|---:|---:|---:|---:|
| No | 12 | 0 | 6 | 0 |
| Easy | 20 | 0 | 48 | 0 |
| Medium | 9 | 1 | 26 | 0 |
| Hard | 0 | 0 | 0 | 0 |

调整后 16 类都可能出现。逐跳审计见 [docs/submerged_jumps.csv](ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9/docs/submerged_jumps.csv)；随 jar 的数据是 [submerged.json](ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9/src/main/resources/assets/submergedparkour/data/submerged.json)。

## 预测模型（未变，按地图独立）

完整推导见 [docs/forecast-model.md](ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9/docs/forecast-model.md)。当前跳跃的生效类别 `c = (Strat实际档, Turn实际档)`；先验：

```
μ(c) = 0.985 × strafeFactor(Strat档) × turnFactor(Turn档)
```

| 档位 | Strat 因子 | Turn 因子 |
|---|---:|---:|
| No | 0.985 | 0.985 |
| Easy | 0.88 | 0.88 |
| Medium | 0.64 | 0.66 |
| Hard | 0.45 | 0.45 |

初始成功率（%）：

| Strat \ Turn | No | Easy | Medium | Hard |
|---|---:|---:|---:|---:|
| No | 95.6 | 85.4 | 64.0 | 43.7 |
| Easy | 85.4 | 76.3 | 57.2 | 39.0 |
| Medium | 62.1 | 55.5 | 41.6 | 28.4 |
| Hard | 43.7 | 39.0 | 29.3 | 19.9 |

前三档沿用 1.0.0 的因子数值，`Hard` 使用透明的 0.45 启发式权重。每当点击某个难度格，这一跳立刻以实际档位移到新类别；同一地图内其它 CP 的同新类别记录会实时参与池化。**不同地图之间不共享历史**，所以导入新地图不会改变 Submerged 的预测，反之亦然。

记当前地图里类别 `c` 的全部记录为 `S_c, N_c`（所有 CP 汇总），目标跳自己为 `s_i,n_i`：

```
θ_c(i) = (12 × μ(c) + S_c - s_i) / (12 + N_c - n_i)
p_i    = (4 × θ_c(i) + s_i) / (4 + n_i)
```

`A_1 = 100%`，`A_j = p_1 × … × p_{j-1}`，下一轮通关预期 `= p_1 × … × p_n`。乘积假设已到达的条件下各跳独立，是估计而非保证。

例如在 Microcosms CP1 第 4 跳 `td2slime` 记录一次失败并把 Strat 从 Medium 调为 Hard 后，该行 `Next` 为 `23.4%`、顶部通关预期为 `8.26%`。

## 数据保存与旧版升级

- 文件仍为 `<1.8.9 游戏实例>/config/submergedparkour.json`（UTF-8 美化 JSON）。**所有地图的课程定义和统计都存在这个文件里**，导入后不需要原 `.xlsx` 留在磁盘上。
- 当前为 **`schemaVersion: 3`**（1.3.0 沿用 1.2.0 的格式，无需迁移）：顶层含 `selectedMapId`、`chartVisible`、`maps`。每个 map 保存 `id`、`name`、`sourceSheet`、`sourceFileName`、`builtin`、`jumpCount`、`currentCheckpoint`、`course`（CP/跳定义、参考难度、原始 G/H、源行号）、`checkpoints`（计数、生效的 `strafeTier`/`turnTier`）和各自的 `lastAction`。
- 每次手动成绩、难度调整、**新增/删除跳**、切换 CP、**切换地图**、**导入/覆盖/删除地图**、切换 `J` 图表后立即保存；写盘使用同目录 `.tmp` + 原子替换。增删跳直接改写当前地图的 `course` 和对应 `checkpoints`：保留跳的统计/难度跟着跳移动，新跳参考与生效档位为 Easy/Easy、计数为 0、`sourceRow` 为 0；结构编辑会把该地图的 `lastAction` 清空。
- **1.1.0 的 `schemaVersion: 2` 与 1.0.0 的 `schemaVersion: 1` 旧文件可直接读取**：记录、当前 CP、图表显隐、撤销槽和已保存的自定义难度全部保留，整体迁移为内置 `Submerged` 地图；缺失的档位按参考值补齐。下一次保存写为 schema 3。
- 文件损坏时原文件改名为 `submergedparkour.json.broken-<时间戳>` 并记录日志，以空状态重新开始（Submerged 仍内置）。
- 读取时修复负数、成功数大于尝试数、缺行、越界 CP、失效撤销槽；缺失难度填参考值。
- 想彻底重来可在退出游戏后删除该 JSON。

## 从源码构建与测试

要求：**JDK 8**（`JAVA_HOME` 指向 JDK 8）和首次构建时的网络（下载 Minecraft 1.8.9 / Forge 11.15.1.2318 / MCP stable_22 映射）。

克隆仓库后，请在仓库根目录执行下面的命令。如果下载的是源码压缩包，请先进入解压后包含 `gradlew.bat` 的目录，从设置 `JAVA_HOME` 那一行开始执行。

```powershell
Set-Location ./ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9
$env:JAVA_HOME = 'C:\path\to\jdk8'
.\gradlew.bat setupDecompWorkspace   # 首次：生成反混淆开发工作区
.\gradlew.bat clean test build       # 40 个测试 + 重新混淆并生成可安装 jar
```

工具链固定：**Gradle 4.10.3、ForgeGradle 2.1.3、Java 8、MCP `stable_22`、Forge `1.8.9-11.15.1.2318-1.8.9`**。构建产物 `build/libs/ConsistencyChecker-1.3.0.jar`；交付到 `dist/ConsistencyChecker-1.3.0-mc1.8.9.jar` 时只重命名。

重跑内置数据导入（需 Python 3 与 `openpyxl`）：

```powershell
python tools/import_submerged.py "C:\path\to\Spreadsheet.xlsx" `
  --out src/main/resources/assets/submergedparkour/data/submerged.json `
  --audit-csv docs/submerged_jumps.csv
```

### 已验证内容

- **40 个 JUnit 4 测试通过**：
  - `MapImporterTest`（6）：`test_sheet.xlsx` 的 8 CP / 54 跳与参考类别、标题去服务器前缀、分词规则、非法工作簿，以及 20 跳 `HPK Tall Test.xlsx` 的 2 CP / 23 跳解析。
  - `StatsTrackerTest`（20）：多地图独立计数/难度/当前 CP/撤销、新地图导入、同名导入必须确认后覆盖（未确认拒绝且状态不变）、覆盖保留匹配记录、旧 schema 1/2 迁移、新增带名称的跳（默认 Easy/Easy、统计随原跳移动、撤销槽清空、重载保留）、删除任意可删跳并重新编号、最后一跳保护、内置地图不可编辑/删除、删除导入地图回退到内置地图、损坏文件处理。
  - `StatsCalculatorTest`（8）、`CourseDataTest`（5）、`DisplayFormatTest`（1）：预测、内置数据与四档颜色。
- **真实 Minecraft 1.8.9 客户端**（Forge 11.15.1.2318 / Java 8；ForgeGradle `runClient`）：Mod List 显示 `ConsistencyChecker 1.3.0`；加载 `4 mods loaded, 4 mods active`。
- 在同一测试世界实际验证：
  - 下拉栏/`+`/`Delete map` 工具栏可用；导入 `test_sheet.xlsx` 自动选中 Microcosms。再次通过 `+` 导入同名 `test_sheet.xlsx` 弹出 `Overwrite existing map?` 提示：`Cancel import` 不改任何状态；先记录一次失败并把 Strat 调为 `Hard*` 再选 `Overwrite`，返回 `Updated 'Microcosms'... Matching records kept.`，失败计数、`Hard*`、撤销记录和 `8.26%` 预期保留。
  - 点击 Microcosms 第 2 行 `+` 打开 `Add jump`，在输入框粘贴 `New Gap Jump` 并点 `Add jump`：新行出现在原 `b2f` 后、原 `chain` 前，`#` 为 03，`Strat Easy / Turn Easy`、0/0，原 `td2slime` 的自定义 `Hard*` 与失败计数随行移到第 05 行；`Undo last` 变灰。再点该新行的 `X` 删除，恢复 54 跳和原来的行/计数。
  - 导入生成的 `HPK Tall Test.xlsx`（CP1 20 跳 / CP2 3 跳）：1200×720 面板显示 1–15 行并出现滚动条；滚轮向下后显示 2–16 行，`End` 后显示 6–20 行；在最后一行后新增 `Tail Insert`（粘贴名称后按 `Enter`）自动滚到第 21 行并显示 `Strat Easy / Turn Easy`、0/0，随后用 `X` 删除恢复 20 跳。
  - 对导入的 Tall Test 点击 `Delete map` → `Confirm delete`：确认后当前选择回退到 `Submerged`，地图下拉栏只剩 `Submerged` 与保留的 `Microcosms`；重启客户端后状态保持，Microcosms 的计数、`Hard*` 和 `8.26%` 仍保留，Mod List 显示 1.3.0。
- 最终 jar 的 `mcmod.info`、`pack.mcmeta`、英文 `.lang`、课程 JSON、按钮图标和所有类均在包内；运行日志无模组异常。

## 已知范围

- 只支持 `.xlsx`（Office Open XML）；不读 `.xls`、加密工作簿；只读第一个工作表，假设文件只有一个工作表且标题采用「服务器名 + 空格 + 地图名」。没有空格时整个标题作为地图名。
- 服务器前缀按**第一个词**判断。如果服务器名本身包含空格且地图名也含空格，无法自动区分；请让工作表标题的第一个词是服务器名。
- 仅 Forge 1.8.9 客户端；不适用于 Forge 1.12.2+、Fabric 或 NeoForge；不需要在系统安装 Excel。
- 没有自动识别地图、自动检测 CP/死亡；所有成绩、难度、地图切换仍需手动操作。
- 可以删除导入的地图（`Delete map` 两步确认）；没有重命名地图的入口。同名导入必须确认 `Overwrite` 才会更新；没有跨地图统计合并。
- 只有导入的地图可以编辑/删除：内置 `Submerged` 不显示每跳 `X`/`+`，`Delete map` 也被禁用。每个 CP 必须保留至少一跳；不能重命名已有跳，只能用 `X` 删除后重新 `+` 新增（新增跳名最长 64 字符）。增删跳会清空当前地图的撤销槽。
- 参考难度和初始概率是透明映射/先验，不是历史拟合；`Hard` 的 0.45 权重是启发式。`Reset CP` 不重置难度，撤销不覆盖难度；要恢复参考难度，继续点击该格直到 `*` 消失。
- 只读文本/缓存值；复杂公式或未保存缓存值的单元格若在 G/H 无可用文本，会按「其余」归类；建议用普通文本填写 G/H。

## 许可

[MIT](ConsistencyChecker-1.3.0-mc1.8.9-source/ConsistencyChecker-1.3.0-mc1.8.9/LICENSE)。源表路线只用于按需求导出跳跃名和参考难度标签；完整工作簿不随源码分发。测试资源中的 `test_sheet.xlsx` 是用户提供用于验证导入的样例，不进入运行时 jar。
