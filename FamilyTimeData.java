package com.familytime;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.UUID;

public class FamilyTimeData extends SavedData {
    private UUID mamaUuid;

    public FamilyTimeData() {}

    public FamilyTimeData(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.hasUUID("MamaUuid")) this.mamaUuid = tag.getUUID("MamaUuid");
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (this.mamaUuid != null) tag.putUUID("MamaUuid", this.mamaUuid);
        return tag;
    }

    public UUID getMamaUuid() { return this.mamaUuid; }
    public void setMamaUuid(UUID uuid) { this.mamaUuid = uuid; setDirty(); }

    public static FamilyTimeData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(FamilyTimeData::new, FamilyTimeData::new, null),
                "familytime_data"
        );
    }
}