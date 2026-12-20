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
    public static final EntityType<Scp173Entity> SCP_173 = Registry.register(Registries.ENTITY_TYPE, ScpTycoon.id("scp_173"),
            FabricEntityTypeBuilder.<Scp173Entity>create(SpawnGroup.MONSTER, Scp173Entity::new).dimensions(EntityDimensions.fixed(0.8F, 1.9F)).trackRangeBlocks(64).trackedUpdateRate(2).build());
    public static final EntityType<Scp049Entity> SCP_049 = Registry.register(Registries.ENTITY_TYPE, ScpTycoon.id("scp_049"),
            FabricEntityTypeBuilder.<Scp049Entity>create(SpawnGroup.MONSTER, Scp049Entity::new).dimensions(EntityDimensions.fixed(0.6F, 1.95F)).trackRangeBlocks(64).trackedUpdateRate(2).build());
    public static final EntityType<Scp096Entity> SCP_096 = Registry.register(Registries.ENTITY_TYPE, ScpTycoon.id("scp_096"),
            FabricEntityTypeBuilder.<Scp096Entity>create(SpawnGroup.MONSTER, Scp096Entity::new).dimensions(EntityDimensions.fixed(0.6F, 2.4F)).trackRangeBlocks(80).trackedUpdateRate(2).build());

    public static final EntityType<FoundationNpcEntity> SCIENTIST = npc("scientist");
    public static final EntityType<FoundationNpcEntity> GUARD = npc("guard");
    public static final EntityType<FoundationNpcEntity> CLASS_D = npc("class_d");

    private static EntityType<FoundationNpcEntity> npc(String id) {
        return Registry.register(Registries.ENTITY_TYPE, ScpTycoon.id(id),
                FabricEntityTypeBuilder.<FoundationNpcEntity>create(SpawnGroup.CREATURE, FoundationNpcEntity::new)
                        .dimensions(EntityDimensions.fixed(0.6F, 1.95F)).trackRangeBlocks(48).trackedUpdateRate(3).build());
    }

    public static DefaultAttributeContainer.Builder createNpcAttributes() {
        return PathAwareEntity.createMobAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 24.0D)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.24D).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 24.0D);
    }
    public static DefaultAttributeContainer.Builder createGuardAttributes() {
        return PathAwareEntity.createMobAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 40.0D)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.27D).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 6.0D)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0D);
    }
    public static DefaultAttributeContainer.Builder create049Attributes() {
        return PathAwareEntity.createMobAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 60.0D)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.25D).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 9.0D)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0D);
    }
    public static DefaultAttributeContainer.Builder create096Attributes() {
        return PathAwareEntity.createMobAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 120.0D)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.35D).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 18.0D)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 48.0D);
    }
    public static DefaultAttributeContainer.Builder create173Attributes() {
        return PathAwareEntity.createMobAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 80.0D)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.42D).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 14.0D)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0D)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1.0D);
    }
    private ModEntities() { }
    public static void register() { }
}
