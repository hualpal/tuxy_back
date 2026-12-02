package es.tuxy.web.service;

import java.io.IOException;

import org.springframework.stereotype.Service;

import es.tuxy.web.dst.DstDataExtractor;
import es.tuxy.web.dst.DstParser;
import es.tuxy.web.dst.DstRenderer;
//import es.tuxy.web.dst.DstToSvgExporter;
import lombok.extern.java.Log;

@Service
@Log
public class WilcomService {
	public void testing() throws IOException {
		
		
		 try {
	            DstParser.DisenoDst diseno = DstParser.parsear("E:\\OneDrive\\bordados\\PERSONALIZADOS\\BME\\bme9.DST");

	            System.out.println("Nombre: " + diseno.getMetadatos().getOrDefault("LA", "N/A"));
	            System.out.printf("Dimensiones: %.2f mm x %.2f mm%n", diseno.getAnchoMm(), diseno.getAltoMm());
	            System.out.println("Puntadas reales: " + diseno.totalPuntadasReales);
	            System.out.println("Saltos: " + diseno.totalSaltos);
	            System.out.println("Hilos distintos: " + (diseno.totalCambiosColor + 1));
	            System.out.println(diseno.getMetadatos().toString());
	            // Inspeccionar las primeras 5 instrucciones
	            System.out.println("\nPrimeras instrucciones:");
	            diseno.getInstrucciones().stream()
	                  .limit(5)
	                  .forEach(System.out::println);

	        } catch (Exception e) {
	            System.err.println("Error al procesar el archivo .dst: " + e.getMessage());
	        }
	    
	
	
		DstDataExtractor.DstReport  dst =  DstDataExtractor.extraerDatos("C:\\Users\\hualp\\Documents\\cota.DST");
		
		
		System.out.println(dst.toJson());
		

		
		DstRenderer.renderizarAPng("C:\\Users\\hualp\\Documents\\cota.DST", "vista_previa.png", 800);
          System.out.println("Imagen PNG generada correctamente.");
          
          
         
      //    DstToSvgExporter.exportarASvg("C:\\Users\\hualp\\Documents\\cota.DST", "vista_previa.svg");
		
         
	}
}
