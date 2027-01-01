package com.jason.rollsoulslike.client;

import com.jason.rollsoulslike.ArmaLancada;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;

/** Desenha a arma lançada girando no voo e cravada inclinada no chão. */
public class RenderArma extends EntityRenderer<ArmaLancada> {
    public RenderArma(EntityRendererProvider.Context contexto) {
        super(contexto);
    }

    @Override
    public void render(ArmaLancada entidade, float yaw, float parcial, PoseStack pose,
                       MultiBufferSource buffer, int luz) {
        pose.pushPose();
        pose.translate(0, 0.35, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-entidade.getYRot()));
        if (entidade.cravada()) {
            // cravada: lâmina para baixo, cabo inclinado para fora do chão
            pose.mulPose(Axis.XP.rotationDegrees(155));
        } else {
            // voando: gira sem parar, igual ao Mjolnir
            float giro = (entidade.tickCount + parcial) * 38f;
            pose.mulPose(Axis.XP.rotationDegrees(giro));
        }
        pose.scale(1.5f, 1.5f, 1.5f);
        Minecraft.getInstance().getItemRenderer().renderStatic(entidade.arma(),
                ItemDisplayContext.GROUND, luz, OverlayTexture.NO_OVERLAY,
                pose, buffer, entidade.level(), entidade.getId());
        pose.popPose();
        super.render(entidade, yaw, parcial, pose, buffer, luz);
    }

    @Override
    public ResourceLocation getTextureLocation(ArmaLancada entidade) {
        return new ResourceLocation("minecraft", "textures/atlas/blocks.png");
    }
}
