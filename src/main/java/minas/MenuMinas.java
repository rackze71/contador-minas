package minas;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

public class MenuMinas extends Screen {
    private static final String[] TITULOS = {"Render", "Jugador", "HUD", "Info", "Menas", "Minas"};
    private record Btn(int x, int y, int w, Supplier<String> texto, BooleanSupplier activo) {}
    private final List<Btn> botones = new ArrayList<>();
    private int ancho;

    public MenuMinas() { super(Component.literal("MinasClient")); }

    private int col(int i) { return (width - ancho * 6) / 2 + i * ancho + 2; }

    @Override
    protected void init() {
        ancho = Math.min(80, (width - 4) / 6);
        botones.clear();
        toggles(0, "BlockESP", "Tras paredes", "Fullbright", "Tracers", "Contadores", "ItemESP", "Sin lluvia", "Sin temblor");
        toggles(1, "AutoSprint", "AutoTool", "AutoRespawn", "Puntos", "Punto muerte", "Sonido");
        toggles(2, "Info", "Modulos", "Armadura", "Teclas", "Efectos", "Contador PvP", "Alertas", "Brujula", "Inventario", "Mira");
        toggles(3, Extras.INFO.keySet().toArray(new String[0]));
        for (int i = 0; i < Esp.MENAS.length; i++) toggle(4, 40 + i * 14, Esp.MENAS[i][0]);
        boton(col(0), 152, ancho - 4, () -> "Rango: " + Esp.rango, () -> false, () -> {
            Esp.rango = Esp.rango % 8 + 2; Esp.reiniciar();
        });
        BlockPos mirado = MinasMod.mira(minecraft);
        if (mirado != null) {
            var id = BuiltInRegistries.BLOCK.getKey(minecraft.level.getBlockState(mirado).getBlock());
            boton(col(0), 166, ancho - 4, () -> (MinasMod.on("id:" + id) ? "- " : "+ ") + id.getPath(),
                    () -> MinasMod.on("id:" + id), () -> MinasMod.cambiar("id:" + id));
        }
        boton(col(2), 184, ancho - 4, () -> "Mover HUD", () -> false, () -> minecraft.setScreen(new Editor()));
        boton(col(5), 40, ancho - 4, () -> "+ Area", () -> false, () -> {
            MinasMod.p1 = null; MinasMod.p2 = null; MinasMod.paso = 1; onClose();
        });
        int y = 58;
        for (Zona z : MinasMod.zonas) {
            if (!MinasMod.aqui(minecraft, z) || y > height - 18) continue;
            boton(col(5), y, ancho - 4, () -> z.nombre, () -> z.sonido == 1,
                    () -> minecraft.setScreen(new Ficha(z, false)));
            y += 14;
        }
    }

    private void toggles(int c, String... n) {
        for (int i = 0; i < n.length; i++) toggle(c, 40 + i * 14, n[i]);
    }

    private void toggle(int c, int y, String n) {
        boton(col(c), y, ancho - 4, () -> n, () -> MinasMod.on(n), () -> MinasMod.cambiar(n));
    }

    // Boton invisible para el clic; el dibujo es propio
    private void boton(int x, int y, int w, Supplier<String> texto, BooleanSupplier activo, Runnable accion) {
        Button b = Button.builder(Component.empty(), k -> accion.run()).bounds(x, y, w, 13).build();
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
            boolean sobre = mx >= b.x() && mx < b.x() + b.w() && my >= b.y() && my < b.y() + 13;
            g.fill(b.x(), b.y(), b.x() + b.w(), b.y() + 13, on ? 0xFF0A6C7D : sobre ? 0xFF3A3A55 : 0xFF20202D);
            if (on) g.fill(b.x(), b.y(), b.x() + 2, b.y() + 13, 0xFF00E5FF);
            g.drawString(font, font.plainSubstrByWidth(b.texto().get(), b.w() - 4), b.x() + 4, b.y() + 2,
                    on || sobre ? 0xFFFFFFFF : 0xFF9A9AB0);
        }
        g.drawCenteredString(font, "MinasClient   X: ESP  C: zoom  B: punto  V: crono  N: salio", width / 2, 9, 0xFF00E5FF);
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

