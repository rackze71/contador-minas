package minas;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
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

    record Fila(String texto, int color, float barra) {}

    private static Fila f(String t) { return new Fila(t, 0xFFE8E8F0, -1); }

    private static int[] caja(GuiGraphics g, String id, int x, int y, int w, int h) {
        int[] p = cfg.hud.computeIfAbsent(id, k -> new int[]{x, y});
        int[] c = {Math.max(0, Math.min(p[0], g.guiWidth() - w)), Math.max(0, Math.min(p[1], g.guiHeight() - h)), w, h};
        cajas.put(id, c);
        g.fill(c[0], c[1], c[0] + w, c[1] + h, 0xA00D0D16);
        g.fillGradient(c[0], c[1], c[0] + 2, c[1] + h, 0xFF00E5FF, 0xFF7B2FF7);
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
        g.drawString(font, titulo, c[0] + 7, c[1] + 4, 0xFF00E5FF);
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
        if (mc.level == null || mc.player == null) return;
        int ancho = g.guiWidth(), alto = g.guiHeight();
        if (paso > 0) g.drawCenteredString(mc.font, "Esquina " + paso + ": clic derecho, Enter confirma, Retroceso cancela",
                ancho / 2, alto / 2 + 20, 0xFF55FFFF);
        if (alerta != null) g.drawCenteredString(mc.font, alerta, ancho / 2, alto / 2 - 30, 0xFFFF4444);
        if (on("Info")) {
            var yo = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
            panel(g, "info", "MinasClient", 4, 4, List.of(
                    f("XYZ " + texto(mc.player.blockPosition()) + " " + mc.player.getDirection().getName()),
                    f("FPS " + mc.getFps() + (yo == null ? "" : "  Ping " + yo.getLatency())),
                    f("Hora " + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))));
        }
        panel(g, "minas", "Minas", 4, 58, filasMinas(mc));
        if (on("Modulos")) panel(g, "modulos", "Activos", ancho - 80, 4,
                Stream.of("BlockESP", "Fullbright", "Tracers", "AutoSprint", "AutoTool")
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
        if (on("Teclas")) teclas(g, mc);
    }

    private static List<Fila> filasMinas(Minecraft mc) {
        List<Fila> filas = new ArrayList<>();
        long ahora = System.currentTimeMillis();
        for (Zona z : zonas) {
            if (!aqui(mc, z)) continue;
            int total = total(z);
            filas.add(new Fila((z.sonido == 1 ? "★ " : "") + z.nombre + (total > 0 ? " [" + reloj(total) + "]" : "")
                    + (z.continuo ? "  " + z.presentes.size() + " listo(s)" : "  (lejos)"),
                    z.sonido == 1 ? 0xFFFFD700 : 0xFFFFFFFF, -1));
            z.anclas.entrySet().stream()
                    .filter(e -> z.segundos != 0 || z.presentes.contains(e.getKey()))
                    .sorted(Comparator.comparingLong(
                            e -> total > 0 ? total - (ahora - e.getValue()) / 1000 % total : -e.getValue()))
                    .limit(4)
                    .forEach(e -> filas.add(fila(z, total, e.getKey(), e.getValue(), ahora)));
        }
        return filas;
    }

    private static Fila fila(Zona z, int total, long pos, long ancla, long ahora) {
        String lugar = texto(BlockPos.of(pos)) + "  ";
        boolean hay = z.presentes.contains(pos);
        int color = hay ? 0xFF55FF55 : 0xFFFFD166;
        long pasado = (ahora - ancla) / 1000;
        if (total <= 0) return new Fila(lugar + (z.segundos == 0 ? "LISTO" : "midiendo " + reloj(pasado)), color, -1);
        boolean toca = z.continuo && !hay && pasado >= total;
        String t = toca ? "ya toca" : (pasado >= total ? "~" : "") + reloj(total - pasado % total);
        return new Fila(lugar + t + (hay ? " LISTO" : ""), color, toca ? 1 : pasado % total / (float) total);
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
