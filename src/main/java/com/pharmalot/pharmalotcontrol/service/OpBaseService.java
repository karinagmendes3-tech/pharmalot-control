package com.pharmalot.pharmalotcontrol.service;

import com.pharmalot.pharmalotcontrol.model.OpBase;
import com.pharmalot.pharmalotcontrol.repository.OpBaseRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class OpBaseService {
    private final OpBaseRepository opBaseRepository;

    public OpBaseService(OpBaseRepository opBaseRepository) {
        this.opBaseRepository = opBaseRepository;
    }

    public List<OpBaseRepository.OrdemDoLote> buscarPorLote(String lote) {
        return opBaseRepository.findByLoteIgnoreCaseOrderByOpAsc(lote.strip());
    }

    public Optional<OpBase> buscarPorOp(String op) {
        if (op == null || op.isBlank()) {
            return Optional.empty();
        }
        return opBaseRepository.findByOpIgnoreCase(op.strip());
    }
}
