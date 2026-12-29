package com.jason.rollsoulslike.client;

import com.jason.rollsoulslike.Rede;
import com.jason.rollsoulslike.RollSoulslikeMod;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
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

@Mod.EventBusSubscriber(modid = RollSoulslikeMod.ID, value = Dist.CLIENT)
public class Cliente {
    // Espelho da estamina (servidor manda), para o HUD e para o feedback de "sem estamina".
    static float estamina = 100f, estaminaMax = 100f, custo = 25f;
    static int piscar = 0;

    private static int rollLocalTick = -1, rollLocalDuracao = 0, rollLocalTipo = 0;
    private static float rollLocalYaw = 0f;

    public static void estamina(float atual, float maxima, float custoRoll) {
        estamina = atual;
        estaminaMax = maxima;
        custo = custoRoll;
    }

    /** Servidor confirmou um roll: toca a animacao nesse player (eu ou outro). */
    @SuppressWarnings("unchecked")
    public static void inicioRoll(int id, int tipo, float yaw, int duracao) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity ent = mc.level.getEntity(id);
        if (!(ent instanceof AbstractClientPlayer jogador)) return;
        String nome = tipo == 0 ? "roll_leve" : tipo == 1 ? "roll_medio" : "roll_pesado";
        var anim = PlayerAnimationRegistry.getAnimation(new ResourceLocation(RollSoulslikeMod.ID, nome));
        if (anim != null) {
            var camada = (ModifierLayer<IAnimation>) PlayerAnimationAccess
                    .getPlayerAssociatedData(jogador).get(Registro.CAMADA);
            if (camada != null) camada.setAnimation(new KeyframeAnimationPlayer(anim));
        }
        jogador.setYRot(yaw);
        jogador.setYBodyRot(yaw);
        jogador.setYHeadRot(yaw);
        if (jogador == mc.player) {
            rollLocalTick = 0;
            rollLocalDuracao = duracao;
            rollLocalTipo = tipo;
            rollLocalYaw = yaw;
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer eu = mc.player;
        if (eu == null || mc.level == null) { rollLocalTick = -1; return; }
        if (piscar > 0) piscar--;

        // Impulso local igual ao do servidor, para o roll responder na hora.
        if (rollLocalTick >= 0) {
            rollLocalTick++;
            if (rollLocalTick > rollLocalDuracao) {
                rollLocalTick = -1;
            } else {
                double progresso = (double) rollLocalTick / rollLocalDuracao;
                double pico = rollLocalTipo == 0 ? 0.62 : rollLocalTipo == 1 ? 0.55 : 0.42;
                double vel = pico * Math.pow(Math.sin(Math.PI * progresso), 0.7);
                double rad = Math.toRadians(rollLocalYaw);
                eu.setDeltaMovement(-Math.sin(rad) * vel, eu.getDeltaMovement().y, Math.cos(rad) * vel);
                eu.setYRot(rollLocalYaw);
                eu.setYBodyRot(rollLocalYaw);
            }
        }

        boolean clicou = false;
        while (Registro.ROLAR.consumeClick()) clicou = true;
        if (!clicou || mc.screen != null || mc.isPaused()) return;
        if (!eu.onGround() || eu.isPassenger() || eu.isFallFlying() || eu.isSwimming()) return;
        if (rollLocalTick >= 0) return;
        if (!eu.isCreative() && estamina < custo) { piscar = 10; return; }

        // Direcao soulslike: rola para onde esta andando; parado, rola para frente.
        float frente = (mc.options.keyUp.isDown() ? 1f : 0f) - (mc.options.keyDown.isDown() ? 1f : 0f);
        float lado = (mc.options.keyLeft.isDown() ? 1f : 0f) - (mc.options.keyRight.isDown() ? 1f : 0f);
        float yaw = eu.getYRot();
        if (frente != 0f || lado != 0f) {
            yaw += (float) Math.toDegrees(Math.atan2(lado, frente));
        }
        Rede.pedirRoll(Mth.wrapDegrees(yaw));
    }
}
