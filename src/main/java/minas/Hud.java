package minas;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import static minas.MinasMod.*;

public class Hud {
    private static int y;

    private static void linea(GuiGraphics g, String s, int color) {
        g.drawString(Minecraft.getInstance().font, s, 4, y, color);
        y += 10;
    }

    static void pintar(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (paso > 0) g.drawCenteredString(mc.font, "Esquina " + paso + ": clic derecho, Enter confirma, Retroceso cancela",
                g.guiWidth() / 2, g.guiHeight() / 2 + 20, 0xFF55FFFF);
        y = 4;
        linea(g, "MinasClient", 0xFF55FFFF);
        if (on("Info")) {
            linea(g, "XYZ " + texto(mc.player.blockPosition()) + " (" + mc.player.getDirection().getName() + ")", 0xFFFFFFFF);
            var yo = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
            linea(g, "FPS " + mc.getFps() + (yo == null ? "" : "  Ping " + yo.getLatency()), 0xFFFFFFFF);
        }
        for (Zona z : zonas) {
            if (!aqui(mc, z)) continue;
            long hay = estados.values().stream().filter(e -> e.zona == z && e.presente).count();
            linea(g, z.nombre + ": " + hay + " bloque(s)", hay > 0 ? 0xFF55FF55 : 0xFFAAAAAA);
            for (Estado e : estados.values()) {
                if (e.zona != z || y > g.guiHeight() - 60) continue;
                String t = contador(e);
                if (t != null) linea(g, "  " + texto(e.pos) + "  " + t, 0xFFFFFF55);
            }
        }
        if (on("Modulos")) {
            int my = 4;
            for (String m : new String[]{"BlockESP", "Fullbright", "AutoSprint"}) {
                if (!on(m)) continue;
                g.drawString(mc.font, m, g.guiWidth() - mc.font.width(m) - 4, my, 0xFF55FF55);
                my += 10;
            }
        }
        if (on("Armadura")) {
            int x = g.guiWidth() / 2 + 10, ay = g.guiHeight() - 56;
            for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack it = mc.player.getItemBySlot(s);
                if (it.isEmpty()) continue;
                g.renderItem(it, x, ay);
                g.renderItemDecorations(mc.font, it, x, ay);
                x += 18;
            }
        }
    }
}
