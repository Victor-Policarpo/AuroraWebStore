# AuroraWebStore

> Backend em desenvolvimento para uma plataforma de comércio digital, com foco inicial em catálogo administrativo de jogos e produtos digitais.

O AuroraWebStore organiza os fundamentos de uma loja digital: autenticação, administração de produtos e categorias, mídia de catálogo e enriquecimento de metadados de jogos. A base também modela conceitos comerciais como carrinho, pedidos, pagamentos, cupons, chaves digitais e fornecedores, que representam espaço de evolução do produto.

O repositório está em desenvolvimento. O escopo disponível concentra-se no backend e ainda não representa uma experiência de compra completa para o cliente.

## Visão do produto

A proposta é oferecer uma base para administrar um catálogo de produtos digitais, especialmente jogos, mantendo separados os metadados descritivos do produto e as informações necessárias à sua comercialização. A consulta à IGDB ajuda a localizar informações de jogos; a decisão de publicar um item para venda continua sendo uma etapa administrativa, e a existência de metadados não significa que haja licença ou estoque comercial disponível.

O projeto também prepara o domínio para evoluir a partir do catálogo: imagens associadas aos produtos, fornecedores e ofertas, inventário de chaves e os conceitos de carrinho, pedido e pagamento já aparecem no modelo de dados. Esses elementos devem ser entendidos como estrutura de domínio, não como fluxos de compra já entregues.

## Capacidades presentes no código

- **Contas e autenticação:** cadastro de usuários com papel inicial de cliente, senha protegida com BCrypt e autenticação por token JWT.
- **Administração do catálogo:** criação, consulta paginada, atualização parcial e mudança de estado de produtos e categorias em rotas administrativas.
- **Estados de produto:** `DRAFT`, `ACTIVE`, `INACTIVE` e `OUT_OF_STOCK`. Novos produtos são criados em `DRAFT`. Os estados `DRAFT` e `INACTIVE` nunca são ativados automaticamente; a ativação manual para `ACTIVE` exige identidade comercial (`platform`, `region` e `baseCurrency` válidos) e ao menos uma oferta elegível com estoque. A transição entre `ACTIVE` e `OUT_OF_STOCK` é gerenciada automaticamente pela disponibilidade de ofertas elegíveis.
- **Metadados de jogos:** integração administrativa com a IGDB para pesquisar jogos e obter detalhes para importação, complementada por consulta opcional à Steam Store API para requisitos mínimos e recomendados de sistema (uma falha na Steam não aborta a importação). A importação cria o produto em `DRAFT` com `platform`, `region` e `basePrice` nulos, `baseCurrency` padrão `"BRL"` e `steamAppId` preenchido quando disponível.
- **Fornecedores e sincronização:** catálogo de fornecedores com ofertas vinculadas ao produto via `steamAppId`, considerando plataforma, região e moeda. A sincronização pode ser disparada manualmente por rota administrativa ou pelo agendador configurável, isolando falhas por fornecedor. Atualmente existem apenas clientes mock (`MOCK_A` e `MOCK_B`), habilitados por `app.suppliers.mock.enabled=true` em `dev`/`test` e `false` em `prod`; integrações reais com fornecedores ainda não estão implementadas.
- **Precificação:** margem global configurável (entre `0` e `0.90000000`, com até 8 casas decimais) e cálculo automático do preço de venda a partir da oferta elegível mais barata. Produtos em `DRAFT` ou `INACTIVE` nunca são publicados automaticamente.
- **Imagens e mídia:** associação de arquivos a produtos, armazenamento no Amazon S3, listagem por URL pré-assinada e remoção de imagens. O código aceita apenas imagens `image/jpeg`, `image/png` e `image/webp`; trailers são registrados apenas como URLs do YouTube em `trailer_url`, sem suporte a upload de vídeo.
- **Contratos HTTP:** DTOs de requisição e resposta, validação de entrada, tratamento centralizado de erros e dependência OpenAPI.
- **Persistência evolutiva:** esquema PostgreSQL gerenciado por migrações Flyway.

As operações observadas de catálogo, imagens, fornecedores, precificação e integração IGDB são administrativas. Não foi identificada uma API pública de navegação de produtos.

### Endpoints administrativos de fornecedores e precificação

Todos os endpoints abaixo exigem autenticação com autoridade `SCOPE_ADMIN`:

- `POST /api/v1/admin/suppliers/sync`: dispara manualmente a sincronização de ofertas dos fornecedores ativos.
- `GET /api/v1/admin/products/{productId}/supplier-offers`: lista as ofertas de fornecedores vinculadas ao produto informado.
- `GET /api/v1/admin/settings/pricing`: retorna a configuração atual da margem global de precificação.
- `PUT /api/v1/admin/settings/pricing`: atualiza a margem global de precificação (de `0` a `0.90000000`, com até 8 casas decimais).

## Modelo de domínio

O modelo relacional contempla:

- **Identidade:** usuários, papéis e carrinho individual.
- **Catálogo:** categorias, produtos e imagens.
- **Compra:** itens de carrinho, pedidos, itens de pedido e pagamentos.
- **Promoções:** cupons e registro de utilização.
- **Entrega digital:** chaves de produto com estados de disponibilidade, reserva e venda.
- **Abastecimento:** fornecedores e ofertas relacionadas a produtos.

Preços e valores monetários são representados como inteiros (`BIGINT` no PostgreSQL e `Long` no modelo Java), com moeda registrada separadamente. As migrações incluem restrições para unicidade e consistência em partes importantes do domínio. A descrição completa do esquema pode ser consultada em [docs/database_diagram.md](docs/database_diagram.md).

## Arquitetura e tecnologias

O projeto adota um backend monolítico organizado em camadas. Controllers recebem requisições HTTP; serviços concentram os casos de uso; repositórios e entidades fazem a persistência; DTOs e mappers isolam o contrato da API do modelo interno.

| Área | Tecnologia ou abordagem |
|---|---|
| Linguagem | Java 21 |
| Aplicação web | Spring Boot 4.1.1 e Spring MVC |
| API | REST, DTOs, validação e OpenAPI |
| Persistência | Spring Data JPA, Hibernate e PostgreSQL |
| Evolução do banco | Flyway |
| Segurança | Spring Security, OAuth2 Resource Server e JWT |
| Mapeamento | MapStruct |
| Imagens | AWS SDK para Amazon S3 |
| Dados de jogos | IGDB com autenticação Twitch OAuth |
| Requisitos e vínculo Steam | Steam Store API (requisitos de sistema opcionais na importação IGDB e vínculo de ofertas via `steamAppId`) |
| Build e dependências | Maven |

O código principal está em `backend/commerce/src/main/java/com/webstore/commerce`, dividido em `controller`, `service`, `repository`, `entity`, `dto`, `mapper`, `config`, `security`, `integration` e `exception`.

## Segurança e integrações

As rotas administrativas usam autorização baseada na autoridade `SCOPE_ADMIN`, incluindo as rotas de catálogo, imagens, IGDB, sincronização e ofertas de fornecedores (`/api/v1/admin/suppliers/sync`, `/api/v1/admin/products/{productId}/supplier-offers`) e configuração de precificação (`/api/v1/admin/settings/pricing`). O cadastro público atribui o papel de cliente, evitando que o próprio usuário escolha privilégios elevados no contrato de cadastro. O projeto também prevê integração com credenciais externas configuradas por ambiente para banco de dados, AWS e IGDB, além de consulta opcional à Steam Store API durante a importação de jogos (cuja indisponibilidade não interrompe a importação).

O armazenamento de imagens e a persistência no banco são sistemas separados. Portanto, a consistência entre esses serviços depende de tratamento de falhas na aplicação. A integração com fornecedores conta apenas com clientes mock (`MOCK_A` e `MOCK_B`), controlados por `app.suppliers.mock.enabled` (`true` em `dev`/`test` e `false` em `prod`); integrações reais com fornecedores, pagamento e e-mail ainda não estão implementadas neste repositório.

## Estado e limites atuais

O AuroraWebStore está em construção. No estado observado, há fundamentos de autenticação, administração de catálogo, mídia, pesquisa/importação de dados de jogos (IGDB + enriquecimento opcional via Steam Store API), sincronização de ofertas de fornecedores (com clientes mock) e precificação por margem. O modelo de dados prevê uma operação de loja mais ampla, mas atualmente estão fora do escopo implementado: frontend, APIs públicas de catálogo para clientes, carrinho, checkout, pagamentos, cupons, entrega de chaves, e-mail e **integrações reais com fornecedores** (apenas clientes mock `MOCK_A` e `MOCK_B` existem no código).

A importação IGDB cria o produto em `DRAFT` com `platform`, `region` e `basePrice` nulos, `baseCurrency` padrão `"BRL"` e vínculo opcional com `steamAppId`, dependendo do tipo de produto `GAME` configurado. Os estados `DRAFT` e `INACTIVE` nunca são ativados automaticamente: a ativação manual exige identidade comercial definida e oferta elegível com estoque, enquanto `ACTIVE` ↔ `OUT_OF_STOCK` é gerenciado pela disponibilidade de ofertas elegíveis. O fluxo deve ser tratado como importador inicial, ainda sujeito a refinamento, e não como importador comercial genérico. O README descreve capacidades identificadas no código, sem afirmar que integrações externas foram validadas em ambiente real.

## Organização do repositório

```text
.
├── backend/
│   └── commerce/       # Aplicação Spring Boot, migrações e testes
└── docs/
    └── database_diagram.md   # Visão relacional do domínio
```

## Documentação relacionada

- [Diagrama e regras do modelo de dados](docs/database_diagram.md)

## Público e objetivo

Este projeto é voltado a demonstrar e evoluir uma arquitetura de backend para comércio digital: da administração do catálogo e integração com metadados de jogos até os componentes de domínio necessários a uma operação de venda de produtos digitais.
