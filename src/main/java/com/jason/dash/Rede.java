package com.jason.dash;

import com.jason.dash.client.Cliente;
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
            new ResourceLocation(DashMod.ID, "rede"), () -> "1", "1"::equals, "1"::equals);

    public record PedidoDash(float yaw) {}
    public record InicioDash(int id, float yaw, int duracao) {}
    public record Estamina(float atual, float maxima, float custo) {}

    static void registrar() {
        CANAL.registerMessage(0, PedidoDash.class,
                (m, b) -> b.writeFloat(m.yaw()),
                b -> new PedidoDash(b.readFloat()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> {
                        ServerPlayer p = ctx.get().getSender();
                        if (p != null) Servidor.pedirDash(p, m.yaw());
                    });
                    ctx.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CANAL.registerMessage(1, InicioDash.class,
                (m, b) -> { b.writeVarInt(m.id()); b.writeFloat(m.yaw()); b.writeVarInt(m.duracao()); },
                b -> new InicioDash(b.readVarInt(), b.readFloat(), b.readVarInt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> Cliente.inicioDash(m.id(), m.yaw(), m.duracao())));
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

    public static void pedirDash(float yaw) {
        CANAL.sendToServer(new PedidoDash(yaw));
    }

    static void avisarInicio(ServerPlayer p, float yaw, int duracao) {
        CANAL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p),
                new InicioDash(p.getId(), yaw, duracao));
    }

    static void sincronizarEstamina(ServerPlayer p, float atual, float maxima, float custo) {
        CANAL.send(PacketDistributor.PLAYER.with(() -> p), new Estamina(atual, maxima, custo));
    }
}
