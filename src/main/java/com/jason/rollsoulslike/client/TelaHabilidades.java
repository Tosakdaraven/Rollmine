package com.jason.rollsoulslike.client;

import com.jason.rollsoulslike.Rede;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * Skill tree: cartas empilhadas uma abaixo da outra, cada uma com icone,
 * nome e descricao ao lado, estado (bloqueada / disponivel / selecionada)
 * e scroll para deslizar e ver outras habilidades (preparado para futuras).
 * Clicar numa carta desbloqueada seleciona aquela habilidade (Alt usa ela).
 */
public class TelaHabilidades extends Screen {

    private record Carta(int id, String nome, String descricao, int nivelRequerido, ItemStack icone) {}

    private static final List<Carta> CARTAS = List.of(
            new Carta(1, "Rolar",
                    "Cambalhota soulslike na direcao do WASD (da para mudar de direcao rolando, "
                            + "camera livre). Rolando antes do ataque inimigo comecar, voce nao toma dano; "
                            + "se ele ja estava atacando, o dano entra. Gasta estamina; armadura pesada "
                            + "deixa o roll mais lento e caro. Desbloqueia no nivel 5 de XP.",
                    5, new ItemStack(Items.LEATHER_BOOTS)),
            new Carta(2, "Dash",
                    "Avanco rapido de 5 blocos na direcao que voce esta andando/olhando, causando "
                            + "5 de dano em quem estiver no caminho e empurrando. Para na parede, sem "
                            + "atravessar. Gasta estamina; armadura pesada aumenta o custo. "
                            + "Desbloqueia no nivel 10 de XP.",
                    10, new ItemStack(Items.FEATHER)),
            new Carta(3, "Lançar Arma",
                    "Aperte Alt para lançar sua espada ou machado na direção que está olhando, "
                            + "causando o mesmo dano da arma. Ela crava no chão onde cair. "
                            + "Aperte Alt de novo e ela volta voando para a sua mão, igual ao "
                            + "Mjolnir do Thor. Desbloqueia no nível 20 de XP.",
                    20, new ItemStack(Items.IRON_SWORD))
    );

    private static final int LARGURA_CARTA = 340;
    private static final int ALTURA_CARTA = 74;
    private static final int ESPACO = 10;
    private static final int TOPO_LISTA = 64;

    private double rolagem = 0; // scroll da lista de cartas

