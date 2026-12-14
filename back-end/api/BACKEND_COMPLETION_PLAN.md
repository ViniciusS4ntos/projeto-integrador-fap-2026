# Plano de conclusão do backend - FullFast

## 1. Objetivo

Este documento define o que falta implementar no backend para transformar o estado atual em uma API completa, segura e documentada para o frontend da plataforma FullFast.

O backend já possui uma base importante:

- Spring Boot.
- Spring Security.
- Autenticação por JWT.
- Login OAuth com GitHub.
- Consulta de repositórios GitHub.
- Criptografia AES-256-GCM.
- Entidades JPA para usuários, aplicações, deploys e variáveis.
- Infraestrutura de execução baseada em Docker, SSH e SFTP.
- CI de build e testes.

O trabalho restante está concentrado em quatro áreas:

1. Exposição dos recursos de aplicação, variáveis e deploy pela API.
2. Integração com GitHub Actions, GHCR e Docker.
3. Integração efetiva com SSH/SFTP.
4. Documentação completa no Swagger/OpenAPI.

---

## 2. Arquitetura alvo

```mermaid
flowchart LR
    F[Frontend React] -->|JWT| B[API Spring Boot]
    B -->|OAuth e API REST| G[GitHub]
    B -->|Persistência| DB[(Banco de dados)]
    B -->|Disparo do workflow| GA[GitHub Actions]
    GA -->|Build e teste| I[Imagem Docker]
    I -->|Publicação| GHCR[GHCR]
    B -->|SFTP| VPS[Servidor de execução]
    B -->|SSH| VPS
    VPS -->|docker pull/run| GHCR
    VPS -->|Containers| APP[Aplicações]
```

O backend deve funcionar como controlador central do sistema. Ele será responsável por:

- Validar identidade e autorização.
- Persistir a configuração das aplicações.
- Guardar o histórico de deploy.
- Criptografar secrets.
- Disparar pipelines no GitHub.
- Monitorar o resultado do build.
- Enviar arquivos e executar comandos na VPS.
- Registrar logs, erros e rollback.

---

## 3. Organização recomendada

### Pacotes

```text
controller
service
repository
entity
dto
  request
  response
exception
integration
  github
  ssh
  docker
config
```

### Regra de responsabilidade

- Controllers: autenticação HTTP, validação e encaminhamento.
- Services: regras de negócio.
- Repositories: acesso ao banco.
- Integrations: comunicação externa.
- DTOs: contratos públicos da API.
- Entities: modelo persistido.

Os controllers não devem acessar repositórios diretamente nem executar comandos SSH.

---

## 4. Modelos de resposta da API

Entidades JPA não devem ser usadas diretamente como request ou response.

### ApplicationResponse

```json
{
  "id": 1,
  "name": "API Clientes",
  "slug": "api-clientes-a8fb19c3",
  "repoOwner": "terabits",
  "repoName": "api-clientes",
  "branch": "main",
  "workflowFile": ".github/workflows/deploy.yml",
  "internalPort": 3000,
  "externalPort": 4001,
  "status": "ONLINE",
  "currentStep": 5,
  "lastDeployTag": "deploy-12",
  "lastDeployAt": "2026-12-11T01:50:00Z",
  "envVariables": [],
  "deployments": []
}
```

### EnvVariableResponse

```json
{
  "id": 101,
  "key": "DATABASE_URL",
  "updatedAt": "2026-12-11T01:50:00Z"
}
```

O valor da variável não deve aparecer em nenhuma resposta da API.

### DeploymentResponse

```json
{
  "id": 12,
  "deployId": "deploy-12",
  "imageTag": "deploy-12",
  "status": "SUCCEEDED",
  "rollback": false,
  "triggeredBy": "Carlos Eduardo",
  "startedAt": "2026-12-11T01:48:00Z",
  "finishedAt": "2026-12-11T01:50:00Z",
  "errorMessage": null
}
```

