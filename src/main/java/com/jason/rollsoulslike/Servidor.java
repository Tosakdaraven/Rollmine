package com.jason.rollsoulslike;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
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
 * Logica autoritativa das habilidades soulslike (Rolar e Dash).
 *
 * Regra dos i-frames do roll (pedida pelo Jason): quem rola ANTES de o ataque
 * inimigo comecar nao toma dano durante a janela de invencibilidade do roll;
 * se o inimigo JA estava atacando (golpe em andamento / projetil ja voando)
 * no instante em que o roll comeca, o dano entra mesmo assim. Para isso, no
 * inicio do roll fotografamos quem ja estava atacando (conjunto "fura") e
 * so esses furam a invencibilidade; ataques que comecam depois sao desviados.
 *
 * Skill tree: Rolar desbloqueia no nivel 5 de XP, Dash no nivel 10 de XP.
 * O jogador escolhe UMA habilidade ativa (tecla O) e pode trocar quando
 * quiser; a tecla de habilidade (Alt) usa a selecionada. Desbloqueios e
 * escolha ficam salvos no NBT persistente do jogador (sobrevive a morte).
 *
 * A camera NUNCA e forcada: so a rotacao do corpo (visual) acompanha a
 * direcao do movimento; o jogador olha para onde quiser durante o roll.
 */
public class Servidor {

    public static final int HAB_NENHUMA = 0, HAB_ROLAR = 1, HAB_DASH = 2, HAB_LANCAR = 3;
    public static final int NIVEL_ROLAR = 5, NIVEL_DASH = 10, NIVEL_LANCAR = 20;
    private static final int DURACAO_DASH = 8;          // ticks
    private static final double DISTANCIA_DASH = 5.0;   // blocos
    private static final float DANO_DASH = 5f;
    private static final float GIRO_MAXIMO = 28f;       // graus por tick ao mudar de direcao rolando

    static class Estado {
        float estamina = 100f;
        int atrasoRegen = 0;
        int acaoTick = -1;      // -1 = nenhuma habilidade em andamento
        int acaoDuracao = 0;
        int tipo = 0;           // roll: 0 leve, 1 medio, 2 pesado (fat roll); dash: 3
        float acaoYaw = 0f;     // direcao atual do movimento
        float alvoYaw = 0f;     // direcao desejada (WASD durante o roll)
        int cooldown = 0;
        Set<UUID> fura = new HashSet<>();      // quem fura os i-frames do roll
        Set<UUID> atingidos = new HashSet<>(); // quem ja tomou o dano deste dash
        float ultimoSync = -1f;
        int ultimoNivel = -1;
    }

    private static final Map<UUID, Estado> ESTADOS = new HashMap<>();

    private static Estado estado(ServerPlayer p) {
        return ESTADOS.computeIfAbsent(p.getUUID(), u -> new Estado());
    }

    // ---------- Peso da armadura / estamina ----------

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

    static float custoDash(float peso) {
        return 18f + peso * 0.6f;
    }

    static float custoAtual(ServerPlayer p) {
        float peso = peso(p);
        return selecionada(p) == HAB_DASH ? custoDash(peso) : custoRoll(peso);
    }

    static int duracaoRoll(int tipo) {
        return tipo == 0 ? 14 : tipo == 1 ? 16 : 20;
    }

    static double velocidadePico(int tipo) {
        return tipo == 0 ? 0.62 : tipo == 1 ? 0.55 : 0.42;
    }

    /** Pico do dash calculado para a curva somar exatamente ~5 blocos. */
    private static double velocidadePicoDash() {
        double soma = 0;
        for (int t = 1; t <= DURACAO_DASH; t++) {
            soma += Math.pow(Math.sin(Math.PI * t / DURACAO_DASH), 0.7);
        }
        return DISTANCIA_DASH / soma;
    }

    // ---------- Skill tree (persistente) ----------

