package com.jason.rollsoulslike.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/**
 * Barrinha fina de estamina logo acima dos icones de armadura
 * (lado esquerdo da hotbar, acima da fileira de armadura/coracoes).
 */
public class HudEstamina {
    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int largura, int altura) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer eu = mc.player;
        if (eu == null || eu.isSpectator() || mc.options.hideGui) return;
        if (!eu.isCreative() && mc.gameMode != null && mc.gameMode.getPlayerMode() == net.minecraft.world.level.GameType.SPECTATOR) return;

        int w = 81, h = 5;
        int x = largura / 2 - 91;
        int y = altura - 57; // acima da fileira de armadura (altura-49), que fica acima dos coracoes
        float frac = Cliente.estaminaMax <= 0 ? 0f
                : Math.max(0f, Math.min(1f, Cliente.estamina / Cliente.estaminaMax));
        int cheio = Math.round(w * frac);

        // fundo + borda
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xAA000000);
        g.fill(x, y, x + w, y + h, 0xFF2A2A2A);
        // preenchimento verde soulslike (pisca vermelho sem estamina)
        int cor = Cliente.piscar > 0 && (Cliente.piscar / 2) % 2 == 0 ? 0xFFE03A2A : 0xFF57C93B;
        if (cheio > 0) g.fill(x, y, x + cheio, y + h, cor);
        if (cheio > 1) g.fill(x, y, x + cheio, y + 2, 0xFF8FE86E);
        // trecho que o proximo roll vai custar, em amarelo clarinho
        if (Cliente.estamina >= Cliente.custo && Cliente.estaminaMax > 0) {
            int custoPx = Math.round(w * Cliente.custo / Cliente.estaminaMax);
            int inicio = Math.max(x, x + cheio - custoPx);
            g.fill(inicio, y + h - 2, x + cheio, y + h, 0xCCF2E38A);
        }
    }
}
