package com.familytime.client.render;

import com.familytime.entity.WolfChildEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

public class WolfChildRenderer extends MobRenderer<WolfChildEntity, HumanoidModel<WolfChildEntity>> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private static final ResourceLocation FOOD_ICON =
            ResourceLocation.fromNamespaceAndPath("familytime", "textures/entity/need_food.png");
    private static final ResourceLocation WATER_ICON =
            ResourceLocation.fromNamespaceAndPath("familytime", "textures/entity/need_water.png");

    public WolfChildRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.25F);
    }

    @Override
    protected void scale(WolfChildEntity entity, PoseStack poseStack, float partialTickTime) {
        poseStack.scale(0.5F, 0.5F, 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(WolfChildEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(WolfChildEntity entity, float entityYaw, float partialTicks, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
        renderNeedIcon(entity, partialTicks, poseStack, buffer);
    }

    private void renderNeedIcon(WolfChildEntity entity, float partialTicks, PoseStack poseStack, MultiBufferSource buffer) {
        if (entity.getNeedLevel() >= 80) return;

        ResourceLocation icon = entity.getNeedType() == 0 ? FOOD_ICON : WATER_ICON;

        float bob = Mth.sin((entity.tickCount + partialTicks) * 0.15F) * 0.05F;

        // Визуальная высота ребёнка: Стив 1.8 блока * масштаб 0.5 = 0.9
        float visualHeight = 1.8F * 0.5F;

        poseStack.pushPose();
        poseStack.translate(0.0, visualHeight + 0.35F + bob, 0.0);
        poseStack.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());

        float s = 0.30F;
        poseStack.scale(s, s, s);

        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(icon));
        Matrix4f mat = poseStack.last().pose();
        int light = 0xF000F0;

        vc.addVertex(mat, -0.5F, -0.5F, 0).setColor(255, 255, 255, 255).setUv(0, 1).setLight(light).setOverlay(OverlayTexture.NO_OVERLAY).setNormal(0, 0, 1);
        vc.addVertex(mat,  0.5F, -0.5F, 0).setColor(255, 255, 255, 255).setUv(1, 1).setLight(light).setOverlay(OverlayTexture.NO_OVERLAY).setNormal(0, 0, 1);
        vc.addVertex(mat,  0.5F,  0.5F, 0).setColor(255, 255, 255, 255).setUv(1, 0).setLight(light).setOverlay(OverlayTexture.NO_OVERLAY).setNormal(0, 0, 1);
        vc.addVertex(mat, -0.5F,  0.5F, 0).setColor(255, 255, 255, 255).setUv(0, 0).setLight(light).setOverlay(OverlayTexture.NO_OVERLAY).setNormal(0, 0, 1);

        poseStack.popPose();
    }
}