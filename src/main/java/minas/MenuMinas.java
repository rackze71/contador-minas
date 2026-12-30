package minas;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;

import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

public class MenuMinas extends Screen {
    private static final String[] TITULOS = {"Render", "Jugador", "HUD", "Menas", "Minas"};
    private record Btn(int x, int y, int w, Supplier<String> texto, BooleanSupplier activo) {}
    private final List<Btn> botones = new ArrayList<>();
    private final Map<Zona, Integer> nombres = new LinkedHashMap<>();
    private int ancho;

    public MenuMinas() { super(Component.literal("MinasClient")); }

    private int col(int i) { return (width - ancho * 5) / 2 + i * ancho + 2; }

    @Override
    protected void init() {
        ancho = Math.min(94, (width - 4) / 5);
        botones.clear();
        nombres.clear();
        toggles(0, "BlockESP", "Tras paredes", "Fullbright", "Tracers", "Contadores");
        toggles(1, "AutoSprint", "AutoTool", "Puntos", "Punto muerte");
        toggles(2, "Info", "Modulos", "Armadura", "Teclas", "Efectos", "Contador PvP", "Alertas");
        for (int i = 0; i < Esp.MENAS.length; i++) toggle(3, 40 + i * 16, Esp.MENAS[i][0]);
        boton(col(0), 120, ancho - 4, () -> "Rango: " + Esp.rango, () -> false, () -> {
            Esp.rango = Esp.rango % 8 + 2; Esp.reiniciar();
        });
        BlockPos mirado = MinasMod.mira(minecraft);
        if (mirado != null) {
            var id = BuiltInRegistries.BLOCK.getKey(minecraft.level.getBlockState(mirado).getBlock());
            boton(col(0), 136, ancho - 4, () -> (MinasMod.on("id:" + id) ? "- " : "+ ") + id.getPath(),
                    () -> MinasMod.on("id:" + id), () -> MinasMod.cambiar("id:" + id));
        }
        boton(col(2), 156, ancho - 4, () -> "Mover HUD", () -> false, () -> minecraft.setScreen(new Editor()));
        boton(col(4), 40, ancho - 4, () -> "+ Area", () -> false, () -> {
            MinasMod.p1 = null; MinasMod.p2 = null; MinasMod.paso = 1; onClose();
        });
        toggle(4, 56, "Sonido");
        int y = 84;
        for (Zona z : MinasMod.zonas) {
            if (!MinasMod.aqui(minecraft, z) || y > height - 18) continue;
            nombres.put(z, y - 10);
            boton(col(4), y, 18, () -> z.sonido == 1 ? "★" : z.sonido == 2 ? "-" : "♪", () -> z.sonido == 1,
                    () -> { z.sonido = (z.sonido + 1) % 3; MinasMod.guardar(); });
            boton(col(4) + 20, y, 42, () -> "Ignorar", () -> false, () -> MinasMod.ignorarActual(z));
            boton(col(4) + 64, y, 14, () -> "X", () -> false, () -> { MinasMod.borrar(z); rebuildWidgets(); });
            y += 28;
        }
    }

    private void toggles(int c, String... n) {
        for (int i = 0; i < n.length; i++) toggle(c, 40 + i * 16, n[i]);
    }

    private void toggle(int c, int y, String n) {
        boton(col(c), y, ancho - 4, () -> n, () -> MinasMod.on(n), () -> MinasMod.cambiar(n));
    }

