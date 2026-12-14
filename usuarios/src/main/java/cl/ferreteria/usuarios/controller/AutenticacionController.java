package cl.ferreteria.usuarios.controller;

import cl.ferreteria.usuarios.dto.InicioSesionRequest;
import cl.ferreteria.usuarios.dto.InicioSesionResponse;
import cl.ferreteria.usuarios.dto.MensajeResponse;
import cl.ferreteria.usuarios.dto.RegistroRequest;
import cl.ferreteria.usuarios.dto.UsuarioDto;
import cl.ferreteria.usuarios.service.AutenticacionService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/autenticacion")
@Tag(name = "Autenticación", description = "Registro, inicio de sesión (emite el JWT) y perfil")
public class AutenticacionController {
    private final AutenticacionService service;

    public AutenticacionController(AutenticacionService service) {
        this.service = service;
    }

    @PostMapping("/registro")
    @Operation(summary = "Crear cuenta de CLIENTE { nombre, correo, telefono?, contrasena } (público)")
    public ResponseEntity<UsuarioDto> registro(@RequestBody RegistroRequest body) {
        return ResponseEntity.status(201).body(service.registrar(body));
    }

    @PostMapping("/inicio-sesion")
    @Operation(summary = "Iniciar sesión { correo, contrasena } → { token, expiraEn, usuario } (público)")
    public InicioSesionResponse inicioSesion(@RequestBody InicioSesionRequest body) {
        return service.iniciarSesion(body);
    }

    @GetMapping("/perfil")
    @Operation(summary = "Datos del dueño del token (requiere sesión)")
    public UsuarioDto perfil(@AuthenticationPrincipal Jwt jwt) {
        return service.perfil(jwt.getSubject());
    }

    @PostMapping("/cierre-sesion")
    @Operation(summary = "Cerrar sesión. El JWT es sin estado: el cliente lo descarta y vence solo")
    public MensajeResponse cierreSesion() {
        return new MensajeResponse("Sesión cerrada correctamente");
    }
}
