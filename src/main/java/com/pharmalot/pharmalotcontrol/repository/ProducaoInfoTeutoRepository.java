package com.pharmalot.pharmalotcontrol.repository;

import com.pharmalot.pharmalotcontrol.model.ProducaoInfoTeuto;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ProducaoInfoTeutoRepository extends JpaRepository<ProducaoInfoTeuto, String> {
    List<ProducaoInfoTeuto> findByLoteIgnoreCaseOrderByNumeroOpAsc(String lote);
}
