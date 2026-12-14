package cl.ferreteria.usuarios.config;

import static cl.ferreteria.shared.seguridad.SeguridadBase.ADMIN;

import cl.ferreteria.shared.seguridad.SeguridadBase;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Usuarios: registrarse e iniciar sesión es público (así se obtiene el token). El perfil requiere
 * sesión y la administración de cuentas es solo de ADMIN.
 */
@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationConverter jwt) throws Exception {
        SeguridadBase.aplicar(http, jwt)
                .authorizeHttpRequests(
                        auth ->
                                auth.requestMatchers(HttpMethod.POST, "/autenticacion/registro", "/autenticacion/inicio-sesion")
                                        .permitAll()
                                        .requestMatchers("/usuarios", "/usuarios/**")
                                        .hasRole(ADMIN)
                                        .anyRequest()
                                        .authenticated());
        return http.build();
    }
}