---

## 5. Contratos da API

### 5.1. Autenticação

```text
POST /api/auth/github
GET  /api/auth/me
```

Implementação atual:

- `AuthController`
- `AuthService`
- `GitHubAuthClient`
- `JwtService`

O backend deve continuar usando OAuth do GitHub e JWT próprio.

O token completo do GitHub não pode ser retornado ao frontend.

Os dois contratos principais são:

```json
{
  "code": "codigo-retornado-pelo-github"
}
```

```json
{
  "token": "jwt-da-plataforma",
  "expiresIn": 86400000,
  "user": {
    "id": 1,
    "githubLogin": "usuario",
    "name": "Nome",
    "email": "usuario@email.com"
  }
}
```

### 5.2. Aplicações

```text
GET    /api/applications
POST   /api/applications
GET    /api/applications/{id}
PUT    /api/applications/{id}
DELETE /api/applications/{id}
```

DTOs necessários:

- `CreateApplicationRequest`
- `UpdateApplicationRequest`
- `ApplicationResponse`

Campos de criação:

- `name`
- `repoOwner`
- `repoName`
- `branch`
- `workflowFile`
- `internalPort`
- `envVariables`

Regras:

- O nome não pode estar vazio.
- Proprietário e repositório são obrigatórios.
- O owner autenticado deve ser associado à aplicação.
- Branch vazia deve usar `main`.
- Porta interna deve ser um valor válido.
- Porta externa deve ser única e alocada automaticamente.
- Slug deve ser único.
- Apenas o proprietário pode ler, alterar ou excluir a aplicação.
- Exclusão deve remover ou desassociar variáveis e, conforme a política escolhida, deploys.

### 5.3. Variáveis de ambiente

```text
GET    /api/applications/{applicationId}/env
POST   /api/applications/{applicationId}/env
PUT    /api/applications/{applicationId}/env/{envId}
DELETE /api/applications/{applicationId}/env/{envId}
```

DTO de criação e atualização:

```json
{
  "key": "DATABASE_URL",
  "value": "valor-do-secret"
}
```

Regras:

- Chave obrigatória.
- Nome válido para variável de ambiente.
- Chave normalizada em maiúsculas.
- Uma aplicação não pode possuir duas variáveis com a mesma chave.
- Valor obrigatório.
- Valor criptografado com `CryptoService`.
- Texto, IV e tag devem ser persistidos separadamente.
- Nunca retornar o valor descriptografado.

O backend já possui a entidade [EnvVariable.java](back-end/api/src/main/java/com/api/entity/EnvVariable.java) e os métodos necessários de criptografia em [CryptoService.java](back-end/api/src/main/java/com/api/service/CryptoService.java).

### 5.4. Deploy

```text
POST /api/applications/{applicationId}/deploy
GET  /api/applications/{applicationId}/deployments
GET  /api/deployments/{deploymentId}
POST /api/deployments/{deploymentId}/rollback
GET  /api/applications/{applicationId}/logs?lines=100
```

`POST /deploy` deve criar o registro antes de disparar o pipeline.

Fluxo:

```text
Criar deployment com status PENDING
    |
    v
Descriptografar token GitHub
    |
    v
Disparar workflow_dispatch
    |
    v
Atualizar status para RUNNING
    |
    v
Monitorar resultado
    |
    v
Atualizar status para SUCCEEDED ou FAILED
```

Não permitir dois deploys ativos para a mesma aplicação simultaneamente.

### 5.5. Logs

Resposta sugerida:

```json
{
  "applicationId": 1,
  "lines": 100,
  "logs": "conteudo dos logs"
}
```

Alternativamente, o frontend já espera uma resposta simples contendo `logs`.

---

## 6. Estados

### Estados da aplicação

- `CREATED`
- `QUEUED`
- `BUILDING`
- `DEPLOYING`
- `ONLINE`
- `FAILED`
- `STOPPED`

