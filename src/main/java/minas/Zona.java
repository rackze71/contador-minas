package minas;

import java.util.*;

public class Zona {
    public String nombre, servidor, dimension;
    public int x1, y1, z1, x2, y2, z2;
    public List<String> ignorados = new ArrayList<>();
    public int segundos = -1;  // -1 auto, 0 sin tiempo, >0 fijo
    public int sonido;         // 0 normal, 1 importante, 2 mudo
    public int modo;           // 0 auto, 1 desde que aparece, 2 desde que se pica
    public boolean soloAire;
    public Map<Long, Punto> puntos = new HashMap<>();
    public Map<String, List<Integer>> ciclo = new HashMap<>(), respawn = new HashMap<>();
    public List<Integer> oleadas = new ArrayList<>();
    public long oleada;

    transient long cargadaDesde, previo;
    transient boolean oleadaExacta, avisada;

    public static class Punto {
        String bloque;
        long aparecio, picado;
        boolean disponible, exacto;            // exacto: se vio cuando aparecio
        transient String estado, nuevo;        // "" vacio, null sin mirar
        transient long desde;
        transient boolean seguidoA, seguidoP;  // mirado sin cortes desde el evento
    }

    void olvidar() {
        cargadaDesde = 0; previo = 0; oleadaExacta = false; avisada = false;
        for (Punto p : puntos.values()) {
            p.estado = null; p.nuevo = null; p.seguidoA = false; p.seguidoP = false;
        }
    }
}
