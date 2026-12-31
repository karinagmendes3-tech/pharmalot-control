package com.pharmalot.pharmalotcontrol.controller;

import com.pharmalot.pharmalotcontrol.service.LeituraFotoOpService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
public class FotoOpController {
    private final LeituraFotoOpService leitura;
    public FotoOpController(LeituraFotoOpService leitura) { this.leitura = leitura; }

    @PostMapping("/producao/foto-op")
    public ResponseEntity<Leitura> foto(@RequestParam("foto") MultipartFile foto) {
        try {
            var candidatos = leitura.reconhecer(foto);
            return ResponseEntity.ok(new Leitura(candidatos, candidatos.isEmpty()
                    ? "Nenhum número de seis dígitos foi reconhecido. Tente outra foto ou digite a OP." : ""));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(new Leitura(List.of(), e.getMessage()));
        }
    }

    public record Leitura(List<String> candidatos, String mensagem) {}
}
