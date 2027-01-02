package com.jason.dash.client;

import com.jason.dash.DashMod;
import com.jason.dash.Rede;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Cliente do Dash. O Souls Moves lê {@link #dashAtivo()} para saber se o Alt
 * deve rolar (função dele) ou dar Dash (função deste adicional).
 */
@Mod.EventBusSubscriber(modid = DashMod.ID, value = Dist.CLIENT)
public class Cliente {
    /** true = Alt dá Dash; false = Alt rola (Souls Moves). Menu na tecla N. */
    public static boolean modoDash = false;

    public static boolean dashAtivo() {
        return modoDash;
    }

    static float estamina = 100f, estaminaMax = 100f, custo = 18f;
    static int piscar = 0;
    private static int dashLocalTick = -1, dashLocalDuracao = 0;
    private static float dashLocalYaw = 0f;

    public static void estamina(float atual, float maxima, float custoDash) {
        estamina = atual;
        estaminaMax = maxima;
        custo = custoDash;
    }

    @SuppressWarnings("unchecked")
    public static void inicioDash(int id, float yaw, int duracao) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity ent = mc.level.getEntity(id);
        if (!(ent instanceof AbstractClientPlayer jogador)) return;
        KeyframeAnimation anim = PlayerAnimationRegistry.getAnimation(
                new ResourceLocation(DashMod.ID, "dash"));
        if (anim != null) {
            ModifierLayer<IAnimation> camada = (ModifierLayer<IAnimation>)
                    PlayerAnimationAccess.getPlayerAssociatedData(jogador).get(Registro.CAMADA);
            if (camada != null) {
                camada.setAnimation(new dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer(anim));
            }
        }
        jogador.setYBodyRot(yaw);
        if (jogador == mc.player) {
            dashLocalTick = 0;
            dashLocalDuracao = duracao;
            dashLocalYaw = yaw;
        }
    }

    private static float direcaoWasd(Minecraft mc, LocalPlayer eu) {
        float frente = (mc.options.keyUp.isDown() ? 1f : 0f) - (mc.options.keyDown.isDown() ? 1f : 0f);
        float lado = (mc.options.keyLeft.isDown() ? 1f : 0f) - (mc.options.keyRight.isDown() ? 1f : 0f);
        if (frente == 0f && lado == 0f) return eu.getYRot();
        return Mth.wrapDegrees(eu.getYRot() + (float) Math.toDegrees(Math.atan2(lado, frente)));
    }

    private static double picoDashLocal() {
        double soma = 0;
        for (int t = 1; t <= 8; t++) soma += Math.pow(Math.sin(Math.PI * t / 8), 0.7);
        return 5.0 / soma;
    }

    private static net.minecraft.client.KeyMapping teclaRollSouls;

    /** A tecla de rolamento do Souls Moves: é ela que aciona o Dash também.
     *  Procura pelo nome em todos os mapas da classe, sem depender do nome
     *  interno do campo (que muda fora do ambiente de desenvolvimento). */
    private static net.minecraft.client.KeyMapping teclaRollDoSouls() {
        if (teclaRollSouls != null) return teclaRollSouls;
        try {
            for (java.lang.reflect.Field campo :
                    net.minecraft.client.KeyMapping.class.getDeclaredFields()) {
                if (!java.util.Map.class.isAssignableFrom(campo.getType())) continue;
                campo.setAccessible(true);
                java.util.Map<?, ?> mapa = (java.util.Map<?, ?>) campo.get(null);
                if (mapa == null) continue;
                for (Object valor : mapa.values()) {
                    if (valor instanceof net.minecraft.client.KeyMapping tecla
                            && "key.soulsmoves.roll".equals(tecla.getName())) {
                        teclaRollSouls = tecla;
                        return teclaRollSouls;
                    }
                }
            }
        } catch (Exception ignorado) {
            // tenta de novo no próximo tick
        }
        return null;
    }

    // Ponte com prioridade máxima, no INÍCIO do tick: o jogo pergunta a este
    // mod primeiro. Modo Dash: consome a tecla do rolamento e dá Dash.
    // Modo Rolar: não encosta em nada e o Souls Moves rola normal.
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
    public static void tick(TickEvent.ClientTickEvent ev) {
        if (ev.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer eu = mc.player;
        if (eu == null || mc.level == null) { dashLocalTick = -1; return; }
        if (piscar > 0) piscar--;

        if (dashLocalTick >= 0) {
            dashLocalTick++;
            if (dashLocalTick > dashLocalDuracao) {
                dashLocalTick = -1;
            } else {
                double progresso = (double) dashLocalTick / dashLocalDuracao;
                double vel = picoDashLocal() * Math.pow(Math.sin(Math.PI * progresso), 0.7);
                double rad = Math.toRadians(dashLocalYaw);
                eu.setDeltaMovement(-Math.sin(rad) * vel, eu.getDeltaMovement().y,
                        Math.cos(rad) * vel);
                eu.setYBodyRot(dashLocalYaw);
            }
        }

        if (mc.screen == null && Registro.MENU.consumeClick()) {
            mc.setScreen(new TelaMenu());
        }
        // Mesma tecla do rolamento do Souls Moves: no modo Rolar ela rola
        // normal e o Dash nem age; no modo Dash, este tick roda antes do
        // Souls Moves, consome o clique dele e dá o Dash no lugar.
        if (modoDash && mc.screen == null) {
            net.minecraft.client.KeyMapping teclaRoll = teclaRollDoSouls();
            boolean apertou = false;
            if (teclaRoll != null) {
                while (teclaRoll.consumeClick()) apertou = true;
            }
            if (apertou) {
                if (!eu.isCreative() && estamina < custo) {
                    piscar = 10;
                } else {
                    Rede.pedirDash(direcaoWasd(mc, eu));
                }
            }
        }
    }

    static void registrarCamada() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(
                Registro.CAMADA, 1500, p -> new ModifierLayer<IAnimation>());
    }
}