    // Boton invisible para el clic; el dibujo es propio
    private void boton(int x, int y, int w, Supplier<String> texto, BooleanSupplier activo, Runnable accion) {
        Button b = Button.builder(Component.empty(), k -> accion.run()).bounds(x, y, w, 14).build();
        b.setAlpha(0);
        addRenderableWidget(b);
        botones.add(new Btn(x, y, w, texto, activo));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        for (int i = 0; i < TITULOS.length; i++) {
            g.fill(col(i) - 2, 22, col(i) + ancho - 3, height - 4, 0xC00D0D16);
            g.fillGradient(col(i) - 2, 22, col(i) + ancho - 3, 37, 0xFF00B4D8, 0xFF5A189A);
            g.drawCenteredString(font, TITULOS[i], col(i) + ancho / 2 - 2, 26, 0xFFFFFFFF);
        }
        for (Btn b : botones) {
            boolean on = b.activo().getAsBoolean();
            boolean sobre = mx >= b.x() && mx < b.x() + b.w() && my >= b.y() && my < b.y() + 14;
            g.fill(b.x(), b.y(), b.x() + b.w(), b.y() + 14, on ? 0xFF0A6C7D : sobre ? 0xFF3A3A55 : 0xFF20202D);
            if (on) g.fill(b.x(), b.y(), b.x() + 2, b.y() + 14, 0xFF00E5FF);
            g.drawString(font, font.plainSubstrByWidth(b.texto().get(), b.w() - 4), b.x() + 4, b.y() + 3,
                    on || sobre ? 0xFFFFFFFF : 0xFF9A9AB0);
        }
        nombres.forEach((z, y) -> g.drawString(font, font.plainSubstrByWidth(z.nombre, ancho - 4), col(4), y,
                z.sonido == 1 ? 0xFFFFD700 : 0xFFFFFFFF));
        g.drawCenteredString(font, "MinasClient   X: ESP   C: zoom   B: punto", width / 2, 9, 0xFF00E5FF);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    public static class Editor extends Screen {
        private String agarrado;
        private int dx, dy, mx, my;

        public Editor() { super(Component.literal("Mover HUD")); }

        @Override
        protected void init() {
            Hud.editando = true;
            Button b = Button.builder(Component.empty(), k -> clic()).bounds(0, 0, width, height).build();
            b.setAlpha(0);
            addRenderableWidget(b);
        }

        private void clic() {
            if (agarrado != null) { agarrado = null; MinasMod.guardar(); return; }
            for (var c : Hud.cajas.entrySet()) {
                int[] r = c.getValue();
                if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
                    agarrado = c.getKey(); dx = mx - r[0]; dy = my - r[1];
                    return;
                }
            }
        }

        @Override
        public void render(GuiGraphics g, int x, int y, float delta) {
            mx = x; my = y;
            if (agarrado != null) MinasMod.cfg.hud.put(agarrado, new int[]{x - dx, y - dy});
            super.render(g, x, y, delta);
            g.drawCenteredString(font, agarrado == null ? "Clic en un cuadro para agarrarlo (Esc sale)"
                    : "Clic para soltarlo", width / 2, height / 2, 0xFFFFFF55);
        }

        @Override
        public void renderBackground(GuiGraphics g, int x, int y, float delta) {}

        @Override
        public void removed() { Hud.editando = false; MinasMod.guardar(); }

        @Override
        public boolean isPauseScreen() { return false; }
    }

    public static class Nueva extends Screen {
        private EditBox nombre, tiempo;
        private int sonido;

        public Nueva() { super(Component.literal("Nueva mina")); }

        @Override
        protected void init() {
            int x = width / 2 - 100;
            nombre = campo(x, 60, MinasMod.libre());
            tiempo = campo(x, 100, "auto");
            addRenderableWidget(Button.builder(etiqueta(), b -> {
                sonido = (sonido + 1) % 3; b.setMessage(etiqueta());
            }).bounds(x, 124, 200, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Guardar"), b -> crear())
                    .bounds(x, 148, 200, 20).build());
        }

        private Component etiqueta() {
            return Component.literal("Aviso: " + (sonido == 1 ? "IMPORTANTE" : sonido == 2 ? "mudo" : "normal"));
        }

        private EditBox campo(int x, int y, String v) {
            EditBox c = new EditBox(font, x, y, 200, 18, Component.empty());
            c.setValue(v);
            return addRenderableWidget(c);
        }

        private void crear() {
            Zona z = new Zona();
            String t = tiempo.getValue().trim();
            try { z.segundos = t.isEmpty() ? 0 : t.equalsIgnoreCase("auto") ? -1 : Integer.parseInt(t); }
            catch (NumberFormatException e) { tiempo.setValue("auto"); return; }
            var a = MinasMod.p1;
            var b = MinasMod.p2;
            long volumen = (long) (Math.abs(a.getX() - b.getX()) + 1) * (Math.abs(a.getY() - b.getY()) + 1)
                    * (Math.abs(a.getZ() - b.getZ()) + 1);
            if (volumen > 50000) { MinasMod.avisar("Area demasiado grande (max 50000)"); onClose(); return; }
            z.nombre = nombre.getValue().trim();
            z.sonido = sonido;
            z.servidor = MinasMod.servidor(minecraft);
            z.dimension = minecraft.level.dimension().identifier().toString();
            z.x1 = a.getX(); z.y1 = a.getY(); z.z1 = a.getZ();
            z.x2 = b.getX(); z.y2 = b.getY(); z.z2 = b.getZ();
            MinasMod.zonas.add(z);
            MinasMod.guardar();
            onClose();
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float delta) {
            super.render(g, mx, my, delta);
            int x = width / 2 - 100;
            g.drawString(font, "Nombre", x, 49, 0xFFFFFFFF);
            g.drawString(font, "Segundos, auto, o vacio (solo avisar)", x, 89, 0xFFFFFFFF);
        }

        @Override
        public boolean isPauseScreen() { return false; }
    }
}
