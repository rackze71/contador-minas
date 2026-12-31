package minas;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static minas.MinasMod.*;

public class Minas {
    // Lo que suele quedar al picar cuenta como vacio
    static final Set<String> FONDO = Set.of("bedrock", "barrier", "stone", "cobblestone", "deepslate",
            "cobbled_deepslate", "netherrack", "end_stone");
    private static final DateTimeFormatter HORA =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    static String bloqueDe(Zona z, BlockState st) {
        if (st.isAir()) return "";
        var key = BuiltInRegistries.BLOCK.getKey(st.getBlock());
        String id = key.toString();
        return z.ignorados.contains(id) || !z.soloAire && FONDO.contains(key.getPath()) ? "" : id;
    }

    static int periodo(Zona z) { return z.segundos < 0 ? z.aprendido : z.segundos; }

    static boolean desdePico(Zona z) { return z.modo == 2 || z.modo == 0 && z.porPico; }

    // Segundos que faltan segun la hora de la PC; -1 si todavia no se sabe
    static long resta(Zona z, long ahora) {
        long p = periodo(z) * 1000L;
        if (p <= 0 || !z.exacta) return -1;
        long ms = desdePico(z) ? Math.max(0, z.ancla + p - ahora) : p - Math.floorMod(ahora - z.ancla, p);
        return (ms + 999) / 1000;
    }

    // Igual que resta, pero sin cuenta mientras el bloque sigue puesto en modo "pico"
    static long falta(Zona z, long ahora) {
        return desdePico(z) && z.bloques > 0 ? -1 : resta(z, ahora);
    }

    static String contador(Zona z, long ahora) {
        if (z.segundos == 0) return "sin contador";
        if (desdePico(z) && z.bloques > 0) return "listo (cuenta al picarlo)";
        String duda = z.segundos < 0 && !z.confirmado ? " ?" : "";
        long r = resta(z, ahora);
        if (r == 0 && z.cargadaDesde > 0 && z.bloques == 0 && ahora - z.ancla > periodo(z) * 1100L + 15000)
            return "vacia, hora desconocida";
        if (r == 0) return "ya debe estar" + duda;
        if (r > 0) return "en " + reloj(r) + "  (" + HORA.format(Instant.ofEpochMilli(ahora + r * 1000)) + ")" + duda;
        if (z.exacta || z.segundos < 0 && z.ancla > 0) return "midiendo " + reloj((ahora - z.ancla) / 1000);
        return "esperando que salga (N = salio)";
    }

    static boolean parecido(int a, int b) { return a >= 10 && b > 0 && Math.abs(a - b) <= Math.max(5, b / 20); }

    // Decide el tiempo y si va por ciclo o desde que se pica
    static void aprender(Zona z, int ciclo, int pico) {
        if (z.segundos > 0) { // tiempo puesto a mano: solo se elige el modo
            if (parecido(ciclo, z.segundos)) z.porPico = false;
            else if (parecido(pico, z.segundos)) z.porPico = true;
        } else if (z.segundos < 0) {
            boolean okCiclo = parecido(ciclo, z.medidaCiclo), okPico = parecido(pico, z.medidaPico);
            // un multiplo del ciclo confirmado es una vuelta sin picar: no cambia nada
            if (z.confirmado && !z.porPico && z.aprendido > 0 && ciclo > z.aprendido + 5) {
                int sobra = ciclo % z.aprendido;
                if (Math.min(sobra, z.aprendido - sobra) <= 5) return;
            }
            if (okPico && !okCiclo) z.porPico = true;
            else if (okCiclo && !okPico) z.porPico = false;
            if (okCiclo || okPico) {
                z.aprendido = z.porPico ? pico : ciclo;
                z.confirmado = true;
            } else if (!z.confirmado) { // primera medida: provisional, sale con "?"
                if (ciclo >= 10) { z.aprendido = ciclo; z.porPico = false; }
                else if (pico >= 10) { z.aprendido = pico; z.porPico = true; }
            }
        }
        if (ciclo >= 10) z.medidaCiclo = ciclo;
        if (pico >= 10) z.medidaPico = pico;
    }

    // La aparicion cae cerca de la hora esperada (margen por el lag del server)
    static boolean cerca(long pasado, long p) {
        long desfase = Math.floorMod(pasado, p);
        return Math.min(desfase, p - desfase) <= Math.max(10000, p / 10);
    }

    static void aparecio(Zona z, long t) {
        int ciclo = z.ultima > 0 ? Math.round((t - z.ultima) / 1000f) : 0;
        int pico = z.picadoEn > 0 ? Math.round((t - z.picadoEn) / 1000f) : 0;
        z.ultima = t;
        z.picadoEn = 0;
        boolean antesPico = desdePico(z);
        int antes = periodo(z);
        aprender(z, ciclo, pico);
        if (desdePico(z)) { // ahi el reloj parte de cuando se pica
            if (!antesPico) z.exacta = false;
            return;
        }
        long p = periodo(z) * 1000L;
        // Con la cuenta corriendo no se reinicia: solo se afina si cuadra
        if (antesPico || Math.abs(periodo(z) - antes) > 5 || !z.exacta || p <= 0 || cerca(t - z.ancla, p)) {
            z.ancla = t;
            z.exacta = true;
        }
    }

    static void picado(Zona z, long t) {
        z.picadoEn = t;
        if (desdePico(z)) { z.ancla = t; z.exacta = true; }
    }

