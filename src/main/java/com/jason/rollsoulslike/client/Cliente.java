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
import net.minecraft.network.chat.Component;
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

    // Espelho da skill tree (servidor manda).
    static int selecionada = 0; // 0 nenhuma, 1 rolar, 2 dash
    static boolean rolarDesbloqueado = false, dashDesbloqueado = false, lancarDesbloqueado = false;
    static int nivel = 0;

    private static int acaoLocalTick = -1, acaoLocalDuracao = 0, acaoLocalTipo = 0;
    private static float acaoLocalYaw = 0f;   // direcao atual do movimento local
    private static float alvoLocalYaw = 0f;   // direcao desejada pelo WASD
    private static float ultimoAlvoEnviado = Float.NaN;

    private static final float GIRO_MAXIMO = 28f; // graus por tick, igual ao servidor

    public static void estamina(float atual, float maxima, float custoHabilidade) {
        estamina = atual;
        estaminaMax = maxima;
        custo = custoHabilidade;
    }

    public static void estadoHabilidades(int sel, boolean rolar, boolean dash, boolean lancar, int nivelXp) {
        selecionada = sel;
        rolarDesbloqueado = rolar;
        dashDesbloqueado = dash;
        lancarDesbloqueado = lancar;
        nivel = nivelXp;
    }

    /** Servidor confirmou uma habilidade: toca a animacao nesse player (eu ou outro).
     *  Camera livre: so a rotacao do corpo acompanha a direcao, nunca a cabeca/camera. */
    @SuppressWarnings("unchecked")
    public static void inicioHabilidade(int id, int tipo, float yaw, int duracao) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity ent = mc.level.getEntity(id);
        if (!(ent instanceof AbstractClientPlayer jogador)) return;
        String nome = tipo == 0 ? "roll_leve" : tipo == 1 ? "roll_medio" : tipo == 2 ? "roll_pesado" : "dash";
        var anim = PlayerAnimationRegistry.getAnimation(new ResourceLocation(RollSoulslikeMod.ID, nome));
        if (anim != null) {
            var camada = (ModifierLayer<IAnimation>) PlayerAnimationAccess
                    .getPlayerAssociatedData(jogador).get(Registro.CAMADA);
            if (camada != null) camada.setAnimation(new KeyframeAnimationPlayer(anim));
        }
        jogador.setYBodyRot(yaw);
        if (jogador == mc.player) {
            acaoLocalTick = 0;
            acaoLocalDuracao = duracao;
            acaoLocalTipo = tipo;
            acaoLocalYaw = yaw;
            alvoLocalYaw = yaw;
            ultimoAlvoEnviado = yaw;
        }
    }

    /** Direcao atual do roll vinda do servidor: corpo acompanha, camera nao. */
    public static void direcaoRoll(int id, float yaw) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity ent = mc.level.getEntity(id);
        if (ent instanceof AbstractClientPlayer jogador && jogador != mc.player) {
            jogador.setYBodyRot(yaw);
        }
    }

    /** Direcao pelo WASD em relacao a camera; sem tecla, para onde esta olhando. */
    private static Float direcaoWasd(Minecraft mc, LocalPlayer eu, boolean exigirTecla) {
        float frente = (mc.options.keyUp.isDown() ? 1f : 0f) - (mc.options.keyDown.isDown() ? 1f : 0f);
        float lado = (mc.options.keyLeft.isDown() ? 1f : 0f) - (mc.options.keyRight.isDown() ? 1f : 0f);
        if (frente == 0f && lado == 0f) return exigirTecla ? null : eu.getYRot();
        return Mth.wrapDegrees(eu.getYRot() + (float) Math.toDegrees(Math.atan2(lado, frente)));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer eu = mc.player;
        if (eu == null || mc.level == null) { acaoLocalTick = -1; return; }
        if (piscar > 0) piscar--;

        // Impulso local igual ao do servidor, para responder na hora.
        // A camera fica livre: nao mexemos em setYRot/setYHeadRot.
        if (acaoLocalTick >= 0) {
            acaoLocalTick++;
            if (acaoLocalTick > acaoLocalDuracao) {
                acaoLocalTick = -1;
            } else {
                // Durante o roll, WASD muda a direcao (giro suave, igual ao servidor).
                if (acaoLocalTipo != 3 && mc.screen == null) {
                    Float alvo = direcaoWasd(mc, eu, true);
                    if (alvo != null) {
                        alvoLocalYaw = alvo;
                        if (Float.isNaN(ultimoAlvoEnviado)
                                || Math.abs(Mth.wrapDegrees(alvo - ultimoAlvoEnviado)) > 2f) {
                            ultimoAlvoEnviado = alvo;
                            Rede.mudarDirecao(alvo);
                        }
                    }
                    float diferenca = Mth.wrapDegrees(alvoLocalYaw - acaoLocalYaw);
                    acaoLocalYaw = Mth.wrapDegrees(acaoLocalYaw
                            + Mth.clamp(diferenca, -GIRO_MAXIMO, GIRO_MAXIMO));
                }
                double progresso = (double) acaoLocalTick / acaoLocalDuracao;
                double pico = acaoLocalTipo == 0 ? 0.62 : acaoLocalTipo == 1 ? 0.55
                        : acaoLocalTipo == 2 ? 0.42 : picoDashLocal();
                double vel = pico * Math.pow(Math.sin(Math.PI * progresso), 0.7);
                double rad = Math.toRadians(acaoLocalYaw);
                eu.setDeltaMovement(-Math.sin(rad) * vel, eu.getDeltaMovement().y, Math.cos(rad) * vel);
                eu.setYBodyRot(acaoLocalYaw);
            }
        }

        // Tecla O: abre/fecha a skill tree.
        boolean abriu = false;
        while (Registro.SKILL_TREE.consumeClick()) abriu = true;
        if (abriu && !mc.isPaused()) {
            if (mc.screen instanceof TelaHabilidades) mc.setScreen(null);
            else if (mc.screen == null) mc.setScreen(new TelaHabilidades());
        }

        boolean clicou = false;
        while (Registro.HABILIDADE.consumeClick()) clicou = true;
        if (!clicou || mc.screen != null || mc.isPaused()) return;
        if (eu.isPassenger() || eu.isFallFlying() || eu.isSwimming()) return;
        if (acaoLocalTick >= 0) return;
        if (selecionada == 0) {
            mc.gui.setOverlayMessage(Component.literal(
                    "Alcance o nivel 5 de XP para desbloquear o Rolar (O abre a skill tree)"), false);
            return;
        }
        if (selecionada == 1 && !eu.onGround()) return; // roll so no chao; dash pode no ar
        if (!eu.isCreative() && estamina < custo) { piscar = 10; return; }

        Float yaw = direcaoWasd(mc, eu, false);
        Rede.pedirHabilidade(yaw);
    }

    /** Mesmo calculo do servidor: curva do dash soma ~5 blocos em 8 ticks. */
    private static double picoDashLocal() {
        double soma = 0;
        for (int t = 1; t <= 8; t++) soma += Math.pow(Math.sin(Math.PI * t / 8), 0.7);
        return 5.0 / soma;
    }
}
