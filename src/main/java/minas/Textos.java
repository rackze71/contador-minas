package minas;

import java.util.*;

public class Textos {
    record Ajuste(String modulo, String clave, String nombre, int def, int min, int max, int paso, String[] opciones) {}

    static final String[] LIBROS = {"mending", "unbreaking", "efficiency", "fortune", "silk_touch", "sharpness",
            "protection", "looting", "fire_aspect", "power", "infinity", "feather_falling"};
    static final String[] SI_NO = {"no", "si"};
    static final int[] COLORES = {0xFF00E5FF, 0xFF55FF55, 0xFFFF55FF, 0xFFFFD700, 0xFFFF5555, 0xFFFFFFFF};
    static final List<Ajuste> AJUSTES = List.of(
            new Ajuste("BlockESP", "rango", "Rango (chunks)", 4, 2, 8, 2, null),
            new Ajuste("BlockESP", "grosor", "Grosor", 2, 1, 5, 1, null),
            new Ajuste("Zoom", "zoom", "Vision del zoom", 30, 30, 60, 5, null),
            new Ajuste("Alertas", "vida", "Vida (medios corazones)", 8, 2, 16, 2, null),
            new Ajuste("Info", "color", "Color", 0, 0, 5, 1, new String[]{"cian", "verde", "rosa", "oro", "rojo", "blanco"}),
            new Ajuste("Info", "fondo", "Fondo del HUD", 160, 0, 240, 40, null),
            new Ajuste("AntiAFK", "afkSeg", "Segundos quieto", 60, 10, 600, 10, null),
            new Ajuste("AntiAFK", "afkGiro", "Giro (mayor = circulo chico)", 6, 3, 20, 1, null),
            new Ajuste("AutoComer", "hambre", "Comer con hambre en", 14, 2, 18, 2, null),
            new Ajuste("AutoTrade", "tradeT", "Ticks entre clics", 4, 2, 20, 2, null),
            new Ajuste("Librero", "libro", "Libro buscado", 0, 0, 11, 1, LIBROS),
            new Ajuste("Librero", "maximo", "Solo nivel maximo", 1, 0, 1, 1, SI_NO),
            new Ajuste("AvisoHerramienta", "usos", "Avisar con usos", 30, 5, 100, 5, null));

    static final Map<String, String> DESC = new HashMap<>();
    static {
        for (String s : ("BlockESP=Marca minerales cercanos (tecla X);Tras paredes=Las marcas se ven a traves de bloques;"
                + "Fullbright=Vision nocturna;Tracers=Lineas a los bloques de tus minas;Contadores=Tiempo sobre cada mina;"
                + "ItemESP=Marca objetos tirados;Sin lluvia=Quita la lluvia;Sin temblor=Sin sacudida al recibir dano;"
                + "AutoSprint=Corre al avanzar;AutoTool=Elige la mejor herramienta;AutoRespawn=Reaparece solo;"
                + "Puntos=Puntos guardados (tecla B);Punto muerte=Guarda donde moriste;Sonido=Avisos sonoros;"
                + "AntiAFK=Camina en circulo si estas quieto;Zoom=Acerca la vista (tecla C);"
                + "AutoTrade=Elige un trueque una vez y lo repite;Librero=Mira el atril junto al aldeano y activalo;"
                + "AutoComer=Come cuando tienes hambre;AutoCaminar=Avanza solo;AutoPesca=Recoge y vuelve a lanzar;"
                + "Recargar=Repone el stack de tu mano;AvisoHerramienta=Avisa si se va a romper;"
                + "Botin=Cuenta tus materiales;Reloj=Hora con segundos;CPS=Clics por segundo;Info=Panel de datos y estilo del HUD;"
                + "Modulos=Lista de activos;Armadura=Estado de armadura;Teclas=Teclas pulsadas;Efectos=Pociones activas;"
                + "Contador PvP=Totems, manzanas y perlas;Alertas=Vida baja y armadura;Brujula=Rumbo arriba;"
                + "Inventario=Tu inventario en pantalla;Mira=Mira propia").split(";")) {
            int i = s.indexOf('=');
            DESC.put(s.substring(0, i), s.substring(i + 1));
        }
        for (String[] m : Esp.MENAS) DESC.put(m[0], "Mostrar este mineral en el BlockESP");
    }

    static int acento() { return COLORES[MinasMod.ajuste("color", 0)]; }
}