    // Sirve para crear y para editar una mina
    public static class Ficha extends Screen {
        private static final String[] MODOS = {"automatico", "que aparece", "que se pica"};
        private static final String[] AVISOS = {"normal", "IMPORTANTE", "mudo"};
        private final Zona z;
        private final boolean nueva;
        private EditBox nombre, tiempo, hora;

        public Ficha(Zona z, boolean nueva) {
            super(Component.literal("Mina"));
            this.z = z;
            this.nueva = nueva;
        }

        @Override
        protected void init() {
            int x = width / 2 - 100;
            nombre = campo(x, 30, z.nombre);
            tiempo = campo(x, 62, z.segundos < 0 ? "auto" : z.segundos == 0 ? "" : "" + z.segundos);
            hora = campo(x, 94, "");
            opcion(x, 118, 200, () -> "Cuenta desde: " + MODOS[z.modo], () -> z.modo = (z.modo + 1) % 3);
            opcion(x, 140, 200, () -> "Aviso: " + AVISOS[z.sonido], () -> z.sonido = (z.sonido + 1) % 3);
            opcion(x, 162, 200, () -> z.soloAire ? "Vacio: solo aire" : "Vacio: aire, piedra, bedrock",
                    () -> z.soloAire = !z.soloAire);
            if (!nueva) {
                opcion(x, 184, 98, () -> "Salio ahora", () -> {
                    z.ancla = System.currentTimeMillis(); z.exacta = true; z.ultima = z.ancla; MinasMod.guardar();
                });
                opcion(x + 102, 184, 98, () -> "Ignorar lo actual", () -> MinasMod.ignorarActual(z));
                opcion(x, 206, 98, () -> "Borrar reloj", () -> {
                    z.ancla = 0; z.exacta = false; z.aprendido = 0; z.confirmado = false; z.porPico = false;
                    z.medidaCiclo = 0; z.medidaPico = 0; z.ultima = 0; MinasMod.guardar();
                });
                opcion(x + 102, 206, 98, () -> "Borrar mina", () -> { MinasMod.borrar(z); onClose(); });
            }
            opcion(x, 232, 200, () -> "GUARDAR", this::aceptar);
        }

        private void opcion(int x, int y, int w, Supplier<String> texto, Runnable accion) {
            addRenderableWidget(Button.builder(Component.literal(texto.get()), b -> {
                accion.run();
                b.setMessage(Component.literal(texto.get()));
            }).bounds(x, y, w, 20).build());
        }

        private EditBox campo(int x, int y, String v) {
            EditBox c = new EditBox(font, x, y, 200, 18, Component.empty());
            c.setValue(v);
            return addRenderableWidget(c);
        }

        private void aceptar() {
            String t = tiempo.getValue().trim(), h = hora.getValue().trim();
            try {
                String[] partes = t.split(":");
                if (t.isEmpty()) z.segundos = 0;
                else if (t.equalsIgnoreCase("auto")) z.segundos = -1;
                else z.segundos = partes.length == 2
                        ? Integer.parseInt(partes[0]) * 60 + Integer.parseInt(partes[1]) : Integer.parseInt(t);
                if (!h.isEmpty()) {
                    z.ancla = LocalDate.now().atTime(LocalTime.parse(h)).atZone(ZoneId.systemDefault())
                            .toInstant().toEpochMilli();
                    z.exacta = true;
                    z.ultima = 0;
                }
            } catch (NumberFormatException | DateTimeParseException e) {
                MinasMod.avisar("Revisa el tiempo o la hora (HH:mm:ss)");
                return;
            }
            if (!nombre.getValue().isBlank()) z.nombre = nombre.getValue().trim();
            if (nueva && !MinasMod.zonas.contains(z)) MinasMod.zonas.add(z);
            MinasMod.guardar();
            onClose();
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float delta) {
            super.render(g, mx, my, delta);
            int x = width / 2 - 100;
            g.drawString(font, "Nombre", x, 20, 0xFFFFFFFF);
            g.drawString(font, "Tiempo: auto, segundos, m:ss o vacio", x, 52, 0xFFFFFFFF);
            g.drawString(font, "Salio a las (HH:mm:ss, opcional)", x, 84, 0xFFFFFFFF);
        }

        @Override
        public boolean isPauseScreen() { return false; }
    }
}
