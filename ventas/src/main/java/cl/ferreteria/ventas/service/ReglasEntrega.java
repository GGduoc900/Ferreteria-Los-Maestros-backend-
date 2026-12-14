package cl.ferreteria.ventas.service;

import cl.ferreteria.ventas.dto.OpcionesEntrega;
import cl.ferreteria.ventas.model.TipoEntrega;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Costo de despacho calculado SIEMPRE en el servidor (el cliente no puede enviarlo).
 * Retiro en tienda: gratis. Despacho: costo fijo, gratis desde cierto subtotal, solo a ciertas comunas.
 */
@Component
public class ReglasEntrega {
    private final int costo;
    private final int gratisDesde;
    private final List<String> comunas;

    public ReglasEntrega(
            @Value("${ventas.despacho.costo:4990}") int costo,
            @Value("${ventas.despacho.gratis-desde:60000}") int gratisDesde,
            @Value("${ventas.despacho.comunas:La Serena,Coquimbo}") String comunas) {
        this.costo = costo;
        this.gratisDesde = gratisDesde;
        this.comunas = Arrays.stream(comunas.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public OpcionesEntrega opciones() {
        return new OpcionesEntrega(costo, gratisDesde, comunas);
    }

    public int costo(TipoEntrega tipo, int subtotal) {
        if (tipo != TipoEntrega.DESPACHO) return 0;
        return subtotal >= gratisDesde ? 0 : costo;
    }

    /** Devuelve la comuna con su nombre oficial ("la serena" → "La Serena") si se despacha allí. */
    public Optional<String> comunaValida(String comuna) {
        String buscada = normalizar(comuna);
        return comunas.stream().filter(c -> normalizar(c).equals(buscada)).findFirst();
    }

    public List<String> comunas() {
        return comunas;
    }

    private static String normalizar(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s.trim().toLowerCase(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
