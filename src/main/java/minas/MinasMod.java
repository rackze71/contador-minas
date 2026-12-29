package minas;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class MinasMod implements ClientModInitializer {
    static final Path DIR = FabricLoader.getInstance().getConfigDir();
    static List<Zona> zonas = new ArrayList<>();
    static Set<String> activos = new LinkedHashSet<>(List.of("Tras paredes", "Info", "Armadura", "Modulos",
            "Contadores", "Sonido", "Diamante", "Esmeralda", "Oro", "Hierro", "Redstone", "Lapis", "Cobre", "Debris"));
    static int paso, fovNormal;
    static boolean luz;
    static BlockPos p1, p2;

    static class Estado {
        Zona zona; BlockPos pos;
        boolean presente, medible; long picado;
    }
    static final Map<String, Estado> estados = new LinkedHashMap<>();
    private int tick;

    static boolean on(String m) { return activos.contains(m); }

    static void cambiar(String m) {
        if (!activos.remove(m)) activos.add(m);
        Esp.reiniciar();
        guardar();
    }

    static KeyMapping tecla(String nombre, int codigo) {
        return KeyBindingHelper.registerKeyBinding(new KeyMapping("MinasClient: " + nombre,
                InputConstants.Type.KEYSYM, codigo, KeyMapping.Category.MISC));
    }

    @Override
    public void onInitializeClient() {
        cargar();
        KeyMapping menu = tecla("menu", GLFW.GLFW_KEY_RIGHT_SHIFT);
        KeyMapping ok = tecla("confirmar", GLFW.GLFW_KEY_ENTER);
        KeyMapping cancelar = tecla("cancelar", GLFW.GLFW_KEY_BACKSPACE);
        KeyMapping esp = tecla("blockesp", GLFW.GLFW_KEY_X);
        KeyMapping zoom = tecla("zoom", GLFW.GLFW_KEY_C);

        // Al seleccionar, el clic derecho solo marca la esquina
        ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            if (paso == 0 || mc.player == null || mc.screen != null) return;
            boolean clic = false;
            while (mc.options.keyUse.consumeClick()) clic = true;
            mc.options.keyUse.setDown(false);
            BlockPos b = clic ? mira(mc) : null;
            if (b != null) {
                if (paso == 1) p1 = b; else p2 = b;
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (menu.consumeClick()) mc.setScreen(new MenuMinas());
            while (esp.consumeClick()) cambiar("BlockESP");
            boolean enter = false, borrar = false;
            while (ok.consumeClick()) enter = true;
            while (cancelar.consumeClick()) borrar = true;
            if (mc.level == null || mc.player == null) return;
            if (borrar) paso = 0;
            if (enter && paso == 1 && p1 != null) paso = 2;
            else if (enter && paso == 2 && p2 != null) { paso = 0; mc.setScreen(new MenuMinas.Nueva()); }
            jugador(mc, zoom.isDown());
            if (++tick % 5 == 0) escanear(mc);
            if (on("BlockESP")) Esp.tick(mc);
        });

        // Las cajas se crean durante el tick del mundo
        ClientTickEvents.END_WORLD_TICK.register(world -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            try {
                dibujar(mc);
                if (on("BlockESP")) Esp.dibujar();
            } catch (IllegalStateException e) {
                avisar("Error al dibujar: " + e.getMessage());
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> {
            estados.clear(); paso = 0; luz = false; Esp.reiniciar();
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("contadorminas", "hud"), (g, delta) -> Hud.pintar(g));
    }

    static void jugador(Minecraft mc, boolean zoom) {
        if (zoom && fovNormal == 0) { fovNormal = mc.options.fov().get(); mc.options.fov().set(30); }
        else if (!zoom && fovNormal != 0) { mc.options.fov().set(fovNormal); fovNormal = 0; }
        var p = mc.player;
        if (on("Fullbright")) {
            var e = p.getEffect(MobEffects.NIGHT_VISION);
            if (e == null || e.getDuration() < 220)
                p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, false, false));
            luz = true;
        } else if (luz) { p.removeEffect(MobEffects.NIGHT_VISION); luz = false; }
        if (on("AutoSprint") && mc.options.keyUp.isDown() && !p.isShiftKeyDown() && !p.horizontalCollision
                && !p.isUsingItem() && p.getFoodData().getFoodLevel() > 6) p.setSprinting(true);
    }

    static String contador(Estado e) {
        if (e.presente || e.picado == 0 || e.zona.segundos == 0) return null;
        long pasado = (System.currentTimeMillis() - e.picado) / 1000;
        int total = e.zona.segundos > 0 ? e.zona.segundos : e.zona.aprendido;
        return total > 0 ? reloj(Math.max(0, total - pasado)) : "midiendo " + reloj(pasado);
    }

    static Iterable<BlockPos> bloquesDe(Zona z) {
        return BlockPos.betweenClosed(new BlockPos(z.x1, z.y1, z.z1), new BlockPos(z.x2, z.y2, z.z2));
    }

    static String id(BlockState st) { return BuiltInRegistries.BLOCK.getKey(st.getBlock()).toString(); }

    private void escanear(Minecraft mc) {
        for (Zona z : zonas) {
            if (!aqui(mc, z)) continue;
            int nuevos = 0;
            for (BlockPos m : bloquesDe(z)) {
                String clave = z.nombre + "@" + m.asLong();
                Estado e = estados.get(clave);
                if (mc.level.getChunkSource().getChunkNow(m.getX() >> 4, m.getZ() >> 4) == null) {
                    if (e != null) { e.presente = false; e.medible = false; }
                    continue;
                }
                BlockState st = mc.level.getBlockState(m);
                boolean hay = !st.isAir() && !z.ignorados.contains(id(st));
                if (hay && (e == null || !e.presente)) {
                    if (e == null) {
                        e = new Estado(); e.zona = z; e.pos = m.immutable();
                        estados.put(clave, e);
                    }
                    if (z.segundos == -1 && e.picado > 0 && e.medible) {
                        z.aprendido = (int) ((System.currentTimeMillis() - e.picado) / 1000);
                        guardar();
                    }
                    e.presente = true; e.picado = 0; nuevos++;
                } else if (!hay && e != null && e.presente) {
                    e.presente = false; e.medible = true; e.picado = System.currentTimeMillis();
                }
            }
            if (nuevos > 0) {
                avisar("Hay bloque en " + z.nombre + " (" + nuevos + ")");
                if (on("Sonido")) mc.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1f, 1f);
            }
        }
    }

    static void encima(GizmoProperties g, boolean tras) { if (tras) g.setAlwaysOnTop(); }

    static void dibujar(Minecraft mc) {
        boolean tras = on("Tras paredes");
        int n = 0;
        for (Estado e : estados.values()) {
            if (n > 200 || !aqui(mc, e.zona)) continue;
            String t = contador(e);
            if (!e.presente && t == null) continue;
            int color = e.presente ? 0xFF55FF55 : 0xFFFFFF55;
            encima(Gizmos.cuboid(e.pos, GizmoStyle.stroke(color)), tras);
            if (t != null && on("Contadores")) encima(Gizmos.billboardText(t, Vec3.atCenterOf(e.pos),
                    TextGizmo.Style.forColorAndCentered(color)), tras);
            n++;
        }
        for (Zona z : zonas) {
            if (aqui(mc, z)) encima(Gizmos.cuboid(AABB.encapsulatingFullBlocks(
                    new BlockPos(z.x1, z.y1, z.z1), new BlockPos(z.x2, z.y2, z.z2)), GizmoStyle.stroke(0x80FFFFFF)), tras);
        }
        if (paso > 0) {
            BlockPos m = mira(mc);
            if (m != null) Gizmos.cuboid(m, GizmoStyle.stroke(0xFFFFFFFF)).setAlwaysOnTop();
            BlockPos fin = paso == 1 ? p1 : (p2 != null ? p2 : m);
            if (p1 != null && fin != null) Gizmos.cuboid(AABB.encapsulatingFullBlocks(p1, fin),
                    GizmoStyle.stroke(0xFF55FFFF, 3f)).setAlwaysOnTop();
        }
    }

    // Alcance de 64 bloques; con Shift toma el hueco de al lado
    static BlockPos mira(Minecraft mc) {
        HitResult h = mc.player.pick(64, 1f, false);
        if (!(h instanceof BlockHitResult b) || h.getType() != HitResult.Type.BLOCK) return null;
        return mc.options.keyShift.isDown() ? b.getBlockPos().relative(b.getDirection()) : b.getBlockPos();
    }

    static void ignorarActual(Zona z) {
        var level = Minecraft.getInstance().level;
        for (BlockPos m : bloquesDe(z)) {
            BlockState st = level.getBlockState(m);
            if (!st.isAir() && !z.ignorados.contains(id(st))) z.ignorados.add(id(st));
        }
        estados.values().removeIf(e -> e.zona == z);
        guardar();
    }

    static void borrar(Zona z) {
        zonas.remove(z);
        estados.values().removeIf(e -> e.zona == z);
        guardar();
    }

    static String servidor(Minecraft mc) {
        return mc.getCurrentServer() == null ? "local" : mc.getCurrentServer().ip;
    }

    static boolean aqui(Minecraft mc, Zona z) {
        return z.servidor.equals(servidor(mc)) && z.dimension.equals(mc.level.dimension().identifier().toString());
    }

    static void avisar(String s) {
        var jugador = Minecraft.getInstance().player;
        if (jugador != null) jugador.displayClientMessage(Component.literal(s), true);
    }

    static String texto(BlockPos p) { return p.getX() + " " + p.getY() + " " + p.getZ(); }

    static String reloj(long s) { return String.format("%d:%02d", s / 60, s % 60); }

    static void cargar() {
        try {
            Path f = DIR.resolve("contadorminas.json");
            if (Files.exists(f)) {
                List<Zona> l = new Gson().fromJson(Files.readString(f), new TypeToken<List<Zona>>() {}.getType());
                if (l != null) zonas = l;
            }
            Path c = DIR.resolve("minasclient.json");
            if (Files.exists(c)) activos = new LinkedHashSet<>(Arrays.asList(
                    new Gson().fromJson(Files.readString(c), String[].class)));
        } catch (Exception e) { e.printStackTrace(); }
    }

    static void guardar() {
        try {
            Files.writeString(DIR.resolve("contadorminas.json"), new Gson().toJson(zonas));
            Files.writeString(DIR.resolve("minasclient.json"), new Gson().toJson(activos));
        } catch (Exception e) { e.printStackTrace(); }
    }
}
