package dev.scp.tycoon.client;

import dev.scp.tycoon.FoundationData;
import dev.scp.tycoon.entity.ModEntities;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import dev.scp.tycoon.Net;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.TextContent;
import net.minecraft.text.TranslatableTextContent;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;

public class ScpTycoonClient implements ClientModInitializer {
    private static final String WORLD = "SCP Foundation";
    private static KeyBinding openKey;
    private static int stage = 0, wait = 0;
    private static boolean done = false, nameSet = false;

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(ModEntities.SCP_173, Scp173Renderer::new);
        EntityRendererRegistry.register(ModEntities.SCP_049, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/scp_049.png")));
        EntityRendererRegistry.register(ModEntities.SCP_096, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/scp_096.png")));
        EntityRendererRegistry.register(ModEntities.SCP_106, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/scp_106.png")));
        EntityRendererRegistry.register(ModEntities.SCP_682, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/scp_682.png")));
        EntityRendererRegistry.register(ModEntities.SCP_939, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/scp_939.png")));
        EntityRendererRegistry.register(ModEntities.SCP_999, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/scp_999.png")));
        EntityRendererRegistry.register(ModEntities.SCP_008, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/scp_008.png")));
        EntityRendererRegistry.register(ModEntities.SCP_035, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/scp_035.png")));
        EntityRendererRegistry.register(ModEntities.SCP_131, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/scp_131.png")));
        EntityRendererRegistry.register(ModEntities.SCP_076, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/scp_076.png")));
        EntityRendererRegistry.register(ModEntities.SCP_087_1, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/scp_087_1.png")));
        EntityRendererRegistry.register(ModEntities.SCP_1048, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/scp_1048.png")));
        EntityRendererRegistry.register(ModEntities.SCP_1048_A, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/scp_1048_a.png")));
        EntityRendererRegistry.register(ModEntities.SCP_457, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/scp_457.png")));
        EntityRendererRegistry.register(ModEntities.SCP_3199, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/scp_3199.png")));
        EntityRendererRegistry.register(ModEntities.SCP_966, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/scp_966.png")));
        EntityRendererRegistry.register(ModEntities.SCP_1507, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/scp_1507.png")));
        EntityRendererRegistry.register(ModEntities.SCIENTIST, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/scientist.png")));
        EntityRendererRegistry.register(ModEntities.GUARD, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/guard.png")));
        EntityRendererRegistry.register(ModEntities.CLASS_D, ctx -> new ScpHumanoidRenderer<>(ctx, new net.minecraft.util.Identifier("scptycoon", "textures/entity/class_d.png")));
        openKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.scptycoon.console", GLFW.GLFW_KEY_K, "key.categories.scptycoon"));

        ClientPlayNetworking.registerGlobalReceiver(Net.STATE, (client, handler, buf, sender) -> {
            NbtCompound n = buf.readNbt();
            int tab = buf.readInt();
            client.execute(() -> {
                ClientData.cur = FoundationData.fromNbt(n);
                if (tab >= 0) client.setScreen(new ConsoleScreen(tab));
                else if (client.currentScreen instanceof ConsoleScreen cs) cs.refresh();
            });
        });

        ClientTickEvents.END_CLIENT_TICK.register(ScpTycoonClient::tick);

        // Простой HUD
        HudRenderCallback.EVENT.register((ctx, delta) -> {
            FoundationData d = ClientData.cur;
            MinecraftClient mc = MinecraftClient.getInstance();
            if (d == null || mc.player == null || mc.options.hudHidden) return;
            var tr = mc.textRenderer;
            int x = 8, y = 8;
            ctx.fill(x - 4, y - 4, x + 150, y + 46, 0x99000000);
            ctx.fill(x - 4, y - 4, x - 2, y + 46, 0xFFC8221A);
            ctx.drawText(tr, FoundationData.fmt(d.money), x, y, 0x55FF55, true);
            ctx.drawText(tr, "Сотр.: " + d.staff + "  Класс-D: " + d.dclass, x, y + 11, 0xFFFFFF, true);
            ctx.drawText(tr, "Безопасность: " + d.security + "%", x, y + 22, 0xFFD25A, true);
            ctx.drawText(tr, "ОИ: " + d.research + "  День " + d.day, x, y + 33, 0x6FB6FF, true);
        });

        // Блокируем «чужие» режимы на титульном экране: мультиплеер и Realms
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof TitleScreen)) return;
            for (ClickableWidget b : Screens.getButtons(screen)) {
                TextContent c = b.getMessage().getContent();
                if (c instanceof TranslatableTextContent t) {
                    String k = t.getKey();
                    if (k.equals("menu.multiplayer") || k.equals("menu.online")) { b.visible = false; b.active = false; }
                }
            }
        });
    }

    private static boolean isKey(ClickableWidget w, String key) {
        return w.getMessage().getContent() instanceof TranslatableTextContent t && t.getKey().equals(key);
    }

    private static void tick(MinecraftClient mc) {
        while (openKey.wasPressed()) {
            if (mc.player != null && mc.currentScreen == null) {
                PacketByteBuf buf = PacketByteBufs.create();
                buf.writeInt(0);
                ClientPlayNetworking.send(Net.OPEN, buf);
            }
        }
        if (done) return;
        Screen s = mc.currentScreen;

        if (stage == 0) {
            if (s instanceof TitleScreen) {
                if (++wait < 20) return;
                Path save = mc.runDirectory.toPath().resolve("saves").resolve(WORLD);
                if (Files.isDirectory(save)) {
                    done = true;
                    mc.createIntegratedServerLoader().start(s, WORLD); // мир уже есть — заходим
                } else {
                    stage = 1; wait = 0;
                    CreateWorldScreen.create(mc, s);                   // мира нет — создаём автоматически
                }
            }
        } else if (stage == 1 && s instanceof CreateWorldScreen) {
            if (++wait < 10) return;
            if (!nameSet) {
                for (ClickableWidget w : Screens.getButtons(s)) {
                    if (w instanceof TextFieldWidget tf) { tf.setText(WORLD); nameSet = true; break; }
                }
                return;
            }
            for (ClickableWidget w : Screens.getButtons(s)) {
                if (w instanceof ButtonWidget bw && isKey(bw, "selectWorld.create") && bw.active) {
                    done = true;
                    bw.onPress();
                    return;
                }
            }
        }
    }
}
