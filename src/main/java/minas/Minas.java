package minas;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

import static minas.MinasMod.*;

public class Minas {
    // Lo que suele quedar al picar cuenta como vacio
    static final Set<String> FONDO = Set.of("bedrock", "barrier", "stone", "cobblestone", "deepslate",
            "cobbled_deepslate", "netherrack", "end_stone");

    record Estado(String texto, long resta, float barra, int color) {}

    static String bloqueDe(Zona z, BlockState st) {
        if (st.isAir()) return "";
        var key = BuiltInRegistries.BLOCK.getKey(st.getBlock());
        String id = key.toString();
        return z.ignorados.contains(id) || !z.soloAire && FONDO.contains(key.getPath()) ? "" : id;
    }

    static void escanear(Minecraft mc) {
        long ahora = System.currentTimeMillis();
        boolean cambio = false;
        for (Zona z : zonas) {
            if (!aqui(mc, z) || !cargada(mc, z)) { z.olvidar(); continue; }
            if (z.cargadaDesde == 0) z.cargadaDesde = ahora;
            boolean asentando = ahora - z.cargadaDesde < 3000; // el server puede tardar en mandar bloques
            int nuevos = 0;
            for (BlockPos m : bloquesDe(z)) {
                String id = bloqueDe(z, mc.level.getBlockState(m));
                boolean hay = !id.isEmpty();
                Zona.Punto p = z.puntos.get(m.asLong());
                if (p == null) {
                    if (!hay) continue;
                    p = new Zona.Punto();
                    if (!asentando) p.estado = "";
                    z.puntos.put(m.asLong(), p);
                }
                if (asentando || p.estado == null) { // primera mirada: no es un evento
                    if (hay != p.disponible) p.picado = 0;
                    p.disponible = hay;
                    p.estado = id;
                    p.nuevo = null;
                    if (hay) {
                        p.bloque = id;
                        if (p.aparecio == 0) p.aparecio = ahora;
                    }
                    continue;
                }
                if (id.equals(p.estado)) { p.nuevo = null; continue; }
                if (!id.equals(p.nuevo)) { p.nuevo = id; p.desde = ahora; continue; }
                if (ahora - p.desde < 1000) continue; // ignora parpadeos
                p.estado = id;
                p.nuevo = null;
                p.disponible = hay;
                cambio = true;
                if (hay) {
                    if (p.seguidoA) muestra(z.ciclo, id, p.desde - p.aparecio);
                    if (p.seguidoP) muestra(z.respawn, id, p.desde - p.picado);
                    p.bloque = id;
                    p.aparecio = p.desde;
                    p.picado = 0;
                    p.exacto = true;
                    p.seguidoA = true;
                    p.seguidoP = false;
                    nuevos++;
                } else {
                    p.picado = p.desde;
                    p.seguidoP = true;
                }
            }
            if (nuevos >= 3) { // se reinicio la mina entera
                if (z.oleadaExacta) agregar(z.oleadas, ahora - z.oleada);
                z.oleada = ahora;
                z.oleadaExacta = true;
            }
            if (nuevos > 0) sonar(mc, z, nuevos);
            if (!asentando && !z.avisada) {
                z.avisada = true;
                int n = (int) z.puntos.values().stream().filter(q -> q.disponible).count();
                if (n > 0 && nuevos == 0) sonar(mc, z, n);
            }
        }
        if (cambio) guardar();
    }

    static void agregar(List<Integer> l, long ms) {
        int s = Math.round(ms / 1000f);
        if (s < 3 || s > 86400) return;
        l.add(s);
        if (l.size() > 7) l.remove(0);
    }

    static void muestra(Map<String, List<Integer>> m, String id, long ms) {
        agregar(m.computeIfAbsent(id, k -> new ArrayList<>()), ms);
        agregar(m.computeIfAbsent("*", k -> new ArrayList<>()), ms);
    }

    // La mediana evita que una medida rara dane el tiempo
    static int mediana(List<Integer> l) {
        return l.isEmpty() ? 0 : l.stream().sorted().toList().get(l.size() / 2);
    }

    static double dispersion(List<Integer> l) {
        return l.size() < 2 ? 0.5 : (Collections.max(l) - Collections.min(l)) / (double) mediana(l);
    }

    // {segundos, 1 si se cuenta desde que se pica}
    static int[] periodo(Zona z, String bloque) {
        if (z.segundos >= 0) return new int[]{z.segundos, z.modo == 1 ? 0 : 1};
        String k = bloque == null ? "*" : bloque;
        List<Integer> c = z.ciclo.getOrDefault(k, z.ciclo.getOrDefault("*", List.of()));
        List<Integer> r = z.respawn.getOrDefault(k, z.respawn.getOrDefault("*", List.of()));
        boolean pico = z.modo == 2 || z.modo == 0 && !r.isEmpty() && (c.isEmpty() || dispersion(r) < dispersion(c));
        return new int[]{mediana(pico ? r : c), pico ? 1 : 0};
    }

