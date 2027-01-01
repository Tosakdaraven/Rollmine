package com.jason.dash;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;

/**
 * Dash: mod adicional do Souls Moves. Tecla N abre o menu que troca a
 * função do Alt entre o rolamento do Souls Moves e o Dash. Sem XP,
 * sem skill tree; só estamina (barra vermelho escarlate escuro).
 */
@Mod(DashMod.ID)
public class DashMod {
    public static final String ID = "dash";

    public DashMod() {
        Rede.registrar();
        MinecraftForge.EVENT_BUS.register(Servidor.class);
    }
}
