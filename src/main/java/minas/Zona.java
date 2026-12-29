package minas;

import java.util.ArrayList;
import java.util.List;

public class Zona {
    public String nombre, servidor, dimension;
    public int x1, y1, z1, x2, y2, z2;
    public List<String> bloques = new ArrayList<>();
    public int segundos;   // 0 = solo avisar, -1 = auto
    public int aprendido;  // segundos medidos en modo auto
}
