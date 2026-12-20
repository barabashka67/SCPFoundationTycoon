package dev.scp.tycoon.entity;

import dev.scp.tycoon.ScpTycoon;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public final class ModEntities {
    public static final EntityType<Scp173Entity> SCP_173 = Registry.register(
            Registries.ENTITY_TYPE,
            ScpTycoon.id("scp_173"),
            FabricEntityTypeBuilder.<Scp173Entity>create(SpawnGroup.MONSTER, Scp173Entity::new)
                    .dimensions(EntityDimensions.fixed(0.8F, 1.9F))
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(2)
                    .build()
    );

    private ModEntities() { }

    public static void register() { }

    public static DefaultAttributeContainer.Builder create173Attributes() {
        return PathAwareEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 80.0D)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.42D)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 14.0D)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0D)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1.0D);
    }
}
