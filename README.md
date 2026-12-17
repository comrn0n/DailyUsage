# Daily Usage

Widget Android em tempo real que mostra o **tempo de tela do dia** (incluindo o tempo com a tela ligada sem nenhum app aberto) e a quantidade de **desbloqueios**. Ao tocar no widget, abre a lista de apps usados naquele dia com o tempo de cada um.

Versão: **2.0** (definida no `AndroidManifest.xml`).

## Recursos

- **Três tamanhos de widget** (todos redimensionáveis e com as mesmas informações: tempo total de tela, desbloqueios, tempo em apps, tempo sem app e barra de proporção):
  - **Pequeno (2×1):** layout compacto em linha.
  - **Médio (2×2):** layout equilibrado em duas colunas.
  - **Grande (4×2):** layout expandido com cards separados.
- **Personalização do widget:** o widget segue automaticamente o Modo Claro/Escuro do Android; toque em **Personalizar** dentro do app para ajustar opacidade (0%–100%), estilo da letra e tamanho da fonte, com prévia ao vivo.
- **Aba Semanal com gráficos comparativos:** alterne entre as abas **Diário** e **Semanal** no topo do app para ver gráficos de barras dia a dia (Seg–Dom), curva de ritmo acumulado e barras comparativas por aplicativo entre duas semanas, além de receber uma notificação de resumo toda segunda-feira às 8h da manhã.
- **Atualização em tempo real:** um serviço leve reage quando a tela liga, desliga ou é desbloqueada, e atualiza o widget na virada de cada minuto enquanto a tela está acesa. Com a tela apagada, não consome bateria.
- **Tela de detalhes:** tempo total de tela, em apps, sem app, desbloqueios e lista ordenada por uso, com ícone, tempo e barra proporcional. As setas ‹ › navegam pelos últimos 7 dias. Tocar em um app abre as informações dele nas Configurações.
- **Atualizador integrado:** na aba **Atualizar**, você pode buscar novas versões direto do GitHub Releases, acompanhar o download e instalar sem precisar abrir o navegador. Todos os dados de uso continuam sendo processados apenas no aparelho.

## Instalar e ativar

1. Baixe `DailyUsage.apk` e instale em um celular com Android 8.0 ou superior.
2. Abra o **Daily Usage** e toque em **Conceder acesso**. Ative o app em *Acesso ao uso* (*Acesso a dados de uso*).
3. Na tela inicial, toque e segure em uma área vazia → **Widgets** → **Daily Usage** e escolha o tamanho desejado (**Pequeno 2×1**, **Médio 2×2** ou **Grande 4×2**).

> **Nota:** Para manter a atualização em tempo real sem ser encerrado pelo Android, o sistema exibe uma notificação discreta de prioridade mínima ("Daily Usage ativo"). Você pode ocultá-la nas configurações de notificação do app sem afetar o funcionamento.

## Como o tempo é calculado

- **Tempo de tela:** calculado pelos eventos `SCREEN_INTERACTIVE` / `SCREEN_NON_INTERACTIVE` do `UsageStatsManager` desde a meia-noite local.
- **Em apps:** soma do tempo em primeiro plano dos apps (launchers e interface do sistema ficam de fora).
- **Sem app:** diferença entre o tempo de tela ligada e o tempo em apps (tela inicial, tela de bloqueio, gaveta de apps, notificações).
- **Desbloqueios:** contagem dos eventos de desbloqueio (`KEYGUARD_HIDDEN`), ou ativações da tela caso não haja bloqueio de tela configurado.

## Compilar

Requer JDK, Android SDK Platform 35, Build Tools 35.0.0, `jar` e `keytool`. Configure `ANDROID_SDK_ROOT` (por padrão usa `~/.local/share/noshorts-sdk`) e execute `./build.sh`. Na primeira execução, o script cria uma chave de desenvolvimento em `~/.local/share/dailyusage/`. Preserve essa chave para instalar atualizações sobre o mesmo app.
