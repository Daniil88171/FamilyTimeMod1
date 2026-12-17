package com.familytime;

import com.familytime.block.FeedingTroughBlock;
import com.familytime.entity.WolfChildEntity;
import com.familytime.entity.WolfMamaEntity;
import com.familytime.network.ModPackets;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.UUID;

public class FamilyTimeMod implements ModInitializer {
    public static final String MOD_ID = "familytime";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final int MAX_CHILDREN = 10;

    public static final EntityType<WolfMamaEntity> WOLF_MAMA = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(MOD_ID, "wolf_mama"),
            EntityType.Builder.of(WolfMamaEntity::new, MobCategory.CREATURE)
                    .sized(0.6F, 0.85F)
                    .clientTrackingRange(10)
                    .build()
    );

    public static final EntityType<WolfChildEntity> WOLF_CHILD = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(MOD_ID, "wolf_child"),
            EntityType.Builder.of(WolfChildEntity::new, MobCategory.CREATURE)
                    .sized(0.4F, 0.55F)
                    .clientTrackingRange(10)
                    .build()
    );

    public static final Block FEEDING_TROUGH = registerBlock("feeding_trough",
            new FeedingTroughBlock(BlockBehaviour.Properties.of()
                    .strength(2.0F, 3.0F)
                    .sound(SoundType.WOOD)));

    private static Block registerBlock(String name, Block block) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(MOD_ID, name);
        Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block, new Item.Properties()));
        return Registry.register(BuiltInRegistries.BLOCK, id, block);
    }

    private int hungerTimer = 0;
    private static final int FIVE_MINUTES_TICKS = 6000;

    @Override
    public void onInitialize() {
        FabricDefaultAttributeRegistry.register(WOLF_MAMA, WolfMamaEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(WOLF_CHILD, WolfChildEntity.createAttributes());

        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(entries -> {
            entries.accept(FEEDING_TROUGH);
        });

        PayloadTypeRegistry.playC2S().register(ModPackets.SpawnChildPayload.TYPE, ModPackets.SpawnChildPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ModPackets.GatherWoodPayload.TYPE, ModPackets.GatherWoodPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ModPackets.ToggleFollowPayload.TYPE, ModPackets.ToggleFollowPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ModPackets.ChildCommandPayload.TYPE, ModPackets.ChildCommandPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ModPackets.GatherSpecificBlockPayload.TYPE, ModPackets.GatherSpecificBlockPayload.CODEC);

        registerPacketHandlers();
        registerEvents();
        registerEntityLoad();
        registerHungerTicker();

        LOGGER.info("Family Time mod initialized!");
    }

    private void registerPacketHandlers() {
        ServerPlayNetworking.registerGlobalReceiver(ModPackets.SpawnChildPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                ServerLevel level = player.serverLevel();
                Entity entity = level.getEntity(payload.mamaEntityId());
                if (entity instanceof WolfMamaEntity mama) {
                    if (mama.isSleeping() && mama.getSleepingPos().isPresent()) {
                        BlockState bedState = level.getBlockState(mama.getSleepingPos().get());
                        if (bedState.is(BlockTags.BEDS)) {
                            mama.setPregnant(true);
                            player.sendSystemMessage(Component.literal("§dМама-волчица беременна! Ложитесь спать, чтобы утром появились дети."));
                        } else {
                            player.sendSystemMessage(Component.literal("§cМама должна спать на кровати!"));
                        }
                    } else {
                        player.sendSystemMessage(Component.literal("§cМама должна сначала лечь спать (ночью)!"));
                    }
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(ModPackets.GatherSpecificBlockPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                ServerLevel level = player.serverLevel();
                BlockPos targetPos = new BlockPos(payload.x(), payload.y(), payload.z());
                AABB area = player.getBoundingBox().inflate(64.0);
                List<WolfChildEntity> children = level.getEntitiesOfClass(WolfChildEntity.class, area,
                        child -> player.getUUID().equals(child.getOwnerUUID()));
                if (!children.isEmpty()) {
                    for (WolfChildEntity child : children) {
                        child.setStaying(false);
                        child.setTarget(null);
                        child.gatherSpecificBlock(targetPos);
                    }
                    player.sendSystemMessage(Component.literal("§a" + children.size() + " волчат побежали ломать блок!"));
                } else {
                    player.sendSystemMessage(Component.literal("§cРядом нет волчат!"));
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(ModPackets.GatherWoodPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            int amount = Math.max(1, Math.min(256, payload.amount()));
            context.server().execute(() -> {
                ServerLevel level = player.serverLevel();
                AABB area = player.getBoundingBox().inflate(32.0);
                List<WolfChildEntity> children = level.getEntitiesOfClass(WolfChildEntity.class, area,
                        child -> player.getUUID().equals(child.getOwnerUUID()));
                if (!children.isEmpty()) {
                    for (WolfChildEntity child : children) {
                        child.setStaying(false);
                        child.startGatheringWood(amount);
                    }
                    player.sendSystemMessage(Component.translatable("message.familytime.gathering_started", amount));
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(ModPackets.ToggleFollowPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                ServerLevel level = player.serverLevel();
                Entity entity = level.getEntity(payload.mamaEntityId());
                if (entity instanceof WolfMamaEntity mama) {
                    boolean newStaying = !mama.isStaying();
                    mama.setStaying(newStaying);
                    if (newStaying) {
                        player.sendSystemMessage(Component.translatable("message.familytime.mama_staying"));
                    } else {
                        player.sendSystemMessage(Component.translatable("message.familytime.mama_following"));
                    }
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(ModPackets.ChildCommandPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                ServerLevel level = player.serverLevel();
                AABB area = player.getBoundingBox().inflate(64.0);
                List<WolfChildEntity> children = level.getEntitiesOfClass(WolfChildEntity.class, area,
                        child -> player.getUUID().equals(child.getOwnerUUID()));
                for (WolfChildEntity child : children) {
                    if (payload.command() == 0) {
                        child.startGatheringWood(0);
                        child.setStaying(true);
                    } else if (payload.command() == 1) {
                        child.startGatheringWood(0);
                        child.setStaying(false);
                    }
                }
                player.sendSystemMessage(Component.literal("§aВсе волчата получили команду!"));
            });
        });
    }

    private void registerEvents() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            ServerLevel level = player.serverLevel();
            if (level.dimension() != Level.OVERWORLD) return;

            FamilyTimeData data = FamilyTimeData.get(level);
            UUID mamaUuid = data.getMamaUuid();

            WolfMamaEntity existingMama = null;
            if (mamaUuid != null) {
                for (ServerLevel l : server.getAllLevels()) {
                    Entity e = l.getEntity(mamaUuid);
                    if (e instanceof WolfMamaEntity m) { existingMama = m; break; }
                }
            }

            if (existingMama == null) {
                // Ищем любую маму в загруженных чанках (на случай, если SavedData пустое)
                outer:
                for (ServerLevel l : server.getAllLevels()) {
                    for (Entity e : l.getAllEntities()) {
                        if (e instanceof WolfMamaEntity m) { existingMama = m; break outer; }
                    }
                }
            }

            if (existingMama != null) {
                if (!player.getUUID().equals(existingMama.getOwnerUUID())) {
                    existingMama.setOwnerUUID(player.getUUID());
                }
                if (data.getMamaUuid() == null || !data.getMamaUuid().equals(existingMama.getUUID())) {
                    data.setMamaUuid(existingMama.getUUID());
                }
                // Удаляем дубликаты мам
                for (ServerLevel l : server.getAllLevels()) {
                    for (Entity e : l.getAllEntities()) {
                        if (e instanceof WolfMamaEntity m && m != existingMama) {
                            m.discard();
                        }
                    }
                }
            } else if (mamaUuid == null) {
                // Мамы нет вообще — спавним первую
                WolfMamaEntity mama = WOLF_MAMA.create(level);
                if (mama != null) {
                    mama.moveTo(player.getX() + 1.5, player.getY(), player.getZ() + 1.5, player.getYRot(), 0.0F);
                    mama.setOwnerUUID(player.getUUID());
                    level.addFreshEntity(mama);
                    data.setMamaUuid(mama.getUUID());
                }
            }
            // Если mamaUuid != null, но existingMama == null — мама в незагруженном чанке, ничего не делаем.

            // Присваиваем владельца всем загруженным детям
            for (ServerLevel l : server.getAllLevels()) {
                for (Entity e : l.getAllEntities()) {
                    if (e instanceof WolfChildEntity child) {
                        if (child.getOwnerUUID() == null || !child.getOwnerUUID().equals(player.getUUID())) {
                            child.setOwnerUUID(player.getUUID());
                        }
                    }
                }
            }
        });

        EntitySleepEvents.STOP_SLEEPING.register((entity, sleepingPos) -> {
            if (entity instanceof ServerPlayer player) {
                ServerLevel level = player.serverLevel();
                AABB area = player.getBoundingBox().inflate(64.0);
                List<WolfChildEntity> existing = level.getEntitiesOfClass(WolfChildEntity.class, area,
                        child -> player.getUUID().equals(child.getOwnerUUID()));
                int current = existing.size();

                List<WolfMamaEntity> mamas = level.getEntitiesOfClass(WolfMamaEntity.class, area,
                        mama -> player.getUUID().equals(mama.getOwnerUUID()) && mama.isPregnant());

                for (WolfMamaEntity mama : mamas) {
                    mama.setPregnant(false);
                    mama.stopSleeping();
                    if (current >= MAX_CHILDREN) {
                        player.sendSystemMessage(Component.literal("§eУже максимум детей (" + MAX_CHILDREN + ")."));
                        continue;
                    }
                    int want = 1 + level.random.nextInt(3);
                    int count = Math.min(want, MAX_CHILDREN - current);
                    for (int i = 0; i < count; i++) {
                        WolfChildEntity child = WOLF_CHILD.create(level);
                        if (child != null) {
                            child.moveTo(mama.getX() + 0.5, mama.getY(), mama.getZ() + 0.5, mama.getYRot(), 0.0F);
                            child.setOwnerUUID(player.getUUID());
                            level.addFreshEntity(child);
                        }
                    }
                    current += count;
                    player.sendSystemMessage(Component.literal("§aУ вас родилось " + count + " волчат!"));
                }
            }
        });
    }

    // Присваиваем владельца любой маме/ребёнку при загрузке (в т.ч. из незагруженных при JOIN чанков)
    private void registerEntityLoad() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            var players = world.getServer().getPlayerList().getPlayers();
            if (players.isEmpty()) return;
            if (entity instanceof WolfMamaEntity mama) {
                UUID owner = mama.getOwnerUUID();
                boolean ownerOnline = owner != null && players.stream().anyMatch(p -> p.getUUID().equals(owner));
                if (!ownerOnline) {
                    mama.setOwnerUUID(players.get(0).getUUID());
                }
            } else if (entity instanceof WolfChildEntity child) {
                UUID owner = child.getOwnerUUID();
                boolean ownerOnline = owner != null && players.stream().anyMatch(p -> p.getUUID().equals(owner));
                if (!ownerOnline) {
                    child.setOwnerUUID(players.get(0).getUUID());
                }
            }
        });
    }

    private void registerHungerTicker() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            hungerTimer++;
            if (hungerTimer >= FIVE_MINUTES_TICKS) {
                hungerTimer = 0;
                for (ServerLevel level : server.getAllLevels()) {
                    for (Entity entity : level.getAllEntities()) {
                        if (entity instanceof WolfMamaEntity mama) {
                            checkChildrenNeeds(level, mama);
                        }
                    }
                }
            }
        });
    }

    private void checkChildrenNeeds(ServerLevel level, WolfMamaEntity mama) {
        AABB box = mama.getBoundingBox().inflate(32.0);
        List<WolfChildEntity> children = level.getEntitiesOfClass(WolfChildEntity.class, box);
        if (children.isEmpty()) return;

        boolean anyNeedy = false;
        for (WolfChildEntity child : children) {
            if (child.getNeedLevel() < 30) { anyNeedy = true; break; }
        }

        if (anyNeedy) {
            mama.increaseAnger();
            ServerPlayer nearestPlayer = (ServerPlayer) level.getNearestPlayer(mama, 32.0);
            if (nearestPlayer != null) {
                nearestPlayer.sendSystemMessage(Component.literal(
                        "§cВолчата хотят есть/пить! Гнев мамы: " + mama.getAngerLevel() + "/3"));
                if (mama.getAngerLevel() >= 3) {
                    mama.setTarget(nearestPlayer);
                    nearestPlayer.sendSystemMessage(Component.literal(
                            "§4Мама-волчица в ярости и атакует вас!"));
                }
            }
        }
    }
}