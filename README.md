# asset-loan-system

Sistema de **empréstimo de equipamentos**: cadastro de equipamentos, empréstimo com
prazo de devolução, devolução com marcação de atraso, lista de disponíveis e de
empréstimos atrasados.

## Problema

Controlar "quem está com o quê e até quando" em planilha gera os erros clássicos:
o mesmo equipamento é emprestado para duas pessoas, ninguém sabe o que está livre e
o atraso só aparece quando alguém procura o item. As regras centrais aqui são:

- **Equipamento emprestado não pode ser emprestado de novo** (nem em manutenção):
  só `AVAILABLE` pode sair; o restante gera conflito `409`.
- **Devolução libera o equipamento** (volta a `AVAILABLE`) e marca `RETURNED_LATE`
  se passou do prazo, ou `RETURNED` se devolveu em dia (no dia do prazo conta como em dia).
- **Atraso é derivado da data:** empréstimo ativo com prazo vencido aparece em
  `/loans/overdue`, com `daysLate` calculado — sem precisar de um job atualizando status.
- **Garantia no banco:** índice único parcial no PostgreSQL impede dois empréstimos
  ativos para o mesmo equipamento, mesmo com requisições simultâneas.

## Funcionalidades

- Cadastrar equipamento (código único, categoria, número de série, localização)
- Listar equipamentos, filtrar por status e listar só os disponíveis
- Enviar para manutenção e retornar (só a partir de `AVAILABLE`/`MAINTENANCE`)
- Emprestar com responsável, e-mail, data e prazo obrigatórios
- Devolver registrando data e observações; histórico de empréstimos por equipamento
- Listar empréstimos ativos/atrasados/devolvidos, com `overdue` e `daysLate` no JSON
- Validação de entrada e erros JSON consistentes: `{"error":"mensagem","status":409}`
  (400 validação, 404 não encontrado, 409 conflito de regra)

## Stack e por que Java puro (sem framework)

- **Java 17+** (records, `switch` moderno, `java.time`)
- **HTTP:** `com.sun.net.httpserver`, o servidor HTTP que já vem no JDK
- **Banco:** PostgreSQL 16 via **JDBC puro** (driver oficial `org.postgresql:postgresql`), sem ORM
- **JSON:** parser/serializador mínimo escrito à mão em `util/Json.java`
- **Build:** script `build.sh` com `javac`/`java`, sem Maven/Gradle
- **Testes:** runner próprio (`main` + verificações), sem JUnit, rodando contra um repositório fake em memória

A escolha é proposital para estudo: sem framework, dá para enxergar o que o Spring Boot
faria por baixo dos panos — roteamento HTTP, serialização JSON, conexão JDBC, transação
e injeção de dependência manual no `Main`. A limitação também é clara: o parser JSON é
mínimo (objetos, arrays, strings, números, booleanos e `null`; não cobre todos os casos
extremos da RFC 8259) e não há pool de conexões, autenticação nem paginação. O passo
natural seguinte é migrar para Spring Boot + Maven (ver "Próximos passos").


## Estrutura

```
src/main/java/br/com/lucasvieira/assetloan/
  Main.java                 # bootstrap: lê variáveis de ambiente e sobe o servidor
  domain/Models.java        # records de domínio e enums
  domain/BusinessException.java  # erro de regra com status HTTP
  repository/               # interface de persistência + implementação JDBC
  service/                  # regras de negócio (testáveis sem banco)
  http/                     # handler/roteamento + utilidades HTTP/JSON
  util/Json.java            # JSON mínimo próprio
src/test/java/br/com/lucasvieira/assetloan/
  Fake*Repository.java      # repositório em memória para os testes
  *ServiceTest.java         # testes das regras (runner próprio)
sql/schema.sql              # tabelas, constraints, FKs e índices
sql/seed.sql                # dados fictícios de demonstração
docker-compose.yml          # somente o PostgreSQL 16
build.sh                    # compile | test | run | download-driver | clean
```



## Como rodar

Pré-requisitos: JDK 17+ e Docker (para o PostgreSQL). Sem Docker, qualquer
PostgreSQL 16 acessível serve — basta ajustar `DB_URL`.

```bash
# 1. Subir o PostgreSQL (schema.sql e seed.sql são aplicados na primeira criação do volume)
docker compose up -d

# 2. Baixar o driver JDBC do PostgreSQL para lib/ (não é versionado)
./build.sh download-driver

# 3. Configurar as variáveis de ambiente (a aplicação lê variáveis de ambiente;
#    ela NÃO lê o arquivo .env sozinha)
cp .env.example .env
export $(grep -v '^#' .env | xargs)

# 4. Compilar e rodar
./build.sh run
# -> asset-loan-system ouvindo em http://localhost:8082

# 5. Conferir
curl http://localhost:8082/health
```

Se o volume do Docker já existia e você quer reaplicar schema/seed do zero:
`docker compose down -v && docker compose up -d`. Alternativa manual, sem Docker:
`psql -h localhost -p 5434 -U app_user -d asset_loan -f sql/schema.sql` e depois o mesmo com `sql/seed.sql`.

### Variáveis de ambiente

