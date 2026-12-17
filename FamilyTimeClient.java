package com.familytime.client;

import com.familytime.FamilyTimeMod;
import com.familytime.client.render.WolfChildRenderer;
import com.familytime.client.render.WolfMamaRenderer;
import com.familytime.client.screen.WolfChildScreen;
import com.familytime.client.screen.WolfMamaScreen;
import com.familytime.entity.WolfChildEntity;
import com.familytime.entity.WolfMamaEntity;
import com.familytime.network.ModPackets;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;

public class FamilyTimeClient implements ClientModInitializer {

    public static final ModelLayerLocation WOLF_MAMA_LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath("familytime", "wolf_mama"), "main"
    );
    public static final ModelLayerLocation WOLF_CHILD_LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath("familytime", "wolf_child"), "main"
    );

    public static KeyMapping gatherBlockKey;

    @Override
    public void onInitializeClient() {

        EntityRendererRegistry.register(FamilyTimeMod.WOLF_MAMA, WolfMamaRenderer::new);
        EntityRendererRegistry.register(FamilyTimeMod.WOLF_CHILD, WolfChildRenderer::new);

        WolfMamaEntity.openScreenCallback = mama ->
                Minecraft.getInstance().setScreen(new WolfMamaScreen(mama.getId()));

        WolfChildEntity.openScreenCallback = child ->
                Minecraft.getInstance().setScreen(new WolfChildScreen());

        gatherBlockKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.familytime.gather_block",
                GLFW.GLFW_KEY_R,
                "category.familytime"
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (gatherBlockKey.consumeClick()) {
                if (client.hitResult != null && client.hitResult.getType() == HitResult.Type.BLOCK) {
                    BlockHitResult blockHit = (BlockHitResult) client.hitResult;

                    if (client.level != null && client.level.getBlockState(blockHit.getBlockPos()).getBlock().defaultDestroyTime() < 0) {
                        continue;
                    }

                    ClientPlayNetworking.send(new ModPackets.GatherSpecificBlockPayload(
                            blockHit.getBlockPos().getX(),
                            blockHit.getBlockPos().getY(),
                            blockHit.getBlockPos().getZ()
                    ));
                }
            }
        });
    }
}