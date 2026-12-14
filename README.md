# FullFast — Plataforma de Deploy e Automação de Infraestrutura (Terabits)

> **Do repositório GitHub ao ar em minutos.** Plataforma *self-service* interna de deploy e automação DevOps (inspirada em Vercel/Render) desenvolvida pela equipe **Terabits** no Projeto Integrador da formação **FAP DevOps**.

![Status](https://img.shields.io/badge/Status-MVP%20Validado%20E2E-10B981)
![Java](https://img.shields.io/badge/Back--end-Java%2025%20%7C%20Spring%20Boot%204-2563EB)
![React](https://img.shields.io/badge/Front--end-React%2019%20%7C%20Vite%208-0EA5E9)
![Docker](https://img.shields.io/badge/Infra-Docker%20%2B%20SSH%2FSFTP-2496ED)
![CI/CD](https://img.shields.io/badge/CI%2FCD-GitHub%20Actions%20%2B%20GHCR-111827)

---

## O que é

O **FullFast** elimina acessos manuais por SSH à VPS e o gerenciamento inseguro de arquivos `.env` na mão. Pelo painel web, o desenvolvedor autentica com a conta **GitHub**, conecta um repositório com `Dockerfile`, cadastra variáveis secretas criptografadas e acompanha todo o ciclo de build, publicação, logs e rollback em 1 clique.

| Dimensão | Processo Manual Anterior | Com o FullFast |
| :--- | :--- | :--- |
| **Acesso à VPS** | SSH manual na máquina de produção | Painel web (zero acesso manual à VPS) |
| **Segredos (`.env`)** | Editados em texto puro no servidor | Criptografia **AES-256-GCM** no banco + entrega via SFTP (`chmod 600`) |
| **Build & Deploy** | Comandos manuais propensos a erro | Pipeline automatizada (**GitHub Actions → GHCR → SSH/Docker**) |
| **Rollback** | Recriação manual lenta | **Rollback em 1 clique** reaplicando tag imutável do GHCR |
| **Observabilidade** | Abrir terminal pra rodar `docker logs` | Leitura de logs ao vivo direto pela API e painel |
| **Custo no MVP** | Dependência de nuvem paga | **Custo zero** via VPS simulada em Docker-in-Docker (`4000–4020`) |

---

## Arquitetura

```mermaid
flowchart LR
    DEV["Dev (Navegador)"] --> FE["Front-end<br/>React 19 + Vite 8 (:5173)"]
    FE -->|"REST + JWT (Proxy /api)"| BE["Back-end API<br/>Java 25 + Spring Boot 4 (:8080)"]
    BE -->|"JPA + Flyway"| DB[("H2 Dev / PostgreSQL Prod")]
    BE -->|"workflow_dispatch + polling"| GHA["GitHub Actions<br/>Testes + Docker Build"]
    GHA -->|"Push tag imutavel"| GHCR["GitHub Container Registry"]
    BE -->|"SFTP .env (chmod 600)<br/>SSH docker pull / run"| VPS["Execution Server<br/>Docker-in-Docker + OpenSSH (:2222)"]
    GHCR -->|"docker pull"| VPS
    VPS -->|"Porta alocada (4000-4020)"| APP["App Online (localhost:Porta)"]
```

---

## Estrutura do Repositório

```text
FullFast/
├── back-end/api/                 # API Java 25 + Spring Boot 4 (T1–T9, Swagger, Flyway, Dockerfile)
├── front-end/                    # Painel React 19 + Vite 8 + Tailwind 4 + Product Tour (driver.js)
├── infra/
│   ├── execution-server/         # VPS simulada local (Docker-in-Docker + OpenSSH ED25519 + SFTP)
│   └── workflow-templates/       # Template oficial .github/workflows/deploy.yml para apps clientes
└── .github/workflows/            # Esteiras oficiais: backend-ci.yml e frontend-ci.yml
```

---

## Funcionalidades Implementadas

- **Autenticação GitHub OAuth 2.0 + JWT (`T4`):** login corporativo sem dependência de serviços terceiros, armazenando o token GitHub criptografado no banco.
- **Listagem e Importação de Repositórios (`T5`):** consulta direta dos repositórios da conta GitHub autenticada.
- **Gestão de Aplicações & Alocação de Portas (`T6`):** CRUD completo com geração segura de `slug` e alocação automática de porta livre na faixa `4000–4020`.
- **Cofre de Segredos AES-256-GCM (`T3` + `T7`):** variáveis cifradas com IV aleatório e `authTag` (API sempre retorna `maskedValue: "********"`).
- **Orquestração, Execução Remota, Rollback & Logs (`T8` + `T9`):** disparo de `workflow_dispatch`, polling de status, envio SFTP de `.env` (`chmod 600`), execução segura na rede `fullfast-net`, rollback via imagem do GHCR e endpoint de logs ao vivo.
- **Documentação Interativa:** Swagger / OpenAPI disponível em `http://localhost:8080/swagger-ui.html`.
- **Onboarding Interativo (Front-end):** *Product Tour* em 4 passos na primeira visita (`driver.js`) com botão `?` na barra superior para repetir o guia.

---

## Como Rodar Localmente

### Pré-requisitos
- Docker + Docker Compose
- Java 25 (ou rodar o back-end via `back-end/api/Dockerfile`)
- Node.js 22+
- Um **GitHub OAuth App** (callback `http://localhost:5173/auth/callback`) para o modo real

### 1. Subir o Servidor de Execução (VM Local)
```bash
mkdir -p infra/execution-server/keys
ssh-keygen -t ed25519 -N "" -C "fullfast-devops-local" -f infra/execution-server/keys/id_ed25519
cp infra/execution-server/keys/id_ed25519.pub infra/execution-server/keys/authorized_keys

docker compose -f infra/execution-server/compose.yaml up -d --build
ssh-keyscan -p 2222 127.0.0.1 > infra/execution-server/keys/known_hosts
```

### 2. Subir o Back-end Java (`:8080`)
Copie `back-end/api/.env.example` para `back-end/api/.env` e preencha as credenciais locais (`MASTER_ENCRYPTION_KEY` e `JWT_SECRET` em **Base64 ≥ 32 bytes**, geráveis com `openssl rand -base64 32`; `MIN_PORT=4000`; `MAX_PORT=4020`; `SSH_HOST=127.0.0.1`; `SSH_PORT=2222`; `SSH_USERNAME=terabits` e caminhos de `id_ed25519` e `known_hosts`).

```bash
cd back-end/api
./mvnw -B -ntp clean package -DskipTests
SPRING_PROFILES_ACTIVE=dev java -Xmx256m -jar target/api-0.0.1-SNAPSHOT.jar
```
- Healthcheck: `http://localhost:8080/api/health`
- Swagger UI: `http://localhost:8080/swagger-ui.html`

### 3. Subir o Front-end (`:5173`)
Copie `front-end/.env.example` para `front-end/.env`. O `vite.config.js` já possui proxy `/api → http://localhost:8080` para desenvolvimento local sem erro de CORS.

```bash
cd front-end
npm ci

# Modo real conectado ao Back-end Java + GitHub OAuth:
VITE_USE_MOCK=false VITE_API_URL=/api VITE_GITHUB_CLIENT_ID=<SEU_CLIENT_ID> npm run dev

# Ou modo simulado (sem precisar subir Back-end/VM):
VITE_USE_MOCK=true npm run dev
```

---

## Testes & Pipelines CI/CD

| Suíte / Workflow | Comando / Gatilho | Escopo |
| :--- | :--- | :--- |
| **Back-end Unit & Integration** | `cd back-end/api && ./mvnw -B -ntp clean verify` | **142 testes** (AES-256-GCM, JPA, dispatch, polling, concorrência, rollback) |
| **Integração SSH/SFTP/Docker** | `RUN_SSH_INTEGRATION_TESTS=true ./mvnw test -Dtest="com.api.integration.ssh.*Test"` | **34 testes reais** contra o `fullfast-execution-server` |
| **Front-end Lint & Build** | `cd front-end && npm run lint && npm run build` | `oxlint` + build de produção Vite |
| **GitHub Actions** | `.github/workflows/backend-ci.yml` e `frontend-ci.yml` | Testes automatizados + build/validação da imagem Docker multi-stage |

### Para habilitar deploy em um repositório cliente
Adicione no repositório alvo apenas:
1. Um `Dockerfile` na raiz.
2. O workflow `.github/workflows/deploy.yml` baseado em [`infra/workflow-templates/deploy.yml`](infra/workflow-templates/deploy.yml).

---

## Regra de Ouro de Segurança
- **Nunca versione `.env` nem chaves SSH privadas** (ambos estão protegidos no `.gitignore`).
- Mantenha `MASTER_ENCRYPTION_KEY` e `JWT_SECRET` com entropia real (`openssl rand -base64 32`).
- Use o ambiente local (`127.0.0.1`) apenas para testes e demonstrações; em produção, exponha o tráfego atrás de proxy reverso com HTTPS e ative *Branch Protection* na `main`.
