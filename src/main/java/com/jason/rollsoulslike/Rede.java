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
            new ResourceLocation(RollSoulslikeMod.ID, "rede"), () -> "3", "3"::equals, "3"::equals);

    /** Cliente -> servidor: usar a habilidade selecionada, com a direcao (yaw em graus). */
    public record PedidoHabilidade(float yaw) {}
    /** Servidor -> clientes: comecou uma habilidade (animacao + impulso local).
     *  tipo: 0/1/2 = roll leve/medio/pesado, 3 = dash. */
    public record InicioHabilidade(int id, int tipo, float yaw, int duracao) {}
    /** Servidor -> dono: estado da estamina para o HUD. */
    public record Estamina(float atual, float maxima, float custo) {}
    /** Cliente -> servidor: WASD durante o roll, nova direcao desejada. */
    public record MudarDirecao(float yaw) {}
    /** Servidor -> clientes: direcao atual do roll (corpo acompanha, camera nao). */
    public record DirecaoRoll(int id, float yaw) {}
    /** Cliente -> servidor: selecionar habilidade na skill tree (1 rolar, 2 dash). */
    public record EscolherHabilidade(int habilidade) {}
    /** Servidor -> dono: estado da skill tree para a tela/HUD. */
    public record EstadoHabilidades(int selecionada, boolean rolar, boolean dash, boolean lancar, int nivel) {}

    static void registrar() {
        CANAL.registerMessage(0, PedidoHabilidade.class,
                (m, b) -> b.writeFloat(m.yaw()),
                b -> new PedidoHabilidade(b.readFloat()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> {
                        ServerPlayer p = ctx.get().getSender();
                        if (p != null) Servidor.pedirHabilidade(p, m.yaw());
                    });
                    ctx.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CANAL.registerMessage(1, InicioHabilidade.class,
                (m, b) -> { b.writeVarInt(m.id()); b.writeByte(m.tipo()); b.writeFloat(m.yaw()); b.writeVarInt(m.duracao()); },
                b -> new InicioHabilidade(b.readVarInt(), b.readByte(), b.readFloat(), b.readVarInt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> Cliente.inicioHabilidade(m.id(), m.tipo(), m.yaw(), m.duracao())));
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

        CANAL.registerMessage(3, MudarDirecao.class,
                (m, b) -> b.writeFloat(m.yaw()),
                b -> new MudarDirecao(b.readFloat()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> {
                        ServerPlayer p = ctx.get().getSender();
                        if (p != null) Servidor.mudarDirecao(p, m.yaw());
                    });
                    ctx.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CANAL.registerMessage(4, DirecaoRoll.class,
                (m, b) -> { b.writeVarInt(m.id()); b.writeFloat(m.yaw()); },
                b -> new DirecaoRoll(b.readVarInt(), b.readFloat()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> Cliente.direcaoRoll(m.id(), m.yaw())));
                    ctx.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));

        CANAL.registerMessage(5, EscolherHabilidade.class,
                (m, b) -> b.writeByte(m.habilidade()),
                b -> new EscolherHabilidade(b.readByte()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> {
                        ServerPlayer p = ctx.get().getSender();
                        if (p != null) Servidor.escolherHabilidade(p, m.habilidade());
                    });
                    ctx.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CANAL.registerMessage(6, EstadoHabilidades.class,
                (m, b) -> { b.writeByte(m.selecionada()); b.writeBoolean(m.rolar()); b.writeBoolean(m.dash()); b.writeBoolean(m.lancar()); b.writeVarInt(m.nivel()); },
                b -> new EstadoHabilidades(b.readByte(), b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readVarInt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> Cliente.estadoHabilidades(m.selecionada(), m.rolar(), m.dash(), m.lancar(), m.nivel())));
                    ctx.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void pedirHabilidade(float yaw) { CANAL.sendToServer(new PedidoHabilidade(yaw)); }

    public static void mudarDirecao(float yaw) { CANAL.sendToServer(new MudarDirecao(yaw)); }

    public static void escolherHabilidade(int habilidade) { CANAL.sendToServer(new EscolherHabilidade(habilidade)); }

    static void avisarInicio(ServerPlayer p, int tipo, float yaw, int duracao) {
        CANAL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p),
                new InicioHabilidade(p.getId(), tipo, yaw, duracao));
    }

    static void avisarDirecao(ServerPlayer p, float yaw) {
        CANAL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p),
                new DirecaoRoll(p.getId(), yaw));
    }

    static void sincronizarEstamina(ServerPlayer p, float atual, float maxima, float custo) {
        CANAL.send(PacketDistributor.PLAYER.with(() -> p), new Estamina(atual, maxima, custo));
    }

    static void sincronizarHabilidades(ServerPlayer p, int selecionada, boolean rolar, boolean dash, boolean lancar, int nivel) {
        CANAL.send(PacketDistributor.PLAYER.with(() -> p),
                new EstadoHabilidades(selecionada, rolar, dash, lancar, nivel));
    }
}
