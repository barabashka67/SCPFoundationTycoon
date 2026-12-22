package dev.scp.tycoon;

import dev.scp.tycoon.entity.HelicopterEntity;
import dev.scp.tycoon.entity.ScpEntity;
import dev.scp.tycoon.entity.StaffEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public final class ModEntities {
    public static EntityType<ScpEntity> SCP;
    public static EntityType<StaffEntity> STAFF;
    public static EntityType<HelicopterEntity> HELI;

    private ModEntities() { }

    public static void register() {
        SCP = Registry.register(Registries.ENTITY_TYPE, ScpTycoon.id("scp"),
                EntityType.Builder.create(ScpEntity::new, SpawnGroup.CREATURE).setDimensions(0.6f, 1.95f).maxTrackingRange(10).build("scp"));
        STAFF = Registry.register(Registries.ENTITY_TYPE, ScpTycoon.id("staff"),
                EntityType.Builder.create(StaffEntity::new, SpawnGroup.CREATURE).setDimensions(0.6f, 1.95f).maxTrackingRange(10).build("staff"));
        HELI = Registry.register(Registries.ENTITY_TYPE, ScpTycoon.id("helicopter"),
                EntityType.Builder.<HelicopterEntity>create(HelicopterEntity::new, SpawnGroup.MISC).setDimensions(3.5f, 2.5f)
                        .maxTrackingRange(24).trackingTickInterval(2).build("helicopter"));
        FabricDefaultAttributeRegistry.register(SCP, ScpEntity.createAttrs());
        FabricDefaultAttributeRegistry.register(STAFF, StaffEntity.createAttrs());
    }
}
