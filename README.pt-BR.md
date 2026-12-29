# Harmonia

> Read in English: [README.md](README.md)

Um sistema de gestão desktop modular, construído para os fluxos de trabalho de
refeitório, suporte técnico de equipamentos e agenda telefônica interna de um
hospital.

**Stack:** Java 17 · JavaFX 21 · PostgreSQL · MongoDB (log de auditoria) · JasperReports · HikariCP · Maven

> O passo a passo completo de configuração do ambiente para Windows/Eclipse,
> a configuração do banco de dados e uma discussão sobre escalabilidade
> também estão disponíveis no documento complementar **Guia_Harmonia.docx**,
> incluído junto a este projeto.

## Visão geral

Harmonia é uma aplicação desktop JavaFX de estação única, com três módulos
independentes, cada um controlado por uma permissão de acesso por conta (veja
**Controle de acesso** abaixo):

| Módulo | Status | O que faz |
|---|---|---|
| **Refeitório** (Cafeteria) | Totalmente implementado | Cadastra colaboradores contratados (agrupados por um registro de categorias próprio), registra suas refeições (tipo/preço derivados automaticamente do horário), configura preços de refeição, importa colaboradores/refeições em lote a partir de arquivos `.txt`, e gera relatórios de gasto em PDF e XLSX por período, filtráveis por categoria, tipo de refeição e colaborador. |
| **Assistência Técnica** (Technical Support) | Totalmente implementado | Acompanha qualquer equipamento (impressoras, notebooks, projetores, monitores, ...) enviado para conserto, sua garantia (em dias), anexo e retorno. Era um módulo exclusivo de impressoras ("Impressoras") -- generalizado e renomeado; as classes antigas, específicas de impressora, foram removidas. |
| **Agenda Telefônica** (Phone Directory) | Totalmente implementado | Setores do hospital, médicos, instituições parceiras, serviços de ambulância/transporte e qualquer outro telefone útil, com seu próprio registro de categorias. Substitui a antiga planilha Excel "Agenda v2.0" usada pela recepção. |

Também existe uma tela **Gerenciar Usuários** (somente contas
ADMINISTRADOR) para criar contas e editar quais dos três módulos cada uma
pode acessar, e uma tela **Preferências** (qualquer conta) para edição de
foto de perfil e configurações pelo próprio usuário.

Toda tela e toda mensagem voltada ao usuário está em português (o público do
sistema é a equipe de um hospital brasileiro); o código em si -- nomes de
classes, métodos e variáveis, comentários -- está em inglês, para que o
projeto possa ser lido, revisado e contribuído por qualquer desenvolvedor
Java, independentemente do idioma.

## Prints das telas

> Nomes reais, números de matrícula e telefones visíveis nas telas originais
> são borrados em todas as imagens abaixo antes de serem commitados aqui,
> já que esses dados pertencem a pessoas e contatos reais do hospital (veja
> **Limitações conhecidas** abaixo para o mesmo motivo aplicado aos contatos
> importados da Agenda Telefônica).

<p align="center">
  <img src="docs/screenshots/hub.png" width="440" alt="Hub / menu principal"/>
</p>

### Refeitório

<p align="center">
  <img src="docs/screenshots/refeitorio-colaboradores.png" width="440" alt="Refeitório - cadastro de colaborador"/>
  <img src="docs/screenshots/refeitorio-refeicoes.png" width="440" alt="Refeitório - registro de refeições"/>
</p>
<p align="center">
  <img src="docs/screenshots/refeitorio-categorias.png" width="440" alt="Refeitório - registro de categorias"/>
  <img src="docs/screenshots/refeitorio-relatorios.png" width="440" alt="Refeitório - relatório de gastos por período"/>
</p>

### Assistência Técnica

<p align="center">
  <img src="docs/screenshots/assistencia-tecnica.png" width="440" alt="Módulo Assistência Técnica"/>
</p>

### Agenda Telefônica

