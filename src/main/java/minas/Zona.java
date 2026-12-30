package minas;

import java.util.*;

public class Zona {
    public String nombre, servidor, dimension;
    public int x1, y1, z1, x2, y2, z2;
    public List<String> ignorados = new ArrayList<>();
    public int segundos = -1;      // 0 = solo avisar, -1 = auto
    public int aprendido, sonido;  // sonido: 0 normal, 1 importante, 2 mudo
    public Map<Long, Long> anclas = new HashMap<>(); // bloque -> ultima aparicion (se guarda)

    transient Set<Long> presentes = new HashSet<>(), exactas = new HashSet<>();
    transient Map<Long, Long> falta = new HashMap<>();
    transient boolean continuo;
    transient long previo;

    void olvidar() {
        continuo = false;
        presentes.clear(); exactas.clear(); falta.clear();
    }
}
