package com.jason.rollsoulslike;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import java.util.UUID;

/**
 * Espada/machado lançado: voa girando, acerta com o dano da arma, crava no
 * chão/parede onde cair e, quando chamado, volta voando para a mão do dono
 * (sem teleportar), igual ao Mjolnir.
 */
public class ArmaLancada extends Entity {
    private static final EntityDataAccessor<ItemStack> ARMA_SYNC =
            SynchedEntityData.defineId(ArmaLancada.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Boolean> CRAVADA_SYNC =
            SynchedEntityData.defineId(ArmaLancada.class, EntityDataSerializers.BOOLEAN);
    private ItemStack arma = ItemStack.EMPTY;
    private UUID dono;
    private boolean cravada;
    private boolean voltando;
    private boolean jaAcertou;

    public ArmaLancada(EntityType<? extends ArmaLancada> tipo, Level mundo) {
        super(tipo, mundo);
        setNoGravity(true);
    }

    public void preparar(ServerPlayer jogador, ItemStack stack) {
        dono = jogador.getUUID();
        arma = stack.copy();
        entityData.set(ARMA_SYNC, arma);
        setPos(jogador.getX(), jogador.getEyeY() - 0.2, jogador.getZ());
        Vec3 olhar = jogador.getLookAngle();
        setDeltaMovement(olhar.scale(1.7));
        setYRot(jogador.getYRot());
        setXRot(jogador.getXRot());
    }

    public boolean ehDoDono(UUID uuid) {
        return uuid.equals(dono);
    }

    public void chamarDeVolta() {
        cravada = false;
        entityData.set(CRAVADA_SYNC, false);
        voltando = true;
        jaAcertou = true; // na volta não fere ninguém
    }

    public ItemStack arma() {
        return level().isClientSide ? entityData.get(ARMA_SYNC) : arma;
    }

    public boolean cravada() {
        return level().isClientSide ? entityData.get(CRAVADA_SYNC) : cravada;
    }

    private float danoDaArma() {
        double dano = 1.0;
        for (AttributeModifier mod : arma.getAttributeModifiers(EquipmentSlot.MAINHAND)
                .get(Attributes.ATTACK_DAMAGE)) {
            dano += mod.getAmount();
        }
        return (float) dano;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        ServerLevel mundo = (ServerLevel) level();
        ServerPlayer jogador = dono != null
                ? mundo.getServer().getPlayerList().getPlayer(dono) : null;

        if (voltando) {
            if (jogador == null || !jogador.isAlive()) {
                voltando = false;
                cravada = true;
                entityData.set(CRAVADA_SYNC, true);
                setDeltaMovement(Vec3.ZERO);
                return;
            }
            Vec3 alvo = new Vec3(jogador.getX(), jogador.getEyeY() - 0.3, jogador.getZ());
            Vec3 direcao = alvo.subtract(position());
            if (direcao.length() < 1.1) {
                ItemStack devolvida = arma.copy();
                if (jogador.getMainHandItem().isEmpty()) {
                    jogador.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, devolvida);
                } else if (!jogador.getInventory().add(devolvida)) {
                    jogador.drop(devolvida, false);
                }
                mundo.playSound(null, getX(), getY(), getZ(),
                        SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.8f, 1.2f);
                discard();
                return;
            }
            setDeltaMovement(direcao.normalize().scale(1.15));
            move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
            return;
        }

        if (cravada) return;

        Vec3 inicio = position();
        Vec3 fim = inicio.add(getDeltaMovement());
        BlockHitResult bloco = mundo.clip(new ClipContext(inicio, fim,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (bloco.getType() != HitResult.Type.MISS) {
            Vec3 ponto = bloco.getLocation();
            setPos(ponto.x, ponto.y, ponto.z);
            cravada = true;
                entityData.set(CRAVADA_SYNC, true);
            setDeltaMovement(Vec3.ZERO);
            mundo.playSound(null, getX(), getY(), getZ(),
                    SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, 0.9f, 0.9f);
            return;
        }
        if (!jaAcertou) {
            AABB caixa = getBoundingBox().expandTowards(getDeltaMovement()).inflate(0.4);
            for (LivingEntity alvo : mundo.getEntitiesOfClass(LivingEntity.class, caixa)) {
                if (alvo.getUUID().equals(dono) || !alvo.isAlive()) continue;
                DamageSource fonte = jogador != null
                        ? mundo.damageSources().playerAttack(jogador)
                        : mundo.damageSources().generic();
                if (alvo.hurt(fonte, danoDaArma())) {
                    jaAcertou = true;
                    mundo.playSound(null, getX(), getY(), getZ(),
                            SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.9f, 1.0f);
                    // depois de acertar, perde força e cai cravando no chão
                    setDeltaMovement(getDeltaMovement().scale(0.25).add(0, -0.25, 0));
                }
                break;
            }
        }
        setDeltaMovement(getDeltaMovement().add(0, -0.035, 0));
        move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
        if (onGround()) {
            cravada = true;
                entityData.set(CRAVADA_SYNC, true);
            setDeltaMovement(Vec3.ZERO);
        }
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(ARMA_SYNC, ItemStack.EMPTY);
        entityData.define(CRAVADA_SYNC, false);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        arma = ItemStack.of(tag.getCompound("arma"));
        if (tag.hasUUID("dono")) dono = tag.getUUID("dono");
        cravada = tag.getBoolean("cravada");
        voltando = tag.getBoolean("voltando");
        jaAcertou = tag.getBoolean("jaAcertou");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.put("arma", arma.save(new CompoundTag()));
        if (dono != null) tag.putUUID("dono", dono);
        tag.putBoolean("cravada", cravada);
        tag.putBoolean("voltando", voltando);
        tag.putBoolean("jaAcertou", jaAcertou);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public boolean isPickable() {
        return false;
    }
}