    static void escanear(Minecraft mc) {
        long ahora = System.currentTimeMillis();
        boolean cambio = false;
        for (Zona z : zonas) {
            if (!aqui(mc, z) || !cargada(mc, z)) { z.olvidar(); continue; }
            List<Long> ahi = new ArrayList<>();
            for (BlockPos m : bloquesDe(z))
                if (!bloqueDe(z, mc.level.getBlockState(m)).isEmpty()) ahi.add(m.asLong());
            int avisos = observar(z, ahi, ahora);
            if (avisos > 0) sonar(mc, z, avisos);
            cambio |= z.cambiada;
        }
        if (cambio) guardar();
    }

    // Convierte lo que se ve en eventos; devuelve cuantos bloques hay que avisar
    static int observar(Zona z, List<Long> ahi, long ahora) {
        z.cambiada = false;
        if (z.cargadaDesde == 0) z.cargadaDesde = ahora;
        int habia = z.vistos.size(), hay = ahi.size(), nuevos = 0;
        for (long p : ahi) if (z.vistos.put(p, ahora) == null) nuevos++;
        z.vistos.values().removeIf(t -> ahora - t > 1500); // ignora parpadeos
        z.bloques = hay;
        if (ahora - z.cargadaDesde < 8000) return 0; // recien llegado: solo mirar
        if (nuevos > 0 && (habia == 0 || nuevos >= Math.max(3, hay / 2))) { aparecio(z, ahora); z.cambiada = true; }
        if (habia > 0 && z.vistos.isEmpty()) { picado(z, ahora - 1500); z.cambiada = true; }
        if (z.ancla == 0 && hay > 0) { z.ancla = ahora; z.cambiada = true; }
        if (!z.avisada && hay > 0) { z.avisada = true; return hay; }
        return nuevos;
    }

    // El bloque acaba de salir: pone en hora la mina mas cercana
    static void sincronizar(Minecraft mc) {
        Zona cerca = zonas.stream().filter(z -> aqui(mc, z))
                .min(Comparator.comparingDouble(z -> mc.player.blockPosition().distSqr(
                        new BlockPos((z.x1 + z.x2) / 2, (z.y1 + z.y2) / 2, (z.z1 + z.z2) / 2))))
                .orElse(null);
        if (cerca == null) return;
        cerca.ancla = System.currentTimeMillis();
        cerca.exacta = true;
        cerca.ultima = cerca.ancla;
        guardar();
        avisar("Reloj de " + cerca.nombre + " puesto en hora");
    }

    static void sonar(Minecraft mc, Zona z, int n) {
        avisar((z.sonido == 1 ? "§6★ " : "") + "Hay bloque en " + z.nombre + " (" + n + ")");
        if (!on("Sonido") || z.sonido == 2) return;
        if (z.sonido == 1) mc.player.playSound(SoundEvents.PLAYER_LEVELUP, 1f, 1f);
        else mc.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1f, 1f);
    }

    static void preaviso(Minecraft mc) {
        long ahora = System.currentTimeMillis();
        for (Zona z : zonas) {
            if (z.sonido != 1 || !aqui(mc, z)) continue;
            long r = falta(z, ahora);
            if (r > 0 && r <= 10 && z.previo > 10) {
                avisar("§6★ " + z.nombre + " en " + r + " s");
                if (on("Sonido")) mc.player.playSound(SoundEvents.NOTE_BLOCK_BELL.value(), 1f, 1f);
            }
            z.previo = r;
        }
    }

    static void encima(GizmoProperties g, boolean tras) { if (tras) g.setAlwaysOnTop(); }

    static void dibujar(Minecraft mc) {
        boolean tras = on("Tras paredes");
        long ahora = System.currentTimeMillis();
        Vec3 ojos = mc.player.getEyePosition().add(mc.player.getLookAngle());
        for (Zona z : zonas) {
            if (!aqui(mc, z)) continue;
            int color = z.sonido == 1 ? 0xFFFFD700 : 0xFF55FF55;
            AABB caja = AABB.encapsulatingFullBlocks(new BlockPos(z.x1, z.y1, z.z1), new BlockPos(z.x2, z.y2, z.z2));
            encima(Gizmos.cuboid(caja, GizmoStyle.stroke(z.bloques > 0 ? color : 0x80FFFFFF,
                    z.sonido == 1 ? 4f : 2f)), tras);
            if (on("Contadores")) encima(Gizmos.billboardText(z.nombre + "  " + contador(z, ahora),
                    new Vec3((caja.minX + caja.maxX) / 2, caja.maxY + 0.6, (caja.minZ + caja.maxZ) / 2),
                    TextGizmo.Style.forColorAndCentered(color)), tras);
            int n = 0;
            for (long p : z.vistos.keySet()) {
                if (n++ > 100) break;
                BlockPos b = BlockPos.of(p);
                encima(Gizmos.cuboid(b, GizmoStyle.stroke(color)), tras);
                if (on("Tracers")) Gizmos.line(ojos, Vec3.atCenterOf(b), color).setAlwaysOnTop();
            }
        }
    }

    static List<Hud.Fila> filas(Minecraft mc) {
        List<Hud.Fila> filas = new ArrayList<>();
        long ahora = System.currentTimeMillis();
        for (Zona z : zonas) {
            if (!aqui(mc, z)) continue;
            String estado = z.cargadaDesde == 0 ? "lejos" : z.bloques > 0 ? "HAY " + z.bloques : "vacia";
            int color = z.sonido == 1 ? 0xFFFFD700 : z.bloques > 0 ? 0xFF55FF55 : 0xFFFFFFFF;
            filas.add(new Hud.Fila((z.sonido == 1 ? "★ " : "") + z.nombre + "  " + estado, color, -1));
            long r = falta(z, ahora);
            float barra = r < 0 ? -1 : 1 - r / (float) periodo(z);
            filas.add(new Hud.Fila("  " + contador(z, ahora), 0xFFFFD166, barra));
        }
        return filas;
    }
}
