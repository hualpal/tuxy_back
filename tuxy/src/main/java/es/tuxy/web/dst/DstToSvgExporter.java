/*package es.tuxy.web.dst;
import java.io.BufferedInputStream;
import java.io.BufferedWriter;
import java.io.FileInputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class DstToSvgExporter {

    private static final String[] PALETA_HEX = {
        "#DC2626", "#2563EB", "#16A34A", "#EAB308",
        "#9333EA", "#EA580C", "#0F172A", "#0D9488"
    };

    private static class TrazoContinuo {
        int indiceColor;
        List<double[]> puntos = new ArrayList<>(); // Pares [x, y] en unidades de 0.1 mm

        TrazoContinuo(int indiceColor) {
            this.indiceColor = indiceColor;
        }
    }

    public static void exportarASvg(String rutaDst, String rutaSvgSalida) throws IOException {
        List<TrazoContinuo> trazos = new ArrayList<>();
        double minX = 0, maxX = 0, minY = 0, maxY = 0;

        try (InputStream is = new BufferedInputStream(new FileInputStream(rutaDst))) {
            if (is.skip(512) < 512) {
                throw new IOException("Archivo .dst inválido o incompleto.");
            }

            byte[] tripleta = new byte[3];
            int x = 0, y = 0;
            int colorActual = 0;
            TrazoContinuo trazoActual = null;

            while (leerExacto(is, tripleta) == 3) {
                int b0 = tripleta[0] & 0xFF;
                int b1 = tripleta[1] & 0xFF;
                int b2 = tripleta[2] & 0xFF;

                if (b0 == 0x00 && b1 == 0x00 && b2 == 0xF3) break; // Fin de archivo

                int dx = decodificarDx(b0, b1, b2);
                int dy = decodificarDy(b0, b1, b2);

                int nuevoX = x + dx;
                int nuevoY = y + dy;
                int control = b2 & 0xC0;

                if (control == 0xC0) {
                    // Cambio de color: cerrar trazo actual
                    colorActual++;
                    trazoActual = null;
                } else if (control == 0x80) {
                    // Salto sin coser: cortar el trazo continuo
                    trazoActual = null;
                } else if (control == 0x00) {
                    // Puntada normal: agregar al trazo continuo actual
                    if (trazoActual == null) {
                        trazoActual = new TrazoContinuo(colorActual);
                        trazoActual.puntos.add(new double[]{x, y});
                        trazos.add(trazoActual);
                    }
                    trazoActual.puntos.add(new double[]{nuevoX, nuevoY});
                }

                x = nuevoX;
                y = nuevoY;

                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;
            }
        }

        // Dimensiones en milímetros (1 unidad = 0.1 mm)
        double margenMm = 2.0;
        double anchoMm = ((maxX - minX) / 10.0) + (margenMm * 2);
        double altoMm = ((maxY - minY) / 10.0) + (margenMm * 2);

        // Escribir el archivo SVG
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(rutaSvgSalida))) {
            // Locale.US asegura que los decimales usen punto (.) y no coma (,)
            writer.write(String.format(Locale.US,
                "<svg xmlns=\"http://w3.org\" viewBox=\"0 0 %.2f %.2f\" width=\"%.2fmm\" height=\"%.2fmm\">\n",
                anchoMm, altoMm, anchoMm, altoMm));

            // Grupo con grosor de hilo estándar (~0.35 mm) y bordes redondeados
            writer.write("  <g fill=\"none\" stroke-width=\"0.35\" stroke-linecap=\"round\" stroke-linejoin=\"round\">\n");

            for (TrazoContinuo trazo : trazos) {
                if (trazo.puntos.size() < 2) continue;

                String colorHex = PALETA_HEX[trazo.indiceColor % PALETA_HEX.length];
                StringBuilder sb = new StringBuilder();
                sb.append("    <polyline stroke=\"").append(colorHex).append("\" points=\"");

                for (double[] p : trazo.puntos) {
                    // Convertir a mm e invertir eje Y
                    double px = ((p[0] - minX) / 10.0) + margenMm;
                    double py = ((maxY - p[1]) / 10.0) + margenMm;
                    sb.append(String.format(Locale.US, "%.2f,%.2f ", px, py));
                }

                sb.append("\"/>\n");
                writer.write(sb.toString());
            }

            writer.write("  </g>\n");
            writer.write("</svg>\n");
        }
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

    public static void main(String[] args) throws IOException {
        exportarASvg("diseno.dst", "diseno_vectorial.svg");
        System.out.println("SVG generado con escala real en milímetros.");
    }
}*/