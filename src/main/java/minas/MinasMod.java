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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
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
    static final EquipmentSlot[] ARMADURA = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    static class Config {
        Set<String> activos = new LinkedHashSet<>(List.of("Tras paredes", "Info", "Armadura", "Modulos", "Contadores",
                "Sonido", "Teclas", "Efectos", "Contador PvP", "Alertas", "Puntos", "Punto muerte",
                "Diamante", "Esmeralda", "Oro", "Hierro", "Redstone", "Lapis", "Cobre", "Debris"));
        Map<String, int[]> hud = new HashMap<>();
        Map<String, Integer> ajustes = new HashMap<>();
    }
    static Config cfg = new Config();
    static List<Zona> zonas = new ArrayList<>();
    static int paso, fovNormal;
    static boolean luz, muerto;
    static BlockPos p1, p2;
    static String alerta;
    private static Object mundo;
    private int tick;

    static int ajuste(String k, int def) { return cfg.ajustes.getOrDefault(k, def); }

    static boolean on(String m) { return cfg.activos.contains(m); }

    static void cambiar(String m) {
        if (!cfg.activos.remove(m)) cfg.activos.add(m);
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
        if (cfg.activos.add("v4")) cfg.activos.addAll(List.of("Brujula", "Mirando", "Velocidad", "Picados", "Huecos"));
        if (cfg.activos.add("v8")) cfg.activos.addAll(List.of("Zoom", "CPS", "Reloj"));
        KeyMapping menu = tecla("menu", GLFW.GLFW_KEY_RIGHT_SHIFT);
        KeyMapping ok = tecla("confirmar", GLFW.GLFW_KEY_ENTER);
        KeyMapping cancelar = tecla("cancelar", GLFW.GLFW_KEY_BACKSPACE);
        KeyMapping esp = tecla("blockesp", GLFW.GLFW_KEY_X);
        KeyMapping zoom = tecla("zoom", GLFW.GLFW_KEY_C);
        KeyMapping punto = tecla("punto", GLFW.GLFW_KEY_B);
        KeyMapping crono = tecla("cronometro", GLFW.GLFW_KEY_V);
        KeyMapping salio = tecla("salio ahora", GLFW.GLFW_KEY_N);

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
            boolean enter = false, borrar = false, marca = false;
            while (ok.consumeClick()) enter = true;
            while (cancelar.consumeClick()) borrar = true;
            while (punto.consumeClick()) marca = true;
            while (crono.consumeClick()) Extras.crono(mc.options.keyShift.isDown());
            if (mc.level == null || mc.player == null) return;
            if (mc.level != mundo) { mundo = mc.level; zonas.forEach(Zona::olvidar); Esp.reiniciar(); }
            if (marca) marcar(mc);
            while (salio.consumeClick()) Minas.sincronizar(mc);
            if (borrar) paso = 0;
            if (enter && paso == 1 && p1 != null) paso = 2;
            else if (enter && paso == 2 && p2 != null) { paso = 0; abrirNueva(mc); }
            jugador(mc, zoom.isDown());
            Extras.tick(mc);
            if (++tick % 4 == 0) Minas.escanear(mc);
            if (tick % 20 == 0) Minas.preaviso(mc);
            if (on("BlockESP")) Esp.tick(mc);
        });

        ClientTickEvents.END_WORLD_TICK.register(world -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            try {
                Minas.dibujar(mc);
                Extras.dibujar(mc);
                dibujarMarcas(mc);
                if (on("BlockESP")) Esp.dibujar();
            } catch (IllegalStateException e) {
                avisar("Error al dibujar: " + e.getMessage());
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> {
            zonas.forEach(Zona::olvidar); mundo = null; paso = 0; luz = false; alerta = null; Esp.reiniciar(); guardar();
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("contadorminas", "hud"), (g, delta) -> Hud.pintar(g));
    }

    static void jugador(Minecraft mc, boolean zoom) {
        var p = mc.player;
        if (zoom && on("Zoom") && fovNormal == 0) { fovNormal = mc.options.fov().get(); mc.options.fov().set(ajuste("zoom", 30)); }
        else if (!zoom && fovNormal != 0) { mc.options.fov().set(fovNormal); fovNormal = 0; }
        if (on("Fullbright")) {
            var e = p.getEffect(MobEffects.NIGHT_VISION);
            if (e == null || e.getDuration() < 220)
                p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, false, false));
            luz = true;
        } else if (luz) { p.removeEffect(MobEffects.NIGHT_VISION); luz = false; }
        if (on("AutoSprint") && mc.options.keyUp.isDown() && !p.isShiftKeyDown() && !p.horizontalCollision
                && !p.isUsingItem() && p.getFoodData().getFoodLevel() > 6) p.setSprinting(true);
        if (on("AutoTool") && mc.options.keyAttack.isDown() && mc.hitResult instanceof BlockHitResult h
                && h.getType() == HitResult.Type.BLOCK) {
            BlockState st = mc.level.getBlockState(h.getBlockPos());
            var inv = p.getInventory();
            int mejor = inv.getSelectedSlot();
            for (int i = 0; i < 9; i++)
                if (inv.getItem(i).getDestroySpeed(st) > inv.getItem(mejor).getDestroySpeed(st)) mejor = i;
            inv.setSelectedSlot(mejor);
        }
        if (!p.isDeadOrDying()) muerto = false;
        else if (!muerto) {
            muerto = true;
            if (on("Punto muerte")) {
                String pre = claveAqui(mc) + "Muerte|";
                cfg.activos.removeIf(s -> s.startsWith(pre));
                cfg.activos.add(pre + p.blockPosition().asLong());
                guardar();
            }
        }
        String antes = alerta;
        alerta = on("Alertas") ? peligro(mc) : null;
        if (alerta != null && antes == null) p.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 1f, 1f);
    }

    static String peligro(Minecraft mc) {
        float vida = mc.player.getHealth();
        if (vida > 0 && vida <= ajuste("vida", 8)) return "¡VIDA BAJA!";
        for (EquipmentSlot s : ARMADURA) {
            ItemStack it = mc.player.getItemBySlot(s);
            if (it.isDamageableItem() && it.getDamageValue() > it.getMaxDamage() * 0.9) return "¡ARMADURA POR ROMPERSE!";
        }
        return null;
    }

    static String claveAqui(Minecraft mc) { return "wp:" + servidor(mc) + "|" + mc.level.dimension().identifier() + "|"; }

    static List<String> puntos(Minecraft mc) {
        String pre = claveAqui(mc);
        return cfg.activos.stream().filter(s -> s.startsWith(pre)).toList();
    }

    static String nombrePunto(String s) { return s.split("\\|")[2]; }

    static BlockPos posPunto(String s) { return BlockPos.of(Long.parseLong(s.substring(s.lastIndexOf('|') + 1))); }

    // Marca donde estas; si ya hay un punto ahi, lo borra
    static void marcar(Minecraft mc) {
        BlockPos yo = mc.player.blockPosition();
        for (String s : puntos(mc)) {
            if (posPunto(s).distSqr(yo) < 9) { cfg.activos.remove(s); guardar(); avisar("Punto borrado"); return; }
        }
        int n = puntos(mc).size() + 1;
        cfg.activos.add(claveAqui(mc) + "Punto " + n + "|" + yo.asLong());
        guardar();
        avisar("Punto " + n + " guardado");
    }

    static Iterable<BlockPos> bloquesDe(Zona z) {
        return BlockPos.betweenClosed(new BlockPos(z.x1, z.y1, z.z1), new BlockPos(z.x2, z.y2, z.z2));
    }

    static String id(BlockState st) { return BuiltInRegistries.BLOCK.getKey(st.getBlock()).toString(); }

    static boolean cargada(Minecraft mc, Zona z) {
        for (int cx = Math.min(z.x1, z.x2) >> 4; cx <= Math.max(z.x1, z.x2) >> 4; cx++)
            for (int cz = Math.min(z.z1, z.z2) >> 4; cz <= Math.max(z.z1, z.z2) >> 4; cz++)
                if (mc.level.getChunkSource().getChunkNow(cx, cz) == null) return false;
        return true;
    }

    static void dibujarMarcas(Minecraft mc) {
        if (on("Puntos")) for (String s : puntos(mc)) {
            BlockPos b = posPunto(s);
            double d = Math.sqrt(b.distSqr(mc.player.blockPosition()));
            int color = nombrePunto(s).equals("Muerte") ? 0xFFFF5555 : 0xFFFF55FF;
            Gizmos.cuboid(b, GizmoStyle.stroke(color)).setAlwaysOnTop();
            Gizmos.billboardText(nombrePunto(s) + " " + (int) d + "m", Vec3.atCenterOf(b).add(0, 1, 0),
                    TextGizmo.Style.forColorAndCentered(color).withScale((float) Math.max(0.4, d * 0.025))).setAlwaysOnTop();
        }
        if (paso > 0) {
            BlockPos m = mira(mc);
            if (m != null) Gizmos.cuboid(m, GizmoStyle.stroke(0xFFFFFFFF)).setAlwaysOnTop();
            BlockPos fin = paso == 1 ? p1 : (p2 != null ? p2 : m);
            if (p1 != null && fin != null) Gizmos.cuboid(AABB.encapsulatingFullBlocks(p1, fin),
                    GizmoStyle.stroke(0xFF55FFFF, 3f)).setAlwaysOnTop();
        }
    }

    static BlockPos mira(Minecraft mc) {
        HitResult h = mc.player.pick(64, 1f, false);
        if (!(h instanceof BlockHitResult b) || h.getType() != HitResult.Type.BLOCK) return null;
        return mc.options.keyShift.isDown() ? b.getBlockPos().relative(b.getDirection()) : b.getBlockPos();
    }

    static void ignorarActual(Zona z) {
        var level = Minecraft.getInstance().level;
        for (BlockPos pos : bloquesDe(z)) {
            String bloque = Minas.bloqueDe(z, level.getBlockState(pos));
            if (!bloque.isEmpty() && !z.ignorados.contains(bloque)) z.ignorados.add(bloque);
        }
        z.olvidar();
        guardar();
    }

    static void abrirNueva(Minecraft mc) {
        long volumen = (long) (Math.abs(p1.getX() - p2.getX()) + 1) * (Math.abs(p1.getY() - p2.getY()) + 1)
                * (Math.abs(p1.getZ() - p2.getZ()) + 1);
        if (volumen > 50000) { avisar("Area demasiado grande (max 50000)"); return; }
        Zona z = new Zona();
        z.nombre = libre();
        z.servidor = servidor(mc);
        z.dimension = mc.level.dimension().identifier().toString();
        z.x1 = p1.getX(); z.y1 = p1.getY(); z.z1 = p1.getZ();
        z.x2 = p2.getX(); z.y2 = p2.getY(); z.z2 = p2.getZ();
        mc.setScreen(new MenuMinas.Ficha(z, true));
    }

    static void borrar(Zona z) { zonas.remove(z); guardar(); }

    static String libre() {
        for (int n = 1; ; n++) {
            String s = "Mina " + n;
            if (zonas.stream().noneMatch(z -> z.nombre.equals(s))) return s;
        }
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
            Path c = DIR.resolve("minasclient2.json");
            if (Files.exists(c)) {
                Config leida = new Gson().fromJson(Files.readString(c), Config.class);
                if (leida != null) cfg = leida;
            }
        } catch (Exception e) { e.printStackTrace(); }
    }

    static void guardar() {
        try {
            Files.writeString(DIR.resolve("contadorminas.json"), new Gson().toJson(zonas));
            Files.writeString(DIR.resolve("minasclient2.json"), new Gson().toJson(cfg));
        } catch (Exception e) { e.printStackTrace(); }
    }
}
