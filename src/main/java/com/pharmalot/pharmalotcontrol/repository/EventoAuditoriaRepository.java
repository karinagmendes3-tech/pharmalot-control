package com.pharmalot.pharmalotcontrol.repository;

import com.pharmalot.pharmalotcontrol.model.EventoAuditoria;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventoAuditoriaRepository extends JpaRepository<EventoAuditoria, Long> {
    Slice<EventoAuditoria> findAllByOrderByIdDesc(Pageable pagina);
    Slice<EventoAuditoria> findByUsuarioOrderByIdDesc(String usuario, Pageable pagina);
}