    static Estado estado(Zona z, Zona.Punto p, long ahora) {
        int[] per = periodo(z, p.bloque);
        int total = per[0];
        if (p.disponible) return new Estado("LISTO " + reloj((ahora - p.aparecio) / 1000), -1, -1,
                z.sonido == 1 ? 0xFFFFD700 : 0xFF55FF55);
        long base = per[1] == 1 ? p.picado : p.exacto ? p.aparecio : 0;
        if (total <= 0 || base == 0) {
            String t = z.segundos == 0 ? "vacio"
                    : p.picado > 0 ? "midiendo " + reloj((ahora - p.picado) / 1000) : "vacio, sin datos";
            return new Estado(t, -1, -1, 0xFFFF8800);
        }
        long pasado = (ahora - base) / 1000, resta = total - pasado;
        String pre = "";
        if (resta <= 0) {
            if (per[1] == 1 || resta > -10) return new Estado("ya toca", 0, 1, 0xFFFF8800);
            resta = total - pasado % total;
            pre = "~";
        }
        return new Estado(pre + reloj(resta), resta, 1 - resta / (float) total, 0xFFFFD166);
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
            long min = z.puntos.values().stream().filter(p -> p.bloque != null && !p.disponible)
                    .mapToLong(p -> estado(z, p, ahora).resta()).filter(r -> r > 0).min().orElse(Long.MAX_VALUE);
            if (min <= 10 && z.previo > 10) {
                avisar("§6★ " + z.nombre + " en " + min + " s");
                if (on("Sonido")) mc.player.playSound(SoundEvents.NOTE_BLOCK_BELL.value(), 1f, 1f);
            }
            z.previo = min;
        }
    }

    static void encima(GizmoProperties g, boolean tras) { if (tras) g.setAlwaysOnTop(); }

    static void dibujar(Minecraft mc) {
        boolean tras = on("Tras paredes");
        long ahora = System.currentTimeMillis();
        Vec3 ojos = mc.player.getEyePosition().add(mc.player.getLookAngle());
        for (Zona z : zonas) {
            if (!aqui(mc, z)) continue;
            encima(Gizmos.cuboid(AABB.encapsulatingFullBlocks(new BlockPos(z.x1, z.y1, z.z1),
                    new BlockPos(z.x2, z.y2, z.z2)), GizmoStyle.stroke(0x80FFFFFF)), tras);
            int n = 0;
            for (var e : z.puntos.entrySet()) {
                Zona.Punto p = e.getValue();
                if (p.bloque == null || n++ > 100) continue;
                BlockPos b = BlockPos.of(e.getKey());
                Estado s = estado(z, p, ahora);
                encima(Gizmos.cuboid(b, GizmoStyle.stroke(s.color(), z.sonido == 1 ? 4f : 2f)), tras);
                if (on("Contadores")) encima(Gizmos.billboardText(s.texto(), Vec3.atCenterOf(b),
                        TextGizmo.Style.forColorAndCentered(s.color())), tras);
                if (p.disponible && on("Tracers")) Gizmos.line(ojos, Vec3.atCenterOf(b), s.color()).setAlwaysOnTop();
            }
        }
    }

    private static long orden(Zona z, Zona.Punto p, long ahora) {
        if (p.disponible) return -1;
        long r = estado(z, p, ahora).resta();
        return r < 0 ? Long.MAX_VALUE : r;
    }

    static List<Hud.Fila> filas(Minecraft mc) {
        List<Hud.Fila> filas = new ArrayList<>();
        long ahora = System.currentTimeMillis();
        for (Zona z : zonas) {
            if (!aqui(mc, z)) continue;
            long listos = z.puntos.values().stream().filter(p -> p.disponible).count();
            long todos = z.puntos.values().stream().filter(p -> p.bloque != null).count();
            int[] per = periodo(z, "*");
            String cab = (z.sonido == 1 ? "★ " : "") + z.nombre + "  " + listos + "/" + todos
                    + (per[0] > 0 ? "  " + reloj(per[0]) + (per[1] == 1 ? " desde pico" : " ciclo") : "")
                    + (z.cargadaDesde == 0 ? "  (lejos)" : "");
            filas.add(new Hud.Fila(cab, z.sonido == 1 ? 0xFFFFD700 : 0xFFFFFFFF, -1));
            int reinicio = mediana(z.oleadas);
            if (reinicio > 0) filas.add(new Hud.Fila("Reinicio de mina en "
                    + reloj(reinicio - (ahora - z.oleada) / 1000 % reinicio), 0xFF55FFFF, -1));
            z.puntos.entrySet().stream()
                    .filter(e -> e.getValue().bloque != null)
                    .sorted(Comparator.comparingLong(e -> orden(z, e.getValue(), ahora)))
                    .limit(4)
                    .forEach(e -> {
                        Estado s = estado(z, e.getValue(), ahora);
                        filas.add(new Hud.Fila(e.getValue().bloque.replace("minecraft:", "") + " "
                                + texto(BlockPos.of(e.getKey())) + "  " + s.texto(), s.color(), s.barra()));
                    });
        }
        return filas;
    }
}
