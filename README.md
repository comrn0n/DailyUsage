# Daily Usage

Widget Android que mostra o **tempo de tela do dia**. Ao tocar no widget, abre a lista de apps usados naquele dia com o tempo de cada um.

Versão: **1.0** (definida no `AndroidManifest.xml`).

## Recursos

- **Widget** (redimensionável, padrão 3×2): tempo total de tela de hoje, app mais usado e horário da última atualização. Atualiza a cada ~15 min enquanto o aparelho está em uso e sempre que o app é aberto.
- **Tela de detalhes**: tempo total, quantidade de apps e lista ordenada por uso, com ícone, tempo e barra proporcional. As setas ‹ › navegam pelos últimos 7 dias. Tocar em um app abre as informações dele nas Configurações.
- Tema claro/escuro automático. Nenhum acesso à internet: tudo é calculado no aparelho.

## Instalar e ativar

1. Copie `DailyUsage.apk` para um celular com Android 8.0 ou superior e instale.
2. Abra o **Daily Usage** e toque em **Conceder acesso**. Ative o app em *Acesso ao uso* (*Acesso a dados de uso*).
3. Na tela inicial, toque e segure em uma área vazia → **Widgets** → **Daily Usage / Tempo de tela** e arraste para a tela.

## Como o tempo é calculado

O tempo vem dos eventos do `UsageStatsManager` (atividade aberta/pausada, tela desligada), contados desde a meia-noite local. Launchers (tela inicial) e a interface do sistema não são contados. O resultado é parecido com o do Bem-estar digital, mas pode variar alguns minutos, pois cada fabricante aplica regras próprias. O Android guarda os eventos detalhados por cerca de uma semana; por isso, a navegação vai até 7 dias atrás.

## Compilar

Requer JDK, Android SDK Platform 35, Build Tools 35.0.0, `jar` e `keytool`. Configure `ANDROID_SDK_ROOT` (por padrão usa `~/.local/share/noshorts-sdk`) e execute `./build.sh`. Na primeira execução, o script cria uma chave de desenvolvimento em `~/.local/share/dailyusage/`. Preserve essa chave para instalar atualizações sobre o mesmo app.
