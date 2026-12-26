package dev.submergedparkour.client;

import dev.submergedparkour.importer.MapImportException;
import dev.submergedparkour.model.CheckpointDefinition;
import dev.submergedparkour.model.CheckpointForecast;
import dev.submergedparkour.model.DifficultyTier;
import dev.submergedparkour.model.JumpDefinition;
import dev.submergedparkour.model.JumpForecast;
import dev.submergedparkour.model.JumpStats;
import dev.submergedparkour.model.LastAction;
import dev.submergedparkour.model.MapImportResult;
import dev.submergedparkour.model.MapState;
import dev.submergedparkour.model.StatsTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.StatCollector;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.awt.FileDialog;
import java.awt.Frame;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * Manual input and the checkpoint-local statistics table for Minecraft 1.8.9.
 *
 * <p>The screen renders forecast rows only for the selected map's
 * {@code currentCheckpoint}.  Other checkpoints contribute
 * silently to the class history in the model but never get a row here.</p>
 */
public final class StatsScreen extends GuiScreen {
    private static final int PANEL = 0xF2101B26;
    private static final int PANEL_LOW = 0xF2080F17;
    private static final int PANEL_BORDER = 0xFF31566A;
    private static final int SUMMARY_BG = 0xD0172935;
    private static final int SUMMARY_BORDER = 0x663F6A7B;
    private static final int ROW_A = 0x3015222E;
    private static final int ROW_B = 0x2015222E;
    private static final int ROW_HOVER = 0x55305469;
    private static final int ROW_SEPARATOR = 0x219AC7D7;
    private static final int RECORDED_ACCENT = 0xFF42D9E8;

    private static final int ID_PREV = 0;
    private static final int ID_NEXT = 1;
    private static final int ID_UNDO = 2;
    private static final int ID_RESET = 3;
    private static final int ID_CLEAR = 4;
    private static final int ID_CHART = 5;
    private static final int ID_CLOSE = 6;
    private static final int ID_MAP = 7;
    private static final int ID_IMPORT = 8;
    private static final int ROW_ID_BASE = 100;
    private static final int STRAT_ID_BASE = 200;
    private static final int TURN_ID_BASE = 300;
    private static final int FONT_HEIGHT = 9;
    private static final int MAP_BUTTON_WIDTH = 132;
    private static final int TOOLBAR_HEIGHT = 16;
    private static final int DROPDOWN_ITEM_HEIGHT = 16;

    private final StatsTracker tracker;
    private Layout layout;
    private int layoutCheckpoint;
    private String layoutMapId;
    private int headerPrevX;
    private int headerNextX;
    private int headerLabelRight;
    private ModButton undoButton;
    private ModButton resetButton;
    private boolean resetConfirm;
    private boolean relayoutPending;
    private boolean dropdownOpen;
    private int dropdownScroll;
    private String statusMessage;

    public StatsScreen(StatsTracker tracker) {
        this.tracker = tracker;
    }

    @Override
    public void initGui() {
        this.buttonList.clear();
        this.dropdownOpen = false;
        MapState selectedMap = tracker.map();
        int checkpoint = selectedMap.currentCheckpoint;
        this.layoutCheckpoint = checkpoint;
        this.layoutMapId = selectedMap.id;
        CheckpointDefinition definition = selectedMap.checkpoint(checkpoint);
        this.layout = Layout.compute(width, height, definition.jumpCount());
        if (statusMessage == null) {
            statusMessage = tr("status.submergedparkour.initial");
        }

        addButton(new ModButton(
                ID_MAP, layout.contentX(), layout.toolbarY(),
                MAP_BUTTON_WIDTH, TOOLBAR_HEIGHT,
                selectedMap.name + "  v", Palette.MAP
        ));
        addButton(new ModButton(
                ID_IMPORT, layout.contentX() + MAP_BUTTON_WIDTH + 4, layout.toolbarY(),
                20, TOOLBAR_HEIGHT, "+", Palette.CHART
        ));

        String checkpointText = checkpointLabel();
        headerNextX = layout.contentRight() - 20;
        headerLabelRight = headerNextX - 4;
        int labelX = headerLabelRight - fontRendererObj.getStringWidth(checkpointText);
        headerPrevX = labelX - 22;

        addButton(new ModButton(
                ID_PREV, headerPrevX, layout.headerY() + 3, 20, 16, "<", Palette.NAV
        ));
        addButton(new ModButton(
                ID_NEXT, headerNextX, layout.headerY() + 3, 20, 16, ">", Palette.NAV
        ));

        for (int i = 0; i < definition.jumpCount(); i++) {
            int buttonY = layout.rowStartY() + i * layout.rowH()
                    + (layout.rowH() - layout.rowButtonH()) / 2;
            JumpDefinition reference = definition.jumps().get(i);
            JumpStats stats = selectedMap.jump(checkpoint, i);
            addButton(new DifficultyButton(
                    STRAT_ID_BASE + i,
                    layout.strafeX(), buttonY, layout.difficultyW(), layout.rowButtonH(),
                    stats.strafeTier, stats.strafeTier != reference.strafeTier()
            ));
            addButton(new DifficultyButton(
                    TURN_ID_BASE + i,
                    layout.turnX(), buttonY, layout.difficultyW(), layout.rowButtonH(),
                    stats.turnTier, stats.turnTier != reference.turnTier()
            ));
            addButton(new ModButton(
                    ROW_ID_BASE + i, layout.actionX(), buttonY,
                    layout.actionW(), layout.rowButtonH(),
                    tr("screen.submergedparkour.died_here"), Palette.DANGER
            ));
        }

        int buttonY = layout.footerButtonY();
        int buttonH = layout.footerButtonH();
        undoButton = new ModButton(
                ID_UNDO, layout.contentX(), buttonY, 78, buttonH,
                tr("screen.submergedparkour.undo"), Palette.DEFAULT
        );
        addButton(undoButton);
        resetButton = new ModButton(
                ID_RESET, layout.contentX() + 83, buttonY, 86, buttonH,
                tr("screen.submergedparkour.reset"), Palette.DEFAULT
        );
        addButton(resetButton);
        addButton(new ModButton(
                ID_CLEAR, layout.contentX() + 174, buttonY, 118, buttonH,
                tr("screen.submergedparkour.cleared"), Palette.SUCCESS
        ));
        addButton(new ModButton(
                ID_CLOSE, layout.contentRight() - 46, buttonY, 46, buttonH,
                tr("screen.submergedparkour.close"), Palette.DEFAULT
        ));
        addButton(new ModButton(
                ID_CHART, layout.contentRight() - 46 - 5 - 88, buttonY, 88, buttonH,
                tr("screen.submergedparkour.chart"), Palette.CHART
        ));
        refreshWidgets();
    }

