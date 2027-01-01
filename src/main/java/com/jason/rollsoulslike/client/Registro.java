package com.jason.rollsoulslike.client;

import com.jason.rollsoulslike.RollSoulslikeMod;
import com.mojang.blaze3d.platform.InputConstants;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = RollSoulslikeMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class Registro {
    static final KeyMapping HABILIDADE = new KeyMapping("key.rollsoulslike.habilidade",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, "key.categories.rollsoulslike");
    static final KeyMapping SKILL_TREE = new KeyMapping("key.rollsoulslike.skilltree",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, "key.categories.rollsoulslike");
    static final ResourceLocation CAMADA = new ResourceLocation(RollSoulslikeMod.ID, "roll");

    @SubscribeEvent
    public static void teclas(RegisterKeyMappingsEvent e) {
        e.register(HABILIDADE);
        e.register(SKILL_TREE);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent e) {
        e.enqueueWork(() -> PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(
                CAMADA, 1500, p -> new ModifierLayer<IAnimation>()));
    }

    @SubscribeEvent
    public static void renderizadores(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(com.jason.rollsoulslike.RollSoulslikeMod.ARMA_LANCADA.get(),
                RenderArma::new);
    }

    @SubscribeEvent
    public static void hud(RegisterGuiOverlaysEvent e) {
        e.registerAboveAll("estamina_roll", HudEstamina::render);
    }
}
