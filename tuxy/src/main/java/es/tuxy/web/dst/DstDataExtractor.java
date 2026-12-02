package es.tuxy.web.dst;

import java.io.BufferedInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import lombok.Data;

@Data
public class DstDataExtractor {
	
    public static class DstReport {
        // Metadatos de cabecera
    	public String nombreDiseno;
        public int registrosCabeceraST;
        public int cambiosColorCabeceraCO;
        public double puntoFinalXMm;
        public double puntoFinalYMm;

        // Conteo exacto (analizando el binario)
        public int puntadasReales;
        public int saltosTotales;
        public int cortesDeHiloEstimados; // Secuencias de >= 3 saltos consecutivos
        public int coloresTotales;

        // Dimensiones reales (en milímetros)
        public double anchoMm;
        public double altoMm;
        public double minXMm, maxXMm, minYMm, maxYMm;

        // Métricas de producción
        public double longitudHiloSuperiorMetros;
        public double longitudHiloBobinaMetros;
        public double tiempoEstimadoMinutos; // A 750 PPM estándar

        public String toJson() {
            return String.format(
                "{\n" +
                "  \"nombre\": \"%s\",\n" +
                "  \"puntadas_reales\": %d,\n" +
                "  \"registros_totales_st\": %d,\n" +
                "  \"saltos\": %d,\n" +
                "  \"cortes_hilo\": %d,\n" +
                "  \"colores\": %d,\n" +
                "  \"dimensiones_mm\": { \"ancho\": %.2f, \"alto\": %.2f },\n" +
                "  \"hilo_estimado_metros\": { \"superior\": %.2f, \"bobina\": %.2f },\n" +
                "  \"tiempo_estimado_min\": %.1f\n" +
                "}",
                nombreDiseno.replace("\"", "\\\""),
                puntadasReales, registrosCabeceraST, saltosTotales, cortesDeHiloEstimados,
                coloresTotales, anchoMm, altoMm,
                longitudHiloSuperiorMetros, longitudHiloBobinaMetros, tiempoEstimadoMinutos
            );
        }
    }

    public static DstReport extraerDatos(String rutaArchivo) throws IOException {
        try (InputStream is = new BufferedInputStream(new FileInputStream(rutaArchivo))) {
            return extraerDatos(is);
        }
    }

    public static DstReport extraerDatos(InputStream is) throws IOException {
        byte[] header = new byte[512];
        if (leerExacto(is, header) < 512) {
            throw new IOException("El archivo .dst no contiene una cabecera válida de 512 bytes.");
        }

        Map<String, String> meta = parsearCabecera(header);
        DstReport report = new DstReport();

        // 1. Extraer metadatos ASCII
        report.nombreDiseno = meta.getOrDefault("LA", "Sin nombre");
        report.registrosCabeceraST = parseIntSafe(meta.get("ST"));
        report.cambiosColorCabeceraCO = parseIntSafe(meta.get("CO"));
        report.puntoFinalXMm = parseIntSafe(meta.get("AX")) / 10.0;
        report.puntoFinalYMm = parseIntSafe(meta.get("AY")) / 10.0;

        // 2. Analizar el cuerpo binario
        byte[] tripleta = new byte[3];
        int x = 0, y = 0;
        int minX = 0, maxX = 0, minY = 0, maxY = 0;
        int saltosConsecutivos = 0;
        double distanciaPuntadasMm = 0.0;

        while (leerExacto(is, tripleta) == 3) {
            int b0 = tripleta[0] & 0xFF;
            int b1 = tripleta[1] & 0xFF;
            int b2 = tripleta[2] & 0xFF;

            if (b0 == 0x00 && b1 == 0x00 && b2 == 0xF3) break; // Fin de archivo

            int dx = decodificarDx(b0, b1, b2);
            int dy = decodificarDy(b0, b1, b2);

            x += dx;
            y += dy;

            if (x < minX) minX = x;
            if (x > maxX) maxX = x;
            if (y < minY) minY = y;
            if (y > maxY) maxY = y;

            int control = b2 & 0xC0;

            if (control == 0xC0) { // Cambio de color
                report.coloresTotales++;
                saltosConsecutivos = 0;
            } else if (control == 0x80) { // Salto (Jump)
                report.saltosTotales++;
                saltosConsecutivos++;
                // En máquinas Tajima, 3 saltos seguidos activan el corte de hilo (Trim)
                if (saltosConsecutivos == 3) {
                    report.cortesDeHiloEstimados++;
                }
            } else { // Puntada normal
                report.puntadasReales++;
                saltosConsecutivos = 0;
                double dxMm = dx / 10.0;
                double dyMm = dy / 10.0;
                distanciaPuntadasMm += Math.hypot(dxMm, dyMm);
            }
        }

        // El primer color no tiene comando de cambio previo
        report.coloresTotales += 1;

        // 3. Dimensiones reales
        report.minXMm = minX / 10.0;
        report.maxXMm = maxX / 10.0;
        report.minYMm = minY / 10.0;
        report.maxYMm = maxY / 10.0;
        report.anchoMm = report.maxXMm - report.minXMm;
        report.altoMm = report.maxYMm - report.minYMm;

        // 4. Cálculos de producción (fórmulas estándar de la industria)
        // Hilo superior ≈ 2.6 veces el recorrido lineal (por tensión y grosor de tela)
        report.longitudHiloSuperiorMetros = (distanciaPuntadasMm * 2.6) / 1000.0;
        // Hilo de bobina ≈ 1.4 veces el recorrido lineal
        report.longitudHiloBobinaMetros = (distanciaPuntadasMm * 1.4) / 1000.0;
        // Tiempo estimado a 750 puntadas/min + 10 seg por cambio de color + 4 seg por corte
        double segPuntadas = (report.puntadasReales / 750.0) * 60.0;
        double segParadas = (report.coloresTotales - 1) * 10.0 + (report.cortesDeHiloEstimados * 4.0);
        report.tiempoEstimadoMinutos = (segPuntadas + segParadas) / 60.0;

        return report;
    }

    private static int leerExacto(InputStream is, byte[] buf) throws IOException {
        int total = 0;
        while (total < buf.length) {
            int n = is.read(buf, total, buf.length - total);
            if (n == -1) break;
            total += n;
        }
        return total;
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

    private static int parseIntSafe(String val) {
        if (val == null || val.isEmpty()) return 0;
        try {
            return Integer.parseInt(val.replaceAll("[^0-9-]", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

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
