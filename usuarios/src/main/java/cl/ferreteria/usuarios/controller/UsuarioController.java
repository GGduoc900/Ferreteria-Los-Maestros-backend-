package cl.ferreteria.usuarios.controller;

import cl.ferreteria.usuarios.dto.CambioUsuarioRequest;
import cl.ferreteria.usuarios.dto.UsuarioDto;
import cl.ferreteria.usuarios.service.AutenticacionService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/usuarios")
@Tag(name = "Usuarios", description = "Administración de cuentas y roles (ADMIN)")
public class UsuarioController {
    private final AutenticacionService service;

    public UsuarioController(AutenticacionService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Listar cuentas (ADMIN)")
    public List<UsuarioDto> listar() {
        return service.listar();
    }

    @PutMapping("/{id}")
    @Operation(summary = "Cambiar rol y/o activar-desactivar { rol?, activo? } (ADMIN)")
    public UsuarioDto cambiar(@PathVariable Long id, @RequestBody CambioUsuarioRequest body, @AuthenticationPrincipal Jwt jwt) {
        return service.cambiar(id, body, jwt.getSubject());
    }
}
