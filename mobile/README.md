# LoanHouse • App Android (Kotlin)

App da disciplina de **Programação para Dispositivos Móveis** (IFPE Belo Jardim, Engenharia de Software).
Equipe: João Gabriel, Lucas Matheus Teixeira e Antonio Mário Vidal.

O LoanHouse organiza o aluguel das casas do Marcos e do pai dele: quais casas estão vagas ou alugadas, quem mora em cada uma, quem está com aluguel, água, luz ou IPTU atrasado, e o contato com inquilinos e prestadores de serviço. O app usa **o mesmo banco do site** (Firebase, projeto `leanhouse`), então o que for feito no celular aparece no site na hora, e o contrário também.

## Instalar o APK

1. Baixe o `LoanHouse-1.0.0.apk` na página de releases do repositório (ou peça o arquivo à equipe).
2. No celular, abra o arquivo e permita "instalar apps desconhecidos" quando o Android pedir.
3. Entre com o e-mail e a senha de um usuário cadastrado no sistema.

O APK é assinado com a chave de testes do Android Studio. Serve para instalar no celular e apresentar, não para publicar na Play Store.

## O que o app faz

| Aba ou tela | O que mostra |
| --- | --- |
| **Login** | Entrada por e-mail e senha (Firebase Authentication), com mensagens de erro claras. |
| **Home** | Só as casas com pendência (aluguel, água, luz, IPTU), o total em atraso e o botão **Cobrar via WhatsApp**. Botões de **Relatórios** e **Verificar atrasos agora**. |
| **Casas** (Painel) | Todas as casas separadas por situação: com pendência, alugadas em dia e vagas, com contadores, filtro e aluguel previsto do mês. |
| **Casa** | Detalhes, cadastro e edição com busca do endereço pelo **CEP (ViaCEP)** e código gerado (ex.: BOA-123). Quadro **Inquilino e pagamentos**: vincular inquilino, mensalidades, registrar pagamento, cobrar no WhatsApp, ligar e encerrar contrato. |
| **Inquilinos** | Lista com a casa de cada um. Ficha com CPF e RG escondidos, cônjuge, contratos, WhatsApp e ligação. Cadastro e edição. |
| **Calendário** | O mês em grade com os vencimentos de aluguel (pago, atrasado, a vencer) e os compromissos (visita, vistoria, manutenção, reunião). Criar, editar e excluir compromissos. |
| **Recursos** | **Parceiros** (eletricista, encanador...) com WhatsApp e ligação, e **Estoque** de materiais com + e − na quantidade e aviso de falta. |
| **Relatórios** | Previsto, recebido e em atraso no mês, ocupação das casas, aluguel de cada casa e botão para compartilhar o resumo. |
| **Notificação** | Todo dia às 9h o app confere os aluguéis e avisa quais casas estão atrasadas, mesmo fechado. |

## Como o app cumpre os requisitos da disciplina

| Requisito | Como é atendido |
| --- | --- |
| Android + Kotlin | Projeto 100% Kotlin, com Views em XML, ViewBinding e Material 3. |
| Activities e Fragments | 5 Activities (`LoginActivity`, `MainActivity`, `CasaActivity`, `InquilinoActivity`, `RelatoriosActivity`) e 5 Fragments nas abas (`HomeFragment`, `PainelFragment`, `InquilinosFragment`, `CalendarioFragment`, `RecursosFragment`). |
| Persistência | Cloud Firestore, com cache offline do próprio SDK: o app abre e mostra os dados mesmo sem internet. |
| Integração com serviço web | **ViaCEP** (API REST, chamada com Retrofit + Gson) no cadastro da casa, e **Firebase** (Authentication e Firestore em tempo real). |
| Intents | WhatsApp (`ACTION_VIEW` com `wa.me`), ligação (`ACTION_DIAL`) e compartilhar relatório (`ACTION_SEND`). |
| Tarefas em segundo plano | **WorkManager**: verificação diária dos aluguéis atrasados com notificação. |
| Repositório Git | Este repositório, com histórico das entregas. |

## Rodar pelo Android Studio

1. **File > Open** e escolha a pasta `mobile/` (não a raiz do repositório).
2. Coloque o `google-services.json` do projeto `leanhouse` em `mobile/app/` (peça à equipe; ele não deve ir para o Git).
3. Rode no emulador ou no celular com o botão **Run**.
4. Entre com um usuário que exista no Authentication **e** tenha um documento em `usuarios/{uid}` no Firestore. Sem esse documento, as regras do banco bloqueiam a leitura.

Sem o `google-services.json` o projeto não compila. O GitHub Actions usa o secret `GOOGLE_SERVICES_JSON` ou, se ele não existir, o `app/google-services.example.json` (valores falsos, só para compilar).

