package dev.scp.tycoon.client;

import dev.scp.tycoon.entity.Scp173Entity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.ZombieEntityModel;
import net.minecraft.util.Identifier;

public class Scp173Renderer extends MobEntityRenderer<Scp173Entity, ZombieEntityModel<Scp173Entity>> {
    private static final Identifier TEXTURE = new Identifier("minecraft", "textures/entity/zombie/zombie.png");

    public Scp173Renderer(EntityRendererFactory.Context context) {
        super(context, new ZombieEntityModel<>(context.getPart(EntityModelLayers.ZOMBIE)), 0.55F);
    }

    @Override
    public Identifier getTexture(Scp173Entity entity) { return TEXTURE; }
}