    private void addButton(GuiButton button) {
        this.buttonList.add(button);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (relayoutPending) {
            relayoutPending = false;
            initGui();
        }
    }

    private String checkpointLabel() {
        MapState selected = tracker.map();
        return tr(
                "screen.submergedparkour.checkpoint",
                selected.currentCheckpoint,
                selected.checkpointCount()
        );
    }

    private void stepCheckpoint(int delta) {
        resetConfirm = false;
        tracker.stepCheckpoint(delta);
        statusMessage = tr(
                "status.submergedparkour.checkpoint_changed",
                tracker.map().currentCheckpoint
        );
        relayoutPending = true;
        refreshWidgets();
    }

    private void recordDeath(int jumpIndex) {
        MapState selected = tracker.map();
        int checkpoint = selected.currentCheckpoint;
        if (!selected.id.equals(layoutMapId) || checkpoint != layoutCheckpoint) {
            // A click landed on a button left from the previous checkpoint
            // before updateScreen rebuilt the list.  Never apply it.
            relayoutPending = true;
            return;
        }
        CheckpointDefinition definition = selected.checkpoint(checkpoint);
        if (jumpIndex < 0 || jumpIndex >= definition.jumpCount()) {
            relayoutPending = true;
            return;
        }
        resetConfirm = false;
        JumpDefinition jump = definition.jumps().get(jumpIndex);
        tracker.recordDeath(jumpIndex);
        if (jumpIndex == 0) {
            statusMessage = tr("status.submergedparkour.death_first", jump.name());
        } else {
            statusMessage = tr(
                    "status.submergedparkour.death_later",
                    jumpIndex + 1, jump.name(), jumpIndex
            );
        }
        refreshWidgets();
    }

    private void handleDifficulty(int jumpIndex, boolean strafeColumn, GuiButton button) {
        MapState selected = tracker.map();
        int checkpoint = selected.currentCheckpoint;
        CheckpointDefinition definition = selected.checkpoint(checkpoint);
        if (!selected.id.equals(layoutMapId) || checkpoint != layoutCheckpoint
                || jumpIndex < 0 || jumpIndex >= definition.jumpCount()) {
            relayoutPending = true;
            return;
        }
        resetConfirm = false;
        JumpDefinition reference = definition.jumps().get(jumpIndex);
        JumpStats stats = selected.jump(checkpoint, jumpIndex);
        DifficultyTier before = strafeColumn ? stats.strafeTier : stats.turnTier;
        DifficultyTier referenceTier = strafeColumn
                ? reference.strafeTier() : reference.turnTier();
        DifficultyTier after = tracker.cycleDifficulty(jumpIndex, strafeColumn);
        if (button instanceof DifficultyButton) {
            ((DifficultyButton) button).setTier(after, after != referenceTier);
        }
        statusMessage = tr(
                "status.submergedparkour.difficulty_changed",
                strafeColumn ? "Strat" : "Turn",
                jumpIndex + 1,
                reference.name(),
                difficultyLabel(before, false),
                difficultyLabel(after, false),
                after == referenceTier ? "reference" : "custom"
        );
        refreshWidgets();
    }

    private void handleClear() {
        resetConfirm = false;
        MapState selected = tracker.map();
        int checkpoint = selected.currentCheckpoint;
        int count = selected.checkpoint(checkpoint).jumpCount();
        tracker.recordCheckpointClear();
        statusMessage = tr("status.submergedparkour.cleared", checkpoint, count);
        refreshWidgets();
    }

    private void handleUndo() {
        resetConfirm = false;
        LastAction action = tracker.map().lastAction;
        if (action == null) {
            statusMessage = tr("status.submergedparkour.undo_empty");
            refreshWidgets();
            return;
        }
        int checkpoint = action.checkpoint;
        int jumpNumber = action.jumpIndex + 1;
        LastAction.Type type = action.type;
        if (tracker.undoLast()) {
            statusMessage = type == LastAction.Type.DEATH
                    ? tr("status.submergedparkour.undone_death", checkpoint, jumpNumber)
                    : tr("status.submergedparkour.undone_clear", checkpoint);
        } else {
            statusMessage = tr("status.submergedparkour.undo_failed");
        }
        refreshWidgets();
    }