    private static CompoundTag dados(ServerPlayer p) {
        CompoundTag raiz = p.getPersistentData();
        if (!raiz.contains(Player.PERSISTED_NBT_TAG)) {
            raiz.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        CompoundTag persistido = raiz.getCompound(Player.PERSISTED_NBT_TAG);
        if (!persistido.contains("rollsoulslike")) {
            persistido.put("rollsoulslike", new CompoundTag());
        }
        return persistido.getCompound("rollsoulslike");
    }

    static boolean desbloqueada(ServerPlayer p, int habilidade) {
        CompoundTag d = dados(p);
        if (habilidade == HAB_ROLAR) return d.getBoolean("rolar");
        if (habilidade == HAB_DASH) return d.getBoolean("dash");
        if (habilidade == HAB_LANCAR) return d.getBoolean("lancar");
        return false;
    }

    static int selecionada(ServerPlayer p) {
        int sel = dados(p).getByte("selecionada");
        return (sel == HAB_ROLAR || sel == HAB_DASH || sel == HAB_LANCAR) && desbloqueada(p, sel) ? sel : HAB_NENHUMA;
    }

    /** Confere nivel de XP e desbloqueia o que ja foi alcancado. */
    private static void conferirDesbloqueios(ServerPlayer p, boolean avisar) {
        CompoundTag d = dados(p);
        boolean mudou = false;
        if (!d.getBoolean("rolar") && p.experienceLevel >= NIVEL_ROLAR) {
            d.putBoolean("rolar", true);
            mudou = true;
            if (avisar) anunciar(p, "Nova habilidade desbloqueada: Rolar! Aperte O para ver a skill tree.");
            if (d.getByte("selecionada") == HAB_NENHUMA) d.putByte("selecionada", (byte) HAB_ROLAR);
        }
        if (!d.getBoolean("dash") && p.experienceLevel >= NIVEL_DASH) {
            d.putBoolean("dash", true);
            mudou = true;
            if (avisar) anunciar(p, "Nova habilidade desbloqueada: Dash! Aperte O para selecionar.");
        }
        if (!d.getBoolean("lancar") && p.experienceLevel >= NIVEL_LANCAR) {
            d.putBoolean("lancar", true);
            mudou = true;
            if (avisar) anunciar(p, "Nova habilidade desbloqueada: Lançar Arma! Aperte O para selecionar.");
        }
        if (mudou) {
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(),
                    SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7f, 1.2f);
            sincronizarHabilidades(p);
        }
    }

    private static void anunciar(ServerPlayer p, String texto) {
        p.displayClientMessage(Component.literal(texto), false);
    }

    static void sincronizarHabilidades(ServerPlayer p) {
        Rede.sincronizarHabilidades(p, selecionada(p),
                desbloqueada(p, HAB_ROLAR), desbloqueada(p, HAB_DASH), desbloqueada(p, HAB_LANCAR), p.experienceLevel);
    }

    /** Cliente pediu para selecionar uma habilidade na skill tree. */
    public static void escolherHabilidade(ServerPlayer p, int habilidade) {
        conferirDesbloqueios(p, false);
        if ((habilidade == HAB_ROLAR || habilidade == HAB_DASH || habilidade == HAB_LANCAR) && desbloqueada(p, habilidade)) {
            dados(p).putByte("selecionada", (byte) habilidade);
            sincronizarHabilidades(p);
            sincronizar(p, estado(p), true);
        } else {
            sincronizarHabilidades(p); // devolve o estado real
        }
    }

    // ---------- Usar habilidade (Alt) ----------

    public static void pedirHabilidade(ServerPlayer p, float yaw) {
        if (!p.isAlive() || p.isSpectator() || p.isPassenger() || p.isFallFlying() || p.isSwimming()) return;
        conferirDesbloqueios(p, false);
        int hab = selecionada(p);
        if (hab == HAB_NENHUMA) {
            anunciar(p, "Nenhuma habilidade ainda: alcance o nivel " + NIVEL_ROLAR
                    + " de XP para desbloquear o Rolar (tecla O abre a skill tree).");
            return;
        }
        if (hab == HAB_ROLAR) pedirRoll(p, yaw);
        else if (hab == HAB_DASH) pedirDash(p, yaw);
        else pedirLancar(p);
    }

