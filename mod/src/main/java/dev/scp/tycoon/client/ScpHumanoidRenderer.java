package dev.scp.tycoon.client;

import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.ZombieEntityModel;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.util.Identifier;

/** Shared humanoid anomaly renderer; each SCP supplies its own texture. */
public class ScpHumanoidRenderer<T extends ZombieEntity> extends MobEntityRenderer<T, ZombieEntityModel<T>> {
    private final Identifier texture;
    public ScpHumanoidRenderer(EntityRendererFactory.Context context, Identifier texture) {
        super(context, new ZombieEntityModel<>(context.getPart(EntityModelLayers.ZOMBIE)), 0.55F);
        this.texture = texture;
    }
    @Override public Identifier getTexture(T entity) { return texture; }
}
