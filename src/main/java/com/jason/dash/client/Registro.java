package com.jason.dash.client;

import com.jason.dash.DashMod;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = DashMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class Registro {
    static final KeyMapping ALT = new KeyMapping("key.dash.alt",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, "key.categories.dash");
    static final KeyMapping MENU = new KeyMapping("key.dash.menu",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, "key.categories.dash");
    static final ResourceLocation CAMADA = new ResourceLocation(DashMod.ID, "dash");

    @SubscribeEvent
    public static void teclas(RegisterKeyMappingsEvent e) {
        e.register(ALT);
        e.register(MENU);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent e) {
        e.enqueueWork(Cliente::registrarCamada);
    }

    @SubscribeEvent
    public static void hud(RegisterGuiOverlaysEvent e) {
        e.registerAboveAll("estamina_dash", HudEstamina::render);
    }
}
