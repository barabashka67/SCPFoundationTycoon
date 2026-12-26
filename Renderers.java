package dev.scp.tycoon.client;

import dev.scp.tycoon.ScpTycoon;
import dev.scp.tycoon.entity.HelicopterEntity;
import dev.scp.tycoon.entity.ScpEntity;
import dev.scp.tycoon.entity.StaffEntity;
import net.minecraft.client.model.*;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import dev.scp.tycoon.Scp;
import net.minecraft.client.model.ModelPart;

public final class Renderers {
    public static final EntityModelLayer BIPED = new EntityModelLayer(ScpTycoon.id("biped"), "main");
    public static final EntityModelLayer SCP = new EntityModelLayer(ScpTycoon.id("scp"), "main");
    public static final EntityModelLayer HELI = new EntityModelLayer(ScpTycoon.id("helicopter"), "main");
    private static final String[] ROLES = {"scientist", "guard", "dclass", "mtf", "engineer", "builder", "chaos"};

    private Renderers() { }

    public static TexturedModelData bipedData() {
        return TexturedModelData.of(BipedEntityModel.getModelData(Dilation.NONE, 0f), 64, 32);
    }

    /** Гуманоид + дополнительные части (клюв, уши, рога, хвост…), которые включаются для нужных аномалий. */
    public static TexturedModelData scpData() {
        ModelData md = BipedEntityModel.getModelData(Dilation.NONE, 0f);
        ModelPartData head = md.getRoot().getChild("head"), body = md.getRoot().getChild("body");
        head.addChild("beak", ModelPartBuilder.create().uv(8, 8).cuboid(-1, -3, -8, 2, 3, 4), ModelTransform.NONE);
        head.addChild("ears", ModelPartBuilder.create().uv(8, 8).cuboid(-5, -10, -1, 2, 2, 1).uv(8, 8).cuboid(3, -10, -1, 2, 2, 1), ModelTransform.NONE);
        head.addChild("crest", ModelPartBuilder.create().uv(8, 8).cuboid(-1, -11, -3, 2, 3, 6).uv(8, 8).cuboid(-5, -9, -4, 1, 2, 2).uv(8, 8).cuboid(4, -9, -4, 1, 2, 2), ModelTransform.NONE);
        head.addChild("jaw", ModelPartBuilder.create().uv(8, 8).cuboid(-3, -3, -10, 6, 3, 6).uv(20, 20).cuboid(-3, 0, -10, 6, 2, 6), ModelTransform.NONE);
        head.addChild("stalks", ModelPartBuilder.create().uv(8, 8).cuboid(-6, -13, -1, 1, 5, 1).uv(8, 8).cuboid(5, -13, -1, 1, 5, 1).uv(8, 8).cuboid(-7, -15, -2, 3, 3, 3).uv(8, 8).cuboid(4, -15, -2, 3, 3, 3), ModelTransform.NONE);
        body.addChild("tail", ModelPartBuilder.create().uv(20, 20).cuboid(-2, 8, 2, 4, 4, 8).uv(20, 20).cuboid(-1, 9, 10, 2, 2, 8), ModelTransform.NONE);
        body.addChild("spines", ModelPartBuilder.create().uv(20, 20).cuboid(-1, -1, 2, 2, 3, 2).uv(20, 20).cuboid(-1, 3, 2, 2, 3, 2).uv(20, 20).cuboid(-1, 7, 2, 2, 3, 2), ModelTransform.NONE);
        return TexturedModelData.of(md, 64, 32);
    }