    private void handleReset() {
        MapState selected = tracker.map();
        if (!resetConfirm) {
            if (!selected.hasAnyRecord(selected.currentCheckpoint)) {
                refreshWidgets();
                return;
            }
            resetConfirm = true;
            statusMessage = tr(
                    "status.submergedparkour.reset_confirm",
                    selected.currentCheckpoint
            );
            refreshWidgets();
            return;
        }
        int checkpoint = selected.currentCheckpoint;
        resetConfirm = false;
        tracker.resetCurrentCheckpoint();
        statusMessage = tr("status.submergedparkour.reset_done", checkpoint);
        refreshWidgets();
    }

    private void openChart() {
        resetConfirm = false;
        tracker.setChartVisible(true);
        mc.displayGuiScreen(null);
    }

    private void refreshWidgets() {
        if (undoButton == null || resetButton == null) {
            return;
        }
        MapState selected = tracker.map();
        int checkpoint = selected.currentCheckpoint;
        undoButton.enabled = selected.lastAction != null;
        resetButton.displayString = tr(
                resetConfirm
                        ? "screen.submergedparkour.reset_confirm"
                        : "screen.submergedparkour.reset"
        );
        resetButton.setPalette(resetConfirm ? Palette.CONFIRM : Palette.DEFAULT);
        resetButton.enabled = resetConfirm || selected.hasAnyRecord(checkpoint);
    }

    private void openDropdown() {
        resetConfirm = false;
        dropdownOpen = true;
        int visible = dropdownVisibleRows();
        int selectedIndex = 0;
        List<MapState> maps = tracker.maps();
        for (int i = 0; i < maps.size(); i++) {
            if (maps.get(i).id.equals(tracker.map().id)) {
                selectedIndex = i;
                break;
            }
        }
        dropdownScroll = selectedIndex >= visible ? selectedIndex - visible + 1 : 0;
        clampDropdownScroll();
        refreshWidgets();
    }

    private void selectMapAt(int index) {
        List<MapState> maps = tracker.maps();
        if (index < 0 || index >= maps.size()) {
            return;
        }
        MapState chosen = maps.get(index);
        boolean changed = !chosen.id.equals(tracker.map().id);
        if (changed) {
            tracker.selectMap(chosen.id);
            statusMessage = tr("status.submergedparkour.map_switched", chosen.name);
            relayoutPending = true;
        }
        dropdownOpen = false;
        resetConfirm = false;
        refreshWidgets();
    }

    private void importMapFromFile() {
        FileDialog dialog = null;
        String directory = null;
        String fileName = null;
        try {
            dialog = new FileDialog((Frame) null, tr("dialog.submergedparkour.import"), FileDialog.LOAD);
            dialog.setFile("*.xlsx");
            dialog.setFilenameFilter((dir, name) ->
                    name != null && name.toLowerCase(Locale.ROOT).endsWith(".xlsx"));
            dialog.setMultipleMode(false);
            dialog.setVisible(true);
            directory = dialog.getDirectory();
            fileName = dialog.getFile();
        } catch (Exception e) {
            statusMessage = tr(
                    "status.submergedparkour.import_failed",
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()
            );
            return;
        } finally {
            if (dialog != null) {
                dialog.dispose();
            }
        }
        if (directory == null || fileName == null) {
            statusMessage = tr("status.submergedparkour.import_cancelled");
            return;
        }
        File chosenFile = new File(directory, fileName);
        try {
            MapImportResult result = tracker.importMap(chosenFile);
            statusMessage = result.updatedExisting()
                    ? tr(
                            "status.submergedparkour.imported_updated",
                            result.mapName(), result.checkpointCount(), result.jumpCount()
                    )
                    : tr(
                            "status.submergedparkour.imported_new",
                            result.mapName(), result.checkpointCount(), result.jumpCount()
                    );
            dropdownOpen = false;
            resetConfirm = false;
            relayoutPending = true;
            refreshWidgets();
        } catch (MapImportException e) {
            statusMessage = tr("status.submergedparkour.import_failed", e.getMessage());
            refreshWidgets();
        }
    }

    private int dropdownX() {
        return layout.contentX();
    }

    private int dropdownY() {
        return layout.toolbarY() + TOOLBAR_HEIGHT + 2;
    }

    private int dropdownWidth() {
        int maximum = MAP_BUTTON_WIDTH;
        for (MapState map : tracker.maps()) {
            maximum = Math.max(maximum, fontRendererObj.getStringWidth(map.name) + 16);
        }
        int available = Math.max(MAP_BUTTON_WIDTH, width - dropdownX() - 4);
        return Math.min(280, Math.min(maximum, available));
    }

    private int dropdownVisibleRows() {
        int available = Math.max(1, (height - dropdownY() - 3) / DROPDOWN_ITEM_HEIGHT);
        return Math.min(tracker.maps().size(), available);
    }

    private void clampDropdownScroll() {
        int maximum = Math.max(0, tracker.maps().size() - dropdownVisibleRows());
        dropdownScroll = Math.max(0, Math.min(maximum, dropdownScroll));
    }

