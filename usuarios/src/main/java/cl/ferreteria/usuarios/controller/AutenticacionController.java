package cl.ferreteria.usuarios.controller;

import cl.ferreteria.usuarios.dto.InicioSesionRequest;
import cl.ferreteria.usuarios.dto.InicioSesionResponse;
import cl.ferreteria.usuarios.dto.MensajeResponse;
import cl.ferreteria.usuarios.dto.RegistroRequest;
import cl.ferreteria.usuarios.dto.VerificacionResponse;
import cl.ferreteria.usuarios.model.Usuario;
import cl.ferreteria.usuarios.service.AutenticacionService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/autenticacion")
public class AutenticacionController {
    private final AutenticacionService service;

    public AutenticacionController(AutenticacionService service) {
        this.service = service;
    }

    @PostMapping("/registro")
    public ResponseEntity<Usuario> registro(@RequestBody RegistroRequest body) {
        return ResponseEntity.status(201).body(service.registrar(body));
    }

    @PostMapping("/inicio-sesion")
    public InicioSesionResponse inicioSesion(@RequestBody InicioSesionRequest body) {
        return service.iniciarSesion(body);
    }

    @GetMapping("/perfil")
    public MensajeResponse perfil() {
        return service.perfil();
    }

    @PostMapping("/verificar")
    public VerificacionResponse verificar() {
        return service.verificar();
    }

    @PostMapping("/cierre-sesion")
    public MensajeResponse cierreSesion() {
        return service.cerrarSesion();
    }
}