| Variável | Padrão (`.env.example`) | Descrição |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5434/asset_loan` | URL JDBC do PostgreSQL |
| `DB_USER` | `app_user` | Usuário do banco |
| `DB_PASSWORD` | `app_password` | Senha do banco (só para estudo local) |
| `PORT` | `8082` | Porta HTTP da API |

### Testes

```bash
./build.sh test
```

Os testes exercitam as regras de negócio da camada de serviço contra um repositório
fake em memória — **não precisam de PostgreSQL nem do driver JDBC**. A data "de hoje"
é injetada no serviço, então os testes simulam vencimento/atraso sem esperar dias reais.

Resultado atual da suíte: **23 verificações passando, 0 falhando** (bloqueio de segundo
empréstimo, liberação na devolução, atraso derivado, manutenção, validações).

## Endpoints

| Método | Rota | Descrição |
|---|---|---|
| GET | `/health` | Saúde do serviço |
| POST | `/assets` | Cadastra equipamento (nasce `AVAILABLE`) |
| GET | `/assets?status=AVAILABLE\|LOANED\|MAINTENANCE\|RETIRED` | Lista equipamentos |
| GET | `/assets/available` | Só os disponíveis |
| GET | `/assets/{id}` | Detalhe do equipamento |
| POST | `/assets/{id}/maintenance` | `AVAILABLE` → `MAINTENANCE` |
| POST | `/assets/{id}/available` | `MAINTENANCE` → `AVAILABLE` |
| POST | `/loans` | Empresta equipamento disponível |
| GET | `/loans?status=ACTIVE\|RETURNED\|RETURNED_LATE\|OVERDUE&assetId=` | Lista empréstimos |
| GET | `/loans/overdue` | Empréstimos ativos atrasados |
| GET | `/loans/{id}` | Detalhe do empréstimo |
| POST | `/loans/{id}/return` | Devolve, libera e marca atraso se houver |

### Exemplos com curl

```bash
# Cadastrar equipamento
curl -X POST http://localhost:8082/assets \
  -H 'Content-Type: application/json' \
  -d '{"code":"NB-010","name":"Notebook ficticio","category":"Informatica",
        "serialNumber":"SN-FICTICIO-010","location":"Sala de estudo"}'

# Emprestar (troque assetId pelo id retornado; dueDate e obrigatorio)
curl -X POST http://localhost:8082/loans \
  -H 'Content-Type: application/json' \
  -d '{"assetId":5,"borrowerName":"Pessoa Exemplo",
        "borrowerEmail":"pessoa.exemplo@empresa-ficticia.com","dueDate":"2026-01-20"}'
# -> 201, "status": "ACTIVE", "overdue": false

# Tentar emprestar o mesmo equipamento de novo -> 409
curl -X POST http://localhost:8082/loans \
  -H 'Content-Type: application/json' \
  -d '{"assetId":5,"borrowerName":"Outra Pessoa","dueDate":"2026-01-22"}'

curl http://localhost:8082/assets/available
curl http://localhost:8082/loans/overdue

# Devolver (returnedAt e opcional; sem ele usa a data de hoje)
curl -X POST http://localhost:8082/loans/3/return \
  -H 'Content-Type: application/json' \
  -d '{"returnNotes":"Devolvido sem avarias (exemplo ficticio)"}'
# -> "status": "RETURNED" ou "RETURNED_LATE", e o equipamento volta a AVAILABLE
```

> O seed já traz um empréstimo ativo atrasado e um equipamento em manutenção,
> então `/loans/overdue` e `/assets/available` têm conteúdo logo após subir o banco.

## Decisões e limitações

- Empréstimo e devolução atualizam **empréstimo + status do equipamento na mesma
  transação JDBC**, para nunca existir empréstimo ativo com equipamento "disponível".
- O status do equipamento é gravado (consulta rápida de disponibilidade) e o atraso é
  **derivado** das datas na leitura — cada um onde faz mais sentido.
- Sem autenticação, paginação, pool de conexões, notificação de atraso ou testes de
  integração com o banco (os testes cobrem as regras via repositório fake).

## Próximos passos

- Migrar para **Spring Boot + Maven** mantendo as regras na camada de serviço
- Testes de integração com Testcontainers e teste de concorrência no empréstimo
- Cadastro de pessoas/setores em vez de nome livre de quem pegou emprestado
- Reserva de equipamento, renovação de prazo e histórico de manutenção
- Lembrete de devolução próxima/atrasada (e-mail ou mensagem)

## Aprendizados

- Regra de disponibilidade precisa de defesa em duas camadas: serviço (mensagem clara)
  e banco (índice único parcial contra corrida entre requisições)
- Nem todo status precisa ser gravado: atraso derivado da data nunca fica desatualizado
- Transação JDBC manual para manter duas tabelas consistentes
- Injetar a data atual no serviço torna regra temporal testável sem esperar dias reais

## Nota

Projeto de estudo/portfólio, desenvolvido com apoio de IA e revisado/testado localmente
(compilação com JDK 21 e testes de regra executados; os testes não dependem do banco).
Todos os dados do `seed.sql` são fictícios. Não é um sistema em produção e não contém
nenhuma informação de empresas reais.
