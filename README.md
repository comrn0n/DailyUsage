# Daily Usage

Aplicativo Android e widget em tempo real para acompanhar seu **tempo de tela ligado**, **desbloqueios**, **períodos do dia** e **evolução semanal e mensal** — com todos os dados processados e salvos localmente no aparelho.

Versão: **4.3** (definida no `AndroidManifest.xml`).

## Recursos

- **Três tamanhos de widget** (redimensionáveis, com **Tempo de tela**, **Desbloqueios** e barra opcional de **Limite diário**):
  - **Pequeno (2×1):** tempo total + pílula de desbloqueios + barra de limite.
  - **Médio (2×2):** layout equilibrado com tempo em destaque, desbloqueios e limite.
  - **Grande (4×2):** layout expandido com bloco lateral de desbloqueios.
- **Limite diário com barra inteligente:** defina um limite (`2h` a `8h`) na aba **Configuração** para exibir no widget uma barra que muda de cor (**verde** < 50%, **amarela** 50–79%, **vermelha** ≥ 80%) e avisa quando o limite for excedido. Sem limite definido, o widget permanece limpo.
- **Aba Diário:** mostra o tempo total de tela ligada, **1º desbloqueio do dia**, distribuição por **períodos do dia** (Madrugada, Manhã, Tarde, Noite), quantidade de desbloqueios e lista de apps usados (toque em um app para abrir as informações dele no Android).
- **Aba Semanal:**
  - Comparação justa pelo mesmo período da semana anterior (ex.: Seg–Ter vs Seg–Ter), além do total da semana anterior completa e destaque de **Pico** e **Mínimo**.
  - Gráficos de barras interativos (toque nas barras para destacar e ver o valor exato) para **Uso por dia** e **Desbloqueios por dia**, além da curva de **Ritmo acumulado**.
  - **Consistência no mês** (quando há limite definido): grade mensal estilo GitHub destacando os dias em que você ficou dentro do limite (persistida por mês inteiro com reset automático na virada do mês).
  - Histórico local persistente ([`UsageHistory.java`](app/src/main/java/com/dailyusage/UsageHistory.java)) e fallback semanal do sistema.
- **Aba Configuração:**
  - **Aparência e idioma:** tema (**Automático**, **Claro**, **Escuro**) e idioma (**Automático**, **Português**, **English**, **Español**, **Français**).
  - **Notificações:** controle independente para avisos de **novas atualizações** (verificação a cada ~15 min usando `ETag`/`304`, sem gastar o limite da API do GitHub) e **resumo semanal** (toda segunda-feira às 8h).
  - **Personalização do widget:** prévia ao vivo alternando entre os 3 tamanhos (`2×1`, `2×2`, `4×2`), opacidade (padrão 85%), estilo de fonte, tamanho da letra e botão para **adicionar o widget direto à tela inicial**.
- **Atualizador integrado:** na aba **Atualizar**, busca novas versões no GitHub Releases, baixa e instala o APK direto pelo app.
- **Aba Sobre:** informações do projeto, privacidade e link de apoio via **Buy Me a Coffee**.

## Instalar e ativar

1. Baixe `DailyUsage.apk` nos [Releases](https://github.com/comrn0n/DailyUsage/releases) e instale em um celular com Android 8.0 ou superior.
2. Abra o **Daily Usage** — o guia inicial explica o app, facilita a concessão de **Acesso ao uso** e permite já adicionar o widget à tela inicial.
3. Você também pode adicionar ou personalizar widgets a qualquer momento na aba **Configuração** (ou segurando em uma área vazia da tela inicial → **Widgets** → **Daily Usage**).

> **Nota:** Para manter a atualização em tempo real sem ser encerrado pelo Android, o sistema exibe uma notificação discreta de prioridade mínima ("Daily Usage ativo"). Você pode ocultá-la nas configurações de notificação do sistema sem afetar o funcionamento.

## Como o tempo é calculado

- **Tempo de tela:** calculado pelos eventos do `UsageStatsManager` (incluindo leitura de estado pré-meia-noite para evitar contagens falsas com a tela desligada).
- **Apps:** soma do tempo em primeiro plano dos aplicativos (launchers e interface do sistema ficam de fora).
- **Desbloqueios:** contagem de `KEYGUARD_HIDDEN` (ou ativações de tela quando não há bloqueio configurado).

## Compilar

Requer JDK, Android SDK Platform 35, Build Tools 35.0.0, `jar` e `keytool`. Configure `ANDROID_SDK_ROOT` (por padrão usa `~/.local/share/noshorts-sdk`) e execute `./build.sh`. Na primeira execução, o script cria uma chave de desenvolvimento em `~/.local/share/dailyusage/`. Preserve essa chave para instalar atualizações sobre o mesmo app.
