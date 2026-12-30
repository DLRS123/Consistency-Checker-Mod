package dev.submergedparkour.client;

import dev.submergedparkour.importer.MapImportException;
import dev.submergedparkour.model.CheckpointDefinition;
import dev.submergedparkour.model.CheckpointForecast;
import dev.submergedparkour.model.DifficultyTier;
import dev.submergedparkour.model.JumpDefinition;
import dev.submergedparkour.model.JumpForecast;
import dev.submergedparkour.model.JumpStats;
import dev.submergedparkour.model.LastAction;
import dev.submergedparkour.model.MapImportPreview;
import dev.submergedparkour.model.MapImportResult;
import dev.submergedparkour.model.MapState;
import dev.submergedparkour.model.StatsTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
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
    private static final int ID_DELETE_MAP = 9;
    private static final int ID_MODAL_CONFIRM = 10;
    private static final int ID_MODAL_CANCEL = 11;
    private static final int ROW_ID_BASE = 1000;
    private static final int STRAT_ID_BASE = 2000;
    private static final int TURN_ID_BASE = 3000;
    private static final int DELETE_JUMP_ID_BASE = 4000;
    private static final int ADD_JUMP_ID_BASE = 5000;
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
    private ModButton deleteMapButton;
    private ModButton modalPrimaryButton;
    private ModButton modalCancelButton;
    private boolean resetConfirm;
    private boolean deleteMapConfirm;
    private boolean relayoutPending;
    private boolean dropdownOpen;
    private int dropdownScroll;
    private String statusMessage;
    private int rowScroll;
    private int scrollToJump = -1;
    private boolean scrollbarDragging;
    private int scrollbarGrabOffset;
    private ModalMode modalMode = ModalMode.NONE;
    private MapImportPreview pendingImport;
    private int modalAfterJump = -1;
    private GuiTextField jumpNameField;
    private String modalError;
    private int modalX;
    private int modalY;
    private int modalWidth;
    private int modalHeight;

    public StatsScreen(StatsTracker tracker) {
        this.tracker = tracker;
    }

    @Override
    public void initGui() {
        this.buttonList.clear();
        this.dropdownOpen = false;
        MapState selectedMap = tracker.map();
        int checkpoint = selectedMap.currentCheckpoint;
        String previousMapId = this.layoutMapId;
        int previousCheckpoint = this.layoutCheckpoint;
        CheckpointDefinition definition = selectedMap.checkpoint(checkpoint);
        this.layout = Layout.compute(
                width, height, definition.jumpCount(), !selectedMap.builtin
        );
        this.layoutCheckpoint = checkpoint;
        this.layoutMapId = selectedMap.id;
        if (!selectedMap.id.equals(previousMapId) || checkpoint != previousCheckpoint) {
            this.rowScroll = 0;
            this.scrollbarDragging = false;
        }
        clampRowScroll();
        if (scrollToJump >= 0) {
            ensureRowVisible(scrollToJump);
            scrollToJump = -1;
        }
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
        deleteMapButton = new ModButton(
                ID_DELETE_MAP, layout.contentX() + MAP_BUTTON_WIDTH + 30,
                layout.toolbarY(), 86, TOOLBAR_HEIGHT,
                tr("screen.submergedparkour.delete_map"),
                Palette.DANGER
        );
        addButton(deleteMapButton);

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

        int firstVisible = layout.scrollable() ? rowScroll : 0;
        int lastVisible = Math.min(definition.jumpCount(),
                firstVisible + layout.viewportRows());
        for (int i = firstVisible; i < lastVisible; i++) {
            int visualRow = i - firstVisible;
            int buttonY = layout.rowStartY() + visualRow * layout.rowH()
                    + (layout.rowH() - layout.rowButtonH()) / 2;
            if (layout.editable()) {
                addButton(new ModButton(
                        DELETE_JUMP_ID_BASE + i, layout.deleteJumpX(), buttonY,
                        layout.editButtonW(), layout.rowButtonH(),
                        tr("button.submergedparkour.delete_jump"), Palette.DANGER
                ));
                addButton(new ModButton(
                        ADD_JUMP_ID_BASE + i, layout.addJumpX(), buttonY,
                        layout.editButtonW(), layout.rowButtonH(),
                        tr("button.submergedparkour.add_jump"), Palette.CHART
                ));
            }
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
        if (modalMode != ModalMode.NONE) {
            layoutModal();
        }
    }

    private void clampRowScroll() {
        int maximum = Math.max(0, layout.totalRows() - layout.viewportRows());
        rowScroll = Math.max(0, Math.min(maximum, rowScroll));
    }

    private void ensureRowVisible(int jumpIndex) {
        if (!layout.scrollable()) {
            rowScroll = 0;
            return;
        }
        if (jumpIndex < rowScroll) {
            rowScroll = jumpIndex;
        } else if (jumpIndex >= rowScroll + layout.viewportRows()) {
            rowScroll = jumpIndex - layout.viewportRows() + 1;
        }
        clampRowScroll();
    }

    /** Scroll by a delta; negative moves toward row 1. */
    private void scrollRows(int delta) {
        setRowScroll(rowScroll + delta);
    }

    private void setRowScroll(int requested) {
        if (layout == null || !layout.scrollable()) {
            rowScroll = 0;
            return;
        }
        int maximum = Math.max(0, layout.totalRows() - layout.viewportRows());
        int next = Math.max(0, Math.min(maximum, requested));
        if (next != rowScroll) {
            rowScroll = next;
            relayoutPending = true;
        }
    }

    private boolean isOnScrollbar(int mouseX, int mouseY) {
        if (layout == null || !layout.scrollable()) {
            return false;
        }
        int trackTop = scrollTrackTop();
        int trackBottom = scrollTrackBottom();
        return mouseX >= layout.contentRight() + 1
                && mouseX < layout.contentRight() + 10
                && mouseY >= trackTop && mouseY <= trackBottom;
    }

    private int scrollTrackTop() {
        return layout.rowStartY() + 1;
    }

    private int scrollTrackBottom() {
        return layout.rowStartY() + layout.viewportRows() * layout.rowH() - 1;
    }

    private int scrollbarThumbHeight() {
        int trackHeight = scrollTrackBottom() - scrollTrackTop();
        int total = Math.max(1, layout.totalRows());
        return Math.max(14, trackHeight * layout.viewportRows() / total);
    }

    private int scrollbarThumbTop() {
        int trackTop = scrollTrackTop();
        int travel = Math.max(0, scrollTrackBottom() - trackTop - scrollbarThumbHeight());
        int maxScroll = Math.max(1, layout.totalRows() - layout.viewportRows());
        return trackTop + travel * rowScroll / maxScroll;
    }

    private void updateScrollbarDrag(int mouseY) {
        int trackTop = scrollTrackTop();
        int trackHeight = scrollTrackBottom() - trackTop;
        int thumbHeight = scrollbarThumbHeight();
        int travel = trackHeight - thumbHeight;
        if (travel <= 0) {
            setRowScroll(0);
            return;
        }
        int top = mouseY - scrollbarGrabOffset;
        double fraction = (double) (top - trackTop) / travel;
        int maxScroll = Math.max(0, layout.totalRows() - layout.viewportRows());
        setRowScroll((int) Math.round(fraction * maxScroll));
    }

    private void handleDeleteMap() {
        MapState selected = tracker.map();
        if (selected.builtin) {
            statusMessage = tr("status.submergedparkour.delete_builtin");
            deleteMapConfirm = false;
            refreshWidgets();
            return;
        }
        if (!deleteMapConfirm) {
            deleteMapConfirm = true;
            resetConfirm = false;
            statusMessage = tr("status.submergedparkour.delete_map_confirm", selected.name);
            refreshWidgets();
            return;
        }
        String deletedName = selected.name;
        deleteMapConfirm = false;
        tracker.deleteSelectedMap();
        rowScroll = 0;
        scrollToJump = -1;
        scrollbarDragging = false;
        statusMessage = tr("status.submergedparkour.delete_map_done", deletedName);
        relayoutPending = true;
        refreshWidgets();
    }

    private void handleDeleteJump(int jumpIndex) {
        MapState selected = tracker.map();
        if (selected.builtin) {
            statusMessage = tr("status.submergedparkour.builtin_readonly");
            refreshWidgets();
            return;
        }
        int checkpoint = selected.currentCheckpoint;
        if (!selected.id.equals(layoutMapId) || checkpoint != layoutCheckpoint) {
            relayoutPending = true;
            return;
        }
        CheckpointDefinition definition = selected.checkpoint(checkpoint);
        if (jumpIndex < 0 || jumpIndex >= definition.jumpCount()) {
            relayoutPending = true;
            return;
        }
        if (definition.jumpCount() <= 1) {
            statusMessage = tr("status.submergedparkour.jump_delete_only");
            refreshWidgets();
            return;
        }
        JumpDefinition removed = definition.jumps().get(jumpIndex);
        try {
            tracker.deleteJump(jumpIndex);
        } catch (RuntimeException e) {
            statusMessage = tr("status.submergedparkour.jump_edit_failed",
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            refreshWidgets();
            return;
        }
        statusMessage = tr(
                "status.submergedparkour.jump_deleted",
                jumpIndex + 1, removed.name(), checkpoint
        );
        relayoutPending = true;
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
        deleteMapConfirm = false;
        scrollToJump = -1;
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
        if (undoButton == null || resetButton == null || deleteMapButton == null) {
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
        deleteMapButton.displayString = tr(
                deleteMapConfirm
                        ? "screen.submergedparkour.delete_map_confirm"
                        : "screen.submergedparkour.delete_map"
        );
        deleteMapButton.setPalette(deleteMapConfirm ? Palette.CONFIRM : Palette.DANGER);
        deleteMapButton.enabled = !selected.builtin;
    }

    private void openDropdown() {
        resetConfirm = false;
        deleteMapConfirm = false;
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
        deleteMapConfirm = false;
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
            MapImportPreview preview = tracker.prepareImport(chosenFile);
            if (preview.existing()) {
                openOverwriteModal(preview);
                return;
            }
            applyImportResult(tracker.applyImport(preview, false));
        } catch (MapImportException e) {
            statusMessage = tr("status.submergedparkour.import_failed", e.getMessage());
            refreshWidgets();
        }
    }

    private void applyImportResult(MapImportResult result) {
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
        deleteMapConfirm = false;
        rowScroll = 0;
        scrollToJump = -1;
        relayoutPending = true;
        refreshWidgets();
    }

    private void openOverwriteModal(MapImportPreview preview) {
        closeModal();
        pendingImport = preview;
        modalMode = ModalMode.OVERWRITE_IMPORT;
        dropdownOpen = false;
        resetConfirm = false;
        deleteMapConfirm = false;
        scrollbarDragging = false;
        layoutModal();
        refreshWidgets();
    }

    private void openAddJumpModal(int afterJumpIndex) {
        MapState selected = tracker.map();
        if (selected.builtin) {
            statusMessage = tr("status.submergedparkour.builtin_readonly");
            refreshWidgets();
            return;
        }
        if (afterJumpIndex < 0
                || afterJumpIndex >= selected.checkpoint(selected.currentCheckpoint).jumpCount()) {
            relayoutPending = true;
            return;
        }
        closeModal();
        modalMode = ModalMode.ADD_JUMP;
        modalAfterJump = afterJumpIndex;
        dropdownOpen = false;
        resetConfirm = false;
        deleteMapConfirm = false;
        scrollbarDragging = false;
        layoutModal();
        refreshWidgets();
    }

    private void closeModal() {
        modalMode = ModalMode.NONE;
        pendingImport = null;
        modalAfterJump = -1;
        jumpNameField = null;
        modalPrimaryButton = null;
        modalCancelButton = null;
        modalError = null;
    }

    private void layoutModal() {
        if (modalMode == ModalMode.NONE) {
            modalPrimaryButton = null;
            modalCancelButton = null;
            return;
        }
        modalWidth = Math.min(360, Math.max(180, width - 24));
        modalHeight = modalMode == ModalMode.ADD_JUMP ? 146 : 142;
        modalX = (width - modalWidth) / 2;
        modalY = (height - modalHeight) / 2;

        String primaryKey;
        String cancelKey;
        if (modalMode == ModalMode.ADD_JUMP) {
            String previous = jumpNameField == null ? "" : jumpNameField.getText();
            jumpNameField = new GuiTextField(
                    901, fontRendererObj,
                    modalX + 20, modalY + 56, modalWidth - 40, 18
            );
            jumpNameField.setMaxStringLength(StatsTracker.MAX_JUMP_NAME_LENGTH);
            jumpNameField.setText(previous);
            jumpNameField.setFocused(true);
            primaryKey = "modal.submergedparkour.add_jump";
            cancelKey = "modal.submergedparkour.cancel";
        } else {
            jumpNameField = null;
            primaryKey = "modal.submergedparkour.overwrite";
            cancelKey = "modal.submergedparkour.cancel_import";
        }
        String primaryLabel = tr(primaryKey);
        String cancelLabel = tr(cancelKey);
        int primaryWidth = Math.max(56, fontRendererObj.getStringWidth(primaryLabel) + 22);
        int cancelWidth = Math.max(48, fontRendererObj.getStringWidth(cancelLabel) + 22);
        int gap = 8;
        int startX = modalX + (modalWidth - primaryWidth - gap - cancelWidth) / 2;
        int buttonY = modalY + modalHeight - 29;
        modalPrimaryButton = new ModButton(
                ID_MODAL_CONFIRM, startX, buttonY, primaryWidth, 18,
                primaryLabel,
                modalMode == ModalMode.ADD_JUMP ? Palette.SUCCESS : Palette.CONFIRM
        );
        modalCancelButton = new ModButton(
                ID_MODAL_CANCEL, startX + primaryWidth + gap, buttonY, cancelWidth, 18,
                cancelLabel, Palette.DEFAULT
        );
    }

    private void handleModalConfirm() {
        if (modalMode == ModalMode.ADD_JUMP) {
            submitAddJump();
        } else if (modalMode == ModalMode.OVERWRITE_IMPORT) {
            confirmOverwriteImport();
        }
    }

    private void handleModalCancel() {
        if (modalMode == ModalMode.ADD_JUMP) {
            closeModal();
            statusMessage = tr("status.submergedparkour.jump_add_cancelled");
        } else if (modalMode == ModalMode.OVERWRITE_IMPORT) {
            closeModal();
            statusMessage = tr("status.submergedparkour.import_cancelled");
        }
        refreshWidgets();
    }

    private void submitAddJump() {
        if (modalMode != ModalMode.ADD_JUMP || jumpNameField == null) {
            return;
        }
        String name = jumpNameField.getText() == null
                ? "" : jumpNameField.getText().trim().replaceAll("\\s+", " ");
        if (name.isEmpty()) {
            modalError = tr("modal.submergedparkour.name_required");
            return;
        }
        if (name.length() > StatsTracker.MAX_JUMP_NAME_LENGTH) {
            modalError = tr("modal.submergedparkour.name_too_long",
                    StatsTracker.MAX_JUMP_NAME_LENGTH);
            return;
        }
        int afterIndex = modalAfterJump;
        int insertedIndex = afterIndex + 1;
        try {
            tracker.insertJumpAfter(afterIndex, name);
        } catch (RuntimeException e) {
            modalError = tr("status.submergedparkour.jump_edit_failed",
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            return;
        }
        closeModal();
        statusMessage = tr(
                "status.submergedparkour.jump_added",
                insertedIndex + 1, name, afterIndex + 1
        );
        scrollToJump = insertedIndex;
        relayoutPending = true;
        refreshWidgets();
    }

    private void confirmOverwriteImport() {
        if (modalMode != ModalMode.OVERWRITE_IMPORT || pendingImport == null) {
            return;
        }
        MapImportPreview preview = pendingImport;
        closeModal();
        try {
            applyImportResult(tracker.applyImport(preview, true));
        } catch (RuntimeException e) {
            statusMessage = tr("status.submergedparkour.import_failed",
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            refreshWidgets();
        }
    }

    private void drawModal(int mouseX, int mouseY) {
        if (modalMode == ModalMode.NONE) {
            return;
        }
        drawGradientRect(0, 0, width, height, 0x99060B12, 0xCC060B12);
        Gui.drawRect(
                modalX + 4, modalY + 4,
                modalX + modalWidth + 4, modalY + modalHeight + 4,
                0x60000000
        );
        Gui.drawRect(modalX, modalY, modalX + modalWidth, modalY + modalHeight, PANEL);
        drawOutline(modalX, modalY, modalWidth, modalHeight, PANEL_BORDER);
        Gui.drawRect(modalX, modalY, modalX + modalWidth, modalY + 2, DisplayFormat.COLOR_CYAN);
        int textX = modalX + 16;
        int textWidth = modalWidth - 32;
        if (modalMode == ModalMode.ADD_JUMP) {
            fontRendererObj.drawString(
                    tr("modal.submergedparkour.add_jump_title"),
                    textX, modalY + 12, DisplayFormat.COLOR_TEXT
            );
            MapState selected = tracker.map();
            int checkpoint = selected.currentCheckpoint;
            String previousName = selected.checkpoint(checkpoint)
                    .jumps().get(modalAfterJump).name();
            String context = tr(
                    "modal.submergedparkour.add_jump_context",
                    checkpoint, modalAfterJump + 1, previousName
            );
            fontRendererObj.drawString(
                    fit(context, textWidth), textX, modalY + 30, DisplayFormat.COLOR_MUTED
            );
            fontRendererObj.drawString(
                    tr("modal.submergedparkour.jump_name"),
                    textX, modalY + 45, DisplayFormat.COLOR_TEXT
            );
            if (jumpNameField != null) {
                jumpNameField.drawTextBox();
            }
            fontRendererObj.drawString(
                    fit(tr("modal.submergedparkour.add_jump_hint"), textWidth),
                    textX, modalY + 81, DisplayFormat.COLOR_FAINT
            );
            if (modalError != null) {
                fontRendererObj.drawString(
                        fit(modalError, textWidth), textX, modalY + 94, DisplayFormat.COLOR_RED
                );
            }
        } else {
            fontRendererObj.drawString(
                    tr("modal.submergedparkour.overwrite_title"),
                    textX, modalY + 12, DisplayFormat.COLOR_TEXT
            );
            MapImportPreview preview = pendingImport;
            String name = preview == null ? "" : preview.mapName();
            fontRendererObj.drawString(
                    fit(tr("modal.submergedparkour.overwrite_message", name), textWidth),
                    textX, modalY + 31, DisplayFormat.COLOR_AMBER
            );
            fontRendererObj.drawString(
                    fit(tr("modal.submergedparkour.overwrite_detail"), textWidth),
                    textX, modalY + 47, DisplayFormat.COLOR_TEXT
            );
            fontRendererObj.drawString(
                    fit(tr("modal.submergedparkour.overwrite_records"), textWidth),
                    textX, modalY + 61, DisplayFormat.COLOR_MUTED
            );
            fontRendererObj.drawString(
                    fit(tr("modal.submergedparkour.overwrite_added"), textWidth),
                    textX, modalY + 75, DisplayFormat.COLOR_MUTED
            );
        }
        if (modalPrimaryButton != null) {
            modalPrimaryButton.drawButton(mc, mouseX, mouseY);
        }
        if (modalCancelButton != null) {
            modalCancelButton.drawButton(mc, mouseX, mouseY);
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
        if (modalMode != ModalMode.NONE) {
            if (wheel != 0) {
                return;
            }
            super.handleMouseInput();
            return;
        }
        if (dropdownOpen && wheel != 0) {
            int visible = dropdownVisibleRows();
            if (tracker.maps().size() > visible) {
                dropdownScroll += wheel > 0 ? -1 : 1;
                clampDropdownScroll();
            }
            return;
        }
        if (!dropdownOpen && wheel != 0 && layout != null && layout.scrollable()) {
            scrollRows(wheel > 0 ? -1 : 1);
            return;
        }
        super.handleMouseInput();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (modalMode != ModalMode.NONE) {
            if (mouseButton == 0) {
                GuiButton[] modalButtons = {modalPrimaryButton, modalCancelButton};
                for (GuiButton button : modalButtons) {
                    if (button != null && mouseX >= button.xPosition && mouseY >= button.yPosition
                            && mouseX < button.xPosition + button.width
                            && mouseY < button.yPosition + button.height) {
                        actionPerformed(button);
                        return;
                    }
                }
                if (modalMode == ModalMode.ADD_JUMP && jumpNameField != null) {
                    jumpNameField.mouseClicked(mouseX, mouseY, mouseButton);
                }
            }
            return;
        }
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
        if (mouseButton == 0 && layout != null && layout.scrollable()
                && isOnScrollbar(mouseX, mouseY)) {
            int thumbTop = scrollbarThumbTop();
            int thumbHeight = scrollbarThumbHeight();
            if (mouseY >= thumbTop && mouseY < thumbTop + thumbHeight) {
                scrollbarDragging = true;
                scrollbarGrabOffset = mouseY - thumbTop;
            } else if (mouseY < thumbTop) {
                scrollRows(-layout.viewportRows());
            } else {
                scrollRows(layout.viewportRows());
            }
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (modalMode != ModalMode.NONE) {
            if (button.id == ID_MODAL_CONFIRM) {
                handleModalConfirm();
            } else if (button.id == ID_MODAL_CANCEL) {
                handleModalCancel();
            }
            return;
        }
        if (button.id != ID_DELETE_MAP && deleteMapConfirm) {
            deleteMapConfirm = false;
            refreshWidgets();
        }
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
            case ID_DELETE_MAP:
                handleDeleteMap();
                return;
            default:
                break;
        }
        if (button.id >= ADD_JUMP_ID_BASE) {
            openAddJumpModal(button.id - ADD_JUMP_ID_BASE);
            return;
        }
        if (button.id >= DELETE_JUMP_ID_BASE) {
            handleDeleteJump(button.id - DELETE_JUMP_ID_BASE);
            return;
        }
        if (button.id >= TURN_ID_BASE) {
            handleDifficulty(button.id - TURN_ID_BASE, false, button);
            return;
        }
        if (button.id >= STRAT_ID_BASE) {
            handleDifficulty(button.id - STRAT_ID_BASE, true, button);
            return;
        }
        if (button.id >= ROW_ID_BASE) {
            recordDeath(button.id - ROW_ID_BASE);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (modalMode != ModalMode.NONE) {
            handleModalKey(typedChar, keyCode);
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE && dropdownOpen) {
            dropdownOpen = false;
            return;
        }
        boolean noModifiers = !isShiftKeyDown() && !isCtrlKeyDown() && !isAltKeyDown();
        if (noModifiers && layout != null && layout.scrollable()) {
            if (keyCode == Keyboard.KEY_UP) {
                scrollRows(-1);
                return;
            }
            if (keyCode == Keyboard.KEY_DOWN) {
                scrollRows(1);
                return;
            }
            if (keyCode == Keyboard.KEY_PRIOR) {
                scrollRows(-layout.viewportRows());
                return;
            }
            if (keyCode == Keyboard.KEY_NEXT) {
                scrollRows(layout.viewportRows());
                return;
            }
            if (keyCode == Keyboard.KEY_HOME) {
                setRowScroll(0);
                return;
            }
            if (keyCode == Keyboard.KEY_END) {
                setRowScroll(layout.totalRows());
                return;
            }
        }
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
        if (keyCode == Keyboard.KEY_ESCAPE && deleteMapConfirm) {
            deleteMapConfirm = false;
            statusMessage = tr("status.submergedparkour.delete_map_cancelled");
            refreshWidgets();
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    private void handleModalKey(char typedChar, int keyCode) {
        if (modalMode == ModalMode.ADD_JUMP) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                handleModalCancel();
            } else if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                handleModalConfirm();
            } else if (jumpNameField != null) {
                jumpNameField.textboxKeyTyped(typedChar, keyCode);
            }
        } else if (modalMode == ModalMode.OVERWRITE_IMPORT) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                handleModalCancel();
            } else if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                handleModalConfirm();
            }
        }
    }

    @Override
    protected void mouseClickMove(
            int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick
    ) {
        if (scrollbarDragging && modalMode == ModalMode.NONE) {
            updateScrollbarDrag(mouseY);
            return;
        }
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (scrollbarDragging) {
            scrollbarDragging = false;
            return;
        }
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    public void onGuiClosed() {
        resetConfirm = false;
        deleteMapConfirm = false;
        dropdownOpen = false;
        scrollbarDragging = false;
        closeModal();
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
        if (modalMode != ModalMode.NONE) {
            drawModal(mouseX, mouseY);
        } else {
            drawDropdown(mouseX, mouseY);
        }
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
        if (l.editable()) {
            drawCenteredAt(
                    tr("table.submergedparkour.edit"),
                    l.contentX() + l.editButtonW(), headerY, DisplayFormat.COLOR_MUTED
            );
        }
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
        int firstVisible = l.scrollable() ? rowScroll : 0;
        int lastVisible = Math.min(jumps.size(), firstVisible + l.viewportRows());
        for (int i = firstVisible; i < lastVisible; i++) {
            JumpForecast row = jumps.get(i);
            JumpDefinition definition = row.definition();
            int visualRow = i - firstVisible;
            int rowY = l.rowStartY() + visualRow * l.rowH();
            int rowBottom = rowY + l.rowH();
            boolean hovered = mouseX >= l.contentX() && mouseX < l.contentRight()
                    && mouseY >= rowY && mouseY < rowBottom;
            int background = hovered ? ROW_HOVER : (visualRow % 2 == 0 ? ROW_A : ROW_B);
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
        if (l.scrollable()) {
            drawScrollbar(l);
        }
    }

    private void drawScrollbar(Layout l) {
        int x = l.contentRight() + 4;
        int top = scrollTrackTop();
        int bottom = scrollTrackBottom();
        Gui.drawRect(x, top, x + 4, bottom, 0x80314A5C);
        int thumbTop = scrollbarThumbTop();
        int thumbHeight = scrollbarThumbHeight();
        int thumbColor = scrollbarDragging ? 0xFFE9FBFF : 0xFF6FDCEB;
        Gui.drawRect(x, thumbTop, x + 4, thumbTop + thumbHeight, thumbColor);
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
        private final int totalRows;
        private final int viewportRows;
        private final boolean editable;
        private final int deleteJumpX;
        private final int addJumpX;
        private final int editButtonW;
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
                int actionX, int actionW,
                int totalRows, int viewportRows, boolean editable,
                int deleteJumpX, int addJumpX, int editButtonW
        ) {
            this.panelX = panelX;
            this.panelY = panelY;
            this.panelW = panelW;
            this.panelH = panelH;
            this.contentX = contentX;
            this.contentRight = contentRight;
            this.contentW = contentW;
            this.totalRows = totalRows;
            this.viewportRows = viewportRows;
            this.editable = editable;
            this.deleteJumpX = deleteJumpX;
            this.addJumpX = addJumpX;
            this.editButtonW = editButtonW;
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

        static Layout compute(
                int screenWidth, int screenHeight, int rowCount, boolean editable
        ) {
            int panelWidth = Math.min(Math.max(340, screenWidth - 12), 1040);
            int maxPanelHeight = Math.max(120, screenHeight - 8);
            int fixedVertical = 142;
            int preferredRowHeight = 18;
            int availableHeight = Math.max(9, maxPanelHeight - fixedVertical);
            int maxFullRows = 15;
            int visibleRows;
            int rowHeight;
            if (rowCount <= maxFullRows) {
                int fitted = Math.min(preferredRowHeight, availableHeight / Math.max(1, rowCount));
                if (fitted >= 11) {
                    visibleRows = rowCount;
                    rowHeight = fitted;
                } else {
                    rowHeight = Math.min(preferredRowHeight,
                            Math.max(9, availableHeight / maxFullRows));
                    visibleRows = Math.min(rowCount, Math.max(1,
                            Math.min(maxFullRows, availableHeight / rowHeight)));
                }
            } else {
                rowHeight = Math.min(preferredRowHeight,
                        Math.max(9, availableHeight / maxFullRows));
                visibleRows = Math.min(maxFullRows,
                        Math.max(1, availableHeight / rowHeight));
            }
            int panelHeight = Math.min(maxPanelHeight,
                    fixedVertical + visibleRows * rowHeight);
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
            int footerInfoY = rowStartY + visibleRows * rowHeight + 3;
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
            int editButtonWidth = 14;
            int deleteJumpX = contentX;
            int addJumpX = contentX + editButtonWidth + 2;
            int indexX = editable ? contentX + 38 : contentX + 8;
            int nameX = editable ? contentX + 58 : contentX + 28;
            int nameW = strafeX - 5 - nameX;

            return new Layout(
                    panelX, panelY, panelWidth, panelHeight,
                    contentX, contentRight, contentWidth,
                    toolbarY,
                    headerY, summaryY, summaryHeight,
                    tableHeaderY, rowStartY, rowHeight,
                    Math.max(9, Math.min(16, rowHeight - 2)),
                    footerInfoY, footerButtonY, footerButtonHeight,
                    indexX, nameX, Math.max(10, nameW),
                    difficultyWidth, strafeX, turnX,
                    strafeRight, turnRight, attemptsRight, successesRight,
                    observedRight, nextRight, actionX, actionWidth,
                    rowCount, visibleRows, editable,
                    deleteJumpX, addJumpX, editButtonWidth
            );
        }

        int panelX() { return panelX; }
        int panelY() { return panelY; }
        int panelW() { return panelW; }
        int panelH() { return panelH; }
        int contentX() { return contentX; }
        int contentRight() { return contentRight; }
        int contentW() { return contentW; }
        int totalRows() { return totalRows; }
        int viewportRows() { return viewportRows; }
        boolean scrollable() { return totalRows > viewportRows; }
        boolean editable() { return editable; }
        int deleteJumpX() { return deleteJumpX; }
        int addJumpX() { return addJumpX; }
        int editButtonW() { return editButtonW; }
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

    private enum ModalMode {
        NONE, ADD_JUMP, OVERWRITE_IMPORT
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
