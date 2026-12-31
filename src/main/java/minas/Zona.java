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
    // El reloj usa la hora de la PC y se guarda: salir no lo cambia
    public long ancla;         // momento en que salio (o se pico)
    public boolean exacta;     // se vio ese momento o lo puso el usuario
    public int aprendido;      // segundos medidos
    public boolean confirmado; // dos medidas iguales
    public boolean porPico;    // lo que detecto el modo auto
    public int medidaCiclo, medidaPico;

    transient Map<Long, Long> vistos = new HashMap<>();
    transient long cargadaDesde, ultima, picadoEn, previo;
    transient int bloques;
    transient boolean avisada, cambiada;

    void olvidar() { // nunca toca el reloj
        vistos.clear();
        cargadaDesde = 0; ultima = 0; picadoEn = 0; bloques = 0; avisada = false;
    }
}