<p align="center">
  <img src="docs/screenshots/agenda-telefonica-contatos.png" width="440" alt="Agenda Telefônica - contatos"/>
  <img src="docs/screenshots/agenda-telefonica-categorias.png" width="440" alt="Agenda Telefônica - registro de categorias"/>
</p>

### Gerenciar Usuários

<p align="center">
  <img src="docs/screenshots/usuarios.png" width="440" alt="Gerenciar Usuários - credenciais e perfil da conta"/>
  <img src="docs/screenshots/usuarios-permissoes.png" width="440" alt="Gerenciar Usuários - permissões de módulo"/>
</p>

## Arquitetura

Harmonia segue uma arquitetura em camadas direta, o que mantém cada
responsabilidade testável e substituível isoladamente:

```
controller/   Controladores JavaFX ligados às telas FXML -- só lógica de UI,
              delega toda regra de negócio a um service.
service/      Regras de negócio e validação. Independente de framework: sem
              JavaFX, sem JDBC. É o que a suíte de testes JUnit cobre.
dao/ + impl/  Acesso a dados (JDBC puro + HikariCP). Uma interface por
              agregado, para que um service possa ser testado contra um fake
              em memória em vez de um banco real (veja src/test).
model/        Classes de dados simples (entidades / enums).
util/         Auxiliares transversais: hash de senha, alertas, geração de
              relatório PDF/HTML, estado de sessão.
config/       Pool de conexão (HikariCP) com o PostgreSQL, além de um
              cliente MongoDB inicializado sob demanda para o log de
              auditoria (veja DatabaseConfig / MongoConfig).
```

Uma requisição flui em uma única direção: `controller -> service -> dao ->
banco de dados`. Controllers nunca tocam JDBC diretamente, e DAOs nunca
contêm regra de negócio -- é isso que torna a camada de service testável sem
um banco de dados (veja **Testes** abaixo).

Tanto as categorias de colaborador do Refeitório quanto as categorias de
contato da Agenda Telefônica são apoiadas por uma tabela de registro própria
(`categorias` / `categorias_agenda`), escolhida em um combo ao invés de
digitada como texto livre -- é isso que evita que "Alunos", "ALUNOS" e
"Alunos " virem três grupos diferentes em um relatório de faturamento ou
lista de contatos.

## Controle de acesso

Cada conta (`usuarios`) tem três permissões independentes --
`acesso_refeitorio`, `acesso_agenda_telefonica` e
`acesso_assistencia_tecnica` -- editáveis por conta na tela **Gerenciar
Usuários**. O `perfil` (USUARIO/ADMINISTRADOR) não determina mais sozinho o
acesso aos módulos, como determinava originalmente; hoje ele só rotula a
conta (exibido na tabela de usuários) e controla o acesso à própria tela
Gerenciar Usuários, que continua baseada em perfil e exclusiva de
ADMINISTRADOR de propósito -- é a tela que distribui todas as outras
permissões, então deixar que ela seja concedida a si mesma ou a outros pela
mesma lista de checkboxes que ela controla seria uma brecha de escalonamento
de privilégio.

## Log de auditoria

Toda ação sensível realizada na tela **Gerenciar Usuários** é registrada em
uma coleção do MongoDB (`audit_log`) via `AuditLogService`:

- Desativação de conta (`EXCLUSAO`, exclusão lógica) e reativação (`REATIVACAO`)
- Alterações de permissão de módulo (`PERMISSAO_ALTERADA`) -- registra o novo
  valor das três permissões de acesso
- Alterações de usuário/senha em outra conta (`CREDENCIAIS_ALTERADAS`) --
  registra *se* o nome de usuário e/ou a senha mudaram, nunca os novos
  valores em si

Cada registro (`AuditLogEntry`) carrega quem realizou a ação (a conta
ADMINISTRADOR logada), em qual conta alvo, quando, e um detalhe curto em
texto livre. O MongoDB foi escolhido no lugar de uma tabela do Postgres
especificamente porque cada tipo de ação carrega um formato de detalhe
diferente, o que é incômodo de modelar como colunas SQL fixas.

