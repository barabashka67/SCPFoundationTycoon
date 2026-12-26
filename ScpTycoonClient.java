package dev.scp.tycoon.client;

import dev.scp.tycoon.FoundationData;
import dev.scp.tycoon.Net;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import org.lwjgl.glfw.GLFW;


public class ScpTycoonClient implements ClientModInitializer {
    private static KeyBinding openKey;
    private static float hudT = 0f;
    private static boolean autoDone = false;

    @Override
    public void onInitializeClient() {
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

        UiConfig.load();
        net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry.registerModelLayer(Renderers.BIPED, Renderers::bipedData);
        net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry.registerModelLayer(Renderers.HELI, Renderers::heliData);
        net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry.registerModelLayer(Renderers.SCP, Renderers::scpData);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(dev.scp.tycoon.ModEntities.SCP, Renderers.ScpRenderer::new);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(dev.scp.tycoon.ModEntities.STAFF, Renderers.StaffRenderer::new);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(dev.scp.tycoon.ModEntities.HELI, Renderers.HeliRenderer::new);
        ClientTickEvents.END_CLIENT_TICK.register(ScpTycoonClient::tick);

        // HUD (настраивается лаунчером: угол, размер, прозрачность, анимация)
        HudRenderCallback.EVENT.register((ctx, delta) -> {
            FoundationData d = ClientData.cur;
            MinecraftClient mc = MinecraftClient.getInstance();
            if (d == null || mc.player == null || mc.options.hudHidden || !UiConfig.hud) return;
            var tr = mc.textRenderer;
            java.util.List<String> lines = new java.util.ArrayList<>();
            java.util.List<Integer> cols = new java.util.ArrayList<>();
            lines.add(FoundationData.fmt(d.money)); cols.add(0x55FF55);
            lines.add("Штат " + d.staff() + "  Кл.-D " + d.dclass + "  Охрана " + d.guards()); cols.add(0xFFFFFF);
            lines.add("Безопасность " + d.security + "%  Аном. " + d.anomalies() + "/" + d.capacity()); cols.add(0xFFD25A);
            lines.add("ОИ " + d.research + "  Ур." + d.level + "  День " + d.day); cols.add(0x6FB6FF);
            lines.add("Тревога: " + FoundationData.ALERTS[d.alert] + (d.outage > 0 ? "  БЛЭКАУТ" : d.riot > 0 ? "  БУНТ" : d.fire > 0 ? "  ПОЖАР" : "")); cols.add(new int[]{0x55FF55, 0xFFFF55, 0xFFAA00, 0xFF5555}[d.alert]);
            if (d.baseBuilt) {
                double dx = d.baseX - mc.player.getX(), dz = d.baseZ - mc.player.getZ(); int dist = (int) Math.sqrt(dx * dx + dz * dz);
                if (dist > 45) {
                    double ang = Math.toDegrees(Math.atan2(-dx, dz)) - mc.player.getYaw();
                    int dir = Math.floorMod((int) Math.round(ang / 45.0), 8);
                    String[] ar = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
                    lines.add("База: " + dist + " м " + ar[dir]); cols.add(0xFFE08A);
                }
            }
            int w = 150, h = 8 + lines.size() * 11;
            float sc = UiConfig.scale;
            int sw = (int) (mc.getWindow().getScaledWidth() / sc), sh = (int) (mc.getWindow().getScaledHeight() / sc);
            int x = UiConfig.corner.endsWith("r") ? sw - w - 8 : 8, y = UiConfig.corner.startsWith("b") ? sh - h - 8 : 8;
            if (UiConfig.hudAnim) { hudT = Math.min(1f, hudT + 0.06f); } else hudT = 1f;
            float e = 1f - (1f - hudT) * (1f - hudT);
            x += (int) ((UiConfig.corner.endsWith("r") ? 1 : -1) * (1 - e) * 40);
            ctx.getMatrices().push(); ctx.getMatrices().scale(sc, sc, 1f);
            int bgA = (int) (UiConfig.opacity * 255 * e) << 24;
            Ui.round(ctx, x - 5, y - 5, x + w + 2, y + h - 3, bgA | 0x0E0E12);
            ctx.fill(x - 4, y - 4, x - 2, y + h - 4, UiConfig.accentArgb());
            for (int i = 0; i < lines.size(); i++) ctx.drawText(tr, lines.get(i), x, y + i * 11, cols.get(i), true);
            ctx.getMatrices().pop();
            // подсказка: что делать дальше и куда идти
            if (d.baseBuilt && mc.currentScreen == null) {
                boolean below = mc.player.getY() < d.baseY - 6;
                double dx = d.baseX + 0.5 - mc.player.getX(), dz = d.baseZ + (below ? -35.0 : -9.5) - mc.player.getZ();
                double ang = Math.toDegrees(Math.atan2(-dx, dz)) - mc.player.getYaw();
                String[] ar = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
                String way = ar[Math.floorMod((int) Math.round(ang / 45.0), 8)] + (below ? " штаб " : " лифт ") + (int) Math.sqrt(dx * dx + dz * dz) + " м";
                int mid = mc.getWindow().getScaledWidth() / 2, by = mc.getWindow().getScaledHeight() - 76;
                String hint = tr.trimToWidth(d.nextStep(), 320);
                int hw = Math.max(tr.getWidth(hint), tr.getWidth(way)) / 2 + 6;
                Ui.round(ctx, mid - hw, by - 3, mid + hw, by + 21, 0x99101014);
                ctx.drawText(tr, hint, mid - tr.getWidth(hint) / 2, by, 0xFFFFE08A, false);
                ctx.drawText(tr, way, mid - tr.getWidth(way) / 2, by + 11, 0xFFFFFFFF, false);
            }
        });

    }

    private static void tick(MinecraftClient mc) {
        while (openKey.wasPressed()) {
            if (mc.player != null && mc.currentScreen == null) {
                PacketByteBuf buf = PacketByteBufs.create();
                buf.writeInt(0);
                ClientPlayNetworking.send(Net.OPEN, buf);
            }
        }
        Worlds.tick(mc);
        if (mc.world == null && Worlds.isTitle(mc.currentScreen)) {
            UiConfig.load();
            FoundationTitleScreen menu = new FoundationTitleScreen();
            mc.setScreen(menu);
            // по настройке лаунчера: сразу открыть последний мир (один раз за запуск)
            if (UiConfig.autoJoin && !autoDone && !Worlds.list().isEmpty()) Worlds.play(menu, Worlds.list().get(0));
            autoDone = true;
        }
    }
}
