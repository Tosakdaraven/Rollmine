package com.jason.rollsoulslike;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Logica autoritativa do roll soulslike.
 *
 * Regra dos i-frames (pedida pelo Jason): quem rola ANTES de o ataque inimigo
 * comecar nao toma dano durante a janela de invencibilidade do roll; se o
 * inimigo JA estava atacando (golpe em andamento / projetil ja voando) no
 * instante em que o roll comeca, o dano entra mesmo assim. Para isso, no
 * inicio do roll fotografamos quem ja estava atacando (conjunto "fura") e
 * so esses furam a invencibilidade; ataques que comecam depois sao desviados.
 */
public class Servidor {

    static class Estado {
        float estamina = 100f;
        int atrasoRegen = 0;
        int rollTick = -1;      // -1 = nao rolando
        int rollDuracao = 0;
        int tipo = 0;           // 0 leve, 1 medio, 2 pesado (fat roll)
        float rollYaw = 0f;
        int cooldown = 0;
        Set<UUID> fura = new HashSet<>();
        float ultimoSync = -1f;
    }

    private static final Map<UUID, Estado> ESTADOS = new HashMap<>();

    private static Estado estado(ServerPlayer p) {
        return ESTADOS.computeIfAbsent(p.getUUID(), u -> new Estado());
    }

    /** Peso da armadura: defesa total + metade da dureza (toughness). */
    static float peso(ServerPlayer p) {
        return p.getArmorValue() + (float) p.getAttributeValue(Attributes.ARMOR_TOUGHNESS) * 0.5f;
    }

    static int tipoPorPeso(float peso) {
        if (peso <= 9f) return 0;    // couro / sem armadura: roll leve
        if (peso <= 16f) return 1;   // ferro, malha, ouro: roll medio
        return 2;                    // diamante/netherite: fat roll
    }

    static float estaminaMaxima(float peso) {
        return Math.max(55f, 100f - Math.max(0f, peso - 9f) * 1.2f);
    }

    static float custoRoll(float peso) {
        return 20f + peso * 0.8f;
    }

    static int duracaoRoll(int tipo) {
        return tipo == 0 ? 14 : tipo == 1 ? 16 : 20;
    }

    static double velocidadePico(int tipo) {
        return tipo == 0 ? 0.62 : tipo == 1 ? 0.55 : 0.42;
    }

    public static void pedirRoll(ServerPlayer p, float yaw) {
        if (!p.isAlive() || p.isSpectator() || p.isPassenger() || p.isFallFlying()
                || p.isSwimming() || p.onClimbable() || !p.onGround()) return;
        Estado e = estado(p);
        if (e.rollTick >= 0 || e.cooldown > 0) return;
        float peso = peso(p);
        float custo = custoRoll(peso);
        e.estamina = Math.min(e.estamina, estaminaMaxima(peso));
        if (!p.isCreative() && e.estamina < custo) {
            sincronizar(p, e, true);
            return;
        }
        if (!p.isCreative()) e.estamina -= custo;
        e.atrasoRegen = 24;
        e.tipo = tipoPorPeso(peso);
        e.rollDuracao = duracaoRoll(e.tipo);
        e.rollTick = 0;
        e.rollYaw = yaw;

        // Fotografia de quem JA estava atacando: esses furam os i-frames.
        e.fura.clear();
        for (LivingEntity mob : p.level().getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().inflate(9.0), m -> m != p && m.isAlive())) {
            boolean atacando = mob.swinging || mob.swingTime > 0
                    || (mob instanceof Creeper c && c.getSwellDir() > 0);
            if (atacando) e.fura.add(mob.getUUID());
        }
        for (Projectile proj : p.level().getEntitiesOfClass(Projectile.class,
                p.getBoundingBox().inflate(40.0), pr -> pr.isAlive())) {
            e.fura.add(proj.getUUID());
            Entity dono = proj.getOwner();
            if (dono != null) e.fura.add(dono.getUUID());
        }

        p.setYRot(yaw);
        p.setYBodyRot(yaw);
        p.setYHeadRot(yaw);
        p.stopUsingItem();
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(),
                SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.5f, 0.8f);
        Rede.avisarRoll(p, e.tipo, yaw, e.rollDuracao);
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

        if (e.rollTick >= 0) {
            e.rollTick++;
            if (e.rollTick > e.rollDuracao || !p.isAlive()) {
                e.rollTick = -1;
                e.cooldown = 3;
                e.fura.clear();
            } else {
                // Impulso do roll: curva suave, mais forte no meio.
                double progresso = (double) e.rollTick / e.rollDuracao;
                double vel = velocidadePico(e.tipo) * Math.pow(Math.sin(Math.PI * progresso), 0.7);
                double rad = Math.toRadians(e.rollYaw);
                Vec3 atual = p.getDeltaMovement();
                p.setDeltaMovement(-Math.sin(rad) * vel, atual.y, Math.cos(rad) * vel);
                p.hurtMarked = true;
                p.setYRot(e.rollYaw);
                p.setYBodyRot(e.rollYaw);
                p.setSprinting(false);
            }
        } else if (e.atrasoRegen > 0) {
            e.atrasoRegen--;
        } else if (e.estamina < maxima) {
            // Regeneracao: armadura pesada regenera mais devagar.
            float taxa = (e.tipo == 2 ? 20f : 30f) / 20f;
            e.estamina = Math.min(maxima, e.estamina + taxa);
        }
        sincronizar(p, e, false);
    }

    private static void sincronizar(ServerPlayer p, Estado e, boolean forcar) {
        if (forcar || Math.abs(e.estamina - e.ultimoSync) > 0.05f) {
            e.ultimoSync = e.estamina;
            float peso = peso(p);
            Rede.sincronizarEstamina(p, e.estamina, estaminaMaxima(peso), custoRoll(peso));
        }
    }

    /** Janela de invencibilidade: do tick 1 ate 3 ticks antes do fim do roll. */
    private static boolean invencivel(Estado e) {
        return e.rollTick >= 1 && e.rollTick <= e.rollDuracao - 3;
    }

    @SubscribeEvent
    public static void aoSerAtacado(LivingAttackEvent ev) {
        if (!(ev.getEntity() instanceof ServerPlayer p)) return;
        Estado e = ESTADOS.get(p.getUUID());
        if (e == null || !invencivel(e)) return;
        DamageSource fonte = ev.getSource();
        Entity atacante = fonte.getEntity();
        Entity direto = fonte.getDirectEntity();
        // So desvia de ataques de entidades/projeteis; queda, fogo, lava etc. entram.
        if (atacante == null && direto == null) return;
        if (atacante == p) return;
        // Quem ja estava atacando quando o roll comecou fura a invencibilidade.
        if (atacante != null && e.fura.contains(atacante.getUUID())) return;
        if (direto != null && e.fura.contains(direto.getUUID())) return;
        ev.setCanceled(true);
    }

    /** Rolando nao ataca (cancela o golpe, estilo soulslike). */
    @SubscribeEvent
    public static void aoAtacar(AttackEntityEvent ev) {
        Estado e = ESTADOS.get(ev.getEntity().getUUID());
        if (e != null && e.rollTick >= 0) ev.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoSair(PlayerEvent.PlayerLoggedOutEvent ev) {
        ESTADOS.remove(ev.getEntity().getUUID());
    }
}
