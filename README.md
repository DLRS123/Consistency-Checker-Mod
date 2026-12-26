# ConsistencyChecker — Minecraft 1.8.9 / Forge

English | [中文](README-zh-CN.md)

Download: [ConsistencyChecker-1.2.0-mc1.8.9.jar](ConsistencyChecker-1.2.0-mc1.8.9.jar) · [source archive](ConsistencyChecker-1.2.0-mc1.8.9-source.zip)

A client-side mod for **Minecraft 1.8.9 + Forge**. It ships with Submerged (16 checkpoints, 122 jumps) and can import other parkour maps in the same `.xlsx` format. The in-game interface is in English and lets you pick a map, record attempts manually, adjust difficulty jump by jump, and forecast your next checkpoint clear.

![ConsistencyChecker 1.2.0 showing the Microcosms map](ConsistencyChecker-1.2.0-mc1.8.9-source/ConsistencyChecker-1.2.0-mc1.8.9/docs/screenshots/stats-panel.png)

> This screenshot is from a test world with **Microcosms** (8 checkpoints, 54 jumps), imported from the sample workbook `HPK Microcosms`. The entries are demonstration data: one recorded failure on CP1 jump 4 and a manual `Hard*` Strat setting. They are not from your save or a claim about your actual performance.

## Version, installation and compatibility

- **Current version:** `1.2.0`; the mod is displayed as **ConsistencyChecker**.
- **Target:** Minecraft **1.8.9**, Forge **11.15.1.2318** (`clientSideOnly = true`).
- **Runtime:** Java 8. Client-side only; Fabric, NeoForge and other API mods are not required. Apache POI is not required either.
- **Install:** copy [ConsistencyChecker-1.2.0-mc1.8.9.jar](ConsistencyChecker-1.2.0-mc1.8.9.jar) into the `mods` folder of your **1.8.9 Forge instance**. If an older jar is still in `mods`, remove it first, then launch the 1.8.9 Forge profile.
- **Interface language:** English. The `+` button opens the operating system's native file browser, so that separate system window uses your OS language.

The Forge Mod List shows `ConsistencyChecker 1.2.0` ([screenshot](ConsistencyChecker-1.2.0-mc1.8.9-source/ConsistencyChecker-1.2.0-mc1.8.9/docs/screenshots/title-forge-1.8.9.png)). The internal mod ID, key-binding category and config filename remain unchanged, and records from 1.0.0 / 1.1.0 are preserved automatically.

## Multiple maps and `.xlsx` import

### New controls at the top of the panel

The top-left corner of the panel now contains the map tools:

- **Map selector:** shows the current map's name. Click it to expand a list of every available map (the built-in `Submerged` plus all successfully imported maps), then click a name to switch. If there are more maps than fit on screen, scroll the list with the mouse wheel.
- **`+` button:** opens the system file browser (a native Open dialog). Choose an `.xlsx` file to import it. A new map is added to the selector and selected automatically. Cancelling the dialog or failing to import leaves the current map and existing data untouched.

![Open map selector](ConsistencyChecker-1.2.0-mc1.8.9-source/ConsistencyChecker-1.2.0-mc1.8.9/docs/screenshots/map-dropdown.png)

![The native file browser opened by the + button](ConsistencyChecker-1.2.0-mc1.8.9-source/ConsistencyChecker-1.2.0-mc1.8.9/docs/screenshots/import-dialog.png)

> The test machine uses a Chinese-locale Windows, so the buttons in that system file dialog are in Chinese. Everything drawn by the mod — panel title, status messages and labels — is in English.

Each map has its **own** course (checkpoint and jump definitions), attempt/success counters, per-jump Strat/Turn difficulty, current checkpoint and most recent undoable action. Switching maps never carries data from one map to another. Forecasts pool history only among jumps **in the current map**; they never borrow data across maps.

### Workbook requirements and parsing

Every workbook is guaranteed to contain a single worksheet in the same format as Submerged. The importer reads `.xlsx` using only the JDK's ZIP and XML APIs — it needs neither Excel nor a third-party library:

