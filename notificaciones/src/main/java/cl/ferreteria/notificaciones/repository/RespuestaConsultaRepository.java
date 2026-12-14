package cl.ferreteria.notificaciones.repository;

import cl.ferreteria.notificaciones.model.RespuestaConsulta;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface RespuestaConsultaRepository extends JpaRepository<RespuestaConsulta, Long> {
    List<RespuestaConsulta> findByIdConsultaOrderByFechaAscIdAsc(Long idConsulta);

    List<RespuestaConsulta> findByIdConsultaIn(Collection<Long> idsConsulta);
}
