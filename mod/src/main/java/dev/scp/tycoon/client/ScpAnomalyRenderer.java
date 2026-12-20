package dev.scp.tycoon.client;

import dev.scp.tycoon.entity.ScpAnomalyEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.render.entity.EntityModelLayers;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.util.Identifier;

public final class ScpAnomalyRenderer extends MobEntityRenderer<ScpAnomalyEntity,ScpAnomalyModel> {
    private final Identifier texture;
    public ScpAnomalyRenderer(EntityRendererFactory.Context ctx,String id) {
        super(ctx,new ScpAnomalyModel(ctx.getPart(new EntityModelLayer(new Identifier("scptycoon",id),"main")),id),0.5F);
        texture=new Identifier("scptycoon","textures/entity/"+id+".png");
    }
    @Override public Identifier getTexture(ScpAnomalyEntity entity){return texture;}
}