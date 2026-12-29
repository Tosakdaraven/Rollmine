package com.jason.rollsoulslike;

import com.jason.rollsoulslike.client.Cliente;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

public class Rede {
    private static final SimpleChannel CANAL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(RollSoulslikeMod.ID, "rede"), () -> "1", "1"::equals, "1"::equals);

    /** Cliente -> servidor: pedido de roll com a direcao (yaw em graus). */
    public record PedidoRoll(float yaw) {}
    /** Servidor -> clientes: comecou um roll (animacao + impulso local). tipo: 0 leve, 1 medio, 2 pesado. */
    public record InicioRoll(int id, int tipo, float yaw, int duracao) {}
    /** Servidor -> dono: estado da estamina para o HUD. */
    public record Estamina(float atual, float maxima, float custo) {}

    static void registrar() {
        CANAL.registerMessage(0, PedidoRoll.class,
                (m, b) -> b.writeFloat(m.yaw()),
                b -> new PedidoRoll(b.readFloat()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> {
                        ServerPlayer p = ctx.get().getSender();
                        if (p != null) Servidor.pedirRoll(p, m.yaw());
                    });
                    ctx.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CANAL.registerMessage(1, InicioRoll.class,
                (m, b) -> { b.writeVarInt(m.id()); b.writeByte(m.tipo()); b.writeFloat(m.yaw()); b.writeVarInt(m.duracao()); },
                b -> new InicioRoll(b.readVarInt(), b.readByte(), b.readFloat(), b.readVarInt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> Cliente.inicioRoll(m.id(), m.tipo(), m.yaw(), m.duracao())));
                    ctx.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));

        CANAL.registerMessage(2, Estamina.class,
                (m, b) -> { b.writeFloat(m.atual()); b.writeFloat(m.maxima()); b.writeFloat(m.custo()); },
                b -> new Estamina(b.readFloat(), b.readFloat(), b.readFloat()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> Cliente.estamina(m.atual(), m.maxima(), m.custo())));
                    ctx.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void pedirRoll(float yaw) { CANAL.sendToServer(new PedidoRoll(yaw)); }

    static void avisarRoll(ServerPlayer p, int tipo, float yaw, int duracao) {
        CANAL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p),
                new InicioRoll(p.getId(), tipo, yaw, duracao));
    }

    static void sincronizarEstamina(ServerPlayer p, float atual, float maxima, float custo) {
        CANAL.send(PacketDistributor.PLAYER.with(() -> p), new Estamina(atual, maxima, custo));
    }
}
