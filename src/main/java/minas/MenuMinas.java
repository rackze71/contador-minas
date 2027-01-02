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
    private static final String[] PESTANAS = {"Render", "Jugador", "Bots", "HUD", "Info", "Menas", "Minas"};
    private static int pestana;
    private record Btn(int x, int y, int w, Supplier<String> texto, BooleanSupplier activo) {}
    private final List<Btn> botones = new ArrayList<>();

    public MenuMinas() { super(Component.literal("MinasClient")); }

    private int izq() { return width / 2 - 182; }

    @Override
    protected void init() {
        botones.clear();
        for (int i = 0; i < PESTANAS.length; i++) {
            int n = i;
            boton(izq(), 32 + i * 20, 70, () -> PESTANAS[n], () -> pestana == n, () -> { pestana = n; rebuildWidgets(); });
        }
        switch (pestana) {
            case 0 -> {
                lista("BlockESP", "Tras paredes", "Fullbright", "Tracers", "Contadores", "ItemESP",
                        "Sin lluvia", "Sin temblor", "Zoom");
                BlockPos mirado = MinasMod.mira(minecraft);
                if (mirado != null) {
                    var id = BuiltInRegistries.BLOCK.getKey(minecraft.level.getBlockState(mirado).getBlock());
                    boton(izq() + 78, 136, 284, () -> (MinasMod.on("id:" + id) ? "Quitar del ESP: " : "Agregar al ESP: ")
                            + id.getPath(), () -> MinasMod.on("id:" + id), () -> MinasMod.cambiar("id:" + id));
                }
            }
            case 1 -> lista("AutoSprint", "AutoTool", "AutoRespawn", "Puntos", "Punto muerte", "Sonido");
            case 2 -> lista("AntiAFK", "AutoTrade", "Librero", "AutoComer", "AutoCaminar", "AutoPesca",
                    "Recargar", "AvisoHerramienta");
            case 3 -> {
                lista("Info", "Modulos", "Armadura", "Teclas", "Efectos", "Contador PvP", "Alertas", "Brujula",
                        "Inventario", "Mira", "Botin", "Reloj", "CPS");
                boton(izq() + 78, 196, 140, () -> "Mover HUD", () -> false, () -> minecraft.setScreen(new Editor()));
            }
            case 4 -> lista(Extras.INFO.keySet().toArray(new String[0]));
            case 5 -> lista(Arrays.stream(Esp.MENAS).map(x -> x[0]).toArray(String[]::new));
            default -> {
                boton(izq() + 78, 32, 140, () -> "+ Nueva area", () -> false, () -> {
                    MinasMod.p1 = null; MinasMod.p2 = null; MinasMod.paso = 1; onClose();
                });
                int i = 0;
                for (Zona z : MinasMod.zonas) {
                    if (!MinasMod.aqui(minecraft, z) || i > 15) continue;
                    boton(izq() + 78 + (i % 2) * 144, 52 + (i / 2) * 19, 140, () -> z.nombre,
                            () -> z.sonido == 1, () -> minecraft.setScreen(new Ficha(z, false)));
                    i++;
                }
            }
        }
    }

    // Cuadro de la izquierda: activa. Nombre: detalles y ajustes
    private void lista(String... n) {
        for (int i = 0; i < n.length; i++) {
            String modulo = n[i];
            int x = izq() + 78 + (i % 2) * 144, y = 32 + (i / 2) * 19;
            boton(x, y, 16, () -> MinasMod.on(modulo) ? "✔" : "", () -> MinasMod.on(modulo),
                    () -> MinasMod.cambiar(modulo));
            boton(x + 18, y, 122, () -> modulo, () -> false, () -> minecraft.setScreen(new Detalle(modulo)));
        }
    }

    private void boton(int x, int y, int w, Supplier<String> texto, BooleanSupplier activo, Runnable accion) {
        Button b = Button.builder(Component.empty(), k -> accion.run()).bounds(x, y, w, 17).build();
        b.setAlpha(0);
        addRenderableWidget(b);
        botones.add(new Btn(x, y, w, texto, activo));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        g.fill(izq() - 6, 10, izq() + 370, 222, 0xE00D0D16);
        g.fillGradient(izq() - 6, 10, izq() + 370, 26, 0xFF00B4D8, 0xFF5A189A);
        g.drawString(font, "MinasClient  -  clic en el nombre: detalles", izq(), 14, 0xFFFFFFFF);
        for (Btn b : botones) {
            boolean on = b.activo().getAsBoolean();
            boolean sobre = mx >= b.x() && mx < b.x() + b.w() && my >= b.y() && my < b.y() + 17;
            g.fill(b.x(), b.y(), b.x() + b.w(), b.y() + 17, on ? 0xFF0A6C7D : sobre ? 0xFF3A3A55 : 0xFF20202D);
            if (on) g.fill(b.x(), b.y(), b.x() + 2, b.y() + 17, Textos.acento());
            g.drawString(font, font.plainSubstrByWidth(b.texto().get(), b.w() - 4), b.x() + 5, b.y() + 5,
                    on || sobre ? 0xFFFFFFFF : 0xFFB0B0C4);
        }
        g.drawString(font, "X: ESP   C: zoom   B: punto   V: crono   N: salio ahora", izq(), 213, 0xFF8888AA);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    public static class Detalle extends Screen {
        private final String modulo;

        public Detalle(String modulo) {
            super(Component.literal(modulo));
            this.modulo = modulo;
        }

        private List<Textos.Ajuste> propios() {
            return Textos.AJUSTES.stream().filter(a -> a.modulo().equals(modulo)).toList();
        }

        @Override
        protected void init() {
            int x = width / 2 - 110;
            addRenderableWidget(Button.builder(estado(), b -> { MinasMod.cambiar(modulo); b.setMessage(estado()); })
                    .bounds(x, 50, 220, 20).build());
            int y = 78;
            for (var a : propios()) {
                addRenderableWidget(Button.builder(Component.literal("-"), b -> mover(a, -a.paso()))
                        .bounds(x, y, 20, 20).build());
                addRenderableWidget(Button.builder(Component.literal("+"), b -> mover(a, a.paso()))
                        .bounds(x + 200, y, 20, 20).build());
                y += 24;
            }
            addRenderableWidget(Button.builder(Component.literal("Volver"), b -> minecraft.setScreen(new MenuMinas()))
                    .bounds(x, y + 6, 220, 20).build());
        }

        private Component estado() { return Component.literal(MinasMod.on(modulo) ? "§aActivado" : "§7Desactivado"); }

        private void mover(Textos.Ajuste a, int d) {
            int v = Math.max(a.min(), Math.min(a.max(), MinasMod.ajuste(a.clave(), a.def()) + d));
            MinasMod.cfg.ajustes.put(a.clave(), v);
            Esp.reiniciar();
            MinasMod.guardar();
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float delta) {
            super.render(g, mx, my, delta);
            g.drawCenteredString(font, modulo, width / 2, 16, Textos.acento());
            g.drawCenteredString(font, Textos.DESC.getOrDefault(modulo, "Dato en el panel de info"), width / 2, 32, 0xFFCCCCDD);
            int y = 84;
            for (var a : propios()) {
                int v = MinasMod.ajuste(a.clave(), a.def());
                String valor = a.opciones() == null ? "" + v : a.opciones()[v];
                g.drawCenteredString(font, a.nombre() + ": " + valor, width / 2, y, 0xFFFFFFFF);
                y += 24;
            }
        }

        @Override
        public boolean isPauseScreen() { return false; }
    }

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
            if (!nueva) {
                int[] saltos = {-10, -1, 1, 10};
                for (int i = 0; i < 4; i++) {
                    int d = saltos[i];
                    opcion(x + i * 51, 228, 47, () -> (d > 0 ? "+" : "") + d + "s", () -> {
                        z.ancla += d * 1000L; MinasMod.guardar();
                    });
                }
            }
            opcion(x, 250, 200, () -> "GUARDAR", this::aceptar);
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
