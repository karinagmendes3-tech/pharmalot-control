package com.pharmalot.pharmalotcontrol.repository;

import com.pharmalot.pharmalotcontrol.model.OpcenterEtapa;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface OpcenterEtapaRepository extends JpaRepository<OpcenterEtapa, Long> {
    List<OpcenterEtapa> findByNumeroOpIgnoreCaseOrderByEtapaAsc(String numeroOp);
}
