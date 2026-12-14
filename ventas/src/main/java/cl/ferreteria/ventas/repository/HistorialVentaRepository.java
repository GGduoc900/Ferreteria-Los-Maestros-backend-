package cl.ferreteria.ventas.repository;

import cl.ferreteria.ventas.model.HistorialVenta;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HistorialVentaRepository extends JpaRepository<HistorialVenta, Long> {
    List<HistorialVenta> findByVentaIdOrderByFechaAscIdAsc(Long ventaId);
}
