package com.jason.rollsoulslike.client;

import com.jason.rollsoulslike.RollSoulslikeMod;
import com.mojang.blaze3d.platform.InputConstants;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = RollSoulslikeMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class Registro {
    static final KeyMapping ROLAR = new KeyMapping("key.rollsoulslike.rolar",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, "key.categories.rollsoulslike");
    static final ResourceLocation CAMADA = new ResourceLocation(RollSoulslikeMod.ID, "roll");

    @SubscribeEvent
    public static void teclas(RegisterKeyMappingsEvent e) { e.register(ROLAR); }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent e) {
        e.enqueueWork(() -> PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(
                CAMADA, 1500, p -> new ModifierLayer<IAnimation>()));
    }

    @SubscribeEvent
    public static void hud(RegisterGuiOverlaysEvent e) {
        e.registerAboveAll("estamina_roll", HudEstamina::render);
    }
}