1. **Only the first worksheet is read.** The file must be `.xlsx` (not the older `.xls` format).
2. Row 1 is the header; data starts at row 2. Only columns **A, B, G and H** are read: A = CP number, B = jump name, G = raw Strat label, H = raw Turn label. Columns C–F, everything from I onward, and any extra worksheets never enter the mod.
3. **CPs:** a non-empty number in column A marks a new checkpoint. Numbers must be consecutive starting at `1`, and every CP needs at least one jump.
4. **Jump names:** under the current CP, each non-empty cell in column B starts a new jump (trimmed). Jumps are numbered consecutively from 1 within each CP. Rows with a blank B are additional route/setup notes for the previous jump and do not count as extra jumps. The raw G/H labels come from the row that contains the jump name. Merged cells are read as Excel saves them.
5. **Reference difficulty:** G/H text is lowercased, split on non-alphanumeric characters, and mapped with the same rules as Submerged (see “Reference difficulty” below). A blank G becomes `Easy`; a blank H becomes `Medium`. Reference values never produce `Hard`.
6. An unparseable CP/A value, missing jumps, an empty worksheet and similar errors are shown at the bottom of the panel as `Import failed: ...`; nothing is written to the state file.

### Worksheet title → map name

Worksheet titles use the form **server name + space + map name**. Import removes the server name, i.e. everything up to the first space:

| Worksheet title | Imported map name | Panel title / subtitle |
|---|---|---|
| `HPK Submerged` | `Submerged` | `Submerged Consistency Stats` / `Submerged - 122 jumps` |
| `HPK Microcosms` | `Microcosms` | `Microcosms Consistency Stats` / `Microcosms - 54 jumps` |
| `LC Realm of Champions` | `Realm of Champions` | `Realm of Champions Consistency Stats` / `Realm of Champions - <total jumps> jumps` |
| Map name only, no space | The whole title | No server prefix to remove |

In other words, the title in the top-left of the panel is **`<map name> Consistency Stats`** and the adjacent metadata is **`<map name> - <total jumps> jumps`**; neither includes the server name.

### Sample verification: `test_sheet.xlsx`

The supplied sample, kept at [test_sheet.xlsx](ConsistencyChecker-1.2.0-mc1.8.9-source/ConsistencyChecker-1.2.0-mc1.8.9/src/test/resources/workbooks/test_sheet.xlsx) as a test resource (not shipped in the runtime jar), contains:

- One worksheet titled `HPK Microcosms` → map name **`Microcosms`**.
- **8 CPs and 54 jumps**; jumps per CP: `5, 6, 8, 7, 7, 8, 10, 3`.
- Merged cells and multiple route rows; the mod correctly produces 54 jumps. For example, CP1's jumps are `first jump, b2f, chain, td2slime, last jump`.
- Reference classes (Strat × Turn): `NO×NO 6`, `NO×EASY 1`, `NO×MEDIUM 1`, `EASY×NO 9`, `EASY×EASY 1`, `EASY×MEDIUM 25`, `MEDIUM×NO 1`, `MEDIUM×MEDIUM 10` — 54 total. No reference `Hard`.

### Re-importing a map with the same name

If the imported map name already exists (case-insensitive, including the built-in `Submerged`), the mod **updates that map's course and reference difficulty** instead of adding a duplicate. Existing records are matched by **CP number + jump number**: positions that still exist keep their attempts, successes and custom difficulty; newly added jumps start at zero with the new reference difficulty; positions no longer in the course are dropped; `currentCheckpoint` is clamped to the valid range; an undo entry that no longer applies is cleared.

There is no separate delete/rename-map UI. The map list lives in the config JSON; if you are comfortable with its structure you can edit it after exiting the game (manual editing is not recommended).

## Controls

| Action | Default key / location |
|---|---|
| Open/close the manual stats panel | `K` (rebind under `Options → Controls → Key Binds → Submerged Parkour`) |
| Show/hide the arrival-probability chart in game | `J` |
| **Select a map** | Click the map selector in the panel's top-left corner, then click a map name |
| **Import an `.xlsx` map** | Click `+` to the right of the selector and choose a file in the system file browser |
| **Adjust one jump's Strat / Turn difficulty** | Click its difficulty cell; cycles `No → Easy → Medium → Hard → No` |
| Record “I died on this jump” | Click **Died here** on that row |
| Record “I cleared this checkpoint” | Click **Cleared CP** at the bottom |
| Switch the current map's current checkpoint | `<` / `>` at the top, or `←` / `→` while the panel is open; the range follows the current map's CP count |
| Undo the current map's latest score entry | **Undo last**, or `Ctrl+Z` |
| Clear the current map's current CP | **Reset CP** → **Confirm** (two-step confirmation; preserves difficulty choices and leaves all other maps untouched) |
| Open the current map's chart from the panel | **Open chart**, or press `J` back in game |
| Close / cancel | `Esc` (closes an open map list first, or cancels a pending reset confirmation first) |

Clicking a Strat or Turn cell immediately recalculates and saves the table, each jump's `Next`, the clear probability at the top and the chart. A trailing `*` (for example `Hard*`) means that cell's current difficulty differs from the workbook reference; the `*` disappears when cycling returns to the reference tier. Undo only reverts Died here / Cleared CP entries, never difficulty changes.

