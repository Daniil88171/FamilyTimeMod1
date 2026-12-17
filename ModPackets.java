package com.familytime.network;

import com.familytime.FamilyTimeMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public class ModPackets {

    // ==========================================
    // 1. КОМАНДЫ ДЛЯ МАМЫ-ВОЛЧИЦЫ
    // ==========================================

    // Приказ "Сделать ребенка" (требует ID мамы)
    public record SpawnChildPayload(int mamaEntityId) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<SpawnChildPayload> TYPE =
                new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(FamilyTimeMod.MOD_ID, "spawn_child"));

        public static final StreamCodec<FriendlyByteBuf, SpawnChildPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SpawnChildPayload::mamaEntityId,
                SpawnChildPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Приказ "Стоять/Следовать" для мамы
    public record ToggleFollowPayload(int mamaEntityId) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<ToggleFollowPayload> TYPE =
                new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(FamilyTimeMod.MOD_ID, "toggle_follow"));

        public static final StreamCodec<FriendlyByteBuf, ToggleFollowPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ToggleFollowPayload::mamaEntityId,
                ToggleFollowPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // ==========================================
    // 2. КОМАНДЫ ДЛЯ ДЕТЕЙ (ВОЛЧАТ)
    // ==========================================

    // Приказ "Собрать дерево" (принимает количество)
    public record GatherWoodPayload(int amount) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<GatherWoodPayload> TYPE =
                new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(FamilyTimeMod.MOD_ID, "gather_wood"));

        public static final StreamCodec<FriendlyByteBuf, GatherWoodPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, GatherWoodPayload::amount,
                GatherWoodPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Глобальная команда для ВСЕХ детей (0 = Стоп, 1 = Следовать)
    public record ChildCommandPayload(int command) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<ChildCommandPayload> TYPE =
                new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(FamilyTimeMod.MOD_ID, "child_command"));

        public static final StreamCodec<FriendlyByteBuf, ChildCommandPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ChildCommandPayload::command,
                ChildCommandPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
    
        // Пакет для приказа ломать конкретный блок
    public record GatherSpecificBlockPayload(int x, int y, int z) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<GatherSpecificBlockPayload> TYPE =
                new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(FamilyTimeMod.MOD_ID, "gather_specific_block"));

        public static final StreamCodec<FriendlyByteBuf, GatherSpecificBlockPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, GatherSpecificBlockPayload::x,
                ByteBufCodecs.VAR_INT, GatherSpecificBlockPayload::y,
                ByteBufCodecs.VAR_INT, GatherSpecificBlockPayload::z,
                GatherSpecificBlockPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}