### Gerar o APK

- **Build > Build App Bundle(s) / APK(s) > Build APK(s)**, com a variante `release` selecionada em **Build Variants**.
- O arquivo sai em `mobile/app/build/outputs/apk/release/app-release.apk`.

### Testes

Os testes unitários ficam em `app/src/test` e cobrem as regras de negócio (pacote `domain`): código da casa, pendências, validações, mensalidades, calendário, cobrança, parceiros, estoque e relatório. Para rodar: abra um arquivo de teste e clique na seta verde ao lado da classe, ou rode a tarefa Gradle `testDebugUnitTest`.

## Como as regras foram feitas

As regras são as mesmas do site, portadas de JavaScript para Kotlin no pacote `domain`, sem código de Android, para dar para testar:

- **Pendências e ordenação** (`Pendencias.kt`): de `web/js/utils/situacao.js`.
- **Código da casa** (`CodigoCasa.kt`): 3 primeiras letras do bairro + número; se já existir, `-2`, `-3`.
- **Mensalidades** (`Mensalidades.kt`): vencem no dia do contrato (ou no último dia do mês); o dia do vencimento ainda conta como em dia. A casa fica `atrasada` se alguma mensalidade vencida não foi paga.
- **Pagamento**: grava `pagamentos/{contratoId}_{AAAA-MM}` e recalcula a situação da casa no mesmo lote.
- **Cobrança** (`Cobranca.kt`): "Olá, {primeiro nome}, tudo bem? Passando pra lembrar do aluguel da casa {código}, que venceu no dia {DD/MM}."
- **Eventos, parceiros e estoque**: mesmos campos e validações de `validacao-evento.js`, `validacao-parceiro.js` e `validacao-estoque.js`. O + e − do estoque usa transação, como no site.

## Estrutura de telas

```
LoginActivity                    login por e-mail (Firebase Authentication)
   │  login ok
   ▼
MainActivity                     navegação inferior com 5 abas; agenda o WorkManager
   ├── HomeFragment              casas com pendência + Cobrar via WhatsApp + Verificar atrasos
   │      └── Relatórios ──────► RelatoriosActivity (totais do mês e compartilhar)
   ├── PainelFragment            aba Casas: contadores e lista por situação
   │      ├── card ────────────► CasaActivity (detalhes, editar, excluir, contrato e pagamentos)
   │      └── Cadastrar Casa ──► CasaActivity (formulário com ViaCEP e código gerado)
   ├── InquilinosFragment        lista de inquilinos com a casa de cada um
   │      └── card / Cadastrar ► InquilinoActivity (ficha, formulário, WhatsApp, ligar)
   ├── CalendarioFragment        vencimentos e compromissos do mês
   └── RecursosFragment          Parceiros (WhatsApp e ligar) e Estoque (+ e −)
```

## Pacotes

```
app/src/main/java/br/edu/ifpe/loanhouse/
├── ui/
│   ├── login/        LoginActivity
│   ├── main/         MainActivity
│   ├── home/         HomeFragment
│   ├── painel/       PainelFragment, PainelAdapter
│   ├── casas/        CasaAdapter (card usado na Home e no Painel)
│   ├── casa/         CasaActivity
│   ├── inquilinos/   InquilinosFragment, InquilinoAdapter
│   ├── inquilino/    InquilinoActivity
│   ├── calendario/   CalendarioFragment, DiaAdapter
│   ├── recursos/     RecursosFragment
│   ├── relatorios/   RelatoriosActivity
│   └── comum/        cabeçalho, badges, cores por situação, Intents de WhatsApp e ligação
├── notificacao/      VerificacaoAtrasoWorker, VerificacaoAtrasos, AgendaAtrasos, NotificacaoAtraso
├── data/
│   ├── model/        Casa, Inquilino, Contrato, Pagamento, Evento, Parceiro, ItemEstoque
│   ├── remote/       ViaCep (Retrofit + Gson)
│   └── repository/   Casa, Inquilino, Contrato, Evento e Recursos (Firestore em tempo real)
└── domain/           regras de negócio puras (testadas em app/src/test)
```

## Coleções do Firestore usadas

`casas`, `inquilinos`, `contratos`, `pagamentos`, `eventos`, `parceiros`, `estoque` e `usuarios` (só leitura, para as regras de acesso). O modelo completo está em `docs/modelagem-banco.md` no repositório do site.

## Versões

Android Gradle Plugin 8.5.2 · Kotlin 1.9.24 · Gradle 8.7 · compileSdk/targetSdk 34 · minSdk 24 (Android 7.0) · Firebase BoM 33.1.2 · Material 1.12.0 · Retrofit 2.11.0 · WorkManager 2.9.1