    private int dropdownIndexAt(int mouseX, int mouseY) {
        int x = dropdownX();
        int y = dropdownY();
        int w = dropdownWidth();
        int visible = dropdownVisibleRows();
        if (mouseX < x || mouseX >= x + w || mouseY < y
                || mouseY >= y + visible * DROPDOWN_ITEM_HEIGHT) {
            return -1;
        }
        int index = dropdownScroll + (mouseY - y) / DROPDOWN_ITEM_HEIGHT;
        return index >= 0 && index < tracker.maps().size() ? index : -1;
    }

    private void drawDropdown(int mouseX, int mouseY) {
        if (!dropdownOpen) {
            return;
        }
        List<MapState> maps = tracker.maps();
        int x = dropdownX();
        int y = dropdownY();
        int w = dropdownWidth();
        int visible = dropdownVisibleRows();
        clampDropdownScroll();
        int bottom = y + visible * DROPDOWN_ITEM_HEIGHT;
        Gui.drawRect(x + 2, y + 2, x + w + 2, bottom + 2, 0x60000000);
        GlStateManager.enableAlpha();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        Gui.drawRect(x, y, x + w, bottom, 0xF20B1620);
        drawOutline(x, y, w, bottom - y, 0xFF52879D);
        for (int row = 0; row < visible; row++) {
            int mapIndex = dropdownScroll + row;
            if (mapIndex >= maps.size()) {
                break;
            }
            MapState map = maps.get(mapIndex);
            boolean selected = map.id.equals(tracker.map().id);
            boolean hovered = mouseX >= x && mouseX < x + w
                    && mouseY >= y + row * DROPDOWN_ITEM_HEIGHT
                    && mouseY < y + (row + 1) * DROPDOWN_ITEM_HEIGHT;
            int bg = selected ? 0xFF1D4555 : hovered ? 0xFF233D4F : 0xFF0D1923;
            int itemY = y + row * DROPDOWN_ITEM_HEIGHT;
            Gui.drawRect(x + 1, itemY + 1, x + w - 1, itemY + DROPDOWN_ITEM_HEIGHT - 1, bg);
            String label = fit(map.name, Math.max(1, w - 16));
            fontRendererObj.drawString(
                    label, x + 6, itemY + (DROPDOWN_ITEM_HEIGHT - FONT_HEIGHT) / 2 + 1,
                    selected ? DisplayFormat.COLOR_CYAN : DisplayFormat.COLOR_TEXT
            );
            if (selected) {
                Gui.drawRect(x + 1, itemY + 1, x + 3, itemY + DROPDOWN_ITEM_HEIGHT - 1,
                        DisplayFormat.COLOR_CYAN);
            }
        }
        if (maps.size() > visible) {
            int trackX = x + w - 4;
            Gui.drawRect(trackX, y + 2, trackX + 2, bottom - 2, 0x80314A5C);
            int trackH = bottom - y - 4;
            int thumbH = Math.max(8, trackH * visible / maps.size());
            int maxScroll = Math.max(1, maps.size() - visible);
            int thumbY = y + 2 + (trackH - thumbH) * dropdownScroll / maxScroll;
            Gui.drawRect(trackX, thumbY, trackX + 2, thumbY + thumbH, 0xFF6FDCEB);
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        int wheel = Mouse.getEventDWheel();
        if (dropdownOpen && wheel != 0) {
            int visible = dropdownVisibleRows();
            if (tracker.maps().size() > visible) {
                dropdownScroll += wheel > 0 ? -1 : 1;
                clampDropdownScroll();
            }
            return;
        }
        super.handleMouseInput();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (dropdownOpen) {
            if (mouseButton == 0) {
                int index = dropdownIndexAt(mouseX, mouseY);
                if (index >= 0) {
                    selectMapAt(index);
                }
            }
            dropdownOpen = false;
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        switch (button.id) {
            case ID_PREV:
                stepCheckpoint(-1);
                return;
            case ID_NEXT:
                stepCheckpoint(1);
                return;
            case ID_CLEAR:
                handleClear();
                return;
            case ID_CHART:
                openChart();
                return;
            case ID_CLOSE:
                mc.displayGuiScreen(null);
                return;
            case ID_UNDO:
                handleUndo();
                return;
            case ID_RESET:
                handleReset();
                return;
            case ID_MAP:
                if (dropdownOpen) {
                    dropdownOpen = false;
                    resetConfirm = false;
                    refreshWidgets();
                } else {
                    openDropdown();
                }
                return;
            case ID_IMPORT:
                dropdownOpen = false;
                resetConfirm = false;
                importMapFromFile();
                return;
            default:
                break;
        }
        if (button.id >= STRAT_ID_BASE && button.id < TURN_ID_BASE) {
            handleDifficulty(button.id - STRAT_ID_BASE, true, button);
            return;
        }
        if (button.id >= TURN_ID_BASE) {
            handleDifficulty(button.id - TURN_ID_BASE, false, button);
            return;
        }
        if (button.id >= ROW_ID_BASE) {
            recordDeath(button.id - ROW_ID_BASE);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE && dropdownOpen) {
            dropdownOpen = false;
            return;
        }
        boolean noModifiers = !isShiftKeyDown() && !isCtrlKeyDown() && !isAltKeyDown();
        if (noModifiers && keyCode == Keyboard.KEY_LEFT) {
            stepCheckpoint(-1);
            return;
        }
        if (noModifiers && keyCode == Keyboard.KEY_RIGHT) {
            stepCheckpoint(1);
            return;
        }
        if (isCtrlKeyDown() && !isShiftKeyDown() && !isAltKeyDown()
                && keyCode == Keyboard.KEY_Z) {
            handleUndo();
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE && resetConfirm) {
            resetConfirm = false;
            statusMessage = tr("status.submergedparkour.reset_cancelled");
            refreshWidgets();
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void onGuiClosed() {
        resetConfirm = false;
        dropdownOpen = false;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        // The in-game background is still visible through this dark wash.
        drawGradientRect(0, 0, width, height, 0xA808111B, 0xE0060B12);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        Layout l = layout;
        CheckpointForecast forecast = tracker.forecast();
        drawPanel(l);
        drawHeader(l);
        drawSummary(l, forecast);
        drawTable(l, forecast, mouseX, mouseY);
        drawFooter(l);
        super.drawScreen(mouseX, mouseY, partialTicks);
        drawDropdown(mouseX, mouseY);
    }

    private void drawPanel(Layout l) {
        Gui.drawRect(
                l.panelX() + 4, l.panelY() + 4,
                l.panelX() + l.panelW() + 4, l.panelY() + l.panelH() + 4,
                0x60000000
        );
        Gui.drawRect(
                l.panelX(), l.panelY(),
                l.panelX() + l.panelW(), l.panelY() + l.panelH(),
                PANEL
        );
        Gui.drawRect(
                l.panelX(), l.panelY() + l.panelH() / 2,
                l.panelX() + l.panelW(), l.panelY() + l.panelH(),
                PANEL_LOW
        );
        drawOutline(l.panelX(), l.panelY(), l.panelW(), l.panelH(), PANEL_BORDER);
        Gui.drawRect(
                l.panelX(), l.panelY(),
                l.panelX() + l.panelW(), l.panelY() + 2,
                DisplayFormat.COLOR_CYAN
        );
        Gui.drawRect(
                l.panelX(), l.panelY() + 2,
                l.panelX() + l.panelW(), l.panelY() + 3,
                0x334DE6F6
        );
    }

    private void drawHeader(Layout l) {
        Gui.drawRect(
                l.contentX(), l.headerY() + 1,
                l.contentX() + 3, l.headerY() + 18,
                DisplayFormat.COLOR_CYAN
        );
        int titleX = l.contentX() + 10;
        MapState selected = tracker.map();
        String title = tr("screen.submergedparkour.title", selected.name);
        fontRendererObj.drawString(title, titleX, l.headerY() + 5, DisplayFormat.COLOR_TEXT);

        String meta = tr(
                "screen.submergedparkour.meta",
                selected.name,
                selected.jumpCount()
        );
        int metaX = titleX + fontRendererObj.getStringWidth(title) + 8;
        if (metaX + fontRendererObj.getStringWidth(meta) < headerPrevX - 8) {
            fontRendererObj.drawString(meta, metaX, l.headerY() + 6, DisplayFormat.COLOR_FAINT);
        }

        String checkpointText = checkpointLabel();
        int labelX = headerLabelRight - fontRendererObj.getStringWidth(checkpointText);
        fontRendererObj.drawString(
                checkpointText,
                labelX,
                l.headerY() + 6,
                DisplayFormat.COLOR_TEXT
        );
    }

    private void drawSummary(Layout l, CheckpointForecast forecast) {
        int left = l.contentX();
        int top = l.summaryY();
        int right = l.contentRight();
        int bottom = top + l.summaryH();
        Gui.drawRect(left, top, right, bottom, SUMMARY_BG);
        drawOutline(left, top, right - left, bottom - top, SUMMARY_BORDER);
        Gui.drawRect(left, top, left + 3, bottom, DisplayFormat.COLOR_CYAN);

        fontRendererObj.drawString(
                tr("screen.submergedparkour.clear_label"),
                left + 11, top + 7, 0xFFC1D4E2
        );
        fontRendererObj.drawString(
                tr("screen.submergedparkour.clear_formula"),
                left + 11, top + 21, DisplayFormat.COLOR_FAINT
        );

        String value = DisplayFormat.percent(forecast.nextClearProbability());
        float scale = 1.35F;
        float valueWidth = fontRendererObj.getStringWidth(value) * scale;
        float valueX = right - 10 - valueWidth;
        GlStateManager.pushMatrix();
        GlStateManager.translate(valueX, top + 3, 0.0F);
        GlStateManager.scale(scale, scale, 1.0F);
        fontRendererObj.drawString(
                value, 0, 0,
                DisplayFormat.probabilityColor(forecast.nextClearProbability())
        );
        GlStateManager.popMatrix();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void drawTable(
            Layout l, CheckpointForecast forecast, int mouseX, int mouseY
    ) {
        int headerY = l.tableHeaderY();
        fontRendererObj.drawString("#", l.indexX(), headerY, DisplayFormat.COLOR_MUTED);
        fontRendererObj.drawString(
                tr("table.submergedparkour.jump"), l.nameX(), headerY, DisplayFormat.COLOR_MUTED
        );
        drawCenteredAt(
                tr("table.submergedparkour.strafe"),
                l.strafeX() + l.difficultyW() / 2, headerY, DisplayFormat.COLOR_MUTED
        );
        drawCenteredAt(
                tr("table.submergedparkour.turn"),
                l.turnX() + l.difficultyW() / 2, headerY, DisplayFormat.COLOR_MUTED
        );
        drawRight(tr("table.submergedparkour.attempts"), l.attemptsRight(), headerY,
                DisplayFormat.COLOR_MUTED);
        drawRight(tr("table.submergedparkour.successes"), l.successesRight(), headerY,
                DisplayFormat.COLOR_MUTED);
        drawRight(tr("table.submergedparkour.observed"), l.observedRight(), headerY,
                DisplayFormat.COLOR_MUTED);
        drawRight(tr("table.submergedparkour.next"), l.nextRight(), headerY,
                DisplayFormat.COLOR_MUTED);
        drawRight(tr("table.submergedparkour.record"), l.actionX() + l.actionW(), headerY,
                DisplayFormat.COLOR_MUTED);
        Gui.drawRect(
                l.contentX(), l.tableHeaderY() + 11,
                l.contentRight(), l.tableHeaderY() + 12,
                0x553C6476
        );

        List<JumpForecast> jumps = forecast.jumps();
        for (int i = 0; i < jumps.size(); i++) {
            JumpForecast row = jumps.get(i);
            JumpDefinition definition = row.definition();
            int rowY = l.rowStartY() + i * l.rowH();
            int rowBottom = rowY + l.rowH();
            boolean hovered = mouseX >= l.contentX() && mouseX < l.contentRight()
                    && mouseY >= rowY && mouseY < rowBottom;
            int background = hovered ? ROW_HOVER : (i % 2 == 0 ? ROW_A : ROW_B);
            Gui.drawRect(l.contentX(), rowY, l.contentRight(), rowBottom, background);
            Gui.drawRect(l.contentX(), rowBottom - 1, l.contentRight(), rowBottom, ROW_SEPARATOR);
            if (row.attempts() > 0) {
                Gui.drawRect(l.contentX(), rowY + 1, l.contentX() + 2, rowBottom - 1,
                        RECORDED_ACCENT);
            }

            int textY = rowY + (l.rowH() - 8) / 2;
            String index = String.format(Locale.ROOT, "%02d", definition.index());
            fontRendererObj.drawString(index, l.indexX(), textY, DisplayFormat.COLOR_FAINT);
            String name = fit(definition.name(), Math.max(1, l.nameW() - 3));
            fontRendererObj.drawString(name, l.nameX(), textY, DisplayFormat.COLOR_TEXT);

            drawRight(DisplayFormat.count(row.attempts()), l.attemptsRight(), textY,
                    DisplayFormat.COLOR_TEXT);
            drawRight(DisplayFormat.count(row.successes()), l.successesRight(), textY,
                    DisplayFormat.COLOR_TEXT);
            drawRight(
                    DisplayFormat.observedPercent(row.observedRate()),
                    l.observedRight(), textY,
                    row.attempts() == 0 ? DisplayFormat.COLOR_FAINT : 0xFFC9D8E4
            );
            drawRight(
                    DisplayFormat.percent(row.nextSuccess()),
                    l.nextRight(), textY,
                    DisplayFormat.probabilityColor(row.nextSuccess())
            );
        }
    }

    private void drawFooter(Layout l) {
        String status = tracker.lastSaveFailed()
                ? tr("status.submergedparkour.save_failed")
                : statusMessage;
        int statusColor = tracker.lastSaveFailed()
                ? DisplayFormat.COLOR_RED
                : DisplayFormat.COLOR_MUTED;
        fontRendererObj.drawString(
                fit(status == null ? "" : status, Math.max(1, l.contentW())),
                l.contentX(), l.footerInfoY(), statusColor
        );
    }

    private void drawRight(String text, int right, int y, int color) {
        fontRendererObj.drawString(text, right - fontRendererObj.getStringWidth(text), y, color);
    }

    private void drawCenteredAt(String text, int centerX, int y, int color) {
        fontRendererObj.drawString(
                text, centerX - fontRendererObj.getStringWidth(text) / 2, y, color
        );
    }

    private static void drawOutline(int x, int y, int width, int height, int color) {
        Gui.drawRect(x, y, x + width, y + 1, color);
        Gui.drawRect(x, y + height - 1, x + width, y + height, color);
        Gui.drawRect(x, y + 1, x + 1, y + height - 1, color);
        Gui.drawRect(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    private static String difficultyLabel(DifficultyTier tier, boolean custom) {
        String label;
        switch (tier) {
            case NO:
                label = tr("difficulty.submergedparkour.no");
                break;
            case EASY:
                label = tr("difficulty.submergedparkour.easy");
                break;
            case MEDIUM:
                label = tr("difficulty.submergedparkour.medium");
                break;
            case HARD:
                label = tr("difficulty.submergedparkour.hard");
                break;
            default:
                label = tier.name();
                break;
        }
        return custom ? label + "*" : label;
    }

    private static String tr(String key, Object... args) {
        if (args.length == 0) {
            return StatCollector.translateToLocal(key);
        }
        return StatCollector.translateToLocalFormatted(key, args);
    }

    private String fit(String text, int maxWidth) {
        return fit(fontRendererObj, text, maxWidth);
    }

    private static String fit(FontRenderer font, String text, int maxWidth) {
        if (font.getStringWidth(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "...";
        int available = maxWidth - font.getStringWidth(ellipsis);
        if (available <= 0) {
            return font.trimStringToWidth(text, Math.max(0, maxWidth));
        }
        return font.trimStringToWidth(text, available) + ellipsis;
    }

    private static final class Layout {
        private final int panelX;
        private final int panelY;
        private final int panelW;
        private final int panelH;
        private final int contentX;
        private final int contentRight;
        private final int contentW;
        private final int toolbarY;
        private final int headerY;
        private final int summaryY;
        private final int summaryH;
        private final int tableHeaderY;
        private final int rowStartY;
        private final int rowH;
        private final int rowButtonH;
        private final int footerInfoY;
        private final int footerButtonY;
        private final int footerButtonH;
        private final int indexX;
        private final int nameX;
        private final int nameW;
        private final int difficultyW;
        private final int strafeX;
        private final int turnX;
        private final int strafeRight;
        private final int turnRight;
        private final int attemptsRight;
        private final int successesRight;
        private final int observedRight;
        private final int nextRight;
        private final int actionX;
        private final int actionW;

        private Layout(
                int panelX, int panelY, int panelW, int panelH,
                int contentX, int contentRight, int contentW,
                int toolbarY,
                int headerY, int summaryY, int summaryH,
                int tableHeaderY, int rowStartY, int rowH, int rowButtonH,
                int footerInfoY, int footerButtonY, int footerButtonH,
                int indexX, int nameX, int nameW,
                int difficultyW, int strafeX, int turnX,
                int strafeRight, int turnRight, int attemptsRight, int successesRight,
                int observedRight, int nextRight,
                int actionX, int actionW
        ) {
            this.panelX = panelX;
            this.panelY = panelY;
            this.panelW = panelW;
            this.panelH = panelH;
            this.contentX = contentX;
            this.contentRight = contentRight;
            this.contentW = contentW;
            this.toolbarY = toolbarY;
            this.headerY = headerY;
            this.summaryY = summaryY;
            this.summaryH = summaryH;
            this.tableHeaderY = tableHeaderY;
            this.rowStartY = rowStartY;
            this.rowH = rowH;
            this.rowButtonH = rowButtonH;
            this.footerInfoY = footerInfoY;
            this.footerButtonY = footerButtonY;
            this.footerButtonH = footerButtonH;
            this.indexX = indexX;
            this.nameX = nameX;
            this.nameW = nameW;
            this.difficultyW = difficultyW;
            this.strafeX = strafeX;
            this.turnX = turnX;
            this.strafeRight = strafeRight;
            this.turnRight = turnRight;
            this.attemptsRight = attemptsRight;
            this.successesRight = successesRight;
            this.observedRight = observedRight;
            this.nextRight = nextRight;
            this.actionX = actionX;
            this.actionW = actionW;
        }

        static Layout compute(int screenWidth, int screenHeight, int rowCount) {
            int panelWidth = Math.min(Math.max(340, screenWidth - 12), 1040);
            int maxPanelHeight = Math.max(120, screenHeight - 8);
            int fixedVertical = 142;
            int preferredRowHeight = 18;
            int rowHeight = preferredRowHeight;
            int preferredPanelHeight = fixedVertical + rowCount * preferredRowHeight;
            if (preferredPanelHeight > maxPanelHeight) {
                rowHeight = Math.max(13, Math.min(18, (maxPanelHeight - fixedVertical) / rowCount));
            }
            int panelHeight = Math.min(maxPanelHeight, fixedVertical + rowCount * rowHeight);
            int contentWidth = panelWidth - 24;
            int panelX = (screenWidth - panelWidth) / 2;
            int panelY = Math.max(2, (screenHeight - panelHeight) / 2);
            int contentX = panelX + 12;
            int contentRight = panelX + panelWidth - 12;

            int toolbarY = panelY + 6;
            int headerY = panelY + 26;
            int summaryY = panelY + 50;
            int summaryHeight = 34;
            int tableHeaderY = panelY + 90;
            int rowStartY = panelY + 103;
            int footerInfoY = rowStartY + rowCount * rowHeight + 3;
            int footerButtonY = footerInfoY + 12;
            int footerButtonHeight = 18;

            int actionWidth = 62;
            int actionX = contentRight - actionWidth;
            int nextRight = actionX - 5;
            int observedRight = nextRight - 50 - 5;
            int successesRight = observedRight - 46 - 5;
            int attemptsRight = successesRight - 32 - 5;
            int difficultyWidth = 46;
            int turnRight = attemptsRight - 32 - 5;
            int turnX = turnRight - difficultyWidth;
            int strafeRight = turnX - 5;
            int strafeX = strafeRight - difficultyWidth;
            int nameX = contentX + 28;
            int nameW = strafeX - 5 - nameX;

            return new Layout(
                    panelX, panelY, panelWidth, panelHeight,
                    contentX, contentRight, contentWidth,
                    toolbarY,
                    headerY, summaryY, summaryHeight,
                    tableHeaderY, rowStartY, rowHeight, Math.max(12, rowHeight - 2),
                    footerInfoY, footerButtonY, footerButtonHeight,
                    contentX + 8, nameX, Math.max(10, nameW),
                    difficultyWidth, strafeX, turnX,
                    strafeRight, turnRight, attemptsRight, successesRight,
                    observedRight, nextRight, actionX, actionWidth
            );
        }

        int panelX() { return panelX; }
        int panelY() { return panelY; }
        int panelW() { return panelW; }
        int panelH() { return panelH; }
        int contentX() { return contentX; }
        int contentRight() { return contentRight; }
        int contentW() { return contentW; }
        int toolbarY() { return toolbarY; }
        int headerY() { return headerY; }
        int summaryY() { return summaryY; }
        int summaryH() { return summaryH; }
        int tableHeaderY() { return tableHeaderY; }
        int rowStartY() { return rowStartY; }
        int rowH() { return rowH; }
        int rowButtonH() { return rowButtonH; }
        int footerInfoY() { return footerInfoY; }
        int footerButtonY() { return footerButtonY; }
        int footerButtonH() { return footerButtonH; }
        int indexX() { return indexX; }
        int nameX() { return nameX; }
        int nameW() { return nameW; }
        int difficultyW() { return difficultyW; }
        int strafeX() { return strafeX; }
        int turnX() { return turnX; }
        int strafeRight() { return strafeRight; }
        int turnRight() { return turnRight; }
        int attemptsRight() { return attemptsRight; }
        int successesRight() { return successesRight; }
        int observedRight() { return observedRight; }
        int nextRight() { return nextRight; }
        int actionX() { return actionX; }
        int actionW() { return actionW; }
    }

    private enum Palette {
        DEFAULT(0xFF1A2A38, 0xFF274157, 0xFF3D657B),
        NAV(0xFF172C3B, 0xFF25475D, 0xFF3E6A80),
        DANGER(0xFF572B36, 0xFF7A3C4B, 0xFFB46270),
        SUCCESS(0xFF1B5948, 0xFF27765F, 0xFF51BC9A),
        CONFIRM(0xFF8B2F36, 0xFFB3424A, 0xFFFF7F8B),
        CHART(0xFF164C57, 0xFF206675, 0xFF52C8D8),
        MAP(0xFF163245, 0xFF244C65, 0xFF4C839B);

        final int base;
        final int hover;
        final int border;

        Palette(int base, int hover, int border) {
            this.base = base;
            this.hover = hover;
            this.border = border;
        }
    }

    /** Clickable colour-coded reference/custom difficulty cell. */
    private static final class DifficultyButton extends GuiButton {
        private DifficultyTier tier;

        private DifficultyButton(
                int id, int x, int y, int width, int height,
                DifficultyTier tier, boolean custom
        ) {
            super(id, x, y, width, height, difficultyLabel(tier, custom));
            this.tier = tier;
        }

        void setTier(DifficultyTier tier, boolean custom) {
            this.tier = tier;
            this.displayString = difficultyLabel(tier, custom);
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY) {
            if (!this.visible) {
                return;
            }
            FontRenderer font = mc.fontRendererObj;
            this.hovered = mouseX >= this.xPosition && mouseY >= this.yPosition
                    && mouseX < this.xPosition + this.width
                    && mouseY < this.yPosition + this.height;
            Gui.drawRect(
                    this.xPosition, this.yPosition,
                    this.xPosition + this.width, this.yPosition + this.height,
                    this.hovered ? 0xFF233B4C : 0xFF14232F
            );
            int tierColor = DisplayFormat.difficultyColor(this.tier);
            drawOutline(
                    this.xPosition, this.yPosition, this.width, this.height,
                    this.hovered ? tierColor : 0xFF3A5264
            );
            String label = fit(font, this.displayString, Math.max(0, this.width - 4));
            int textX = this.xPosition + (this.width - font.getStringWidth(label)) / 2;
            int textY = this.yPosition + (this.height - FONT_HEIGHT) / 2 + 1;
            font.drawStringWithShadow(label, textX, textY, tierColor);
        }
    }

    private static final class ModButton extends GuiButton {
        private Palette palette;

        private ModButton(
                int id, int x, int y, int width, int height,
                String text, Palette palette
        ) {
            super(id, x, y, width, height, text);
            this.palette = palette;
        }

        void setPalette(Palette palette) {
            this.palette = palette;
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY) {
            if (!this.visible) {
                return;
            }
            FontRenderer font = mc.fontRendererObj;
            this.hovered = mouseX >= this.xPosition && mouseY >= this.yPosition
                    && mouseX < this.xPosition + this.width
                    && mouseY < this.yPosition + this.height;
            int background;
            if (!this.enabled) {
                background = 0xFF252E37;
            } else if (this.hovered) {
                background = this.palette.hover;
            } else {
                background = this.palette.base;
            }
            Gui.drawRect(
                    this.xPosition, this.yPosition,
                    this.xPosition + this.width, this.yPosition + this.height,
                    background
            );
            drawOutline(
                    this.xPosition, this.yPosition, this.width, this.height,
                    this.enabled ? this.palette.border : 0xFF43515D
            );
            String label = fit(font, this.displayString, Math.max(0, this.width - 5));
            int textX = this.xPosition + (this.width - font.getStringWidth(label)) / 2;
            int textY = this.yPosition + (this.height - FONT_HEIGHT) / 2 + 1;
            font.drawStringWithShadow(
                    label, textX, textY,
                    this.enabled ? 0xFFF1F7FB : 0xFF77838F
            );
        }
    }
}
