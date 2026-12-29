package com.jason.rollsoulslike;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;

@Mod(RollSoulslikeMod.ID)
public class RollSoulslikeMod {
    public static final String ID = "rollsoulslike";

    public RollSoulslikeMod() {
        Rede.registrar();
        MinecraftForge.EVENT_BUS.register(Servidor.class);
    }
}