### Estados do deployment

- `PENDING`
- `RUNNING`
- `SUCCEEDED`
- `FAILED`
- `ROLLBACK`
- `CANCELLED`

Os enums e o Swagger devem usar exatamente os mesmos nomes.

Caso o frontend permaneça em português, a tradução deve ser feita no frontend ou em um mapper, não por duplicidade de estados no backend.

---

## 7. Integração com GitHub Actions

O backend deve implementar o endpoint de `workflow_dispatch` da API do GitHub.

Endpoint GitHub:

```text
POST /repos/{owner}/{repo}/actions/workflows/{workflow}/dispatches
```

Payload:

```json
{
  "ref": "main",
  "inputs": {
    "deployment_id": "12",
    "image_tag": "deploy-12"
  }
}
```

Responsabilidades do serviço:

- Descriptografar o token GitHub do usuário.
- Resolver o repositório informado na aplicação.
- Validar a existência do workflow.
- Enviar o dispatch.
- Tratar erros de autenticação e acesso.
- Associar o workflow ao deployment.
- Atualizar o status por polling ou webhook.

O workflow do GitHub deve:

1. Fazer checkout do repositório.
2. Executar testes.
3. Construir a imagem Docker.
4. Gerar uma tag versionada.
5. Publicar no GHCR.
6. Informar o backend sobre o resultado.

As opções de monitoramento são:

- Polling da API do GitHub.
- Webhook assinado.
- Callback HTTP autenticado.

Para o MVP, polling é suficiente. Para um ambiente mais robusto, webhook é preferível.

---

## 8. Integração SSH/SFTP

O projeto já possui configuração SSH em [AppProperties.java](back-end/api/src/main/java/com/api/config/AppProperties.java).

O servidor de laboratório já está preparado em [infra/execution-server/](infra/execution-server/):

- OpenSSH.
- SFTP.
- Docker Engine.
- Rede `fullfast-net`.
- Portas `4000-4020`.
- Volume persistente das aplicações.

A integração final pode ser dividida em um `DeploymentExecutionService` com três componentes:

### SSH

- Conexão por chave privada.
- Host conhecido.
- Timeout de conexão.
- Timeout de comando.
- Validação de resultado dos comandos.

### SFTP

- Transferência do arquivo `.env`.
- Diretório no caminho `/opt/terabits/apps/{slug}`.
- Permissão `600`.
- Remoção segura de arquivos temporários.

### Docker

- `docker pull`.
- `docker stop`.
- `docker rm`.
- `docker run`.
- `docker logs`.
- `docker ps`.

Exemplo de execução conceitual:

```text
Criar diretório da aplicação
Enviar .env por SFTP
Baixar imagem pelo GHCR
Parar container anterior
Remover container anterior
Iniciar novo container
Mapear porta interna para porta externa
Validar container
Atualizar aplicação como ONLINE
```

O rollback deve repetir o fluxo usando a imagem de um deployment anterior e não apagar o histórico.

---

## 9. Segurança

Todos os endpoints, exceto healthcheck, login GitHub e documentação Swagger, devem exigir autenticação JWT.

Adicionar verificações em cada serviço:

```text
application.owner.id == usuário autenticado
```

Isso é obrigatório para:

- Listagem.
- Detalhes.
- Alteração.
- Exclusão.
- Variáveis.
- Deploy.
- Rollback.
- Logs.

Outras melhorias necessárias:

- Configurar CORS.
- Validar tamanho máximo dos payloads.
- Usar parâmetros preparados pelo JPA.
- Não registrar valores de variáveis em logs.
- Não retornar exceptions técnicas ao cliente.
- Não expor a chave mestra.
- Não expor o access token GitHub.
- Bloquear login por senha no backend real.
- Usar HTTPS em produção.
- Usar secrets fora do repositório.
- Validar host conhecido do servidor SSH.
- Limitar diretórios acessíveis por SFTP.

