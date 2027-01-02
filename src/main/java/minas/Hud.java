package minas;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Stream;

import static minas.MinasMod.*;

public class Hud {
    static final Map<String, int[]> cajas = new LinkedHashMap<>(); // x, y, ancho, alto
    static boolean editando;
    private static final Deque<Long> clics = new ArrayDeque<>();
    private static boolean pulsado;

    record Fila(String texto, int color, float barra) {}

    private static Fila f(String t) { return new Fila(t, 0xFFE8E8F0, -1); }

    private static int[] caja(GuiGraphics g, String id, int x, int y, int w, int h) {
        int[] p = cfg.hud.computeIfAbsent(id, k -> new int[]{x, y});
        int[] c = {Math.max(0, Math.min(p[0], g.guiWidth() - w)), Math.max(0, Math.min(p[1], g.guiHeight() - h)), w, h};
        cajas.put(id, c);
        g.fill(c[0], c[1], c[0] + w, c[1] + h, (ajuste("fondo", 160) << 24) | 0x0D0D16);
        g.fillGradient(c[0], c[1], c[0] + 2, c[1] + h, Textos.acento(), 0xFF7B2FF7);
        return c;
    }

    private static void panel(GuiGraphics g, String id, String titulo, int x, int y, List<Fila> filas) {
        if (filas.isEmpty()) {
            if (!editando) return;
            filas = List.of(f("(vacio)"));
        }
        Font font = Minecraft.getInstance().font;
        int w = font.width(titulo) + 14;
        for (Fila r : filas) w = Math.max(w, font.width(r.texto()) + 12);
        int[] c = caja(g, id, x, y, w, 16 + filas.size() * 11);
        g.drawString(font, titulo, c[0] + 7, c[1] + 4, Textos.acento());
        int ly = c[1] + 15;
        for (Fila r : filas) {
            g.drawString(font, r.texto(), c[0] + 7, ly, r.color());
            if (r.barra() >= 0) g.fill(c[0] + 7, ly + 9, c[0] + 7 + (int) ((w - 12) * r.barra()), ly + 10, r.color());
            ly += 11;
        }
    }