Isso é propositalmente um **esforço best-effort, de importância
secundária**: uma falha ao gravar o registro de auditoria (por exemplo, o
cluster MongoDB estar inacessível) é capturada e registrada localmente, e
nunca bloqueia ou falha a ação original de gerenciamento de usuário. Criar
uma conta (`Criar Conta de Usuário`) e listar contas não são auditados, já
que não são considerados mudanças sensíveis em uma conta *já existente*.

## Diagramas de Caso de Uso

Quatro atores interagem com o sistema: uma conta genérica pode receber
qualquer combinação das três permissões de módulo descritas acima
(Refeitório, Agenda Telefônica, Assistência Técnica), enquanto só uma conta
**ADMINISTRADOR** pode acessar **Gerenciar Usuários** -- a tela que concede
essas mesmas permissões a todas as outras.

### Visão geral do sistema

![Diagrama de caso de uso - visão geral](docs/diagrams/uc_overview.svg)

### Refeitório

![Diagrama de caso de uso - Refeitório](docs/diagrams/uc_cafeteria.svg)

### Assistência Técnica

![Diagrama de caso de uso - Assistência Técnica](docs/diagrams/uc_assistencia.svg)

### Agenda Telefônica

![Diagrama de caso de uso - Agenda Telefônica](docs/diagrams/uc_agenda.svg)

### Gerenciar Usuários

![Diagrama de caso de uso - Gerenciar Usuários](docs/diagrams/uc_usuarios.svg)

## Pré-requisitos

- JDK 17+
- Maven 3.8+ (ou uma IDE com suporte a Maven -- o projeto foi desenvolvido no
  Eclipse com o pacote "Enterprise Java and Web Developers")
- PostgreSQL 13+
- MongoDB (instalação local ou um cluster gratuito no Atlas) -- necessário
  apenas para o log de auditoria; o resto da aplicação funciona sem ele
  (veja **Log de auditoria**)

## Configuração

As credenciais do banco são lidas de `src/main/resources/db.properties`,
com opção de sobrescrita por variáveis de ambiente (`DB_URL`, `DB_USER`,
`DB_PASSWORD`, `MONGO_URI`, `MONGO_DATABASE`) --
**prefira as variáveis de ambiente em qualquer ambiente compartilhado ou de
produção**, para que credenciais nunca precisem ser commitadas no
versionamento.

```properties
db.url=jdbc:postgresql://localhost:5432/harmonia
db.user=postgres
db.password=your_password_here

mongo.uri=mongodb://localhost:27017
mongo.database=harmonia_audit
```

A conexão com o MongoDB é configurada de forma independente do PostgreSQL e
conecta sob demanda (só na primeira gravação), de modo que um cluster Mongo
mal configurado ou inacessível não pode quebrar o resto da aplicação ao
iniciar -- veja **Log de auditoria** acima e o comentário em `MongoConfig`.

## Executando

```bash
# 1. Cria o banco e carrega o schema
createdb harmonia
psql harmonia < src/main/resources/db/schema.sql

# 2. Gera o hash bcrypt da senha de cada usuário inicial e atualiza a
#    tabela "usuarios" com ele (veja as instruções da própria classe)
mvn compile exec:java -Dexec.mainClass=com.hospital.harmonia.util.InitialHashGenerator

# 3. Executa a aplicação
mvn javafx:run
```

Alternativamente, `mvn package` gera um "fat jar" autocontido
(`target/harmonia.jar`, via `maven-shade-plugin`) que pode ser executado
diretamente com `java -jar target/harmonia.jar` em qualquer máquina com JDK
17+ e sem Maven instalado. Um profile opcional `mvn package -Ppackage-msi`
gera um instalador `.msi` para Windows (requer o WiX Toolset v3 -- veja o
comentário sobre esse profile no `pom.xml`).