    public static TexturedModelData heliData() {
        ModelData md = new ModelData(); ModelPartData root = md.getRoot();
        ModelPartData h = root.addChild("heli", ModelPartBuilder.create(), ModelTransform.pivot(0, 24, 0));
        h.addChild("body", ModelPartBuilder.create().uv(0, 0).cuboid(-12, -26, -22, 24, 18, 40), ModelTransform.NONE);
        h.addChild("nose", ModelPartBuilder.create().uv(0, 60).cuboid(-9, -22, -30, 18, 12, 8), ModelTransform.NONE);
        h.addChild("tail", ModelPartBuilder.create().uv(0, 90).cuboid(-3, -24, 18, 6, 8, 36), ModelTransform.NONE);
        h.addChild("fin", ModelPartBuilder.create().uv(60, 90).cuboid(-1, -36, 48, 2, 14, 8), ModelTransform.NONE);
        h.addChild("skidL", ModelPartBuilder.create().uv(60, 60).cuboid(-14, -2, -20, 3, 2, 36), ModelTransform.NONE);
        h.addChild("skidR", ModelPartBuilder.create().uv(60, 60).cuboid(11, -2, -20, 3, 2, 36), ModelTransform.NONE);
        h.addChild("mast", ModelPartBuilder.create().uv(60, 0).cuboid(-2, -32, -2, 4, 6, 4), ModelTransform.NONE);
        ModelPartData rotor = h.addChild("rotor", ModelPartBuilder.create().uv(0, 120).cuboid(-60, -33, -3, 120, 1, 6).uv(0, 120).cuboid(-3, -33, -60, 6, 1, 120), ModelTransform.NONE);
        h.addChild("tailRotor", ModelPartBuilder.create().uv(0, 120).cuboid(-1, -34, 53, 2, 14, 1).uv(0, 120).cuboid(-7, -28, 53, 14, 2, 1), ModelTransform.NONE);
        return TexturedModelData.of(md, 128, 128);
    }

    public static class ScpRenderer extends MobEntityRenderer<ScpEntity, ScpModel> {
        public ScpRenderer(EntityRendererFactory.Context ctx) { super(ctx, new ScpModel(ctx.getPart(SCP)), 0.5f); }
        @Override public Identifier getTexture(ScpEntity e) { return ScpTycoon.id("textures/entity/" + e.base().key + ".png"); }
        @Override protected void scale(ScpEntity e, MatrixStack m, float d) { float s = e.getScalePct(); m.scale(s, s, s); }
    }

    public static class StaffRenderer extends MobEntityRenderer<StaffEntity, BipedEntityModel<StaffEntity>> {
        public StaffRenderer(EntityRendererFactory.Context ctx) { super(ctx, new BipedEntityModel<>(ctx.getPart(BIPED)), 0.4f); }
        @Override public Identifier getTexture(StaffEntity e) { return ScpTycoon.id("textures/entity/" + ROLES[Math.floorMod(e.getRole(), ROLES.length)] + ".png"); }
    }

    public static class HeliRenderer extends EntityRenderer<HelicopterEntity> {
        private final ModelPart root;
        private static final Identifier TEX = ScpTycoon.id("textures/entity/helicopter.png");

        public HeliRenderer(EntityRendererFactory.Context ctx) { super(ctx); this.root = ctx.getPart(HELI); this.shadowRadius = 1.5f; }

        @Override public Identifier getTexture(HelicopterEntity e) { return TEX; }

        @Override
        public void render(HelicopterEntity e, float yaw, float tickDelta, MatrixStack m, VertexConsumerProvider vc, int light) {
            m.push();
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f - yaw));
            m.scale(-1f, -1f, 1f);
            m.scale(1.4f, 1.4f, 1.4f);
            m.translate(0, -1.501f, 0);
            ModelPart heli = root.getChild("heli");
            heli.getChild("rotor").yaw = (e.age + tickDelta) * 1.6f;
            heli.getChild("tailRotor").roll = (e.age + tickDelta) * 1.9f;
            VertexConsumer c = vc.getBuffer(RenderLayer.getEntityCutoutNoCull(TEX));
            root.render(m, c, light, OverlayTexture.DEFAULT_UV, 1f, 1f, 1f, 1f);
            m.pop();
            super.render(e, yaw, tickDelta, m, vc, light);
        }
    }
}

/** Гуманоидная модель аномалий: у каждой своя поза и анимация (поверх обычной ходьбы). */
class ScpModel extends BipedEntityModel<ScpEntity> {
    private final ModelPart beak, ears, crest, jaw, stalks, tail, spines;

    public ScpModel(ModelPart root) {
        super(root);
        beak = head.getChild("beak"); ears = head.getChild("ears"); crest = head.getChild("crest"); jaw = head.getChild("jaw");
        stalks = head.getChild("stalks"); tail = body.getChild("tail"); spines = body.getChild("spines");
    }

