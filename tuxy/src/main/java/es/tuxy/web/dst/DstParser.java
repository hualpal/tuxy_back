package es.tuxy.web.dst;

import java.io.BufferedInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DstParser {

    // Tipos de instrucciones soportadas por el formato Tajima .dst
    public enum TipoComando {
        PUNTADA,       // Penetración normal de aguja (Stitch)
        SALTO,         // Movimiento sin coser (Jump)
        CAMBIO_COLOR,  // Parada para cambio de hilo (Color Change / Stop)
        LENTEJUELA,    // Modo lentejuela (Sequin mode - poco común)
        FIN            // Fin de archivo (EOF: 0x00, 0x00, 0xF3)
    }

    // Representa una instrucción individual decodificada
    public static class InstruccionPuntada {
        public final int indice;
        public final double xMm;       // Coordenada absoluta X en milímetros
        public final double yMm;       // Coordenada absoluta Y en milímetros
        public final double dxMm;      // Desplazamiento relativo X en milímetros
        public final double dyMm;      // Desplazamiento relativo Y en milímetros
        public final TipoComando comando;
        public final int bloqueColor;  // Índice del hilo actual (0, 1, 2...)

        public InstruccionPuntada(int indice, double xMm, double yMm, double dxMm, double dyMm,
                                  TipoComando comando, int bloqueColor) {
            this.indice = indice;
            this.xMm = xMm;
            this.yMm = yMm;
            this.dxMm = dxMm;
            this.dyMm = dyMm;
            this.comando = comando;
            this.bloqueColor = bloqueColor;
        }

        @Override
        public String toString() {
            return String.format("#%d [%s] X: %.2f mm, Y: %.2f mm (Hilo %d)",
                    indice, comando, xMm, yMm, bloqueColor + 1);
        }
    }

    // Contenedor del diseño completo parseado
    public static class DisenoDst {
        private final Map<String, String> metadatos;
        private final List<InstruccionPuntada> instrucciones;
        public final double minXMm, maxXMm, minYMm, maxYMm;
        public final int totalPuntadasReales;
        public final int totalSaltos;
        public final int totalCambiosColor;

        public DisenoDst(Map<String, String> metadatos, List<InstruccionPuntada> instrucciones,
                         double minXMm, double maxXMm, double minYMm, double maxYMm,
                         int totalPuntadasReales, int totalSaltos, int totalCambiosColor) {
            this.metadatos = Collections.unmodifiableMap(metadatos);
            this.instrucciones = Collections.unmodifiableList(instrucciones);
            this.minXMm = minXMm;
            this.maxXMm = maxXMm;
            this.minYMm = minYMm;
            this.maxYMm = maxYMm;
            this.totalPuntadasReales = totalPuntadasReales;
            this.totalSaltos = totalSaltos;
            this.totalCambiosColor = totalCambiosColor;
        }

        public Map<String, String> getMetadatos() { return metadatos; }
        public List<InstruccionPuntada> getInstrucciones() { return instrucciones; }
        public double getAnchoMm() { return maxXMm - minXMm; }
        public double getAltoMm() { return maxYMm - minYMm; }
    }

    // Método principal de lectura desde ruta de archivo
    public static DisenoDst parsear(String rutaArchivo) throws IOException {
        try (InputStream is = new BufferedInputStream(new FileInputStream(rutaArchivo))) {
            return parsear(is);
        }
    }

    // Sobrecarga para leer desde cualquier InputStream (archivos, red, recursos, etc.)
    public static DisenoDst parsear(InputStream inputStream) throws IOException {
        // 1. Leer cabecera fija de 512 bytes
        byte[] header = new byte[512];
        int leidos = leerExacto(inputStream, header);
        if (leidos < 512) {
            throw new IOException("Cabecera inválida: se esperaban 512 bytes, se leyeron " + leidos);
        }
        Map<String, String> metadatos = parsearCabecera(header);

        // 2. Leer cuerpo binario en tripletas de 3 bytes
        List<InstruccionPuntada> listaInstrucciones = new ArrayList<>();
        byte[] tripleta = new byte[3];

        int xUnidades = 0; // Unidades nativas: 1 unidad = 0.1 mm
        int yUnidades = 0;
        int minX = 0, maxX = 0, minY = 0, maxY = 0;

        int puntadasReales = 0;
        int saltos = 0;
        int cambiosColor = 0;
        int bloqueColorActual = 0;
        int indice = 0;

        while (leerExacto(inputStream, tripleta) == 3) {
            int b0 = tripleta[0] & 0xFF;
            int b1 = tripleta[1] & 0xFF;
            int b2 = tripleta[2] & 0xFF;

            // Verificar marca de fin de archivo (0x00, 0x00, 0xF3)
            if (b0 == 0x00 && b1 == 0x00 && b2 == 0xF3) {
                listaInstrucciones.add(new InstruccionPuntada(
                        indice++, xUnidades / 10.0, yUnidades / 10.0, 0, 0,
                        TipoComando.FIN, bloqueColorActual
                ));
                break;
            }

            int dx = decodificarDx(b0, b1, b2);
            int dy = decodificarDy(b0, b1, b2);

            xUnidades += dx;
            yUnidades += dy;

            // Actualizar caja delimitadora (Bounding Box)
            if (xUnidades < minX) minX = xUnidades;
            if (xUnidades > maxX) maxX = xUnidades;
            if (yUnidades < minY) minY = yUnidades;
            if (yUnidades > maxY) maxY = yUnidades;

            // Evaluar bits de control en b2 (bits 7 y 6)
            TipoComando cmd = decodificarComando(b2);

            switch (cmd) {
                case PUNTADA:
                    puntadasReales++;
                    break;
                case SALTO:
                    saltos++;
                    break;
                case CAMBIO_COLOR:
                    cambiosColor++;
                    bloqueColorActual++;
                    break;
                default:
                    break;
            }

            listaInstrucciones.add(new InstruccionPuntada(
                    indice++,
                    xUnidades / 10.0,
                    yUnidades / 10.0,
                    dx / 10.0,
                    dy / 10.0,
                    cmd,
                    bloqueColorActual
            ));
        }

        return new DisenoDst(
                metadatos,
                listaInstrucciones,
                minX / 10.0, maxX / 10.0,
                minY / 10.0, maxY / 10.0,
                puntadasReales,
                saltos,
                cambiosColor
        );
    }

    // Garantiza la lectura completa del buffer incluso en streams lentos
    private static int leerExacto(InputStream is, byte[] buffer) throws IOException {
        int totalLeido = 0;
        while (totalLeido < buffer.length) {
            int n = is.read(buffer, totalLeido, buffer.length - totalLeido);
            if (n == -1) break;
            totalLeido += n;
        }
        return totalLeido;
    }

    private static Map<String, String> parsearCabecera(byte[] header) {
        String ascii = new String(header, StandardCharsets.US_ASCII);
        Map<String, String> map = new HashMap<>();
        for (String linea : ascii.split("[\\r\\n]+")) {
            int sep = linea.indexOf(':');
            if (sep > 0) {
                map.put(linea.substring(0, sep).trim(), linea.substring(sep + 1).trim());
            }
        }
        return map;
    }

    private static TipoComando decodificarComando(int b2) {
        // Los dos bits más significativos de b2 definen el control:
        // 00xxxxxx (0x00) -> Puntada normal
        // 10xxxxxx (0x80) -> Salto (Jump)
        // 11xxxxxx (0xC0) -> Cambio de color / Parada
        // 01xxxxxx (0x40) -> Modo lentejuela (Sequin)
        int control = b2 & 0xC0;
        if (control == 0xC0) return TipoComando.CAMBIO_COLOR;
        if (control == 0x80) return TipoComando.SALTO;
        if (control == 0x40) return TipoComando.LENTEJUELA;
        return TipoComando.PUNTADA;
    }

    // Codificación ternaria balanceada de Tajima para el eje X
    private static int decodificarDx(int b0, int b1, int b2) {
        int dx = 0;
        if ((b0 & 0x01) != 0) dx += 1;
        if ((b0 & 0x02) != 0) dx -= 1;
        if ((b0 & 0x04) != 0) dx += 9;
        if ((b0 & 0x08) != 0) dx -= 9;
        if ((b1 & 0x01) != 0) dx += 3;
        if ((b1 & 0x02) != 0) dx -= 3;
        if ((b1 & 0x04) != 0) dx += 27;
        if ((b1 & 0x08) != 0) dx -= 27;
        if ((b2 & 0x04) != 0) dx += 81;
        if ((b2 & 0x08) != 0) dx -= 81;
        return dx;
    }

    // Codificación ternaria balanceada de Tajima para el eje Y
    private static int decodificarDy(int b0, int b1, int b2) {
        int dy = 0;
        if ((b0 & 0x80) != 0) dy += 1;
        if ((b0 & 0x40) != 0) dy -= 1;
        if ((b0 & 0x20) != 0) dy += 9;
        if ((b0 & 0x10) != 0) dy -= 9;
        if ((b1 & 0x80) != 0) dy += 3;
        if ((b1 & 0x40) != 0) dy -= 3;
        if ((b1 & 0x20) != 0) dy += 27;
        if ((b1 & 0x10) != 0) dy -= 27;
        if ((b2 & 0x20) != 0) dy += 81;
        if ((b2 & 0x10) != 0) dy -= 81;
        return dy;
    }
}