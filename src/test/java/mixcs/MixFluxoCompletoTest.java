package mixcs;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class MixFluxoCompletoTest {

    @Autowired
    MockMvc mvc;

    @Test
    void fluxoCompleto_lobby_votos_balanceamento_draft() throws Exception {
        mvc.perform(post("/api/resetar")).andExpect(status().isOk());
        mvc.perform(get("/api/health")).andExpect(status().isOk());

        // votação bloqueada antes de ter 10
        mvc.perform(post("/api/votar").param("autor", "p1").param("alvo", "p2").param("tier", "3"))
                .andExpect(status().isBadRequest());

        for (int i = 1; i <= 10; i++) {
            mvc.perform(post("/api/entrar").param("nome", "p" + i)).andExpect(status().isOk());
        }
        // duplicado e lobby cheio
        mvc.perform(post("/api/entrar").param("nome", "P1")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/entrar").param("nome", "p11")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/jogadores")).andExpect(jsonPath("$", hasSize(10)));

        // tier fora da faixa
        mvc.perform(post("/api/votar").param("autor", "p1").param("alvo", "p2").param("tier", "9"))
                .andExpect(status().isBadRequest());

        // todos votam em todos (tier = índice do alvo, de 1 a 5)
        for (int a = 1; a <= 10; a++) {
            for (int b = 1; b <= 10; b++) {
                if (a == b) continue;
                mvc.perform(post("/api/votar").param("autor", "p" + a).param("alvo", "p" + b)
                        .param("tier", String.valueOf((b % 5) + 1))).andExpect(status().isOk());
            }
            mvc.perform(post("/api/finalizar-votos").param("autor", "p" + a)).andExpect(status().isOk());
        }
        // voto travado
        mvc.perform(post("/api/votar").param("autor", "p1").param("alvo", "p2").param("tier", "2"))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/votos-concluidos-count")).andExpect(content().string("10"));
        mvc.perform(get("/api/status-votacao")).andExpect(jsonPath("$.totalVotaram").value(10))
                .andExpect(jsonPath("$.partidaGerada").value(true));

        mvc.perform(get("/api/balancear"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].jogadores", hasSize(5)))
                .andExpect(jsonPath("$[1].jogadores", hasSize(5)));

        // draft
        mvc.perform(get("/api/draft")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/draft/iniciar")).andExpect(status().isOk())
                .andExpect(jsonPath("$.disponiveis", hasSize(8)));
        mvc.perform(post("/api/draft/pick").param("capitao", "naoexiste").param("escolhido", "p1"))
                .andExpect(status().isBadRequest());

        mvc.perform(delete("/api/jogadores/p10")).andExpect(status().isOk());
        mvc.perform(get("/api/jogadores")).andExpect(jsonPath("$", hasSize(9)));

        mvc.perform(post("/api/resetar")).andExpect(status().isOk());
        mvc.perform(get("/api/jogadores")).andExpect(jsonPath("$", hasSize(0)));
    }
}