---

## 10. Swagger/OpenAPI

Adicionar ao `pom.xml` o starter do SpringDoc compatível com a versão do Spring Boot:

```xml
<dependency>
    <groupId>org.springdoc</groupId>
    <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
</dependency>
```

A versão deve ser compatível com Spring Boot 4 e deve ser definida no processo de implementação.

O Swagger deverá apresentar:

- Informações da API.
- Servidor local.
- Segurança Bearer JWT.
- Todos os DTOs.
- Todos os códigos de resposta.
- Exemplos de request e response.
- Respostas de erro.
- Agrupamento por tags.

Configuração mínima:

```java
@Bean
public OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("FullFast API")
            .description("API da plataforma de deploy FullFast")
            .version("1.0"))
        .addSecurityItem(
            new SecurityRequirement().addList("Bearer Authentication")
        )
        .components(new Components()
            .addSecuritySchemes(
                "Bearer Authentication",
                new SecurityScheme()
                    .type(SecuritySchemeType.HTTP)
                    .scheme("bearer")
                    .bearerFormat("JWT")
            ));
}
```

Rotas públicas no Spring Security:

```text
/api/health
/api/auth/github
/swagger-ui/**
/swagger-ui.html
/v3/api-docs/**
```

URL após a configuração:

```text
http://localhost:8080/swagger-ui/index.html
```

Usar anotações como:

- `@Tag`
- `@Operation`
- `@ApiResponse`
- `@ApiResponses`
- `@Schema`
- `@ExampleObject`
- `@Parameter`

---

## 11. Tratamento de erros

O `GlobalExceptionHandler` deve fornecer respostas consistentes.

Estrutura sugerida:

```json
{
  "timestamp": "2026-12-11T01:50:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Dados inválidos.",
  "path": "/api/applications",
  "details": {}
}
```

Status esperados:

- `400`: dados inválidos.
- `401`: JWT ausente ou inválido.
- `403`: usuário sem acesso ao recurso.
- `404`: aplicação, variável ou deploy inexistente.
- `409`: conflito ou deploy simultâneo.
- `502`: falha GitHub, SSH ou Docker.
- `500`: erro interno não esperado.

No Swagger, cada endpoint deve declarar pelo menos:

- `200`, `201` ou `204`, conforme o contrato.
- `400`
- `401`
- `403`
- `404`
- `409`, quando aplicável.
- `500` ou `502`.

Não deve haver retorno da stacktrace ou mensagens internas.

---

## 12. Configuração de ambiente

O backend precisa validar todas as propriedades obrigatórias na inicialização.

Configurações necessárias:

```properties
# Banco
DB_URL
DB_USERNAME
DB_PASSWORD
DB_DDL_AUTO

# Segurança
MASTER_ENCRYPTION_KEY
JWT_SECRET
JWT_EXPIRATION_MS

# GitHub
GITHUB_CLIENT_ID
GITHUB_CLIENT_SECRET
GITHUB_API_URL
GITHUB_AUTH_URL
GITHUB_TOKEN_URL

# Portas
MIN_PORT
MAX_PORT

# SSH
SSH_HOST
SSH_PORT
SSH_USERNAME
SSH_PRIVATE_KEY_PATH
SSH_KNOWN_HOSTS_PATH
SSH_CONNECTION_TIMEOUT_MS
SSH_COMMAND_TIMEOUT_MS

# Execução
VPS_APPS_DIR
VPS_DOCKER_NETWORK
VPS_PUBLIC_URL_BASE
```

Os valores não devem possuir defaults vazios em ambiente de produção.

Para desenvolvimento local, H2 pode continuar como fallback. PostgreSQL é necessário para a validação completa do modelo.

---

## 13. Validação e testes

### Testes unitários

