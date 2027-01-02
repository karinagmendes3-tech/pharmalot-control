package com.pharmalot.pharmalotcontrol;

import com.pharmalot.pharmalotcontrol.model.*;
import com.pharmalot.pharmalotcontrol.repository.*;
import com.pharmalot.pharmalotcontrol.service.*;
import java.lang.reflect.Proxy;
import java.time.*;
import java.util.*;
import java.util.function.BiFunction;

/** Testes isolados: dados sintéticos, sem conexão com PostgreSQL. */
public final class CenariosMelhorias {
    private CenariosMelhorias() {}

    @SuppressWarnings("unchecked")
    private static <T> T repositorio(Class<T> tipo, BiFunction<String, Object[], Object> executar) {
        return (T) Proxy.newProxyInstance(tipo.getClassLoader(), new Class<?>[]{tipo},
                (proxy, metodo, args) -> executar.apply(metodo.getName(), args == null ? new Object[0] : args));
    }
    private static void conferir(boolean ok, String mensagem) {
        if (!ok) throw new AssertionError(mensagem);
    }
    private static HistoricoProducao registro(String op, String lote, String status, LocalDate data) {
        var ordem = new OrdemProducao();
        ordem.setNumeroOp(op); ordem.setLote(lote);
        var registro = new HistoricoProducao();
        registro.setOrdemProducao(ordem); registro.setStatusProcesso(status);
        registro.setDataAtualizacao(data); registro.setDataHoraRegistro(data.atTime(10, 0));
        registro.registrarDataProducao(null, ordem);
        return registro;
    }

    private static OpBase baseExportada(String numeroOp, String lote) {
        var base = new OpBase();
        base.setOp(numeroOp);
        base.setLote(lote);
        return base;
    }

