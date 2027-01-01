package com.jason.rollsoulslike;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(RollSoulslikeMod.ID)
public class RollSoulslikeMod {
    public static final String ID = "rollsoulslike";

    private static final DeferredRegister<EntityType<?>> ENTIDADES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    public static final RegistryObject<EntityType<ArmaLancada>> ARMA_LANCADA =
            ENTIDADES.register("arma_lancada", () -> EntityType.Builder
                    .<ArmaLancada>of(ArmaLancada::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f).clientTrackingRange(8).updateInterval(1)
                    .build(ID + ":arma_lancada"));

    public RollSoulslikeMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTIDADES.register(bus);
        Rede.registrar();
        MinecraftForge.EVENT_BUS.register(Servidor.class);
    }
}
