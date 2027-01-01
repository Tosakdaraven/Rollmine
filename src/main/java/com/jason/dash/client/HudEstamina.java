package com.jason.dash.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/** Barra de estamina vermelho escarlate escuro, acima dos corações. */
public class HudEstamina {
    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int largura, int altura) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer eu = mc.player;
        if (eu == null || eu.isSpectator() || mc.options.hideGui) return;

        int w = 81, h = 3;
        int x = largura / 2 - 91;
        int y = altura - 55;
        float frac = Cliente.estaminaMax <= 0 ? 0f
                : Math.max(0f, Math.min(1f, Cliente.estamina / Cliente.estaminaMax));
        int cheio = Math.round(w * frac);

        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xAA000000);
        g.fill(x, y, x + w, y + h, 0xFF2A0505);
        // escarlate escuro; pisca claro quando falta estamina
        int cor = Cliente.piscar > 0 && (Cliente.piscar / 2) % 2 == 0 ? 0xFFFFE9E9 : 0xFF8B0000;
        if (cheio > 0) g.fill(x, y, x + cheio, y + h, cor);
        if (cheio > 1) g.fill(x, y, x + cheio, y + 1, 0xFFB22222);
        if (Cliente.estamina >= Cliente.custo && Cliente.estaminaMax > 0) {
            int custoPx = Math.round(w * Cliente.custo / Cliente.estaminaMax);
            int inicio = Math.max(x, x + cheio - custoPx);
            g.fill(inicio, y + h - 1, x + cheio, y + h, 0xCCDC143C);
        }
    }
}