`src/main/resources/db/migrations/` tem os scripts SQL avulsos para
atualizar um banco já existente com uma mudança de schema que não é coberta
pelos `CREATE TABLE IF NOT EXISTS` do próprio `schema.sql` (por exemplo, uma
coluna nova em uma tabela que já existe). Rode os que se aplicarem ao seu
banco, em ordem de data; cada um documenta, no próprio comentário de
cabeçalho, o que faz e se é seguro rodar mais de uma vez.

## Logs

O log usa **SLF4J + Logback** (`src/main/resources/logback.xml`). Todo DAO,
service e controller registra por ele em vez de `System.out`/
`printStackTrace`, de modo que o histórico operacional sempre fica
disponível, mesmo que a UI só mostre ao usuário uma mensagem curta e
amigável. Uma exceção não tratada em qualquer thread também é capturada
globalmente (`App.handleUncaughtException`) e mostrada como um alerta em
português, em vez de falhar silenciosamente.

- Saída no console durante o desenvolvimento (`mvn javafx:run` / rodando
  pela IDE).
- `logs/harmonia.log`, rotacionado diariamente e a cada 10MB, com 30 dias de
  histórico mantidos -- é o primeiro lugar a checar quando um usuário
  reporta "algo deu errado".
- O pacote da própria aplicação loga em `DEBUG` por padrão; reduza para
  `INFO` para um log de produção mais enxuto, editando o único elemento
  `<logger>` em `logback.xml` -- sem precisar mudar código.

Note que isso é log operacional (para depuração), separado do **log de
auditoria** baseado em MongoDB acima (para responsabilização em ações
sensíveis de gerenciamento de usuário).

## Testes

```bash
mvn test
```

A suíte de testes (`src/test/java`) cobre a **camada de service** com JUnit
5 puro, usando pequenos fakes em memória, escritos à mão, das interfaces de
DAO, em vez de uma conexão real com o banco -- é por isso que a maioria dos
services expõe um construtor package-private que aceita um DAO, além do seu
construtor sem argumentos normal, usado pelo resto da aplicação. A cobertura
hoje inclui:

- `MealTypeTest` -- os limites de horário de funcionamento do refeitório (`byTime`).
- `PasswordUtilTest` -- hash/verificação de senha, incluindo
  null-safety e um caso de hash corrompido.
- `EmployeeServiceTest`, `MealServiceTest`, `MealPriceServiceTest` --
  validação de entrada, o cálculo de total gasto, e configuração de preços.
- `AuthServiceTest` -- login bem-sucedido, senha errada, usuário desconhecido.
- `CategoryServiceTest` -- o registro de categorias compartilhado pelos colaboradores.
- `EquipmentServiceTest` -- as regras de validação da Assistência Técnica.
- `UserServiceTest` -- cadastro de conta e atualização de permissões por módulo.

Ainda não coberto: nenhum controller, nenhuma implementação de DAO (os
testes acima usam fakes, então o SQL real nunca é exercitado por um teste
automatizado), o `ContactService`/`ContactCategoryService`/`ReportFilters`
da Agenda Telefônica, e o próprio `AuditLogService` (ele fala diretamente
com uma `MongoCollection` real, em vez de passar por uma interface que
pudesse ser mockada -- vale revisitar se ele crescer mais lógica do que uma
única chamada a `insertOne`). O mesmo padrão de fake-DAO usado acima pode
ser estendido para os dois primeiros.

## Tratamento de erros

- A camada DAO envolve toda `SQLException` em uma
  `com.hospital.harmonia.dao.DataAccessException` não verificada e
  dedicada, registrada em log com contexto completo antes de ser relançada
  -- quem chama pode capturar esse tipo específico em vez de uma
  `RuntimeException` genérica, caso precise reagir de forma diferente a uma
  falha de persistência.