    public TelaHabilidades() {
        super(Component.literal("Habilidades"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int alturaLista() {
        return CARTAS.size() * (ALTURA_CARTA + ESPACO) - ESPACO;
    }

    private int alturaVisivel() {
        return Math.max(ALTURA_CARTA, this.height - TOPO_LISTA - 34);
    }

    private double rolagemMaxima() {
        return Math.max(0, alturaLista() - alturaVisivel());
    }

    private boolean desbloqueada(Carta c) {
        return c.id() == 1 ? Cliente.rolarDesbloqueado
                : c.id() == 2 ? Cliente.dashDesbloqueado : Cliente.lancarDesbloqueado;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);
        int centro = this.width / 2;

        g.drawCenteredString(this.font, "§lHabilidades", centro, 22, 0xFFFFFFFF);
        g.drawCenteredString(this.font,
                "Seu nivel de XP: " + Cliente.nivel
                        + "   •   clique numa carta para selecionar (Alt usa, O fecha)",
                centro, 38, 0xFFB8B8B8);

        int x0 = centro - LARGURA_CARTA / 2;
        int yVisivel0 = TOPO_LISTA;
        int yVisivel1 = TOPO_LISTA + alturaVisivel();
        rolagem = Mth.clamp(rolagem, 0, rolagemMaxima());

        g.enableScissor(x0 - 6, yVisivel0 - 4, x0 + LARGURA_CARTA + 14, yVisivel1 + 4);
        for (int i = 0; i < CARTAS.size(); i++) {
            Carta c = CARTAS.get(i);
            int y = TOPO_LISTA + i * (ALTURA_CARTA + ESPACO) - (int) rolagem;
            desenharCarta(g, c, x0, y, mouseX, mouseY);
        }
        g.disableScissor();

        // Barra de scroll (aparece quando ha cartas alem da area visivel)
        if (rolagemMaxima() > 0) {
            int barraX = x0 + LARGURA_CARTA + 6;
            int barraAltura = alturaVisivel();
            g.fill(barraX, yVisivel0, barraX + 4, yVisivel0 + barraAltura, 0x66000000);
            int polegar = Math.max(18, barraAltura * alturaVisivel() / alturaLista());
            int polegarY = yVisivel0 + (int) ((barraAltura - polegar) * (rolagem / rolagemMaxima()));
            g.fill(barraX, polegarY, barraX + 4, polegarY + polegar, 0xFFC8C8C8);
            g.drawCenteredString(this.font, "role para ver mais habilidades",
                    centro, yVisivel1 + 10, 0xFF909090);
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    private void desenharCarta(GuiGraphics g, Carta c, int x, int y, int mouseX, int mouseY) {
        boolean liberada = desbloqueada(c);
        boolean selecionada = Cliente.selecionada == c.id();
        boolean sobre = mouseX >= x && mouseX <= x + LARGURA_CARTA
                && mouseY >= y && mouseY <= y + ALTURA_CARTA;

        int fundo = selecionada ? 0xE63A2A14 : liberada ? 0xE61E1E26 : 0xE6141418;
        int borda = selecionada ? 0xFFF2C14E : sobre && liberada ? 0xFF9A9AB0 : 0xFF3A3A46;
        g.fill(x, y, x + LARGURA_CARTA, y + ALTURA_CARTA, fundo);
        g.fill(x, y, x + LARGURA_CARTA, y + 1, borda);
        g.fill(x, y + ALTURA_CARTA - 1, x + LARGURA_CARTA, y + ALTURA_CARTA, borda);
        g.fill(x, y, x + 1, y + ALTURA_CARTA, borda);
        g.fill(x + LARGURA_CARTA - 1, y, x + LARGURA_CARTA, y + ALTURA_CARTA, borda);

        // Icone grande a esquerda, com moldura
        int iconeX = x + 14, iconeY = y + ALTURA_CARTA / 2 - 16;
        g.fill(iconeX - 6, iconeY - 6, iconeX + 38, iconeY + 38, 0xFF101016);
        g.fill(iconeX - 6, iconeY - 6, iconeX + 38, iconeY - 5, borda);
        g.fill(iconeX - 6, iconeY + 37, iconeX + 38, iconeY + 38, borda);
        g.pose().pushPose();
        g.pose().translate(iconeX, iconeY, 0);
        g.pose().scale(2f, 2f, 1f);
        g.renderItem(c.icone(), 0, 0);
        g.pose().popPose();
        if (!liberada) {
            g.fill(iconeX - 6, iconeY - 6, iconeX + 38, iconeY + 38, 0x99000000);
        }

        // Nome + estado
        int textoX = x + 66;
        int corNome = liberada ? 0xFFFFFFFF : 0xFF8A8A8A;
        g.drawString(this.font, "§l" + c.nome(), textoX, y + 8, corNome);
        String estado = selecionada ? "§6★ Selecionada (Alt usa esta)"
                : liberada ? "§aDisponível — clique para selecionar"
                : "§cBloqueada — alcance o nível " + c.nivelRequerido() + " de XP";
        g.drawString(this.font, estado, textoX, y + 20, 0xFFFFFFFF);

        // Descricao ao lado do icone
        g.drawWordWrap(this.font, Component.literal(c.descricao()),
                textoX, y + 34, LARGURA_CARTA - 78, liberada ? 0xFFD8D8D8 : 0xFF7A7A7A);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int botao) {
        if (botao == 0) {
            int x0 = this.width / 2 - LARGURA_CARTA / 2;
            for (int i = 0; i < CARTAS.size(); i++) {
                Carta c = CARTAS.get(i);
                int y = TOPO_LISTA + i * (ALTURA_CARTA + ESPACO) - (int) rolagem;
                if (mouseX >= x0 && mouseX <= x0 + LARGURA_CARTA
                        && mouseY >= y && mouseY <= y + ALTURA_CARTA
                        && mouseY >= TOPO_LISTA && mouseY <= TOPO_LISTA + alturaVisivel()) {
                    if (desbloqueada(c)) {
                        Cliente.selecionada = c.id(); // otimista; servidor confirma
                        Rede.escolherHabilidade(c.id());
                        if (this.minecraft != null && this.minecraft.player != null) {
                            this.minecraft.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.6f, 1.2f);
                        }
                    } else if (this.minecraft != null) {
                        this.minecraft.gui.setOverlayMessage(Component.literal(
                                c.nome() + " desbloqueia no nível " + c.nivelRequerido() + " de XP"), false);
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, botao);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        rolagem = Mth.clamp(rolagem - delta * 24, 0, rolagemMaxima());
        return true;
    }
}