### Four difficulty tiers and colours (unchanged)

| Tier | Colour | Reference source |
|---|---|---|
| `No` | Blue | Old `Lowest` |
| `Easy` | Green | Old `Medium` |
| `Medium` | Yellow (not the orange used for high probability numbers) | Old `Highest` / `Higher` |
| `Hard` | Red | **Player-selected only**; reference values never produce Hard |

### How scores are recorded (unchanged)

Let the current CP have `n` jumps:

- **Died here** on row `k`: jumps `1..k-1` each gain `+1 try, +1 win`; jump `k` gains `+1 try, +0 wins`; later jumps are unchanged.
- **Cleared CP**: every jump in that CP gains `+1 try, +1 win`.
- Tries = number of times that jump was reached; Wins = number of those attempts that passed it; `Actual = Wins ÷ Tries` (or `-` with no records).
- Every click refreshes the panel and writes to disk immediately. Undo reverts both the direct failure and the implied wins credited to earlier jumps.
- **Reset CP → Confirm** clears only the current map's current CP counters and an undo entry belonging to that CP. Custom difficulty on that CP is preserved, and other CPs and all other maps are untouched.

## Reading the panel

| Column / area | Meaning |
|---|---|
| Top-left map selector | Current map; expand it to choose any imported map |
| Title | `<map name> Consistency Stats`, without the server prefix |
| Beside the title | `<map name> - <total jumps> jumps` |
| Strat / Turn | Current effective difficulty; click to change, `*` means custom |
| Tries / Wins | Total arrivals at that jump / times it was passed |
| Actual | Wins ÷ Tries; `-` when there are no records |
| Next | Predicted probability `p_i` of passing that jump next time, given that you reach it |
| Number at the top | Expected probability of clearing the current CP of the current map on the next attempt |
| Chart | Probability `A_j` of reaching jump j (not the pass rate); the `/ N` in its title uses the current map's CP count |

The auxiliary colours for probability numbers (green ≥75%, yellow ≥50%, orange ≥25%, red below that) are separate from the four difficulty-cell colours. The 10-row CP8 layout still fits at 1200×720 ([screenshot](ConsistencyChecker-1.2.0-mc1.8.9-source/ConsistencyChecker-1.2.0-mc1.8.9/docs/screenshots/checkpoint-8-ten-jumps.png)); the chart for an adjusted map is shown in [the chart screenshot](ConsistencyChecker-1.2.0-mc1.8.9-source/ConsistencyChecker-1.2.0-mc1.8.9/docs/screenshots/chart-overlay.png).

## Built-in Submerged data

The source worksheet is `HPK Submerged`; only columns A, B, G and H are read. The bundle contains 16 CPs and 122 jumps. The import script and [audit CSV](ConsistencyChecker-1.2.0-mc1.8.9-source/ConsistencyChecker-1.2.0-mc1.8.9/docs/submerged_jumps.csv) remain reproducible with [tools/import_submerged.py](ConsistencyChecker-1.2.0-mc1.8.9-source/ConsistencyChecker-1.2.0-mc1.8.9/tools/import_submerged.py).

| CP | Jumps | CP | Jumps | CP | Jumps | CP | Jumps |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 1 | 9 | 5 | 7 | 9 | 4 | 13 | 8 |
| 2 | 7 | 6 | 6 | 10 | 8 | 14 | 6 |
| 3 | 9 | 7 | 8 | 11 | 8 | 15 | 7 |
| 4 | 9 | 8 | 10 | 12 | 8 | 16 | 8 |

Reference classification rules (the same rules apply to imported workbooks):

- **Strat (G):** standalone token `wad`, `wdwa` or `wawd` → `Medium`; otherwise `no` → `No`; anything else → `Easy`.
- **Turn (H):** `no` → `No`; otherwise `easy` or `free` → `Easy`; anything else → `Medium`.
- Blank cells count as “anything else”: blank G → `Easy`, blank H → `Medium`.
- Old-name mapping: Lowest→No, Medium→Easy, Highest/Higher→Medium. Reference values never produce `Hard`.

Built-in Submerged reference class counts:

| Strat \ Turn | No | Easy | Medium | Hard |
|---|---:|---:|---:|---:|
| No | 12 | 0 | 6 | 0 |
| Easy | 20 | 0 | 48 | 0 |
| Medium | 9 | 1 | 26 | 0 |
| Hard | 0 | 0 | 0 | 0 |

