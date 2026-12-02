package es.tuxy.web.dst;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public class DstRenderer {

    // Paleta de colores predeterminada (el .dst solo indica cambios de hilo, no el color RGB)
    private static final Color[] PALETA_HILOS = {
        new Color(220, 38, 38),   // Rojo
        new Color(37, 99, 235),   // Azul
        new Color(22, 163, 74),   // Verde
        new Color(234, 179, 8),   // Amarillo
        new Color(147, 51, 234),  // Morado
        new Color(234, 88, 12),   // Naranja
        new Color(15, 23, 42),    // Negro / Azul oscuro
        new Color(13, 148, 136)   // Turquesa
    };

    private static class Segmento {
        double x1, y1, x2, y2;
        int indiceColor;

        Segmento(double x1, double y1, double x2, double y2, int indiceColor) {
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
            this.indiceColor = indiceColor;
        }
    }

    public static void renderizarAPng(String rutaDst, String rutaPngSalida, int tamanoMaxPx) throws IOException {
        List<Segmento> puntadas = new ArrayList<>();
        double minX = 0, maxX = 0, minY = 0, maxY = 0;

        try (InputStream is = new BufferedInputStream(new FileInputStream(rutaDst))) {
            // Saltar los 512 bytes de cabecera
            if (is.skip(512) < 512) {
                throw new IOException("Archivo .dst inválido o incompleto.");
            }

            byte[] tripleta = new byte[3];
            int x = 0, y = 0;
            int colorActual = 0;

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
                    // Cambio de color
                    colorActual++;
                } else if (control == 0x00) {
                    // Puntada normal: guardar segmento para dibujar
                    puntadas.add(new Segmento(x, y, nuevoX, nuevoY, colorActual));
                }
                // Si control == 0x80 (Salto), solo actualizamos coordenadas sin dibujar línea

                x = nuevoX;
                y = nuevoY;

                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;
            }
        }

        if (puntadas.isEmpty()) {
            throw new IOException("El archivo .dst no contiene puntadas dibujables.");
        }

        // Calcular dimensiones y factor de escala manteniendo proporción
        double anchoDiseno = maxX - minX;
        double altoDiseno = maxY - minY;
        int margen = 30; // Píxeles de margen alrededor
        double areaDibujo = tamanoMaxPx - (margen * 2.0);
        double escala = areaDibujo / Math.max(anchoDiseno, altoDiseno);

        int imgAncho = (int) Math.ceil(anchoDiseno * escala) + (margen * 2);
        int imgAlto = (int) Math.ceil(altoDiseno * escala) + (margen * 2);

        // Crear lienzo ARGB (soporta transparencia)
        BufferedImage imagen = new BufferedImage(imgAncho, imgAlto, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2d = imagen.createGraphics();

        // Configurar calidad de renderizado (Antialiasing)
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2d.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        // Opcional: Fondo blanco sólido (comentar estas 2 líneas si deseas fondo transparente)
        g2d.setColor(Color.WHITE);
        g2d.fillRect(0, 0, imgAncho, imgAlto);

        // Grosor del hilo proporcional a la escala (mínimo 1.2 px para simular hilo real)
        float grosorHilo = (float) Math.max(1.2, 2.2 * escala);
        g2d.setStroke(new BasicStroke(grosorHilo, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

        // Dibujar cada puntada
        for (Segmento s : puntadas) {
        	double px1 = margen + (s.x1 - minX) * escala;
            double py1 = margen + (maxY - s.y1) * escala;
            double px2 = margen + (s.x2 - minX) * escala;
            double py2 = margen + (maxY - s.y2) * escala;  
            
            
        	Color base = PALETA_HILOS[s.indiceColor % PALETA_HILOS.length];
        	Color sombra = base.darker().darker();
        	Color brillo = base.brighter();
        	
        	
            g2d.setColor(PALETA_HILOS[s.indiceColor % PALETA_HILOS.length]);

            // Transformar coordenadas: centrar e invertir eje Y
            

            g2d.draw(new Line2D.Double(px1, py1, px2, py2));
        	
            /*
        	Color base = PALETA_HILOS[s.indiceColor % PALETA_HILOS.length];
        	Color sombra = base.darker().darker();
        	Color brillo = base.brighter();

        	// 1. Sombra exterior (simula el grosor y hundimiento en la tela)
        	g2d.setColor(sombra);
        	g2d.setStroke(new BasicStroke(grosorHilo * 1.15f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        	g2d.draw(new Line2D.Double(px1, py1, px2, py2));

        	// 2. Cuerpo principal del hilo
        	g2d.setColor(base);
        	g2d.setStroke(new BasicStroke(grosorHilo * 0.85f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        	g2d.draw(new Line2D.Double(px1, py1, px2, py2));

        	// 3. Reflejo de luz central (simula el brillo del poliéster/rayón)
        	g2d.setColor(new Color(brillo.getRed(), brillo.getGreen(), brillo.getBlue(), 140));
        	g2d.setStroke(new BasicStroke(grosorHilo * 0.30f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        	g2d.draw(new Line2D.Double(px1, py1, px2, py2));
        	*/
        	
        	
        }

        g2d.dispose();

        // Guardar archivo PNG
        ImageIO.write(imagen, "PNG", new File(rutaPngSalida));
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

}