package dev.submergedparkour.client;

import dev.submergedparkour.model.CheckpointForecast;
import dev.submergedparkour.model.JumpForecast;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.StatCollector;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reference-style arrival chart: x is jump number, y is the probability of
 * reaching that jump on the next attempt.  Jump 1 is always at 100%; the
 * checkpoint-clear probability is the product after the final jump.
 */
public final class ChartRenderer {
    private static final int PANEL = 0xEC0B141E;
    private static final int PANEL_GLOW = 0x351B4C60;
    private static final int PANEL_BORDER = 0xFF31566A;
    private static final int GRID = 0x30B3D6E4;
    private static final int AXIS = 0x659BC4D6;
    private static final int LINE_GLOW = 0x384DE6F6;
    private static final int LINE = 0xFF57E7F5;
    private static final int POINT = 0xFFF1FEFF;
    private static final int POINT_EDGE = 0xFF1CA9C1;

    private ChartRenderer() {
    }

    public static void render(
            FontRenderer font,
            CheckpointForecast forecast,
            int checkpointCount,
            int screenWidth,
            int screenHeight
    ) {
        int panelWidth = Math.min(Math.max(320, screenWidth - 16), 900);
        int panelHeight = Math.min(Math.max(150, screenHeight - 24), 250);
        int x = (screenWidth - panelWidth) / 2;
        int y = Math.max(8, (screenHeight - panelHeight) / 2 - 12);
        int right = x + panelWidth;
        int bottom = y + panelHeight;

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        // Soft shadow + translucent panel.  Two fills emulate the modern gradient.
        Gui.drawRect(x + 4, y + 4, right + 4, bottom + 4, 0x50000000);
        Gui.drawRect(x, y, right, bottom, PANEL);
        Gui.drawRect(x, y, right, y + 54, PANEL_GLOW);
        Gui.drawRect(x, y, right, y + 2, DisplayFormat.COLOR_CYAN);
        drawOutline(x, y, panelWidth, panelHeight, PANEL_BORDER);

        String title = tr("chart.submergedparkour.title", forecast.checkpoint(), checkpointCount);
        String clearText = tr(
                "chart.submergedparkour.next_clear",
                DisplayFormat.percent(forecast.nextClearProbability())
        );
        font.drawString(title, x + 12, y + 10, DisplayFormat.COLOR_TEXT);
        font.drawString(
                clearText,
                right - 12 - font.getStringWidth(clearText),
                y + 10,
                DisplayFormat.probabilityColor(forecast.nextClearProbability())
        );
        font.drawString(
                tr("chart.submergedparkour.axis_hint"),
                x + 12,
                y + 22,
                DisplayFormat.COLOR_MUTED
        );

        List<JumpForecast> jumps = forecast.jumps();
        int plotLeft = x + 48;
        int plotRight = right - 18;
        int plotTop = y + 52;
        int plotBottom = bottom - 28;
        int plotWidth = Math.max(1, plotRight - plotLeft);
        int plotHeight = Math.max(1, plotBottom - plotTop);

        for (int level = 0; level <= 4; level++) {
            double probability = level / 4.0;
            int gridY = plotBottom - (int) Math.round(probability * plotHeight);
            Gui.drawRect(plotLeft, gridY, plotRight + 1, gridY + 1, GRID);
            String label = String.format(Locale.ROOT, "%d%%", level * 25);
            font.drawString(label, plotLeft - 8 - font.getStringWidth(label), gridY - 4, 0xFFB9D1DF);
        }
        Gui.drawRect(plotLeft, plotTop, plotLeft + 1, plotBottom + 1, AXIS);
        Gui.drawRect(plotLeft, plotBottom, plotRight + 1, plotBottom + 1, AXIS);

        int count = jumps.size();
        if (count == 0) {
            return;
        }
        List<PlotPoint> points = new ArrayList<PlotPoint>(count);
        for (int i = 0; i < count; i++) {
            double ratioX = count == 1 ? 0.5 : i / (double) (count - 1);
            int px = plotLeft + (int) Math.round(ratioX * plotWidth);
            int py = plotBottom - (int) Math.round(
                    clamp01(jumps.get(i).arrivalBefore()) * plotHeight
            );
            points.add(new PlotPoint(px, py));
        }

        drawPolyline(points, LINE_GLOW, 5.0F);
        drawPolyline(points, LINE, 2.0F);

        int minSpacing = 24;
        int labelStep = Math.max(
                1,
                (int) Math.ceil(count / (double) Math.max(1, plotWidth / minSpacing))
        );
        for (int i = 0; i < count; i++) {
            int number = i + 1;
            boolean edge = i == 0 || i == count - 1;
            if (!edge && number % labelStep != 0) {
                continue;
            }
            String label = Integer.toString(number);
            int lx = points.get(i).x() - font.getStringWidth(label) / 2;
            lx = Math.max(plotLeft - 5, Math.min(plotRight + 5 - font.getStringWidth(label), lx));
            font.drawString(label, lx, plotBottom + 7, 0xFFC3D7E3);
        }

        for (PlotPoint point : points) {
            drawPoint(point.x(), point.y());
        }

        String legend = tr("chart.submergedparkour.legend");
        String hint = tr("chart.submergedparkour.footer_hint");
        font.drawString(legend, x + 12, bottom - 13, DisplayFormat.COLOR_MUTED);
        font.drawString(
                hint,
                right - 12 - font.getStringWidth(hint),
                bottom - 13,
                DisplayFormat.COLOR_MUTED
        );
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static double clamp01(double value) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, value));
    }

    /** 1.8.9's public Gui.drawRect covers the common case, so draw the outline manually. */
    private static void drawOutline(int x, int y, int width, int height, int color) {
        Gui.drawRect(x, y, x + width, y + 1, color);
        Gui.drawRect(x, y + height - 1, x + width, y + height, color);
        Gui.drawRect(x, y + 1, x + 1, y + height - 1, color);
        Gui.drawRect(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    private static void drawPoint(int cx, int cy) {
        Gui.drawRect(cx - 1, cy - 1, cx + 2, cy + 2, POINT_EDGE);
        Gui.drawRect(cx - 1, cy, cx + 1, cy + 1, POINT);
        Gui.drawRect(cx, cy - 1, cx + 1, cy, POINT);
    }

    /**
     * Hardware polyline rather than hundreds of one-pixel quad calls: the
     * legacy overlay is drawn every frame, so this is both smoother and cheaper.
     */
    private static void drawPolyline(List<PlotPoint> points, int color, float width) {
        if (points.size() < 2) {
            return;
        }
        float red = ((color >> 16) & 0xFF) / 255.0F;
        float green = ((color >> 8) & 0xFF) / 255.0F;
        float blue = (color & 0xFF) / 255.0F;
        float alpha = ((color >> 24) & 0xFF) / 255.0F;

        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.disableAlpha();
        GL11.glLineWidth(width);
        GL11.glEnable(GL11.GL_LINE_SMOOTH);
        GL11.glHint(GL11.GL_LINE_SMOOTH_HINT, GL11.GL_NICEST);
        GL11.glColor4f(red, green, blue, alpha);
        GL11.glBegin(GL11.GL_LINE_STRIP);
        for (PlotPoint point : points) {
            GL11.glVertex2f(point.x() + 0.5F, point.y() + 0.5F);
        }
        GL11.glEnd();
        GL11.glDisable(GL11.GL_LINE_SMOOTH);
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
        GL11.glLineWidth(1.0F);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static String tr(String key, Object... args) {
        if (args.length == 0) {
            return StatCollector.translateToLocal(key);
        }
        return StatCollector.translateToLocalFormatted(key, args);
    }

    private static final class PlotPoint {
        private final int x;
        private final int y;

        private PlotPoint(int x, int y) {
            this.x = x;
            this.y = y;
        }

        int x() {
            return x;
        }

        int y() {
            return y;
        }
    }
}
