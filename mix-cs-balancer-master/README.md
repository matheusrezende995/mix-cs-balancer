# 🎯 Mix CS Balancer
link para acesso: https://mix-cs-balancer-1.onrender.com
> Aplicação web full-stack desenvolvida com **Spring Boot** e **WebSockets** para gerenciar lobbies de partidas customizadas (Mix / PCW de CS2), automatizar o ecossistema de jogadores em tempo real e realizar o **balanceamento inteligente e justo de 2 times (5v5)**.

---

## 🚀 Sobre o Projeto

O **Mix CS Balancer** nasceu para resolver o problema clássico das partidas entre amigos: criar times desequilibrados, gerenciar o lobby manualmente e perder tempo decidindo quem joga com quem. 

A aplicação entrega uma experiência fluida e em tempo real (via WebSockets), onde os jogadores entram no lobby, o sistema processa os dados de forma assíncrona, valida as regras de negócio de ponta a ponta e gera dois times perfeitamente equilibrados com base em algoritmos de combinação.

---

## 🛠️ Tecnologias e Arquitetura

O projeto foi construído seguindo boas práticas de mercado e padrões de arquitetura corporativa:

* **Linguagem:** Java 17
* **Backend:** Spring Boot 3 (Spring Web, Spring Data JPA, Spring WebSocket)
* **Comunicação em Tempo Real:** STOMP Protocol, SockJS & WebSockets
* **Tratamento de Erros & Padrões:** DTOs (Data Transfer Objects), `@RestControllerAdvice` (Global Exception Handler)
* **Banco de Dados:** H2 embutido (padrão, grátis) — MySQL ou PostgreSQL opcionais via variáveis de ambiente
* **Gerenciador de Dependências:** Maven
* **Frontend:** HTML5, CSS3, JavaScript (Vanilla JS, SockJS Client, STOMP Client, Fetch API)
* **Containerização:** Docker (`Dockerfile` multi-stage)
* **Hospedagem / Deploy:** Render / Nuvem

---

## 📋 Status do Desenvolvimento & Funcionalidades

### ✅ Concluído & Implementado

- [x] **Comunicação em Tempo Real (WebSockets + STOMP)**
  - Substituição completa de polling por *Server-Push* via WebSocket, atualizando o lobby e contadores instantaneamente para todos os clientes conectados.
- [x] **Padronização da API e Tratamento Global de Erros**
  - Implementação de `ErroResponseDTO` e um tratador global de exceções (`@RestControllerAdvice`), garantindo respostas JSON padronizadas e limpas para o front-end.
- [x] **Persistência de Dados Relacional (Spring Data JPA + MySQL)**
  - Mapeamento objeto-relacional (`@Entity`) de Jogadores e Votos, substituindo armazenamento em memória por um banco de dados relacional robusto.
- [x] **Algoritmo de Balanceamento Inteligente**
  - Implementação do `BalanceadorService` utilizando lógica combinatória para calcular e equilibrar a soma/média de tiers de dois times (5v5) com o mínimo de desvio.
- [x] **Endpoints RESTful (`MixController`)**
  - Rotas estruturadas para gerenciar entrada de jogadores, registro de votos, matriz de notas, cálculo de times e reset do lobby.
- [x] **Interface Web Responsiva (Frontend)**
  - Interface moderna consumindo a API e escutando eventos via WebSocket em tempo real.
- [x] **Containerização e Deploy (Docker)**
  - Configuração de `Dockerfile` otimizado para empacotar a aplicação pronta para ambientes em nuvem.

---

### 🚀 Próximas Funcionalidades (Roadmap)

- [ ] **Sistema de Escolha de Mapas (Veto / Pick & Ban)** — Votação interativa para eliminação de mapas da pool do CS2.
- [ ] **Histórico e Registro de Partidas** — Tabela para salvar confrontos realizados e placares.
- [ ] **Estatísticas e KDR por Jogador** — Módulo de winrate e desempenho individual.
- [ ] **Perfis Permanentes & Autenticação** — Cadastro fixo e histórico acumulado por temporada.
- [ ] **Integração com Discord (Bot)** — Notificações automáticas e movimentação para salas de voz.

---

## ⚙️ Como Executar Localmente

**Com Docker (recomendado):**
```bash
docker compose up --build
```
Abra http://localhost:8080 — documentação da API em http://localhost:8080/swagger-ui.html

**Sem Docker** (Java 17 + Maven):
```bash
mvn spring-boot:run
```

**Com MySQL de verdade (opcional):**
```bash
docker compose -f docker-compose.yml -f docker-compose.mysql.yml up --build
```

Por padrão o app usa um banco H2 em memória: não precisa instalar nada, e como o lobby é temporário, perder os dados ao reiniciar não atrapalha.
Para usar um banco externo, defina `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD`.

---

## 🌐 Deploy Grátis (Render)

1. Suba o projeto para um repositório no GitHub.
2. No [Render](https://render.com): **New + → Blueprint** → escolha o repositório (ele lê o `render.yaml`).
   Ou **New + → Web Service** → runtime **Docker** → plano **Free**.
3. Não precisa configurar variáveis nem banco. Em ~5 min o site estará em `https://mix-cs-balancer.onrender.com` (ou o nome que você escolher).

**Limites do plano grátis:** o serviço "dorme" após 15 min sem acesso e a primeira visita seguinte leva cerca de 1 minuto para acordar.
Para evitar isso, crie um monitor gratuito (ex.: UptimeRobot) fazendo ping a cada 5 min em `/api/health`.
Detalhe: o plano grátis tem 750 horas/mês por workspace; mantendo o serviço acordado 24/7 esse limite é atingido em ~31 dias, então prefira o ping só no horário de jogo.

---

## 📡 Endpoints da API

Documentação interativa: `/swagger-ui.html` · JSON OpenAPI: `/api-docs`

| Método | Rota | Descrição |
|---|---|---|
| GET | `/api/health` | Health check |
| GET | `/api/jogadores` | Lista jogadores do lobby |
| POST | `/api/entrar?nome=` | Entra no lobby (máx. 10) |
| DELETE | `/api/jogadores/{nome}` | Sai do lobby |
| POST | `/api/votar?autor=&alvo=&tier=` | Vota no tier (1 a 5) de outro jogador |
| POST | `/api/finalizar-votos?autor=` | Trava os votos do jogador |
| GET | `/api/status-votacao` | Quem já votou / falta votar |
| GET | `/api/votos-concluidos-count` | Quantos já finalizaram |
| GET | `/api/votos-detalhados` | Matriz autor → alvo → tier |
| GET | `/api/balancear` | Calcula os 2 times 5v5 mais equilibrados |
| POST | `/api/draft/iniciar` | Inicia draft de capitães |
| GET | `/api/draft` | Estado do draft |
| POST | `/api/draft/pick?capitao=&escolhido=` | Capitão da vez escolhe jogador |
| POST | `/api/resetar` | Limpa lobby, votos e draft |

WebSocket (STOMP/SockJS): conectar em `/ws-mix` e assinar `/topic/status`.

Erros de regra de negócio retornam `400` com `{"mensagem": "..."}`.
