package com.jason.dash;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Dash autoritativo + estamina. Reaproveitado do antigo mod Roll, sem o roll. */
public class Servidor {
    private static final int DURACAO = 8;
    private static final double DISTANCIA = 5.0;
    private static final float DANO = 5f;

    static class Estado {
        float estamina = 100f;
        int atrasoRegen = 0;
        int dashTick = -1;
        float yaw = 0f;
        int cooldown = 0;
        Set<UUID> atingidos = new HashSet<>();
        float ultimoSync = -1f;
    }

    private static final Map<UUID, Estado> ESTADOS = new HashMap<>();

    private static Estado estado(ServerPlayer p) {
        return ESTADOS.computeIfAbsent(p.getUUID(), u -> new Estado());
    }

    static float peso(ServerPlayer p) {
        return p.getArmorValue() + (float) p.getAttributeValue(Attributes.ARMOR_TOUGHNESS) * 0.5f;
    }

    static float estaminaMaxima(float peso) {
        return Math.max(55f, 100f - Math.max(0f, peso - 9f) * 1.2f);
    }

    static float custo(float peso) {
        return 18f + peso * 0.6f;
    }

    private static double velocidadePico() {
        double soma = 0;
        for (int t = 1; t <= DURACAO; t++) {
            soma += Math.pow(Math.sin(Math.PI * t / DURACAO), 0.7);
        }
        return DISTANCIA / soma;
    }

    public static void pedirDash(ServerPlayer p, float yaw) {
        if (!p.isAlive() || p.isSpectator() || p.isPassenger()) return;
        Estado e = estado(p);
        float peso = peso(p);
        if (e.dashTick >= 0 || e.cooldown > 0) return;
        e.estamina = Math.min(e.estamina, estaminaMaxima(peso));
        if (!p.isCreative() && e.estamina < custo(peso)) {
            sincronizar(p, e, true);
            return;
        }
        if (!p.isCreative()) e.estamina -= custo(peso);
        e.atrasoRegen = 24;
        e.dashTick = 0;
        e.yaw = yaw;
        e.atingidos.clear();
        p.setYBodyRot(yaw);
        p.stopUsingItem();
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8f, 0.7f);
        Rede.avisarInicio(p, yaw, DURACAO);
        sincronizar(p, e, true);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || ev.player.level().isClientSide()) return;
        if (!(ev.player instanceof ServerPlayer p)) return;
        Estado e = estado(p);
        float peso = peso(p);
        float maxima = estaminaMaxima(peso);
        if (e.estamina > maxima) e.estamina = maxima;
        if (e.cooldown > 0) e.cooldown--;

        if (e.dashTick >= 0) {
            e.dashTick++;
            boolean bateuParede = p.horizontalCollision && e.dashTick > 1;
            if (e.dashTick > DURACAO || !p.isAlive() || bateuParede) {
                e.dashTick = -1;
                e.cooldown = 8;
                e.atingidos.clear();
            } else {
                double progresso = (double) e.dashTick / DURACAO;
                double vel = velocidadePico() * Math.pow(Math.sin(Math.PI * progresso), 0.7);
                double rad = Math.toRadians(e.yaw);
                double dx = -Math.sin(rad), dz = Math.cos(rad);
                Vec3 atual = p.getDeltaMovement();
                p.setDeltaMovement(dx * vel, atual.y, dz * vel);
                p.hurtMarked = true;
                p.setYBodyRot(e.yaw);
                p.setSprinting(false);
                for (LivingEntity alvo : p.level().getEntitiesOfClass(LivingEntity.class,
                        p.getBoundingBox().inflate(0.7),
                        m -> m != p && m.isAlive() && !m.isSpectator())) {
                    if (!e.atingidos.add(alvo.getUUID())) continue;
                    if (alvo.hurt(p.damageSources().playerAttack(p), DANO)) {
                        alvo.knockback(0.55, -dx, -dz);
                    }
                }
            }
        } else if (e.atrasoRegen > 0) {
            e.atrasoRegen--;
        } else if (e.estamina < maxima) {
            float taxa = (peso > 16f ? 20f : 30f) / 20f;
            e.estamina = Math.min(maxima, e.estamina + taxa);
        }
        sincronizar(p, e, false);
    }

    private static void sincronizar(ServerPlayer p, Estado e, boolean forcar) {
        if (forcar || Math.abs(e.estamina - e.ultimoSync) > 0.05f) {
            e.ultimoSync = e.estamina;
            Rede.sincronizarEstamina(p, e.estamina, estaminaMaxima(peso(p)), custo(peso(p)));
        }
    }

    @SubscribeEvent
    public static void aoEntrar(PlayerEvent.PlayerLoggedInEvent ev) {
        if (ev.getEntity() instanceof ServerPlayer p) sincronizar(p, estado(p), true);
    }
}
