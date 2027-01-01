package com.jason.dash.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Menu da tecla N: escolhe a função do Alt, Rolar (Souls Moves) ou Dash. */
public class TelaMenu extends Screen {
    public TelaMenu() {
        super(Component.literal("Função do Alt"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int[] caixa(int indice) {
        return new int[]{width / 2 - 160, height / 2 - 30 + indice * 64, 320, 52};
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int botao) {
        for (int i = 0; i < 2; i++) {
            int[] c = caixa(i);
            if (mouseX >= c[0] && mouseX <= c[0] + c[2]
                    && mouseY >= c[1] && mouseY <= c[1] + c[3]) {
                Cliente.modoDash = i == 1;
                Minecraft.getInstance().setScreen(null);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, botao);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        g.drawCenteredString(font, "§lFunção do Alt", width / 2, height / 2 - 78, 0xFFFFFFFF);
        String[] nomes = {"Rolar", "Dash"};
        String[] descricoes = {
                "Rolamento do Souls Moves",
                "Avanço rápido de 5 blocos, 5 de dano, gasta estamina"
        };
        for (int i = 0; i < 2; i++) {
            int[] c = caixa(i);
            boolean selecionado = Cliente.modoDash == (i == 1);
            boolean emCima = mouseX >= c[0] && mouseX <= c[0] + c[2]
                    && mouseY >= c[1] && mouseY <= c[1] + c[3];
            g.fill(c[0], c[1], c[0] + c[2], c[1] + c[3],
                    selecionado ? 0xFF8B0000 : emCima ? 0xFF5A2020 : 0xFF332222);
            g.drawString(font, (selecionado ? "§l" : "") + nomes[i]
                    + (selecionado ? "  (ativo)" : ""), c[0] + 14, c[1] + 10, 0xFFFFFFFF);
            g.drawString(font, descricoes[i], c[0] + 14, c[1] + 28, 0xFFD8B8B8);
        }
        super.render(g, mouseX, mouseY, partial);
    }
}