- Criptografia e descriptografia.
- Geração e validação JWT.
- Criação de slug.
- Alocação de porta.
- Validação de variáveis.
- Controle de acesso.
- Criação de deployment.
- Criação de rollback.

### Testes de controller

Usar `@WebMvcTest` ou configuração equivalente:

- Login.
- CRUD de aplicações.
- CRUD de variáveis.
- Deploy.
- Rollback.
- Logs.
- Respostas de erro.
- Segurança Bearer.

### Testes de integração

- Persistência JPA.
- Propriedades de configuração.
- GitHub API por mock.
- SSH por servidor de teste.
- SFTP por servidor de teste.
- Docker em ambiente controlado.

### Testes ponta a ponta

```text
Login
Listar repositórios
Criar aplicação
Cadastrar variável
Disparar deploy
Acompanhar build
Confirmar container ativo
Consultar logs
Executar rollback
Excluir aplicação
```

---

## 14. Melhorias técnicas relacionadas

- Migrar o schema com Flyway.
- Usar PostgreSQL em ambiente persistente.
- Configurar Redis apenas quando houver necessidade real.
- Configurar timeouts no `RestClient`.
- Configurar Retry limitado para integrações externas.
- Configurar correlation ID para rastrear deploys.
- Configurar logs estruturados.
- Definir limite de linhas de logs.
- Configurar healthcheck funcional.
- Publicar métricas básicas.
- Configurar profile `dev`, `test` e `prod`.
- Remover credenciais dos arquivos `.env`.
- Corrigir o Dockerfile quando necessário para Java 25.
- Criar testes no CI antes da entrega.

---

## 15. Ordem de implementação

### Fase 1 - Contratos e segurança

1. Adicionar SpringDoc.
2. Configurar OpenAPI.
3. Configurar segurança do Swagger.
4. Criar DTOs de aplicação e deploy.
5. Padronizar respostas de erro.
6. Configurar CORS.
7. Finalizar autorização por proprietário.

### Fase 2 - Aplicações e variáveis

1. Criar `ApplicationController`.
2. Criar `ApplicationService`.
3. Criar regras de slug e porta.
4. Criar `EnvVariableController`.
5. Criar `EnvVariableService`.
6. Integrar criptografia.
7. Implementar testes.

### Fase 3 - Deploy

1. Criar `DeploymentController`.
2. Criar `DeploymentService`.
3. Criar estados e transições.
4. Criar histórico de deploy.
5. Impedir deploy simultâneo.
6. Implementar rollback.
7. Implementar endpoint de logs.

### Fase 4 - Integrações

1. Implementar GitHub Actions dispatch.
2. Implementar polling ou webhook.
3. Implementar serviço SSH.
4. Implementar serviço SFTP.
5. Implementar execução Docker.
6. Integrar atualização de status.
7. Implementar segurança dos secrets.

### Fase 5 - Conclusão

1. Completar Swagger.
2. Adicionar exemplos e respostas.
3. Criar testes de integração.
4. Executar build completo.
5. Validar fluxo ponta a ponta.
6. Revisar segurança.
7. Documentar configuração e execução.

---

## 16. Critérios de conclusão

O backend pode ser considerado concluído somente quando:

- Todos os endpoints usados pelo frontend existem.
- Todas as operações exigem o JWT apropriado.
- Apenas o proprietário manipula sua aplicação.
- Variáveis são persistidas criptografadas.
- O valor real das variáveis não aparece em respostas ou logs.
- Deploy cria e atualiza um registro real.
- GitHub Actions é disparado pelo backend.
- GHCR recebe imagens versionadas.
- SSH/SFTP acessa o servidor de execução.
- Docker inicia a aplicação na porta correta.
- Logs podem ser consultados pela API.
- Rollback restaura uma versão anterior.
- Erros são padronizados.
- O Swagger documenta todos os contratos.
- Existe autenticação Bearer no Swagger.
- Testes unitários e de integração passam no CI.
