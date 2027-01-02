package minas;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.*;
import java.util.function.Supplier;

import static minas.MinasMod.*;

public class Extras {
    static final Map<String, Supplier<String>> INFO = new LinkedHashMap<>();
    private static final long inicio = System.currentTimeMillis();
    private static long cronoDesde, cronoTotal;
    private static boolean cronoActivo, lleno;
    private static double velocidad, ux, uy, uz, temblorAntes = -1;
    private static int picados;
    private static BlockPos picando;
    private static Block bloquePicando;

    private static Minecraft mc() { return Minecraft.getInstance(); }

    static {
        INFO.put("Velocidad", () -> String.format("Velocidad %.1f b/s", velocidad));
        INFO.put("Nether", () -> "Nether " + mc().player.getBlockX() / 8 + " " + mc().player.getBlockZ() / 8);
        INFO.put("Bioma", () -> "Bioma " + mc().level.getBiome(mc().player.blockPosition()).unwrapKey()
                .map(k -> k.identifier().getPath()).orElse("?"));
        INFO.put("Chunk", () -> "Chunk " + (mc().player.getBlockX() >> 4) + " " + (mc().player.getBlockZ() >> 4));
        INFO.put("RAM", () -> {
            Runtime r = Runtime.getRuntime();
            return "RAM " + (r.totalMemory() - r.freeMemory()) / 1048576 + " / " + r.maxMemory() / 1048576 + " MB";
        });
        INFO.put("Sesion", () -> "Sesion " + reloj((System.currentTimeMillis() - inicio) / 1000));
        INFO.put("Server", () -> servidor(mc()) + "  "
                + (mc().getConnection() == null ? 0 : mc().getConnection().getOnlinePlayers().size()) + " online");
        INFO.put("Luz", () -> "Luz " + mc().level.getBrightness(LightLayer.BLOCK, mc().player.blockPosition()));
        INFO.put("Mirando", () -> {
            BlockPos b = mira(mc());
            return b == null ? "Mirando: -" : mc().level.getBlockState(b).getBlock().getName().getString()
                    + " a " + (int) Math.sqrt(b.distSqr(mc().player.blockPosition())) + "m";
        });
        INFO.put("En mano", () -> {
            ItemStack it = mc().player.getMainHandItem();
            if (it.isEmpty()) return "En mano: -";
            return it.getHoverName().getString() + (it.isDamageableItem()
                    ? "  " + (it.getMaxDamage() - it.getDamageValue()) + " usos" : "  x" + it.getCount());
        });
        INFO.put("Huecos", () -> "Huecos libres " + libres(mc()));
        INFO.put("Picados", () -> "Picados " + picados);
        INFO.put("Cronometro", () -> "Crono (V) "
                + reloj((cronoTotal + (cronoActivo ? System.currentTimeMillis() - cronoDesde : 0)) / 1000));
    }

    static int libres(Minecraft mc) {
        int n = 0;
        for (int i = 0; i < 36; i++) if (mc.player.getInventory().getItem(i).isEmpty()) n++;
        return n;
    }

    static void tick(Minecraft mc) {
        var p = mc.player;
        double dx = p.getX() - ux, dy = p.getY() - uy, dz = p.getZ() - uz;
        velocidad = Math.sqrt(dx * dx + dy * dy + dz * dz) * 20;
        ux = p.getX(); uy = p.getY(); uz = p.getZ();
        if (picando != null && !mc.level.getBlockState(picando).is(bloquePicando)) { picados++; picando = null; }
        if (mc.options.keyAttack.isDown() && mc.hitResult instanceof BlockHitResult h
                && h.getType() == HitResult.Type.BLOCK) {
            picando = h.getBlockPos();
            bloquePicando = mc.level.getBlockState(picando).getBlock();
        } else picando = null;
        if (on("AutoRespawn") && mc.screen instanceof DeathScreen) { p.respawn(); mc.setScreen(null); }
        if (on("Sin lluvia")) { mc.level.setRainLevel(0); mc.level.setThunderLevel(0); }
        var temblor = mc.options.damageTiltStrength();
        if (on("Sin temblor")) {
            if (temblorAntes < 0) temblorAntes = temblor.get();
            temblor.set(0.0);
        } else if (temblorAntes >= 0) { temblor.set(temblorAntes); temblorAntes = -1; }
        boolean ahoraLleno = libres(mc) == 0;
        if (ahoraLleno && !lleno && on("Huecos")) {
            avisar("§cInventario lleno");
            p.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 1f, 1f);
        }
        lleno = ahoraLleno;
        afk(mc);
        Bots.tick(mc);
    }

    private static int quieto;
    private static boolean girando;
    private static float giroAntes;

    // Tras 60 s sin tocar nada camina en circulo; cualquier tecla lo detiene
    private static void afk(Minecraft mc) {
        var o = mc.options;
        var p = mc.player;
        boolean tocado = mc.screen != null || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown()
                || o.keyJump.isDown() || o.keyAttack.isDown() || o.keyUse.isDown()
                || !girando && (o.keyUp.isDown() || p.getYRot() != giroAntes);
        if (!on("AntiAFK") || tocado) {
            if (girando) { o.keyUp.setDown(false); girando = false; }
            quieto = 0;
        } else if (++quieto >= 20 * ajuste("afkSeg", 60)) {
            girando = true;
            o.keyUp.setDown(true);
            p.setYRot(p.getYRot() + ajuste("afkGiro", 6));
        }
        giroAntes = p.getYRot();
    }

    static void crono(boolean reiniciar) {
        long ahora = System.currentTimeMillis();
        if (reiniciar) { cronoTotal = 0; cronoActivo = false; return; }
        if (cronoActivo) cronoTotal += ahora - cronoDesde;
        else cronoDesde = ahora;
        cronoActivo = !cronoActivo;
    }

    static void dibujar(Minecraft mc) {
        if (!on("ItemESP")) return;
        for (var e : mc.level.entitiesForRendering())
            if (e.getType() == EntityType.ITEM)
                Gizmos.cuboid(e.getBoundingBox().inflate(0.15), GizmoStyle.stroke(0xFF00FFCC)).setAlwaysOnTop();
    }
}