All 16 classes can occur after adjustments. See the per-jump [audit CSV](ConsistencyChecker-1.2.0-mc1.8.9-source/ConsistencyChecker-1.2.0-mc1.8.9/docs/submerged_jumps.csv) and the data bundled in the jar, [submerged.json](ConsistencyChecker-1.2.0-mc1.8.9-source/ConsistencyChecker-1.2.0-mc1.8.9/src/main/resources/assets/submergedparkour/data/submerged.json).

## Forecast model (unchanged, applied per map)

The full derivation is in [docs/forecast-model.md](ConsistencyChecker-1.2.0-mc1.8.9-source/ConsistencyChecker-1.2.0-mc1.8.9/docs/forecast-model.md). A jump's effective class is `c = (effective Strat tier, effective Turn tier)`; its prior is:

```
μ(c) = 0.985 × strafeFactor(Strat tier) × turnFactor(Turn tier)
```

| Tier | Strat factor | Turn factor |
|---|---:|---:|
| No | 0.985 | 0.985 |
| Easy | 0.88 | 0.88 |
| Medium | 0.64 | 0.66 |
| Hard | 0.45 | 0.45 |

Initial success-rate priors (%):

| Strat \ Turn | No | Easy | Medium | Hard |
|---|---:|---:|---:|---:|
| No | 95.6 | 85.4 | 64.0 | 43.7 |
| Easy | 85.4 | 76.3 | 57.2 | 39.0 |
| Medium | 62.1 | 55.5 | 41.6 | 28.4 |
| Hard | 43.7 | 39.0 | 29.3 | 19.9 |

The first three tiers keep the 1.0.0 factor values. `Hard` uses a transparent 0.45 heuristic weight. Clicking a difficulty cell immediately moves that jump into its new effective class; other CPs in that map with the same new class join the pool in real time. **Different maps never share history**, so importing a new map does not change Submerged's forecasts, and vice versa.

Let `S_c, N_c` be all records for class `c` in the current map (summed over all its CPs), and let the target jump's own records be `s_i, n_i`:

```
θ_c(i) = (12 × μ(c) + S_c - s_i) / (12 + N_c - n_i)
p_i    = (4 × θ_c(i) + s_i) / (4 + n_i)
```

`A_1 = 100%`, `A_j = p_1 × … × p_{j-1}`, and the next-clear forecast is `p_1 × … × p_n`. The product assumes conditional independence between jumps once reached; it is an estimate, not a guarantee.

For example, after recording one failure on Microcosms CP1 jump 4 (`td2slime`) and changing its Strat from Medium to Hard, that row's `Next` is `23.4%` and the clear forecast at the top is `8.26%`.

## Data storage and upgrades

- File: `<1.8.9 game instance>/config/submergedparkour.json` (pretty-printed UTF-8 JSON). **Course definitions and statistics for every map live in this file**, so the original `.xlsx` does not need to stay on disk after import.
- Current format: **`schemaVersion: 3`**. The top level contains `selectedMapId`, `chartVisible` and `maps`. Each map stores `id`, `name`, `sourceSheet`, `sourceFileName`, `builtin`, `jumpCount`, `currentCheckpoint`, `course` (CP/jump definitions, reference tiers, raw G/H, source row numbers), `checkpoints` (counters plus effective `strafeTier`/`turnTier`) and its own `lastAction`.
- Saves happen immediately after every manual score, difficulty change, CP switch, **map switch**, **map import/update** and `J` chart toggle. Writing uses a sibling `.tmp` file and an atomic replace.
- **Old `schemaVersion: 2` (1.1.0) and `schemaVersion: 1` (1.0.0) files are read directly:** records, current CP, chart visibility, undo state and saved custom difficulty are all preserved and migrated into the built-in `Submerged` map; missing tiers are filled from the reference values. The next save writes schema 3.
- A corrupt file is renamed to `submergedparkour.json.broken-<timestamp>` and logged; the mod starts with clean state while Submerged remains built in.
- On load, repairs are applied for negative values, wins exceeding tries, missing rows, out-of-range CPs and invalid undo entries; missing difficulty becomes the reference tier.
- To start over completely, exit the game and delete this JSON file.

## Building and testing from source

