package minas;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public class Esp {
    static final String[][] MENAS = {
            {"Diamante", "diamond", "00FFFF"}, {"Esmeralda", "emerald", "00FF00"}, {"Oro", "gold", "FFFF00"},
            {"Hierro", "iron", "FFFFFF"}, {"Redstone", "redstone", "FF0000"}, {"Lapis", "lapis", "2050FF"},
            {"Cobre", "copper", "FF8000"}, {"Carbon", "coal", "808080"}, {"Debris", "ancient_debris", "A040FF"}};
    static final int MAXIMO = 1500;
    static int rango = 4; // en chunks

    record Linea(Vec3 a, Vec3 b, int color) {}

    private static final Map<Block, Integer> colores = new IdentityHashMap<>();
    private static final Deque<int[]> cola = new ArrayDeque<>();
    private static Map<BlockPos, Integer> pasada = new HashMap<>();
    private static Set<Linea> lineas = new HashSet<>();

    static void reiniciar() {
        colores.clear(); cola.clear(); pasada = new HashMap<>(); lineas = new HashSet<>();
    }

    private static int color(BlockState s) {
        return colores.computeIfAbsent(s.getBlock(), b -> {
            var id = BuiltInRegistries.BLOCK.getKey(b);
            if (MinasMod.on("id:" + id)) return 0xFFFF55FF;
            String p = id.getPath();
            for (String[] m : MENAS) {
                if (MinasMod.on(m[0]) && (p.equals(m[1]) || p.endsWith(m[1] + "_ore") || p.equals(m[1] + "_block")))
                    return 0xFF000000 | Integer.parseInt(m[2], 16);
            }
            return 0;
        });
    }

    // Revisa 4 chunks por tick para no bajar los FPS
    static void tick(Minecraft mc) {
        if (cola.isEmpty()) {
            armar(mc.player.blockPosition());
            rango = MinasMod.ajuste("rango", 4);
            int cx = mc.player.getBlockX() >> 4, cz = mc.player.getBlockZ() >> 4;
            for (int x = -rango; x <= rango; x++)
                for (int z = -rango; z <= rango; z++) cola.add(new int[]{cx + x, cz + z});
        }
        for (int i = 0; i < 4 && !cola.isEmpty(); i++) {
            int[] c = cola.poll();
            escanear(mc, c[0], c[1]);
        }
    }

    private static void escanear(Minecraft mc, int cx, int cz) {
        LevelChunk chunk = mc.level.getChunkSource().getChunkNow(cx, cz);
        if (chunk == null) return;
        var secciones = chunk.getSections();
        for (int i = 0; i < secciones.length; i++) {
            var s = secciones[i];
            if (s.hasOnlyAir() || !s.maybeHas(b -> color(b) != 0)) continue;
            int y0 = chunk.getSectionYFromSectionIndex(i) << 4;
            for (int x = 0; x < 16; x++)
                for (int y = 0; y < 16; y++)
                    for (int z = 0; z < 16; z++) {
                        int c = color(s.getBlockState(x, y, z));
                        if (c != 0) pasada.put(new BlockPos((cx << 4) + x, y0 + y, (cz << 4) + z), c);
                    }
        }
    }

    private static void armar(BlockPos yo) {
        Map<BlockPos, Integer> cerca = new HashMap<>();
        pasada.entrySet().stream()
                .sorted(Comparator.comparingDouble(e -> e.getKey().distSqr(yo)))
                .limit(MAXIMO)
                .forEach(e -> cerca.put(e.getKey(), e.getValue()));
        Set<Linea> nuevas = new HashSet<>();
        cerca.forEach((p, c) -> bordes(p, c, cerca, nuevas));
        lineas = nuevas;
        pasada = new HashMap<>();
    }

    // Une bloques vecinos del mismo color: solo dibuja el contorno
    private static void bordes(BlockPos p, int color, Map<BlockPos, Integer> m, Set<Linea> out) {
        for (int eje = 0; eje < 3; eje++) {
            int a = (eje + 1) % 3, b = (eje + 2) % 3;
            for (int i = 0; i < 4; i++) {
                int da = i % 2 == 0 ? -1 : 1, db = i < 2 ? -1 : 1;
                boolean u = igual(m, mover(p, a, da, b, 0), color), v = igual(m, mover(p, a, 0, b, db), color);
                if (!u && !v || u && v && !igual(m, mover(p, a, da, b, db), color)) {
                    BlockPos ini = mover(p, a, da > 0 ? 1 : 0, b, db > 0 ? 1 : 0);
                    out.add(new Linea(Vec3.atLowerCornerOf(ini), Vec3.atLowerCornerOf(mover(ini, eje, 1, b, 0)), color));
                }
            }
        }
    }

    private static boolean igual(Map<BlockPos, Integer> m, BlockPos p, int color) {
        Integer c = m.get(p);
        return c != null && c == color;
    }

    private static BlockPos mover(BlockPos p, int a, int da, int b, int db) {
        int[] c = {p.getX(), p.getY(), p.getZ()};
        c[a] += da;
        c[b] += db;
        return new BlockPos(c[0], c[1], c[2]);
    }

    static void dibujar() {
        boolean tras = MinasMod.on("Tras paredes");
        for (Linea l : lineas) {
            var g = Gizmos.line(l.a(), l.b(), l.color(), MinasMod.ajuste("grosor", 2));
            if (tras) g.setAlwaysOnTop();
        }
    }
}