- Um número de matrícula de colaborador duplicado é detectado no nível de
  constraint do banco (`unique_violation` do Postgres, SQLSTATE `23505`) e
  transformado em uma mensagem clara ao usuário, em vez de um erro SQL cru.
- A validação de negócio (campos obrigatórios, preços negativos, intervalos
  de data inválidos, etc.) é centralizada na camada de service e lança
  `IllegalArgumentException`, que os controllers capturam e mostram através
  do `AlertUtil` -- a validação nunca chega à camada DAO.

## Estrutura do projeto

```
src/main/java/com/hospital/harmonia/
  App.java, Launcher.java     Inicialização da aplicação JavaFX
  config/                     Pool de conexão (HikariCP) + cliente MongoDB
  model/                      Entidades e enums (Employee, Meal, Contact, User, AuditLogEntry, ...)
  dao/ e dao/impl/             Acesso a dados (JDBC puro)
  service/                    Regras de negócio e validação, incl. AuditLogService
  controller/                 Controllers JavaFX das telas FXML
  util/                       Hash de senha, alertas, sessão, relatórios PDF/XLSX

src/main/resources/
  fxml/          Telas (login, hub, refeitório, assistência técnica, agenda
                 telefônica, gerenciar usuários, preferências)
  css/           Estilo visual
  reports/       Templates JasperReports (.jrxml)
  db/            schema.sql, mais os scripts de migração avulsos em migrations/
  images/        Ícones e imagens padrão
  logback.xml    Configuração de log

src/test/java/com/hospital/harmonia/
  model/, util/, service/     Testes JUnit 5 das camadas independentes de framework

docs/
  screenshots/   Prints reais de cada tela (veja Prints das telas acima)
  diagrams/      SVGs dos Diagramas de Caso de Uso (veja Diagramas de Caso de Uso acima)
```

## Limitações conhecidas e próximos passos

- **A nomenclatura do banco ainda está em português.** Nomes de tabela e
  coluna (`colaboradores`, `refeicoes`, `nome`, `cpf`, ...) são anteriores à
  tradução do código para o inglês e foram intencionalmente deixados como
  estão por enquanto -- o banco ainda está em fase de testes e isso está
  planejado como uma migração futura. Todo DAO carrega um comentário
  `NOTE:` apontando exatamente quais strings SQL vão precisar mudar junto
  com essa migração.
- **`Employee.registrationNumber`** é armazenado em uma coluna do banco
  ainda chamada `cpf`, mesmo guardando um número interno de
  matrícula/crachá, não um CPF de verdade -- renomear essa coluna faz parte
  da mesma migração futura.
- Arquivos anexados localmente (fotos de perfil, anexos de garantia) ficam
  no sistema de arquivos local (`fotos_perfil/`, `anexos_impressoras/`);
  mudar para um armazenamento compartilhado (uma pasta de rede, ou um
  bucket S3/MinIO) é recomendado antes de rodar isso em mais de uma
  estação de trabalho.
- **As migrações de schema são scripts SQL simples**, aplicados manualmente
  em ordem de data (veja **Executando** acima) -- não há um rastreamento
  no estilo Flyway/Liquibase de qual migração já rodou em qual banco. Tudo
  bem para um único banco de produção com uma pessoa aplicando as mudanças;
  vale revisitar se isso deixar de ser verdade.
- Os cerca de 5.100 contatos legados da Agenda Telefônica (da antiga
  planilha "Agenda v2.0") foram importados diretamente contra o banco de
  produção; os scripts de importação/padronização intencionalmente **não**
  são commitados neste repositório, já que contêm dados reais de contato
  (nomes, telefones) de pessoas e instituições ligadas ao hospital.
- **O módulo Descarte de Ativos foi removido.** Uma versão anterior deste
  projeto tinha uma tela placeholder (e uma camada de service totalmente
  implementada e testada por trás dela) para consultar um ativo em um banco
  externo e emitir um laudo de descarte. Foi descartado em favor de focar
  nos três módulos realmente em uso, para abrir espaço para o log de
  auditoria.