    /** Alt com Lançar Arma: lança a espada/machado, ou chama de volta voando. */
    private static void pedirLancar(ServerPlayer p) {
        net.minecraft.server.level.ServerLevel mundo = p.serverLevel();
        for (ArmaLancada arma : mundo.getEntitiesOfClass(ArmaLancada.class,
                p.getBoundingBox().inflate(256))) {
            if (arma.ehDoDono(p.getUUID())) {
                arma.chamarDeVolta();
                return;
            }
        }
        net.minecraft.world.item.ItemStack mao = p.getMainHandItem();
        boolean espadaOuMachado = mao.getItem() instanceof net.minecraft.world.item.SwordItem
                || mao.getItem() instanceof net.minecraft.world.item.AxeItem;
        if (!espadaOuMachado) {
            anunciar(p, "Segure uma espada ou machado para lançar.");
            return;
        }
        ArmaLancada arma = RollSoulslikeMod.ARMA_LANCADA.get().create(mundo);
        if (arma == null) return;
        arma.preparar(p, mao);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                net.minecraft.world.item.ItemStack.EMPTY);
        mundo.addFreshEntity(arma);
        mundo.playSound(null, p.getX(), p.getY(), p.getZ(),
                net.minecraft.sounds.SoundEvents.TRIDENT_THROW,
                net.minecraft.sounds.SoundSource.PLAYERS, 0.9f, 1.1f);
    }

    private static boolean preparar(ServerPlayer p, Estado e, float custo) {
        if (e.acaoTick >= 0 || e.cooldown > 0) return false;
        e.estamina = Math.min(e.estamina, estaminaMaxima(peso(p)));
        if (!p.isCreative() && e.estamina < custo) {
            sincronizar(p, e, true);
            return false;
        }
        if (!p.isCreative()) e.estamina -= custo;
        e.atrasoRegen = 24;
        return true;
    }

    public static void pedirRoll(ServerPlayer p, float yaw) {
        if (!p.onGround() || p.onClimbable()) return;
        Estado e = estado(p);
        float peso = peso(p);
        if (!preparar(p, e, custoRoll(peso))) return;
        e.tipo = tipoPorPeso(peso);
        e.acaoDuracao = duracaoRoll(e.tipo);
        e.acaoTick = 0;
        e.acaoYaw = yaw;
        e.alvoYaw = yaw;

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

        // So o corpo (visual) aponta para a direcao do roll; camera livre.
        p.setYBodyRot(yaw);
        p.stopUsingItem();
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(),
                SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.PLAYERS, 0.5f, 0.8f);
        Rede.avisarInicio(p, e.tipo, yaw, e.acaoDuracao);
        sincronizar(p, e, true);
    }

    public static void pedirDash(ServerPlayer p, float yaw) {
        Estado e = estado(p);
        float peso = peso(p);
        if (!preparar(p, e, custoDash(peso))) return;
        e.tipo = 3;
        e.acaoDuracao = DURACAO_DASH;
        e.acaoTick = 0;
        e.acaoYaw = yaw;
        e.alvoYaw = yaw;
        e.atingidos.clear();

        p.setYBodyRot(yaw);
        p.stopUsingItem();
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8f, 0.7f);
        Rede.avisarInicio(p, e.tipo, yaw, e.acaoDuracao);
        sincronizar(p, e, true);
    }

    /** WASD durante o roll: nova direcao desejada (o giro e suave, no tick). */
    public static void mudarDirecao(ServerPlayer p, float yawAlvo) {
        Estado e = ESTADOS.get(p.getUUID());
        if (e != null && e.acaoTick >= 0 && e.tipo != 3) e.alvoYaw = yawAlvo;
    }

    // ---------- Tick ----------

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || ev.player.level().isClientSide()) return;
        if (!(ev.player instanceof ServerPlayer p)) return;
        Estado e = estado(p);
        float peso = peso(p);
        float maxima = estaminaMaxima(peso);
        if (e.estamina > maxima) e.estamina = maxima;

        if (p.experienceLevel != e.ultimoNivel) {
            e.ultimoNivel = p.experienceLevel;
            conferirDesbloqueios(p, true);
            sincronizarHabilidades(p);
        }

        if (e.cooldown > 0) e.cooldown--;

        if (e.acaoTick >= 0) {
            e.acaoTick++;
            boolean bateuParede = e.tipo == 3 && p.horizontalCollision && e.acaoTick > 1;
            if (e.acaoTick > e.acaoDuracao || !p.isAlive() || bateuParede) {
                e.acaoTick = -1;
                e.cooldown = e.tipo == 3 ? 8 : 3;
                e.fura.clear();
                e.atingidos.clear();
            } else {
                // Mudar de direcao durante o roll: gira suave ate a direcao do WASD.
                if (e.tipo != 3) {
                    float diferenca = Mth.wrapDegrees(e.alvoYaw - e.acaoYaw);
                    float giro = Mth.clamp(diferenca, -GIRO_MAXIMO, GIRO_MAXIMO);
                    if (Math.abs(giro) > 0.01f) {
                        e.acaoYaw = Mth.wrapDegrees(e.acaoYaw + giro);
                        Rede.avisarDirecao(p, e.acaoYaw);
                    }
                }
                double progresso = (double) e.acaoTick / e.acaoDuracao;
                double pico = e.tipo == 3 ? velocidadePicoDash() : velocidadePico(e.tipo);
                double vel = pico * Math.pow(Math.sin(Math.PI * progresso), 0.7);
                double rad = Math.toRadians(e.acaoYaw);
                double dx = -Math.sin(rad), dz = Math.cos(rad);
                Vec3 atual = p.getDeltaMovement();
                p.setDeltaMovement(dx * vel, atual.y, dz * vel);
                p.hurtMarked = true;
                // Camera livre: nada de setYRot/setYHeadRot aqui.
                p.setYBodyRot(e.acaoYaw);
                p.setSprinting(false);

                if (e.tipo == 3) danoDoDash(p, e, dx, dz);
            }
        } else if (e.atrasoRegen > 0) {
            e.atrasoRegen--;
        } else if (e.estamina < maxima) {
            // Regeneracao: armadura pesada regenera mais devagar.
            float taxa = (tipoPorPeso(peso) == 2 ? 20f : 30f) / 20f;
            e.estamina = Math.min(maxima, e.estamina + taxa);
        }
        sincronizar(p, e, false);
    }

    /** Dash acerta quem estiver no caminho: 5 de dano, uma vez por inimigo. */
    private static void danoDoDash(ServerPlayer p, Estado e, double dx, double dz) {
        for (LivingEntity alvo : p.level().getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().inflate(0.7),
                m -> m != p && m.isAlive() && !m.isSpectator())) {
            if (!e.atingidos.add(alvo.getUUID())) continue;
            if (alvo.hurt(p.damageSources().playerAttack(p), DANO_DASH)) {
                alvo.knockback(0.55, -dx, -dz);
            }
        }
    }

    private static void sincronizar(ServerPlayer p, Estado e, boolean forcar) {
        if (forcar || Math.abs(e.estamina - e.ultimoSync) > 0.05f) {
            e.ultimoSync = e.estamina;
            Rede.sincronizarEstamina(p, e.estamina, estaminaMaxima(peso(p)), custoAtual(p));
        }
    }

    /** Janela de invencibilidade do roll: do tick 1 ate 3 ticks antes do fim. */
    private static boolean invencivel(Estado e) {
        return e.tipo != 3 && e.acaoTick >= 1 && e.acaoTick <= e.acaoDuracao - 3;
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

    /** Rolando/dash nao ataca manualmente (o dano do dash e o proprio dash). */
    @SubscribeEvent
    public static void aoAtacar(AttackEntityEvent ev) {
        Estado e = ESTADOS.get(ev.getEntity().getUUID());
        if (e != null && e.acaoTick >= 0) ev.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoEntrar(PlayerEvent.PlayerLoggedInEvent ev) {
        if (ev.getEntity() instanceof ServerPlayer p) {
            conferirDesbloqueios(p, false);
            sincronizarHabilidades(p);
            sincronizar(p, estado(p), true);
        }
    }

    @SubscribeEvent
    public static void aoSair(PlayerEvent.PlayerLoggedOutEvent ev) {
        ESTADOS.remove(ev.getEntity().getUUID());
    }
}
