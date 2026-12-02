package es.tuxy.web.controller;

import java.io.IOException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import es.tuxy.web.service.WilcomService;
import lombok.extern.java.Log;

@RestController
@RequestMapping("/wilcom")
@Log
public class Wilcom {
	
	@Autowired
	private WilcomService wilcomService;
	
	@GetMapping()
	public void reporteInscripcionPdf() throws IOException{	
		wilcomService.testing();
		
	}
	
	
	@GetMapping("/hola")
	public void saludo() throws IOException{	
		System.out.println("hola");
		
	}
}




/*
@RequestMapping("/mspvc-premio/v1/inscripcion")
public class InscripcionUnidadController {
	
	@Autowired
	private PreinscripcionUnidadService service;
	
	
	
	@GetMapping("/{id}/actaPdf")
	public ResponseEntity<byte[]> reporteInscripcionPdf(@PathVariable("id") Long id) throws JRException, FileNotFoundException, UnsupportedEncodingException{	
		HttpHeaders headers = new HttpHeaders();
		headers.set(HttpHeaders.CONTENT_DISPOSITION, "inline;filename=actaInscripcion.pdf" );
		return ResponseEntity.ok().headers(headers).body( service.reporteInscripcionPdf( id ));
	}
	
	@GetMapping("/{id}/comprobante")
	public ResponseEntity<byte[]> comprobanteInscripcionPdf(@PathVariable("id") Long id) throws JRException, FileNotFoundException, UnsupportedEncodingException{	
		HttpHeaders headers = new HttpHeaders();
		headers.set(HttpHeaders.CONTENT_DISPOSITION, "inline;filename=comprobanteInscripcion.pdf" );
		return ResponseEntity.ok().headers(headers).body( service.comprobanteInscripcionPdf( id ));
	}
}
*/