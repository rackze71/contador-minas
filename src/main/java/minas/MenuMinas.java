package minas;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class MenuMinas extends Screen {
    private static final String[] TITULOS = {"Render", "Jugador", "HUD", "Menas", "Minas"};
    private final List<Zona> lista = new ArrayList<>();

    public MenuMinas() { super(Component.literal("MinasClient")); }

    private int col(int i) { return width / 2 - 233 + i * 94; }

    @Override
    protected void init() {
        toggles(0, "BlockESP", "Tras paredes", "Fullbright");
        toggles(1, "AutoSprint");
        toggles(2, "Info", "Armadura", "Modulos");
        int y = 40;
        for (String[] m : Esp.MENAS) { toggle(3, y, m[0]); y += 21; }
        boton(col(0), 103, 90, "Rango: " + Esp.rango, () -> {
            Esp.rango = Esp.rango % 8 + 2; Esp.reiniciar(); rebuildWidgets();
        });
        BlockPos mirado = MinasMod.mira(minecraft);
        if (mirado != null) {
            var id = BuiltInRegistries.BLOCK.getKey(minecraft.level.getBlockState(mirado).getBlock());
            boton(col(0), 124, 90, (MinasMod.on("id:" + id) ? "- " : "+ ") + id.getPath(),
                    () -> { MinasMod.cambiar("id:" + id); rebuildWidgets(); });
        }
        boton(col(4), 40, 90, "+ Area", () -> {
            MinasMod.p1 = null; MinasMod.p2 = null; MinasMod.paso = 1; onClose();
        });
        toggle(4, 61, "Contadores");
        toggle(4, 82, "Sonido");
        lista.clear();
        int zy = 118;
        for (Zona z : MinasMod.zonas) {
            if (!MinasMod.aqui(minecraft, z) || zy > height - 22) continue;
            lista.add(z);
            boton(col(4), zy, 68, "Ignorar", () -> MinasMod.ignorarActual(z));
            boton(col(4) + 70, zy, 20, "X", () -> { MinasMod.borrar(z); rebuildWidgets(); });
            zy += 33;
        }
    }

    private void boton(int x, int y, int w, String texto, Runnable r) {
        addRenderableWidget(Button.builder(Component.literal(texto), b -> r.run()).bounds(x, y, w, 20).build());
    }

    private void toggles(int c, String... nombres) {
        for (int i = 0; i < nombres.length; i++) toggle(c, 40 + i * 21, nombres[i]);
    }

    private void toggle(int c, int y, String n) {
        addRenderableWidget(Button.builder(etiqueta(n), b -> { MinasMod.cambiar(n); b.setMessage(etiqueta(n)); })
                .bounds(col(c), y, 90, 20).build());
    }

    private static Component etiqueta(String n) {
        return Component.literal((MinasMod.on(n) ? "§a" : "§7") + n);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        g.drawCenteredString(font, "X = BlockESP   C = zoom", width / 2, 10, 0xFFAAAAAA);
        for (int i = 0; i < TITULOS.length; i++) {
            g.fill(col(i), 24, col(i) + 90, 37, 0xFF005F73);
            g.drawCenteredString(font, TITULOS[i], col(i) + 45, 27, 0xFFFFFFFF);
        }
        int y = 108;
        for (Zona z : lista) {
            String t = z.segundos == 0 ? "sin tiempo" : z.segundos < 0 ? "auto" : z.segundos + "s";
            g.drawString(font, z.nombre + " (" + t + ")", col(4), y, 0xFFFFFFFF);
            y += 33;
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }

    public static class Nueva extends Screen {
        private EditBox nombre, tiempo;

        public Nueva() { super(Component.literal("Nueva mina")); }

        @Override
        protected void init() {
            int x = width / 2 - 100;
            nombre = campo(x, 60, "Mina " + (MinasMod.zonas.size() + 1));
            tiempo = campo(x, 100, "auto");
            addRenderableWidget(Button.builder(Component.literal("Guardar"), b -> crear())
                    .bounds(x, 130, 200, 20).build());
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
            z.servidor = MinasMod.servidor(minecraft);
            z.dimension = minecraft.level.dimension().identifier().toString();
            z.x1 = a.getX(); z.y1 = a.getY(); z.z1 = a.getZ();
            z.x2 = b.getX(); z.y2 = b.getY(); z.z2 = b.getZ();
            MinasMod.zonas.removeIf(o -> o.nombre.equals(z.nombre));
            MinasMod.estados.values().removeIf(e -> e.zona.nombre.equals(z.nombre));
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
