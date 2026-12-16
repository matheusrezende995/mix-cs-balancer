package mixcs;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
@Tag(name = "Mix CS Balancer", description = "Lobby, votação de tiers, balanceamento 5v5 e draft de capitães")
public class MixController {

    @Autowired
    private JogadorRepository jogadorRepository;

    @Autowired
    private VotoRepository votoRepository;

    @Autowired
    private SimpMessagingTemplate messagingTemplate;

    @Autowired
    private BalanceadorService balanceadorService;

    @GetMapping("/jogadores")
    public List<Jogador> getJogadores() {
        return jogadorRepository.findAll();
    }

    @PostMapping("/entrar")
    public ResponseEntity<String> entrarLobby(@RequestParam String nome) {
        if (nome == null || nome.trim().isEmpty()) {
            throw new IllegalArgumentException("Nome inválido!");
        }

        if (jogadorRepository.existsByNomeIgnoreCase(nome)) {
            throw new IllegalArgumentException("Jogador já cadastrado no lobby!");
        }

        if (jogadorRepository.count() >= 10) {
            throw new IllegalArgumentException("Lobby cheio (máximo 10 jogadores)!");
        }

        jogadorRepository.save(new Jogador(nome.trim()));

        notificarAtualizacaoGeral();

        return ResponseEntity.ok("Jogador " + nome + " entrou no lobby!");
    }

    @PostMapping("/votar")
    public ResponseEntity<String> votarTier(@RequestParam String autor, @RequestParam String alvo, @RequestParam double tier) {
        if (jogadorRepository.count() < 10) {
            throw new IllegalStateException("A votação só é liberada com 10 jogadores!");
        }

        if (tier < 1 || tier > 5) {
            throw new IllegalArgumentException("O tier deve estar entre 1 e 5!");
        }

        Optional<Jogador> autorOpt = jogadorRepository.findByNomeIgnoreCase(autor);
        Optional<Jogador> alvoOpt = jogadorRepository.findByNomeIgnoreCase(alvo);

        if (autorOpt.isEmpty() || alvoOpt.isEmpty()) {
            throw new IllegalArgumentException("Jogador autor ou alvo não foi encontrado!");
        }

        Jogador autorObj = autorOpt.get();
        Jogador alvoObj = alvoOpt.get();

        if (autorObj.getId().equals(alvoObj.getId())) {
            throw new IllegalArgumentException("Não é permitido votar em si mesmo!");
        }

        // TRAVA DE SEGURANÇA DEFINITIVA: Se o jogador já finalizou os votos, rejeita qualquer alteração!
        if (autorObj.isVotou()) {
            throw new IllegalStateException("O jogador " + autor + " já finalizou os votos e não pode mais alterá-los!");
        }

        Optional<Voto> votoExistente = votoRepository.findByAutorAndAlvo(autorObj, alvoObj);

        if (votoExistente.isPresent()) {
            Voto v = votoExistente.get();
            v.setTier(tier);
            votoRepository.save(v);
        } else {
            votoRepository.save(new Voto(autorObj, alvoObj, tier));
        }

        notificarAtualizacaoGeral();

        return ResponseEntity.ok("Voto registrado com sucesso!");
    }

    // Endpoint para travar o usuário definitivamente após mandar todos os votos da tela
    @PostMapping("/finalizar-votos")
    public ResponseEntity<String> finalizarVotos(@RequestParam String autor) {
        if (autor == null || autor.trim().isEmpty()) {
            throw new IllegalArgumentException("Nome do autor inválido!");
        }

        Optional<Jogador> jogadorOpt = jogadorRepository.findByNomeIgnoreCase(autor.trim());
        if (jogadorOpt.isEmpty()) {
            throw new IllegalArgumentException("Jogador não encontrado!");
        }

        Jogador j = jogadorOpt.get();
        j.setVotou(true); // Marca permanentemente no banco que ele votou
        jogadorRepository.save(j);

        gerarPartidaSeTodosVotaram();
        notificarAtualizacaoGeral();
        return ResponseEntity.ok("Votos finalizados e travados para " + autor);
    }

    @GetMapping("/votos-concluidos-count")
    public ResponseEntity<Long> getVotosConcluidosCount() {
        // Conta quantos jogadores possuem a flag votou = true no banco
        long count = jogadorRepository.findAll().stream().filter(Jogador::isVotou).count();
        return ResponseEntity.ok(count);
    }

    @GetMapping("/votos-detalhados")
    public ResponseEntity<Map<String, Map<String, Double>>> getVotosDetalhados() {
        Map<String, Map<String, Double>> matriz = new HashMap<>();
        List<Voto> todosVotos = votoRepository.findAll();

        for (Voto v : todosVotos) {
            matriz.computeIfAbsent(v.getAutor().getNome(), k -> new HashMap<>())
                    .put(v.getAlvo().getNome(), v.getTier());
        }

        return ResponseEntity.ok(matriz);
    }

