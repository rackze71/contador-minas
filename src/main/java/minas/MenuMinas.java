package minas;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

public class MenuMinas extends Screen {
    private EditBox nombre, bloques, tiempo;

    public MenuMinas() { super(Component.literal("Minas")); }

    @Override
    protected void init() {
        int x = width / 2 - 110;
        nombre = campo(x, 40, "Mina 1");
        bloques = campo(x, 75, "diamond_ore");
        tiempo = campo(x, 110, "");
        addRenderableWidget(Button.builder(Component.literal("Guardar mina"), b -> crear())
                .bounds(x, 140, 220, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Borrar mina con ese nombre"), b -> borrar())
                .bounds(x, 165, 220, 20).build());
    }

    private EditBox campo(int x, int y, String valor) {
        EditBox c = new EditBox(font, x, y, 220, 18, Component.empty());
        c.setMaxLength(200);
        c.setValue(valor);
        return addRenderableWidget(c);
    }

    private void borrar() {
        String n = nombre.getValue().trim();
        MinasMod.zonas.removeIf(z -> z.nombre.equals(n));
        MinasMod.estados.values().removeIf(e -> e.zona.nombre.equals(n));
        MinasMod.guardar();
        MinasMod.avisar("Borrada: " + n);
        onClose();
    }

    private void crear() {
        BlockPos a = MinasMod.p1, b = MinasMod.p2;
        if (a == null || b == null) { MinasMod.avisar("Marca antes /mina p1 y /mina p2"); onClose(); return; }
        long volumen = (long) (Math.abs(a.getX() - b.getX()) + 1) * (Math.abs(a.getY() - b.getY()) + 1)
                * (Math.abs(a.getZ() - b.getZ()) + 1);
        if (volumen > 50000) { MinasMod.avisar("Zona demasiado grande (max 50000 bloques)"); onClose(); return; }
        Zona z = new Zona();
        z.nombre = nombre.getValue().trim();
        z.servidor = MinasMod.servidor(minecraft);
        z.dimension = minecraft.level.dimension().identifier().toString();
        z.x1 = a.getX(); z.y1 = a.getY(); z.z1 = a.getZ();
        z.x2 = b.getX(); z.y2 = b.getY(); z.z2 = b.getZ();
        for (String s : bloques.getValue().split(",")) {
            s = s.trim().toLowerCase();
            if (!s.isEmpty()) z.bloques.add(s.contains(":") ? s : "minecraft:" + s);
        }
        String t = tiempo.getValue().trim().toLowerCase();
        try { z.segundos = t.isEmpty() ? 0 : t.equals("auto") ? -1 : Integer.parseInt(t); }
        catch (NumberFormatException e) { MinasMod.avisar("Tiempo: segundos, auto o vacio"); onClose(); return; }
        MinasMod.zonas.removeIf(o -> o.nombre.equals(z.nombre));
        MinasMod.estados.values().removeIf(e -> e.zona.nombre.equals(z.nombre));
        MinasMod.zonas.add(z);
        MinasMod.guardar();
        MinasMod.avisar("Guardada: " + z.nombre);
        onClose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        int x = width / 2 - 110;
        g.drawString(font, "Nombre de la mina", x, 30, 0xFFFFFFFF);
        g.drawString(font, "Bloques (separados por coma)", x, 65, 0xFFFFFFFF);
        g.drawString(font, "Segundos, auto, o vacio (solo avisar)", x, 100, 0xFFFFFFFF);
    }
}
