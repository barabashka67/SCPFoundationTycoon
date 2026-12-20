package dev.scpfoundation.client;

import dev.scpfoundation.network.BuildActionPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public final class FoundationMenuScreen extends Screen {
    private int page = 0;
    public FoundationMenuScreen() { super(Text.literal("SCP Foundation // Директор")); }

    @Override protected void init() { rebuild(); }

    private void rebuild() {
        clearChildren();
        int left = Math.max(12, width / 2 - 205);
        int top = Math.max(55, height / 2 - 105);
        addDrawableChild(ButtonWidget.builder(Text.literal("СТРОИТЕЛЬСТВО"), b -> { page=0; rebuild(); }).dimensions(left, top-38, 130, 26).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("ПЕРСОНАЛ"), b -> { page=1; rebuild(); }).dimensions(left+135, top-38, 105, 26).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("ОПЕРАЦИИ"), b -> { page=2; rebuild(); }).dimensions(left+245, top-38, 105, 26).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("УПРАВЛЕНИЕ"), b -> { page=3; rebuild(); }).dimensions(left+355, top-38, 120, 26).build());

        if (page==0) {
            add("СТАРТОВЫЙ КОМПЛЕКС",0,left,top);
            add("КОМНАТА 7×7",1,left,top+34,7);
            add("КОМНАТА 11×11",1,left+242,top+34,11);
            add("КОМНАТА 15×15",1,left,top+68,15);
            add("ЛАБОРАТОРИЯ (250)",9,left+242,top+68);
            add("ГЕНЕРАТОР (300)",10,left,top+102);
            add("КАМЕРА SCP-173 (220)",11,left+242,top+102);
            add("ЗАЛ СОВЕТА O5 (350)",8,left,top+136);
        } else if (page==1) {
            add("НАНЯТЬ УЧЁНОГО (180)",2,left,top);
            add("НАНЯТЬ ОХРАНУ (150)",3,left+242,top);
            add("НАНЯТЬ ИНЖЕНЕРА (170)",4,left,top+34);
            add("НАНЯТЬ МЕДИКА (160)",5,left+242,top+34);
            add("ПРИНЯТЬ D-КЛАСС (50)",6,left,top+68);
            add("ОТЧЁТ ПО ПЕРСОНАЛУ",13,left+242,top+68);
        } else if (page==2) {
            add("ОПЕРАЦИЯ: УЧЕБНЫЙ ВЫХОД",7,left,top);
            add("КОНТРАКТ СНАБЖЕНИЯ",15,left+242,top);
            add("ПРОВЕСТИ АНАЛИЗ",14,left,top+34);
            add("ОТЧЁТ ПО ОПЕРАЦИЯМ",13,left+242,top+34);
        } else {
            add("ОТЧЁТ ДИРЕКТОРА",13,left,top);
            add("РЕЖИМ БЛОКИРОВКИ",12,left+242,top);
            add("ОТКРЫТЬ ЗАЛ СОВЕТА O5",8,left,top+34);
        }
        addDrawableChild(ButtonWidget.builder(Text.literal("ЗАКРЫТЬ"), b -> close()).dimensions(left+345,top+178,130,26).build());
    }

    private void add(String label,int action,int x,int y) { add(label,action,x,y,0); }
    private void add(String label,int action,int x,int y,int size) {
        addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> send(action,size))
            .dimensions(x,y,230,28).build());
    }
    private void send(int action,int size) {
        if(client!=null && client.getNetworkHandler()!=null) {
            ClientPlayNetworking.send(new BuildActionPayload(action,size));
            close();
        }
    }

    @Override public void render(DrawContext context,int mouseX,int mouseY,float delta) {
        renderBackground(context,mouseX,mouseY,delta);
        context.drawCenteredTextWithShadow(textRenderer,"SCP FOUNDATION // ЦЕНТР УПРАВЛЕНИЯ ДИРЕКТОРА",width/2,height/2-145,0xFFE8EAED);
        String subtitle = switch(page) {
            case 0 -> "Стройте инфраструктуру и камеры содержания";
            case 1 -> "Учёные • охрана • инженеры • медики • D-класс";
            case 2 -> "Полевые операции, контракты и исследования";
            default -> "Финансы • безопасность • Совет O5";
        };
        context.drawCenteredTextWithShadow(textRenderer,subtitle,width/2,height/2-127,0xFF9AA3AD);
        super.render(context,mouseX,mouseY,delta);
    }
    @Override public boolean shouldPause() { return true; }
}