    @Override
    public void setAngles(ScpEntity e, float limb, float limbDist, float age, float headYaw, float headPitch) {
        super.setAngles(e, limb, limbDist, age, headYaw, headPitch);
        Scp k = e.base();
        beak.visible = k == Scp.S049; ears.visible = k == Scp.S1048; crest.visible = k == Scp.S682;
        jaw.visible = k == Scp.S939 || k == Scp.S682; stalks.visible = k == Scp.S131;
        tail.visible = k == Scp.S682 || k == Scp.S939 || k == Scp.S106; spines.visible = k == Scp.S682;
        tail.yaw = (float) Math.sin(age * 0.15f) * 0.25f;
        float t = age * 0.1f, s = (float) Math.sin(t), c = (float) Math.cos(t * 0.7f);
        boolean run = e.isBreached() || limbDist > 0.1f;
        switch (e.base()) {
            case S173 -> { // каменная неподвижность, лёгкий «скрежет» головы
                rightArm.pitch = 0.05f; leftArm.pitch = 0.05f; rightArm.roll = 0.12f; leftArm.roll = -0.12f;
                head.roll = (float) Math.sin(age * 0.9f) * 0.03f * (e.isWatched() ? 0 : 1);
            }
            case S049 -> { rightArm.pitch = -1.45f + s * 0.05f; leftArm.pitch = -1.45f - s * 0.05f; body.pitch = 0.1f; head.pitch += 0.15f; }
            case S096 -> {
                if (e.isBreached()) { rightArm.pitch = -0.4f + (float) Math.sin(age * 1.4f) * 0.9f; leftArm.pitch = -0.4f - (float) Math.sin(age * 1.4f) * 0.9f; rightArm.roll = 1.1f; leftArm.roll = -1.1f; body.pitch = 0.4f; }
                else { rightArm.pitch = -2.7f; leftArm.pitch = -2.7f; rightArm.yaw = -0.5f; leftArm.yaw = 0.5f; body.pitch = 0.15f + s * 0.1f; head.pitch += 0.3f; }
            }
            case S106 -> { body.pitch = 0.55f; head.pitch -= 0.45f; rightArm.pitch = -1.2f + s * 0.2f; leftArm.pitch = -1.2f - s * 0.2f; }
            case S682 -> { body.pitch = 0.25f; rightArm.pitch = -0.6f + (float) Math.sin(age * 0.5f) * 0.5f; leftArm.pitch = -0.6f - (float) Math.sin(age * 0.5f) * 0.5f; head.yaw += s * 0.1f; }
            case S999 -> { body.pivotY += s * 0.6f; head.pivotY += s * 0.6f; rightArm.roll = 0.9f + s * 0.5f; leftArm.roll = -0.9f - s * 0.5f; rightArm.pitch = 0; leftArm.pitch = 0; }
            case S131 -> { rightArm.roll = 0.2f + s * 0.2f; leftArm.roll = -0.2f - s * 0.2f; head.roll = c * 0.1f; }
            case S035 -> { rightArm.pitch = -0.9f; leftArm.pitch = -0.9f; rightArm.yaw = -0.6f; leftArm.yaw = 0.6f; head.roll = s * 0.08f; }
            case S457 -> { rightArm.roll = 0.5f + s * 0.1f; leftArm.roll = -0.5f - s * 0.1f; body.roll = s * 0.04f; }
            case S939 -> { body.pitch = 0.75f; head.pitch -= 0.55f; rightArm.pitch = -1.0f; leftArm.pitch = -1.0f; }
            case S1048 -> { rightArm.pitch = (float) Math.sin(age * 0.4f) * 0.8f - 0.4f; leftArm.pitch = 0; head.roll = s * 0.1f; }
            case S066 -> { head.pitch += s * 0.1f; rightArm.pitch = -0.3f; leftArm.pitch = -0.3f; }
            default -> { }
        }
        if (run && e.base() != Scp.S173) { body.roll += (float) Math.sin(limb * 0.6f) * 0.05f; }
    }
}
