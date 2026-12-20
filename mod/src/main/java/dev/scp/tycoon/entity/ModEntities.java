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

    // Extended physical anomaly catalogue (unique registry IDs, texture and AI profile).
    public static final EntityType<ScpAnomalyEntity> SCP_106 = anomaly("scp_106", 0.9F, 2.1F);
    public static final EntityType<ScpAnomalyEntity> SCP_682 = anomaly("scp_682", 1.5F, 3.0F);
    public static final EntityType<ScpAnomalyEntity> SCP_939 = anomaly("scp_939", 1.1F, 2.0F);
    public static final EntityType<ScpAnomalyEntity> SCP_999 = anomaly("scp_999", 0.9F, 1.0F);
    public static final EntityType<ScpAnomalyEntity> SCP_008 = anomaly("scp_008", 0.7F, 1.9F);
    public static final EntityType<ScpAnomalyEntity> SCP_035 = anomaly("scp_035", 0.6F, 1.9F);
    public static final EntityType<ScpAnomalyEntity> SCP_131 = anomaly("scp_131", 0.65F, 0.75F);
    public static final EntityType<ScpAnomalyEntity> SCP_076 = anomaly("scp_076", 0.7F, 2.0F);
    public static final EntityType<ScpAnomalyEntity> SCP_087_1 = anomaly("scp_087_1", 0.7F, 2.0F);
    public static final EntityType<ScpAnomalyEntity> SCP_1048 = anomaly("scp_1048", 0.6F, 1.0F);
    public static final EntityType<ScpAnomalyEntity> SCP_1048_A = anomaly("scp_1048_a", 0.8F, 1.8F);
    public static final EntityType<ScpAnomalyEntity> SCP_457 = anomaly("scp_457", 0.8F, 2.0F);
    public static final EntityType<ScpAnomalyEntity> SCP_3199 = anomaly("scp_3199", 1.0F, 2.2F);
    public static final EntityType<ScpAnomalyEntity> SCP_966 = anomaly("scp_966", 0.7F, 1.9F);
    public static final EntityType<ScpAnomalyEntity> SCP_1507 = anomaly("scp_1507", 0.9F, 1.8F);

    private static EntityType<ScpAnomalyEntity> anomaly(String id, float width, float height) {
        return Registry.register(Registries.ENTITY_TYPE, ScpTycoon.id(id),
                FabricEntityTypeBuilder.<ScpAnomalyEntity>create(SpawnGroup.MONSTER, ScpAnomalyEntity::new)
                        .dimensions(EntityDimensions.fixed(width,height)).trackRangeBlocks(80).trackedUpdateRate(2).build());
    }

    public static DefaultAttributeContainer.Builder createAnomalyAttributes() {
        return PathAwareEntity.createMobAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 70.0D)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.29D).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 10.0D)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 36.0D);
    }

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
