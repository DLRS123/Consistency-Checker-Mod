package dev.submergedparkour.client;

import dev.submergedparkour.model.CourseData;
import dev.submergedparkour.model.StatsTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.input.Keyboard;

import java.io.File;
import java.nio.file.Path;

/** Client wiring: Forge key bindings, tick polling, HUD overlay and lazy state. */
@SideOnly(Side.CLIENT)
public final class SubmergedParkourClient {
    private static final Logger LOGGER = LogManager.getLogger("submergedparkour");

    private static KeyBinding openKey;
    private static KeyBinding chartKey;
    private static StatsTracker tracker;

    private SubmergedParkourClient() {
    }

    /** Called from the mod's preInit handler on the physical client. */
    public static void init() {
        openKey = new KeyBinding(
                "key.submergedparkour.open",
                Keyboard.KEY_K,
                "key.categories.submergedparkour"
        );
        chartKey = new KeyBinding(
                "key.submergedparkour.chart",
                Keyboard.KEY_J,
                "key.categories.submergedparkour"
        );
        ClientRegistry.registerKeyBinding(openKey);
        ClientRegistry.registerKeyBinding(chartKey);
        MinecraftForge.EVENT_BUS.register(EventHandler.INSTANCE);
        LOGGER.info("ConsistencyChecker client initialized (Minecraft 1.8.9)");
    }

    public static StatsTracker tracker() {
        StatsTracker current = tracker;
        if (current == null) {
            synchronized (SubmergedParkourClient.class) {
                current = tracker;
                if (current == null) {
                    Minecraft minecraft = Minecraft.getMinecraft();
                    Path file = new File(
                            new File(minecraft.mcDataDir, "config"),
                            "submergedparkour.json"
                    ).toPath();
                    current = StatsTracker.open(CourseData.builtin(), file);
                    tracker = current;
                    LOGGER.info("Submerged statistics file: {}", file);
                }
            }
        }
        return current;
    }

    @SideOnly(Side.CLIENT)
    public static final class EventHandler {
        static final EventHandler INSTANCE = new EventHandler();

        private EventHandler() {
        }

        @SubscribeEvent
        public void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            Minecraft minecraft = Minecraft.getMinecraft();
            while (openKey.isPressed()) {
                if (minecraft.currentScreen == null && minecraft.thePlayer != null) {
                    minecraft.displayGuiScreen(new StatsScreen(tracker()));
                }
            }
            while (chartKey.isPressed()) {
                if (minecraft.currentScreen == null && minecraft.thePlayer != null) {
                    tracker().toggleChart();
                }
            }
        }

        @SubscribeEvent
        public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
            if (event.type != RenderGameOverlayEvent.ElementType.ALL) {
                return;
            }
            Minecraft minecraft = Minecraft.getMinecraft();
            StatsTracker current = tracker();
            if (!current.state().chartVisible
                    || minecraft.currentScreen != null
                    || minecraft.thePlayer == null
                    || minecraft.gameSettings.hideGUI) {
                return;
            }
            dev.submergedparkour.model.MapState selectedMap = current.map();
            ChartRenderer.render(
                    minecraft.fontRendererObj,
                    current.forecast(),
                    selectedMap.checkpointCount(),
                    event.resolution.getScaledWidth(),
                    event.resolution.getScaledHeight()
            );
        }
    }
}
