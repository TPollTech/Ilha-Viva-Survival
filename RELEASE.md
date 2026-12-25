# Como publicar uma atualização do Ilha Viva

O jogo (a partir da v1.1) verifica sozinho se tem versão nova, baixa e abre a
instalação. O jogador só toca em **Instalar** — o Android não permite instalar
sem essa confirmação fora da Play Store.

## Uma vez só (para ligar o sistema)

1. Criar o repositório público **TPollTech/Ilha-Viva-Survival** no GitHub
   (a integração do Muse não consegue criar repositórios novos).
2. Subir o código-fonte para a branch `main`, **incluindo o `version.json`**
   na raiz. O jogo lê:
   `https://raw.githubusercontent.com/TPollTech/Ilha-Viva-Survival/main/version.json`
3. Criar a primeira release e anexar o APK com o nome exato
   **`Ilha-Viva-Survival.apk`**. O jogo baixa de:
   `https://github.com/TPollTech/Ilha-Viva-Survival/releases/latest/download/Ilha-Viva-Survival.apk`
4. Quem tem a **v1.0** instalada precisa instalar a **v1.1 manualmente uma
   última vez** (a v1.0 não tem o atualizador). Da v1.1 em diante, tudo é
   dentro do jogo.

## A cada versão nova

1. Subir `versionCode` (+1) e `versionName` no `AndroidManifest.xml`.
2. Rodar `./build.sh` — **sempre com o mesmo `debug.keystore`**. Se a chave
   mudar, o Android recusa instalar por cima da versão anterior e o jogador
   teria que desinstalar (perdendo o save). Nunca apagar/regenerar a keystore.
3. Atualizar o `version.json` na raiz do repositório (`versionCode`,
   `versionName`, `notes` com o que mudou, em palavras simples) e dar push
   na `main`.
4. Criar uma release nova no GitHub e anexar o APK como
   `Ilha-Viva-Survival.apk` (nome exato, é o que o `apkUrl` procura).
5. Pronto: na próxima vez que o jogador abrir o jogo, ele vê
   "Nova versão disponível!", toca em **Atualizar agora**, o jogo baixa
   mostrando a porcentagem e abre a tela de instalação do Android.
   Também dá pra verificar na mão pelo botão **⟳ Atualização** no menu/pausa.

## Observações

- Sem internet ou sem o repositório publicado, a verificação falha em
  silêncio e o jogo abre normal. Nada trava.
- Na primeira atualização, o Android pode pedir pra permitir que o Ilha Viva
  instale atualizações ("instalar apps desconhecidos"). O jogo explica e
  manda pra tela certa das configurações; ao voltar, a instalação continua.
- As URLs ficam como constantes no topo de
  `src/com/tpoll/ilhaviva/UpdateChecker.java` — trocar de hospedagem é
  mudar duas linhas e publicar uma versão nova.