    @GetMapping("/balancear")
    public ResponseEntity<List<Time>> balancearPartida() {
        // Todos os navegadores recebem exatamente a mesma partida já gerada
        List<Time> partidaExistente = balanceadorService.getPartidaAtual();
        if (partidaExistente != null) {
            return ResponseEntity.ok(partidaExistente);
        }

        List<Jogador> lobby = jogadorRepository.findAll();
        if (lobby.size() < 10) {
            throw new IllegalStateException("É necessário ter 10 jogadores no lobby!");
        }

        calcularMedias(lobby);

        List<Time> times = balanceadorService.balancearTimes(lobby);
        balanceadorService.setPartidaAtual(times);
        notificarAtualizacaoGeral();
        return ResponseEntity.ok(times);
    }

    @DeleteMapping("/jogadores/{nome}")
    @Operation(summary = "Remove um jogador do lobby (e os votos ligados a ele)")
    public ResponseEntity<String> sairLobby(@PathVariable String nome) {
        Jogador j = jogadorRepository.findByNomeIgnoreCase(nome.trim())
                .orElseThrow(() -> new IllegalArgumentException("Jogador não encontrado!"));
        votoRepository.deleteAll(votoRepository.findByAlvo(j));
        votoRepository.deleteAll(votoRepository.findByAutor(j));
        jogadorRepository.delete(j);
        balanceadorService.limparPartida();
        notificarAtualizacaoGeral();
        return ResponseEntity.ok("Jogador " + j.getNome() + " saiu do lobby.");
    }

    // ===== DRAFT DE CAPITÃES =====

    @PostMapping("/draft/iniciar")
    @Operation(summary = "Inicia o draft: os 2 jogadores de menor tier viram capitães")
    public ResponseEntity<DraftState> iniciarDraft() {
        List<Jogador> lobby = jogadorRepository.findAll();
        calcularMedias(lobby);
        DraftState draft = balanceadorService.iniciarDraft(lobby);
        notificarAtualizacaoGeral();
        return ResponseEntity.ok(draft);
    }

    @GetMapping("/draft")
    @Operation(summary = "Estado atual do draft")
    public ResponseEntity<DraftState> estadoDraft() {
        DraftState draft = balanceadorService.getDraftAtual();
        if (draft == null) {
            throw new IllegalStateException("Nenhum draft em andamento.");
        }
        return ResponseEntity.ok(draft);
    }

    @PostMapping("/draft/pick")
    @Operation(summary = "Capitão da vez escolhe um jogador")
    public ResponseEntity<DraftState> pickDraft(@RequestParam String capitao, @RequestParam String escolhido) {
        DraftState draft = balanceadorService.pickJogador(capitao, escolhido);
        notificarAtualizacaoGeral();
        return ResponseEntity.ok(draft);
    }

    @PostMapping("/resetar")
    public ResponseEntity<String> resetarLobby() {
        balanceadorService.limparDraft();
        balanceadorService.limparPartida();
        votoRepository.deleteAll();
        jogadorRepository.deleteAll(); // Limpa também os jogadores e reseta o status 'votou'

        notificarAtualizacaoGeral();

        return ResponseEntity.ok("Lobby e votos limpos no banco de dados!");
    }

    @GetMapping("/status-votacao")
    public ResponseEntity<Map<String, Object>> obterStatusVotacao() {
        List<Jogador> todos = jogadorRepository.findAll();

        List<String> votaram = new ArrayList<>();
        List<String> faltam = new ArrayList<>();

        for (Jogador j : todos) {
            if (j.isVotou()) {
                votaram.add(j.getNome());
            } else {
                faltam.add(j.getNome());
            }
        }

        Map<String, Object> response = new HashMap<>();
        response.put("votaram", votaram);
        response.put("faltam", faltam);
        response.put("totalVotaram", votaram.size());
        response.put("totalJogadores", todos.size());
        response.put("partidaGerada", balanceadorService.getPartidaAtual() != null);

        return ResponseEntity.ok(response);
    }

    // Quando o 10º jogador finaliza os votos, o servidor já gera os times para todo mundo
    private void gerarPartidaSeTodosVotaram() {
        try {
            List<Jogador> lobby = jogadorRepository.findAll();
            boolean todosVotaram = lobby.size() == 10 && lobby.stream().allMatch(Jogador::isVotou);
            if (todosVotaram && balanceadorService.getPartidaAtual() == null) {
                calcularMedias(lobby);
                balanceadorService.setPartidaAtual(balanceadorService.balancearTimes(lobby));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void calcularMedias(List<Jogador> lobby) {
        for (Jogador j : lobby) {
            double media = votoRepository.findByAlvo(j).stream()
                    .mapToDouble(Voto::getTier)
                    .average()
                    .orElse(3.0);
            j.setHabilidadeMedia(media);
        }
    }

    private void notificarAtualizacaoGeral() {
        try {
            ResponseEntity<Map<String, Object>> responseEntity = obterStatusVotacao();
            messagingTemplate.convertAndSend("/topic/status", responseEntity.getBody());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}