    public static void executar() {
        LocalDate dia = LocalDate.of(2026,8,3);
        conferir(SemanaProjeto.numero(dia)==1 && SemanaProjeto.numero(dia.plusDays(6))==1
                && SemanaProjeto.numero(dia.plusDays(7))==2 && SemanaProjeto.numero(dia.minusDays(1))==null,
                "Limites das semanas do projeto");
        conferir(LeituraFotoOpService.extrairCandidatos("OP 606786 lote 12345678 OP 606786 / 012345")
                .equals(List.of("606786", "012345")), "OCR: seis dígitos exatos, preserva zeros, elimina duplicidade");
        var info = repositorio(ProducaoInfoTeutoRepository.class, (m,a) -> switch(m) {
            case "findAll" -> List.of(new ProducaoInfoTeuto("100","P","Produto","L",dia),
                    new ProducaoInfoTeuto("101","P","Produto","L",dia.plusDays(1)),
                    new ProducaoInfoTeuto("102","Q","Produto Q","M",dia.plusDays(2)));
            case "findById" -> Optional.empty();
            case "findByLoteIgnoreCaseOrderByNumeroOpAsc" -> List.of();
            default -> throw new AssertionError(m);
        });
        var indicadores = new IndicadoresProjetoService(info);
        var r = indicadores.resumir(List.of(registro("100","L","Em andamento",dia),
                registro("100","L","Concluído",dia.plusDays(2)),
                registro("101","L","Interrompido",dia),
                registro("999","Z","Concluído",dia)), dia, dia.plusDays(13), p -> true);
        conferir(r.total()==3 && r.concluidos()==1 && r.interrompidos()==1 && r.andamento()==0 && r.semStatus()==1,
                "Contagem distinta por OP, apenas InfoTeuto, e último status");
        conferir(r.semanas().size()==2 && r.semanas().get(1).total()==0, "Semana vazia");
        conferir(Math.abs(r.semanas().getFirst().taxa()-100.0/3)<0.001, "Denominador inclui OP sem status");

        var exportacao = List.of(baseExportada("100","L"), baseExportada(" 100 ","l"),
                baseExportada("101","L"), baseExportada("102","LOTE-ERRADO"),
                baseExportada("999","Z"), baseExportada("",""));
        var eventos = List.of(registro("100","L","Em andamento",dia),
                registro("100","L","Concluído",dia.plusDays(1)),
                registro("100","LOTE-ERRADO","Interrompido",dia.plusDays(2)),
                registro("101","L","Interrompido",dia),
                registro("101","L","Concluído",OpcoesProducao.hoje().plusDays(1)),
                registro("999","Z","Concluído",dia));
        var apurado = indicadores.resumir(eventos, dia, dia.plusDays(6), p -> true, exportacao);
        var painel = apurado.integracao();
        conferir(apurado.acompanhadas()==2 && apurado.taxaAcompanhamento().equals("66,7%")
                && apurado.conclusaoEntreAcompanhadas().equals("50,0%")
                && apurado.semanas().getFirst().integradas()==2
                && apurado.semanas().getFirst().taxaIntegracao().equals("66,7%"),
                "Integração e cobertura manual têm denominadores próprios");
        conferir(apurado.interrupcoes().size()==1 && apurado.interrupcoesPendentes()==1
                && apurado.causas().get("Motivo não informado")==1
                && apurado.etapasInterrompidas().get("Etapa não informada")==1,
                "Interrupção sem motivo identificado continua no total");
        eventos.get(3).setMotivoInterrupcao("ERRO NO SISTEMA");
        eventos.get(3).setEtapa("Acondicionamento");
        eventos.get(3).validar("supervisor");
        var validado = indicadores.resumir(eventos,dia,dia.plusDays(6),p->true,exportacao);
        conferir(validado.interrupcoesValidadas()==1 && validado.interrupcoesPendentes()==0
                && validado.causas().get("ERRO NO SISTEMA")==1
                && validado.etapasInterrompidas().get("Acondicionamento")==1
                && validado.ultimaProducao().equals(dia.plusDays(2)),
                "Validação e identificação de causa e etapa no registro atual");
        conferir(painel.produzidas()==3 && painel.total()==2 && painel.naoLocalizadas()==1
                && painel.concluidos()==1 && painel.interrompidos()==1
                && painel.taxaIntegracao().equals("66,7%") && painel.taxaConclusao().equals("50,0%"),
                "Integração por OP/lote, sem duplicação, último status do lote correto");
        conferir(Math.abs(painel.fimConcluidos()-50)<.001 && painel.fimInterrompidos()==100
                && painel.distribuicao().stream().mapToInt(IndicadoresProjetoService.Fatia::quantidade).sum()==painel.total(),
                "Distribuição das integradas");
        var todas = indicadores.resumir(eventos, dia, dia.plusDays(6), p -> true,
                List.of(baseExportada("100","L"), baseExportada("101","L"), baseExportada("102","M"))).integracao();
        conferir(todas.total()==3 && todas.semStatus()==1 && todas.taxaIntegracao().equals("100,0%")
                && todas.taxaConclusao().equals("33,3%"), "OP integrada sem atualização pertence ao denominador");
        var filtro = indicadores.resumir(eventos,dia,dia.plusDays(6), p -> p.codigoProduto().equals("Q"), exportacao).integracao();
        conferir(filtro.produzidas()==1 && filtro.total()==0 && filtro.taxaIntegracao().equals("0,0%")
                && filtro.taxaConclusao().equals("—"), "Filtros e denominador vazio de conclusão");
        var semBase = indicadores.resumir(eventos,dia,dia.plusDays(6),p -> true,List.of()).integracao();
        conferir(semBase.produzidas()==3 && semBase.total()==0 && semBase.taxaIntegracao().equals("—"),
                "Exportação ausente não simula taxa medida");
        var vazio = indicadores.resumir(eventos,dia.plusDays(7),dia.plusDays(6),p -> true,exportacao).integracao();
        conferir(vazio.produzidas()==0 && vazio.total()==0 && vazio.taxaIntegracao().equals("—"), "Recorte inválido");

        var salvas = new ArrayList<OrdemProducao>();
        var registros = new ArrayList<HistoricoProducao>();
        var ordens = repositorio(OrdemProducaoRepository.class, (m,a) -> switch(m) {
            case "findByNumeroOpIgnoreCase" -> salvas.stream().filter(o->o.getNumeroOp().equalsIgnoreCase((String)a[0])).findFirst();
            case "findByLoteIgnoreCaseOrderByNumeroOpAsc" -> salvas.stream().filter(o->o.getLote().equalsIgnoreCase((String)a[0])).toList();
            case "save" -> { var o=(OrdemProducao)a[0]; if(!salvas.contains(o))salvas.add(o); yield o; }
            default -> throw new AssertionError(m);
        });
        var bases = repositorio(OpBaseRepository.class, (m,a) -> switch(m) {
            case "findByOpIgnoreCase" -> {
                if (!"300".equalsIgnoreCase((String)a[0])) yield Optional.empty();
                var base = new OpBase();
                base.setOp("300"); base.setProduto("COD"); base.setDescricaoProduto("Importado");
                base.setLote("LT-300"); base.setStatusOp("Criado"); base.setQuantidadeDesvios(4);
                yield Optional.of(base);
            }
            case "findByLoteIgnoreCaseOrderByOpAsc" -> List.of();
            default -> throw new AssertionError(m);
        });
        var hist = repositorio(HistoricoProducaoRepository.class, (m,a) -> switch(m) {
            case "save" -> {
                var h=(HistoricoProducao)a[0];
                try { var campo = HistoricoProducao.class.getDeclaredField("id"); campo.setAccessible(true);
                    campo.set(h, (long) registros.size()+1); } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
                registros.add(h); yield h;
            }
            case "bloquearPorId", "findById" -> Optional.of(registros.getFirst());
            default -> throw new AssertionError(m);
        });
        var audit = new AuditoriaService(repositorio(EventoAuditoriaRepository.class,(m,a)->a[0]));
        var fotos = new HashMap<Long,EvidenciaProducao>();
        var evidencias = repositorio(EvidenciaProducaoRepository.class, (m,a) -> switch(m) {
            case "save" -> { var e=(EvidenciaProducao)a[0]; fotos.put(e.getHistorico().getId(),e); yield e; }
            case "idsComEvidencia" -> List.copyOf(fotos.keySet());
            case "findByHistorico_Id" -> Optional.ofNullable(fotos.get(a[0]));
            default -> throw new AssertionError(m);
        });
        var revisoesSalvas = new ArrayList<RevisaoHistoricoProducao>();
        var revisoes = repositorio(RevisaoHistoricoProducaoRepository.class,(m,a)->switch(m) {
            case "save" -> { var revisao = (RevisaoHistoricoProducao)a[0]; revisoesSalvas.add(revisao); yield revisao; }
            case "idsComRevisoes" -> revisoesSalvas.isEmpty() ? List.of() : List.of(1L);
            case "findByHistorico_IdOrderByDataHoraDescIdDesc" -> List.copyOf(revisoesSalvas.reversed());
            default -> throw new AssertionError(m);
        });
        var servico = new ProducaoService(ordens,hist,new OpBaseService(bases),audit,info,evidencias,revisoes);
        String jpeg;
        try {
            var imagem = new java.awt.image.BufferedImage(60,40,java.awt.image.BufferedImage.TYPE_INT_RGB);
            var buffer = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(imagem,"JPEG",buffer);
            jpeg = Base64.getEncoder().encodeToString(buffer.toByteArray());
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        for (String invalida : List.of("não é uma imagem", Base64.getEncoder().encodeToString(new byte[3]), "A".repeat(1_066_672))) {
            try { EvidenciaImagem.preparar(invalida,"Interrompido"); throw new AssertionError("Aceitou foto inválida"); }
            catch (IllegalArgumentException esperado) { }
        }
        try {
            servico.salvarAtualizacao("200","P","Descrição","LOTE-1","Criado","Encapsulamento",
                    "Concluído","","assistente","",dia,jpeg);
            throw new AssertionError("Aceitou foto para processo concluído");
        } catch (IllegalArgumentException esperado) { conferir(registros.isEmpty(), "Nenhum registro indevido"); }
        var salva = servico.salvarAtualizacao("200","P","Descrição","LOTE-1","Criado","Encapsulamento",
                "Interrompido","ERRO NO SISTEMA","assistente","",dia,jpeg);
        conferir(fotos.size()==1 && fotos.get(1L).getHistorico()==registros.getFirst()
                && servico.registrosComEvidencia().equals(Set.of(1L)), "Foto vinculada ao evento");
        var historicoController = new com.pharmalot.pharmalotcontrol.controller.HistoricoController(servico);
        var respostaFoto = historicoController.foto(1L);
        conferir(respostaFoto.getStatusCode().value()==200 && respostaFoto.getHeaders().getContentType().toString().equals("image/jpeg")
                && respostaFoto.getBody().length>0 && historicoController.foto(999L).getStatusCode().value()==404, "Rota da foto e ausência");
        conferir(salva.getOrigemDados().equals("MANUAL") && servico.buscarPorLote("LOTE-1").size()==1, "OP manual pesquisável pelo lote");
        servico.salvarAtualizacao("200","ALTERADO","ALTERADO","ALTERADO","Fechado","Envase",
                "Concluído","ERRO NO SISTEMA","assistente","",dia.plusDays(1));
        conferir(salva.getLote().equals("LOTE-1") && salva.getCodigoProduto().equals("P") &&
                salva.getDescricaoProduto().equals("Descrição") && salva.getStatusOp().equals("Fechado"), "Identidade protegida, status editável");
        conferir(registros.size()==2 && registros.getFirst().getMotivoInterrupcao().equals("ERRO NO SISTEMA") &&
                registros.getLast().getMotivoInterrupcao()==null && registros.getLast().getQuantidadeDesvios()==null,
                "Motivo e desvios");
        try {
            servico.salvarAtualizacao("200","","","","Fechado","Envase","Interrompido","","assistente","",dia);
            throw new AssertionError("Motivo obrigatório");
        } catch(IllegalArgumentException esperado) { conferir(registros.size()==2,"Sem registro inválido"); }
        servico.validarRegistro(1L,"supervisor");
        conferir(registros.getFirst().getValidadoPor().equals("supervisor") && registros.getFirst().getValidadoEm()!=null, "Validação auditada");
        try { servico.validarRegistro(1L,"outro"); throw new AssertionError("Validação duplicada"); }
        catch(IllegalStateException esperado) { conferir(registros.getFirst().getValidadoPor().equals("supervisor"),"Validação preservada"); }
        int antes = registros.size();
        servico.atualizarDoHistorico(1L,"200","","","","Fechado","Envase","Concluído","",
                "assistente","Nova atualização",dia.plusDays(2));
        conferir(registros.size()==antes+1 && registros.getFirst().getStatusProcesso().equals("Interrompido")
                && registros.getFirst().getValidadoEm()!=null && registros.getLast().getValidadoEm()==null
                && registros.getLast().getStatusProcesso().equals("Concluído") && registros.getLast().getSemanaAtualizacao()==1,
                "Atualizar pelo lápis preserva original e cria nova validação pendente");
        conferir(fotos.size()==1 && fotos.containsKey(1L) && servico.buscarEvidencia(3L).isEmpty(),
                "Foto antiga preservada, não copiada a nova atualização");
        try {
            servico.atualizarDoHistorico(1L,"999","","","","Fechado","Envase","Concluído","",
                    "assistente","",dia.plusDays(2));
            throw new AssertionError("OP incompatível");
        } catch(IllegalArgumentException esperado) { conferir(registros.size()==antes+1,"Sem alterar registro de outra OP"); }
        var importada = servico.salvarAtualizacao("300","X","X","X","Fechado","Flexografia",
                "Concluído","","assistente","",dia);
        conferir(importada.getCodigoProduto().equals("COD") && importada.getLote().equals("LT-300")
                && registros.getLast().getQuantidadeDesvios()==4, "Proteção e desvios da base importada");
        // Corrigir a linha selecionada não acrescenta outra etapa nem perde a foto.
        var original = registros.getFirst();
        int quantidadeAnterior = registros.size();
        String tokenOriginal = original.getTokenEdicao();
        conferir(servico.corrigirHistorico(1L,tokenOriginal,dia,"Encapsulamento","Interrompido","ERRO NO SISTEMA",
                "Complemento da investigação","supervisor"), "Salvou observação");
        conferir(original.getObservacao().equals("Complemento da investigação") && original.getValidadoEm()!=null
                && original.getOperador().equals("assistente") && registros.size()==quantidadeAnterior
                && fotos.containsKey(1L) && revisoesSalvas.size()==1, "Observação, validação, operador, foto e linha preservados");
        conferir(revisoesSalvas.getFirst().getAnterior().contains("Observação:") &&
                revisoesSalvas.getFirst().getPosterior().contains("Complemento da investigação") &&
                revisoesSalvas.getFirst().getUsuario().equals("supervisor"), "Revisão preserva antes/depois e autor");
        try {
            servico.corrigirHistorico(1L,tokenOriginal,dia,"Encapsulamento","Concluído","","","outro");
            throw new AssertionError("Token antigo aceito");
        } catch (IllegalStateException esperado) { conferir(revisoesSalvas.size()==1,"Sem sobrescrita concorrente"); }
        try {
            servico.corrigirHistorico(1L,original.getTokenEdicao(),dia,"Envase","Interrompido","","","supervisor");
            throw new AssertionError("Motivo obrigatório para correção do processo");
        } catch (IllegalArgumentException esperado) { conferir(revisoesSalvas.size()==1,"Sem correção inválida"); }
        conferir(!servico.corrigirHistorico(1L,original.getTokenEdicao(),dia,"Encapsulamento","Interrompido",
                "ERRO NO SISTEMA","Complemento da investigação","supervisor"), "Sem alteração não cria revisão");
        String tokenAntesStatus = original.getTokenEdicao();
        conferir(servico.corrigirHistorico(1L,tokenAntesStatus,dia.plusDays(7),"Envase","Concluído","","Verificado","supervisor")
                && registros.size()==quantidadeAnterior && original.getValidadoEm()==null && original.getSemanaAtualizacao()==2
                && original.getMotivoInterrupcao()==null && fotos.containsKey(1L) && revisoesSalvas.size()==2,
                "Correção de status/data/etapa mantém linha/foto e solicita nova validação");
        try {
            servico.validarRegistro(1L,"supervisor",tokenAntesStatus);
            throw new AssertionError("Validação de versão antiga");
        } catch (IllegalStateException esperado) { conferir(original.getValidadoEm()==null,"Não valida versão desatualizada"); }
        conferir(servico.buscarRevisoes(1L).size()==2 && servico.registrosComRevisoes().contains(1L), "Consulta das revisões");
        original.setStatusProcesso("Interrompido"); original.setMotivoInterrupcao(null);
        conferir(servico.corrigirHistorico(1L,original.getTokenEdicao(),dia.plusDays(7),"Envase","Interrompido","","Complemento legado","supervisor"),
                "Observação em registro legado sem motivo");
        var relatorios = new com.pharmalot.pharmalotcontrol.controller.RelatoriosController(
                repositorio(OpBaseRepository.class,(m,a)->exportacao),
                repositorio(OpcenterEtapaRepository.class,(m,a)->List.of()),
                repositorio(HistoricoProducaoRepository.class,(m,a)->List.of()),
                indicadores, repositorio(ImplantacaoSemanalRepository.class,(m,a)->List.of()));
        // Mesmas ordens de grandeza do PDF, sem copiar registros do banco de produção.
        var exemploRelatorio = new IndicadoresProjetoService.Resumo(List.of(),0,2,2,3656,Map.of(),Map.of(),
                new IndicadoresProjetoService.Integracao(3660,0,2,1,2912,true),dia,Map.of(),List.of());
        conferir(exemploRelatorio.integracao().taxaIntegracao().equals("79,6%")
                && exemploRelatorio.integracao().naoLocalizadas()==745
                && exemploRelatorio.taxaAcompanhamento().equals("0,1%")
                && exemploRelatorio.conclusaoEntreAcompanhadas().equals("50,0%"),
                "Não confundir cobertura manual com conclusão da produção");
        var bd2 = com.pharmalot.pharmalotcontrol.controller.RelatoriosController.ImplantacaoLinha.de(
                new ImplantacaoSemanal(18,31,132,45,100));
        conferir(bd2.percentualMaquinas()==100 && bd2.total()==177 && bd2.percentualOpcenter().equals("74,6%"),
                "Percentual de máquinas não é percentual de lotes");
        var model = new org.springframework.ui.ExtendedModelMap();
        relatorios.relatorios(null,null,"",
                com.pharmalot.pharmalotcontrol.controller.RelatoriosController.TipoLote.TODOS, 1, model);
        var resumo = (IndicadoresProjetoService.Resumo)model.get("resumoProjeto");
        conferir(resumo.total()==3 && resumo.semanas().size()==1 && resumo.semanas().getFirst().numero()==1,
                "Filtro de semana aplicado ao total e ao gráfico");
        conferir(resumo.integracao().total()==2 && resumo.integracao().semStatus()==2,
                "Controller usa exportação Opcenter e o recorte InfoTeuto");
        exportacao.getFirst().setDataHoraCriacao(dia.atStartOfDay());
        exportacao.getLast().setDataHoraCriacao(dia.minusDays(1).atStartOfDay());
        relatorios.relatorios(null,null,"",
                com.pharmalot.pharmalotcontrol.controller.RelatoriosController.TipoLote.TODOS, null, model);
        conferir(model.get("inicioEfetivo").equals(dia) && model.get("totalOps").equals(1),
                "Exportação complementar começa no início do projeto, não em 2025");
        relatorios.relatorios(dia.plusDays(7),null,"",
                com.pharmalot.pharmalotcontrol.controller.RelatoriosController.TipoLote.TODOS, 1, model);
        conferir(Boolean.TRUE.equals(model.get("intervaloInvalido")) &&
                ((IndicadoresProjetoService.Resumo)model.get("resumoProjeto")).total()==0, "Intervalo incompatível com semana");
        var usuario = new Usuario("teste","Teste","hash",false);
        conferir(new UsuarioAutenticado(usuario).getAuthorities().stream().noneMatch(a->a.getAuthority().equals("ROLE_SUPERVISOR")), "Assistente sem perfil");
        usuario.definirSupervisor(true);
        conferir(new UsuarioAutenticado(usuario).getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_SUPERVISOR")), "Supervisor autorizado");
    }
    public static void main(String[] args) { executar(); System.out.println("Cenarios de melhorias: OK"); }
}
