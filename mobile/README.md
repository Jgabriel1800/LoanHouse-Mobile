# App Android (Kotlin)

App da disciplina de **Programação para Dispositivos Móveis**. Usa o mesmo Firebase do site (projeto `leanhouse`).

## Como abrir e rodar

1. No Android Studio: **File > Open** e escolha a pasta `mobile/` (não a raiz do repositório).
2. No Console do Firebase (projeto `leanhouse`), em **Configurações do projeto > Seus apps > Adicionar app > Android**, registre o pacote `br.edu.ifpe.loanhouse` e baixe o `google-services.json`.
3. Coloque o arquivo em `mobile/app/google-services.json`. **Não faça commit dele** (o `.gitignore` já bloqueia).
4. Rode no emulador ou no celular. Entre com um usuário que exista no Authentication **e** tenha um documento em `usuarios/{uid}` no Firestore; sem esse documento as regras bloqueiam a leitura das casas.

Sem o `google-services.json` o projeto não compila. O GitHub Actions usa o secret `GOOGLE_SERVICES_JSON` ou, se ele não existir, o `app/google-services.example.json` (valores falsos, só para compilar).

## Estrutura de telas (layout do Figma)

```
LoginActivity                    login só por e-mail (Firebase Authentication)
   │  login ok
   ▼
MainActivity                     navegação inferior com 5 abas
   ├── HomeFragment              SÓ as casas com pendência + alerta "Cobrar via WhatsApp"
   │      └── Relatórios ──────► RelatoriosActivity (conteúdo na task de 30/11)
   ├── PainelFragment            aba Casas: contadores e lista por situação
   │      │                       (Com pendência → Alugadas em dia → Vagas), com filtro
   │      ├── card ────────────► CasaActivity (detalhes, editar e excluir)
   │      └── Cadastrar Casa ──► CasaActivity (formulário com ViaCEP e código gerado)
   ├── InquilinosFragment        lista de inquilinos, com a casa onde cada um mora
   │      ├── card ────────────► InquilinoActivity (ficha, editar, excluir, WhatsApp, contratos)
   │      └── Cadastrar ───────► InquilinoActivity (formulário com cônjuge)
   ├── EmBreveFragment           Calendário + Google Agenda (23/11)
   └── EmBreveFragment           Recursos: Parceiros e Estoque (26/11)
```

A regra de pendências (aluguel, água, luz, IPTU) e a ordenação estão em `domain/Pendencias.kt`, portadas de `listarPendenciasCasa` e `ordenarCasasPorPrioridade` do site (`web/js/utils/situacao.js`). Os testes em `app/src/test` usam os mesmos casos do `web/tests/regras.test.js`.

## Cadastro da casa (CasaActivity)

1. Na aba Casas, toque em **Cadastrar Casa**.
2. Digite o CEP. Com 8 números o app busca sozinho no ViaCEP (`data/remote/ViaCep.kt`, com Retrofit) e preenche rua, bairro, cidade e UF. CEP geral de cidade pequena vem sem rua e bairro, e aí o app pede para digitar. Para testar, use um CEP de rua, como 55150-010 (Centro de Belo Jardim).
3. Ao digitar bairro e número, aparece a prévia do código (ex.: **BOA-123**). Se já existir uma casa com esse código, ela é salva como **BOA-123-2**, igual ao site (`codigoDisponivel`).
4. A casa é gravada em `casas/{codigo}` com os mesmos campos do site. A validação (`domain/ValidacaoCasa.kt`) é a mesma do `web/js/utils/validacao-casa.js`.
5. Em uma casa aberta, **Editar** abre o mesmo formulário preenchido. O código não muda na edição, porque é o ID do documento.

## Inquilinos, contrato e pagamentos

- **Aba Inquilinos** (`InquilinosFragment`): todos os inquilinos em ordem alfabética, com a casa onde cada um mora.
- **InquilinoActivity**: ficha com CPF escondido (igual ao site), cônjuge, contratos e WhatsApp; cadastro e edição com as validações de `web/js/utils/validacao-inquilino.js`. Não deixa excluir quem tem contrato ativo.
- **Vincular inquilino à casa**: na casa vaga, o quadro "Inquilino e pagamentos" tem o botão **Vincular inquilino**. Ele cria o documento em `contratos` e marca a casa como alugada no mesmo lote, igual ao `criarContrato()` do site.
- **Registrar pagamento**: o mesmo quadro lista as mensalidades do contrato (`domain/Mensalidades.kt`). A mensalidade de cada mês vence no dia do contrato (ou no último dia do mês). Ao registrar, o app grava `pagamentos/{contratoId}_{AAAA-MM}` com `status = pago` e recalcula a situação da casa na hora: com alguma mensalidade vencida e não paga ela fica `atrasada`, senão `alugada`.

## Conferindo a conexão com o Firebase

1. Na versão de teste (Run no Android Studio), a tela de login mostra em verde **"Conectado ao Firebase: leanhouse"**. Isso confirma que o `google-services.json` foi lido.
2. Depois do login, a Home mostra **"Tudo em dia!"** se a leitura do Firestore funcionou. Se aparecer o aviso de acesso, falta o documento `usuarios/{uid}` (veja o passo 4 acima).
3. Com o banco vazio, a Home mostra o botão **"Criar casas de exemplo"** (só na versão de teste). Ele grava 5 casas inventadas na coleção `casas`, com os mesmos campos do site, para as telas terem o que mostrar.

## Pacotes

```
app/src/main/java/br/edu/ifpe/loanhouse/
├── ui/
│   ├── login/        LoginActivity
│   ├── main/         MainActivity
│   ├── home/         HomeFragment
│   ├── painel/       PainelFragment, PainelAdapter (aba Casas, por situação)
│   ├── casas/        CasaAdapter (card usado na Home e no Painel)
│   ├── casa/         CasaActivity (detalhes, cadastro, edição, contrato e pagamentos)
│   ├── inquilinos/   InquilinosFragment, InquilinoAdapter
│   ├── inquilino/    InquilinoActivity
│   ├── relatorios/   RelatoriosActivity
│   ├── embreve/      EmBreveFragment (abas das próximas tasks)
│   └── comum/        cabeçalho, badges, cores por estado, WhatsApp
├── data/
│   ├── model/        Casa, Inquilino, Contrato, Pagamento (mesmos campos do site)
│   ├── remote/       ViaCep (Retrofit + Gson)
│   └── repository/   CasaRepository, InquilinoRepository, ContratoRepository
└── domain/           Pendencias, CodigoCasa, ValidacaoCasa, Painel, ValidacaoInquilino,
                      Mensalidades (e ValidacaoContrato), Datas, Formatos
```

## Como o app cumpre os requisitos da disciplina

| Requisito | Como é atendido |
| --- | --- |
| 2. Android + Kotlin | Projeto 100% Kotlin |
| 3. Activities e Fragments | `LoginActivity`, `MainActivity`, `CasaActivity`, `InquilinoActivity` e `RelatoriosActivity`, com os Fragments `HomeFragment`, `PainelFragment`, `InquilinosFragment` e `EmBreveFragment` |
| 4. Persistência | Cloud Firestore (remoto, com cache offline do próprio SDK) |
| 5. Serviço web | Firebase Authentication e Firestore, e a API REST do ViaCEP via Retrofit |
| 6. Repositório Git | Este repositório, com acesso do professor |

## Versões

Android Gradle Plugin 8.5.2 · Kotlin 1.9.24 · Gradle 8.7 · compileSdk/targetSdk 34 · minSdk 24 · Firebase BoM 33.1.2 · Material 1.12.0 · Retrofit 2.11.0
