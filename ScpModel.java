package dev.scp.tycoon.client;

import dev.scp.tycoon.Scp;
import dev.scp.tycoon.entity.ScpEntity;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;

/** Гуманоидная модель аномалий: у каждой своя поза и анимация (поверх обычной ходьбы). */
public class ScpModel extends BipedEntityModel<ScpEntity> {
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
