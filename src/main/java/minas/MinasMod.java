package minas;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public class MinasMod implements ClientModInitializer {
    static final Path ARCHIVO = FabricLoader.getInstance().getConfigDir().resolve("contadorminas.json");
    static List<Zona> zonas = new ArrayList<>();
    static BlockPos p1, p2;

    static class Estado {
        Zona zona; BlockPos pos; String bloque;
        boolean presente; long picado; boolean medible;
    }
    static final Map<String, Estado> estados = new LinkedHashMap<>();
    private int tick;

    @Override
    public void onInitializeClient() {
        cargar();
        KeyMapping menu = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Menu de minas", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, KeyMapping.Category.MISC));

        ClientCommandRegistrationCallback.EVENT.register((d, r) -> d.register(literal("mina")
                .then(literal("p1").executes(c -> { p1 = mirando(); avisar("Punto 1: " + texto(p1)); return 1; }))
                .then(literal("p2").executes(c -> { p2 = mirando(); avisar("Punto 2: " + texto(p2)); return 1; }))));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (menu.consumeClick()) mc.setScreen(new MenuMinas());
            if (mc.level == null || mc.player == null) return;
            if (++tick % 5 == 0) escanear(mc);
            if (tick % 10 == 0) resaltar(mc);
        });

        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> estados.clear());

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("contadorminas", "hud"), (g, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) return;
            int y = 6;
            for (Estado e : estados.values()) {
                if (!aqui(mc, e.zona)) continue;
                String info;
                int color;
                if (e.presente) { info = "DISPONIBLE"; color = 0xFF55FF55; }
                else if (e.picado == 0) continue;
                else {
                    long pasado = (System.currentTimeMillis() - e.picado) / 1000;
                    int total = e.zona.segundos > 0 ? e.zona.segundos : e.zona.aprendido;
                    if (e.zona.segundos == 0) continue;
                    if (total > 0) info = reloj(Math.max(0, total - pasado));
                    else info = "midiendo " + reloj(pasado);
                    color = 0xFFFFFF55;
                }
                g.drawString(mc.font, e.zona.nombre + " | " + e.bloque.replace("minecraft:", "")
                        + " [" + texto(e.pos) + "] " + info, 6, y, color);
                y += 10;
                if (y > g.guiHeight() - 40) break;
            }
        });
    }

    static String servidor(Minecraft mc) {
        return mc.getCurrentServer() == null ? "local" : mc.getCurrentServer().ip;
    }

    static boolean aqui(Minecraft mc, Zona z) {
        return z.servidor.equals(servidor(mc)) && z.dimension.equals(mc.level.dimension().identifier().toString());
    }

    private void escanear(Minecraft mc) {
        for (Zona z : zonas) {
            if (!aqui(mc, z)) continue;
            for (BlockPos mutable : BlockPos.betweenClosed(z.x1, z.y1, z.z1, z.x2, z.y2, z.z2)) {
                String clave = z.nombre + "@" + mutable.asLong();
                Estado e = estados.get(clave);
                if (!mc.level.hasChunk(mutable.getX() >> 4, mutable.getZ() >> 4)) {
                    if (e != null) { e.medible = false; e.presente = false; }
                    continue;
                }
                String id = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(mutable).getBlock()).toString();
                boolean hay = z.bloques.contains(id);
                if (e == null) {
                    if (!hay) continue;
                    e = new Estado();
                    e.zona = z; e.pos = mutable.immutable();
                    estados.put(clave, e);
                }
                if (hay && !e.presente) {
                    if (z.segundos == -1 && e.picado > 0 && e.medible) {
                        z.aprendido = (int) ((System.currentTimeMillis() - e.picado) / 1000);
                        guardar();
                    }
                    e.presente = true; e.picado = 0; e.bloque = id;
                    avisar("Bloque en " + z.nombre + " (" + texto(e.pos) + ")");
                    mc.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1f, 1f);
                } else if (!hay && e.presente) {
                    e.presente = false; e.picado = System.currentTimeMillis(); e.medible = true;
                }
            }
        }
    }

    // Particulas encima del bloque: no se ven a traves de paredes
    private void resaltar(Minecraft mc) {
        int n = 0;
        for (Estado e : estados.values()) {
            if (!e.presente || !aqui(mc, e.zona)) continue;
            mc.level.addParticle(ParticleTypes.END_ROD,
                    e.pos.getX() + 0.5, e.pos.getY() + 1.2, e.pos.getZ() + 0.5, 0, 0, 0);
            if (++n >= 40) break;
        }
    }

    static BlockPos mirando() {
        HitResult h = Minecraft.getInstance().hitResult;
        return h instanceof BlockHitResult b && h.getType() == HitResult.Type.BLOCK ? b.getBlockPos() : null;
    }

    static void avisar(String s) {
        var jugador = Minecraft.getInstance().player;
        if (jugador != null) jugador.displayClientMessage(Component.literal(s), true);
    }

    static String texto(BlockPos p) {
        return p == null ? "sin marcar" : p.getX() + " " + p.getY() + " " + p.getZ();
    }

    static String reloj(long s) { return String.format("%d:%02d", s / 60, s % 60); }

    static void cargar() {
        try {
            if (Files.exists(ARCHIVO)) {
                List<Zona> l = new Gson().fromJson(Files.readString(ARCHIVO), new TypeToken<List<Zona>>() {}.getType());
                if (l != null) zonas = l;
            }
        } catch (Exception e) { e.printStackTrace(); }
    }

    static void guardar() {
        try { Files.writeString(ARCHIVO, new Gson().toJson(zonas)); }
        catch (Exception e) { e.printStackTrace(); }
    }
}