Requirements: **JDK 8** (`JAVA_HOME` pointing to it) and network access for the first build (Minecraft 1.8.9 / Forge 11.15.1.2318 / MCP stable_22 mappings).

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk8'
.\gradlew.bat setupDecompWorkspace   # first time: generate the deobfuscated workspace
.\gradlew.bat clean test build       # 34 tests + reobfuscate and build the installable jar
```

The toolchain is pinned to **Gradle 4.10.3, ForgeGradle 2.1.3, Java 8, MCP `stable_22`, Forge `1.8.9-11.15.1.2318-1.8.9`**. The build output is `build/libs/ConsistencyChecker-1.2.0.jar`; the distribution copy at `dist/ConsistencyChecker-1.2.0-mc1.8.9.jar` is only renamed.

To regenerate the built-in course data (requires Python 3 and `openpyxl`):

```powershell
python tools/import_submerged.py "C:\path\to\Spreadsheet.xlsx" `
  --out src/main/resources/assets/submergedparkour/data/submerged.json `
  --audit-csv docs/submerged_jumps.csv
```

### What has been verified

- **34 JUnit 4 tests pass:**
  - `MapImporterTest` (5): reads the real `test_sheet.xlsx`, checks 8 CPs / 54 jumps and `[5,6,8,7,7,8,10,3]`, reference class counts, trimming of raw columns, removal of the server prefix from the sheet title, tokenisation rules and invalid-workbook errors.
  - `StatsTrackerTest` (15) and `StatsCalculatorTest` (8): independent counters/difficulty/current CP/undo per map, importing and auto-selecting a new map, same-name updates retaining matching records, schema 1/2 migration, corrupt files, adjustable difficulty and the forecast model.
  - `CourseDataTest` (5) and `DisplayFormatTest` (1): built-in data and the four difficulty colours.
- **A real Minecraft 1.8.9 client** (Forge 11.15.1.2318, Java 8, ForgeGradle `runClient`): the Mod List shows `ConsistencyChecker 1.2.0` and startup logs `4 mods loaded, 4 mods active`.
- Verified in that test world:
  - The top-left selector shows `Submerged v` with `+` to its right. Clicking `+` opens a native Windows file dialog titled `Import map workbook (.xlsx)`; `test_sheet.xlsx` was selected through it.
  - After import the panel selects **Microcosms**: title `Microcosms Consistency Stats`, subtitle `Microcosms - 54 jumps`, `Checkpoint 1 / 8`, with the five CP1 jump names matching the sample. The config stores `microcosms` and its complete `course`.
  - The selector lists `Submerged` and `Microcosms`, and clicking them switches maps. Switching to `Submerged` restores its title, subtitle and 16 CPs.
  - On Microcosms CP1 jump 4 one failure was recorded and Strat was changed from Medium to `Hard*`: the label turned red, `Next` was `23.4%`, and the clear forecast was `8.26%`. `Open chart` showed `Checkpoint 1 / 8` and `Next clear 8.26%`. A failure on Submerged CP1 jump 3 did not affect Microcosms' counters or forecast (independent undo slots are covered by unit tests).
  - After quitting and relaunching the client, the selector still chose `Microcosms`, and the failure count, `Hard*` and `8.26%` were restored. Switching back to `Submerged` showed its separate record intact.
  - Opening the `Reset CP` confirm step and cancelling left records in place; `←` / `→` CP navigation worked; Submerged CP8's 10 rows still fit at 1200×720.
- The final jar contains `mcmod.info`, `pack.mcmeta`, the English `.lang`, course JSON, button icons and all classes; the runtime log showed no mod errors.

## Known limitations

- Only `.xlsx` (Office Open XML) is supported; `.xls` and encrypted workbooks are not. Only the first worksheet is read. The format assumes a single worksheet and a title of “server name + space + map name”; with no space, the whole title is used as the map name.
- The server prefix is identified as the **first word**. If both the server name and map name contain spaces, they cannot be distinguished automatically; make the first word of the worksheet title the server name.
- Forge 1.8.9 client only; not Forge 1.12.2+, Fabric or NeoForge. Excel does not need to be installed.
- There is no automatic map recognition, CP detection or death detection; scores, difficulty and map selection are manual.
- There is no separate map deletion/renaming UI; re-importing the same name updates the course. There is no cross-map statistics aggregation.
- Reference tiers and initial probabilities are transparent mappings/priors rather than fitted history; Hard's 0.45 weight is heuristic. `Reset CP` does not reset difficulty, and undo does not revert difficulty. To restore the reference tier, keep clicking the cell until the `*` disappears.
- Only text/cached values are read. If a formula cell has no usable text/value in G or H, it is classified as “anything else”; plain text in G/H is recommended.

## License

[MIT](ConsistencyChecker-1.2.0-mc1.8.9-source/ConsistencyChecker-1.2.0-mc1.8.9/LICENSE). Route content from the source sheet is used only to export jump names and reference difficulty labels; the complete workbook is not distributed with the source. The test resource `test_sheet.xlsx` is the user-supplied import sample and is not included in the runtime jar.