    static void pintar(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        cajas.clear();
        boolean pulsa = mc.options.keyAttack.isDown();
        long ya = System.currentTimeMillis();
        if (pulsa && !pulsado) clics.add(ya);
        pulsado = pulsa;
        while (!clics.isEmpty() && ya - clics.peekFirst() > 1000) clics.removeFirst();
        if (mc.level == null || mc.player == null) return;
        int ancho = g.guiWidth(), alto = g.guiHeight();
        if (paso > 0) g.drawCenteredString(mc.font, "Esquina " + paso + ": clic derecho, Enter confirma, Retroceso cancela",
                ancho / 2, alto / 2 + 20, 0xFF55FFFF);
        if (alerta != null) g.drawCenteredString(mc.font, alerta, ancho / 2, alto / 2 - 30, 0xFFFF4444);
        if (on("Info")) {
            var yo = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
            List<Fila> datos = new ArrayList<>(List.of(
                    f("XYZ " + texto(mc.player.blockPosition()) + " " + mc.player.getDirection().getName()),
                    f("FPS " + mc.getFps() + (yo == null ? "" : "  Ping " + yo.getLatency())),
                    f("Hora " + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))));
            Extras.INFO.forEach((n, s) -> { if (on(n)) datos.add(f(s.get())); });
            panel(g, "info", "MinasClient", 4, 4, datos);
        }
        panel(g, "minas", "Minas", 4, 110, Minas.filas(mc));
        if (on("Modulos")) panel(g, "modulos", "Activos", ancho - 80, 4,
                Stream.of("BlockESP", "Fullbright", "Tracers", "AutoSprint", "AutoTool",
                        "ItemESP", "AutoRespawn", "Sin lluvia", "Sin temblor")
                        .filter(MinasMod::on).map(Hud::f).toList());
        if (on("Efectos")) panel(g, "efectos", "Efectos", ancho - 110, 70, mc.player.getActiveEffects().stream()
                .map(e -> f(e.getEffect().value().getDisplayName().getString() + " " + (e.getAmplifier() + 1) + "  "
                        + (e.isInfiniteDuration() ? "--" : reloj(e.getDuration() / 20)))).toList());
        if (on("Contador PvP")) panel(g, "pvp", "PvP", 4, alto - 80, List.of(
                f("Totems " + contar(mc, Items.TOTEM_OF_UNDYING)),
                f("Manzanas " + contar(mc, Items.GOLDEN_APPLE) + " / " + contar(mc, Items.ENCHANTED_GOLDEN_APPLE)),
                f("Perlas " + contar(mc, Items.ENDER_PEARL))));
        if (on("Puntos")) panel(g, "puntos", "Puntos", ancho - 130, alto / 2, MinasMod.puntos(mc).stream()
                .map(s -> f(nombrePunto(s) + "  " + (int) Math.sqrt(posPunto(s).distSqr(mc.player.blockPosition()))
                        + "m  " + texto(posPunto(s)))).toList());
        if (on("Armadura")) armadura(g, mc);
        if (on("Reloj")) panel(g, "reloj", "Hora", ancho / 2 + 100, 2,
                List.of(f(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")))));
        if (on("CPS")) panel(g, "cps", "CPS", 4, alto / 2, List.of(f(clics.size() + " clics/s")));
        if (on("Botin")) panel(g, "botin", "Botin", 4, alto - 140, List.of(
                f("Diamantes " + contar(mc, Items.DIAMOND)), f("Esmeraldas " + contar(mc, Items.EMERALD)),
                f("Oro " + contar(mc, Items.GOLD_INGOT)), f("Netherita " + contar(mc, Items.NETHERITE_SCRAP))));
        if (on("Teclas")) teclas(g, mc);
        if (on("Brujula")) brujula(g, mc);
        if (on("Inventario")) inventario(g, mc);
        if (on("Mira")) cruceta(g, ancho / 2, alto / 2);
    }

    private static void brujula(GuiGraphics g, Minecraft mc) {
        int[] c = caja(g, "brujula", g.guiWidth() / 2 - 92, 2, 184, 14);
        String[] r = {"S", "SO", "O", "NO", "N", "NE", "E", "SE"};
        for (int i = 0; i < 8; i++) {
            float d = Mth.wrapDegrees(i * 45 - mc.player.getYRot());
            if (Math.abs(d) < 85) g.drawCenteredString(mc.font, r[i], c[0] + 92 + (int) d, c[1] + 3,
                    r[i].length() == 1 ? 0xFFFFFFFF : 0xFF8888AA);
        }
        g.fill(c[0] + 91, c[1] + 11, c[0] + 93, c[1] + 14, 0xFF00E5FF);
    }

    private static void inventario(GuiGraphics g, Minecraft mc) {
        int[] c = caja(g, "inventario", g.guiWidth() - 170, g.guiHeight() - 140, 168, 58);
        for (int i = 9; i < 36; i++) {
            ItemStack it = mc.player.getInventory().getItem(i);
            int x = c[0] + 4 + (i % 9) * 18, y = c[1] + 2 + (i / 9 - 1) * 18;
            g.renderItem(it, x, y);
            g.renderItemDecorations(mc.font, it, x, y);
        }
    }

    private static void cruceta(GuiGraphics g, int x, int y) {
        g.fill(x - 6, y, x - 2, y + 1, 0xFF00E5FF);
        g.fill(x + 3, y, x + 7, y + 1, 0xFF00E5FF);
        g.fill(x, y - 6, x + 1, y - 2, 0xFF00E5FF);
        g.fill(x, y + 3, x + 1, y + 7, 0xFF00E5FF);
    }

    private static int contar(Minecraft mc, Item item) {
        var inv = mc.player.getInventory();
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++)
            if (inv.getItem(i).is(item)) n += inv.getItem(i).getCount();
        return n;
    }

    private static void armadura(GuiGraphics g, Minecraft mc) {
        int[] c = caja(g, "armadura", g.guiWidth() / 2 + 98, g.guiHeight() - 32, 78, 30);
        int x = c[0] + 4;
        for (EquipmentSlot s : ARMADURA) {
            ItemStack it = mc.player.getItemBySlot(s);
            if (!it.isEmpty()) {
                g.renderItem(it, x, c[1] + 3);
                if (it.isDamageableItem()) {
                    int pct = 100 - it.getDamageValue() * 100 / it.getMaxDamage();
                    g.drawCenteredString(mc.font, pct + "", x + 8, c[1] + 20,
                            pct > 50 ? 0xFF55FF55 : pct > 20 ? 0xFFFFD166 : 0xFFFF4444);
                }
            }
            x += 18;
        }
    }

    private static void teclas(GuiGraphics g, Minecraft mc) {
        var o = mc.options;
        int[] c = caja(g, "teclas", g.guiWidth() - 68, g.guiHeight() - 72, 64, 63);
        int x = c[0] + 2, y = c[1];
        tecla(g, x + 20, y + 2, 20, "W", o.keyUp.isDown());
        tecla(g, x, y + 17, 19, "A", o.keyLeft.isDown());
        tecla(g, x + 20, y + 17, 20, "S", o.keyDown.isDown());
        tecla(g, x + 41, y + 17, 19, "D", o.keyRight.isDown());
        tecla(g, x, y + 32, 29, "LMB", o.keyAttack.isDown());
        tecla(g, x + 31, y + 32, 29, "RMB", o.keyUse.isDown());
        tecla(g, x, y + 47, 60, "---", o.keyJump.isDown());
    }

    private static void tecla(GuiGraphics g, int x, int y, int w, String s, boolean pulsada) {
        g.fill(x, y, x + w, y + 14, pulsada ? 0xFF00E5FF : 0xC0252533);
        g.drawCenteredString(Minecraft.getInstance().font, s, x + w / 2, y + 3, pulsada ? 0xFF000000 : 0xFFFFFFFF);
    }
}
