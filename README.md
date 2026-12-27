# 🌴 Náufraga

> Antes chamado **Ilha Viva: Sobrevivência** — o nome trocou na v1.5. O repositório, o pacote do app e os links continuam os mesmos pra atualização dentro do jogo seguir funcionando.

Jogo survival 3D para celular (Android), em Java puro + OpenGL ES 2.0, sem bibliotecas externas.

> Protótipo **original**, inspirado na exploração de ilhas do Pacífico. Não usa personagens, nomes ou assets de nenhuma franquia.

Você é uma exploradora em ilhas desertas. Colete recursos, cuide da fome e da sede, monte fogueira e cabana, conserte a canoa, navegue entre **3 ilhas**, desvie de tubarões e tempestades e acenda o farol.

📋 Veja o [checklist de melhorias](MELHORIAS.md) — o que já foi feito e o que vem depois.

## ▶ Jogar no navegador (sem instalar)

**https://tpolltech.github.io/Ilha-Viva-Survival/**

Versão web (`docs/index.html`, WebGL puro): explorar as ilhas, derrubar
coqueiros, cavar, fogueira, pesca, canoa, conchas e sinal — direto no
navegador do celular ou do computador, com joystick na tela ou WASD + mouse.

**Instalar como aplicativo (PWA):** abra o link no celular e toque em
"📲 Instalar o jogo" no menu (no iPhone: Compartilhar → Adicionar à Tela
de Início). Instalado, abre em tela cheia na **horizontal**, com ícone
próprio, e funciona **offline** depois da primeira visita.

**Multiplayer (web/PWA):** no menu, toque em **Multiplayer** → **Criar
sala** e mande o código (ou o link de convite) pros amigos; eles tocam em
**Entrar com código**. Até 8 pessoas no mesmo mundo aberto, cada uma com
sua personagem e nome, com emotes e frases rápidas. Sem conta e sem
senha. Cada um coleta os próprios itens; o dia e o clima seguem quem
criou a sala — se essa pessoa sair, a sessão termina. No Android o jogo
continua solo por enquanto (a tela Multiplayer de lá explica e aponta
pra versão web).

## v1.9.4 — câmera em 3ª pessoa refeita (só web)

- A câmera virou uma **esfera com colisão de verdade**: ela para antes de
  encostar em parede, teto, chão, estalactite, cristal e tora da caverna —
  nada sobrepõe a tela ao entrar, virar no túnel ou encostar no canto da
  câmara
- Se o ângulo pedido encurrala a câmera, ela **gira sozinha pro lado livre**
  em vez de enfiar na personagem; de muito perto, a personagem desvanece
- Distância automática mais curta no túnel (5,4m) e na câmara (7m), pitch
  contido na caverna (dá pra olhar pra cima sem bater no teto), FOV um pouco
  mais aberto lá dentro e zoom por pinça até 3,5m
- Mundo aberto: colisão com morro e tronco de palmeira, nunca debaixo da terra
- Junto vai o escavar/minerar melhorado: anel de mira no ponto exato, parede
  de buraco com estratos de terra, pá de madeira, pedra angular com rachadura
  e flash ao bater, ferro bruto + fornalha pra fundir, bloco de pedra
  colocável e avisos flutuantes do que pegou

## Como jogar

- **Joystick esquerdo** — mover (relativo à câmera); empurre até o fim para **correr**
- **Arrastar o lado direito da tela** — girar a câmera
- **AÇÃO** — interagir: pegar coco/concha, derrubar coqueiro, cavar na areia, montar fogueira, cozinhar, pescar, entrar na canoa, desembarcar, acender o sinal. Cada ação tem um **tempinho (cooldown)** casando com a animação e o botão mostra enchendo de volta; apertar um pouquinho antes fica guardado, e **segurar** repete cortar/cavar
- **PULAR** — pular
- **COMER** — comer peixe cozido, caranguejo, coco ou peixe cru
- **BEBER** — beber garrafa de água, água de coco ou da beira do mar

## Mecânicas

- Barras de **Vida, Fome e Sede** que caem com o tempo
- Pegar **cocos** (comida e bebida) e **derrubar coqueiros** (3 golpes): a árvore
  **cai no chão** com poeira e tremida, e derruba **troncos e cocos** para pegar
  passando por cima. Depois de alguns minutos nasce um broto no lugar
- **Cavar na areia**: procure o **X com brilho** na praia e aperte AÇÃO 3 vezes —
  pode achar **caranguejo** 🦀, **garrafa de água** 💧, coco ou madeira enterrada.
  Novos pontos aparecem com o tempo
- **Pesca** com timing: aperte AÇÃO quando o peixe fisgar
- **Fogueira** (5 madeiras) para cozinhar peixe — cozido alimenta muito mais que cru
- **Canoa** (4 madeiras para consertar) e navegação livre pelo mar até a segunda ilha
- **Conchas brilhantes** colecionáveis e sinal de fogo para vencer
- **Ciclo dia/noite** (~4 min): céu, sol, entardecer, noite com luz da fogueira
- Mar animado com ondas e brilho, palmeiras, pedras, grama, flores, nuvens, neblina e marcador de objetivo
- Mãos e braços animados ao cortar, cavar, pegar e pescar (com machadinha de pedra),
  poeira nos passos, respingo na beira do mar, câmera suave e banner de objetivo completo
- Progresso **salvo automaticamente** (continuar ao reabrir o app), incluindo
  palmeiras caídas e itens no chão

## Objetivos

1. Pegue 3 cocos
2. Derrube coqueiros, pegue 5 troncos e monte a fogueira
3. Pesque e cozinhe 1 peixe
4. Junte 4 madeiras e conserte a canoa
5. Navegue até a segunda ilha
6. Pegue 3 conchas brilhantes
7. Acenda o sinal na fogueira da ilha 2 🔥
8. Navegue até a ilha do farol (nordeste) e pegue 3 cristais 💎
9. Acenda o farol no topo da terceira ilha 🗼

## Baixar e instalar

Baixe o APK (link de download na conversa/release) e abra no celular Android 7.0+. O Android vai pedir permissão para instalar de fontes desconhecidas — é normal para APK fora da Play Store.

## Atualizações dentro do jogo (v1.1+)

A partir da **v1.1**, o jogo se atualiza sozinho: ao abrir, ele verifica se
tem versão nova (arquivo `version.json` no repositório do GitHub), avisa
"Nova versão disponível!", baixa o APK mostrando a porcentagem e abre a tela
de instalação do Android — é só tocar em **Instalar** (o Android não deixa
instalar sem essa confirmação fora da Play Store). Também tem o botão
**⟳ Atualização** no menu e na pausa para verificar na mão.

Quem tem a v1.0 precisa instalar a v1.1 manualmente uma última vez; depois
disso, nunca mais precisa baixar APK na mão. Passo a passo para publicar
versões novas em [RELEASE.md](RELEASE.md).

> ⚠️ Todos os builds precisam ser assinados com o **mesmo `debug.keystore`**
> desta pasta. Se a chave mudar, a atualização não instala por cima da versão
> anterior. Nunca apague nem regenere a keystore.
>
> O jogo agora pede permissão de internet — usada **só** para verificar e
> baixar atualizações. Sem internet, o jogo funciona normal.

## Compilar

Requer JDK 17 e Android SDK (platform 34 + build-tools 34) em `~/workspace/tools/` (ajuste os caminhos no `build.sh` se necessário):

```bash
./build.sh   # gera ~/workspace/your_files/ilha-viva-survival.apk
```

Build manual, sem Gradle: `aapt2` + `javac` + `d8` + `zipalign` + `apksigner`.

## Estrutura

- `src/com/tpoll/ilhaviva/Game.java` — regras, survival, objetivos, pesca, canoa, save
- `src/com/tpoll/ilhaviva/Renderer.java` — render 3D OpenGL ES 2.0 (terreno, mar, palmeiras, ciclo do dia)
- `src/com/tpoll/ilhaviva/HudView.java` — HUD e controles touch
- `src/com/tpoll/ilhaviva/MainActivity.java` — tela cheia landscape
- `src/com/tpoll/ilhaviva/UpdateChecker.java` — atualização dentro do jogo (verifica, baixa, instala)
- `src/com/tpoll/ilhaviva/ApkProvider.java` — entrega o APK baixado ao instalador do Android
- `version.json` — versão mais recente publicada (o jogo lê este arquivo no GitHub)

## Limitações conhecidas / próximos passos

- Gráficos **estilizados**, não realistas: o refinamento é feito dentro do OpenGL ES 2.0 próprio (texturas procedurais, luz e sombras leves); realismo de verdade pediria Unity/Godot
- Multiplayer só na versão web/PWA por enquanto (Android solo); recursos e objetivos são locais por jogador
- Próximas ideias no [MELHORIAS.md](MELHORIAS.md)

> Nota: o ícone `res/drawable/ic_launcher.png` é um arquivo binário e não está neste repositório (o push usado aceita só texto UTF-8). Para compilar a partir daqui, gere um PNG simples nesse caminho ou troque o `android:icon` do manifest.

## Gráficos e qualidade (v1.6)

Refinamento visual pensado pra celular, sem pesar: **texturas procedurais**
(areia, grama, casca de palmeira, folha, pedra, madeira, palha, tecido da
roupa, vela da canoa, cristal, pedra do farol) geradas por código num atlas
único — nenhum arquivo de imagem no APK. Luz do sol quente com ambiente
hemisférico e brilho especular (areia molhada, cabelo, cristal), **sombras
suaves** que esticam conforme o sol baixa, céu em gradiente com halo do sol
e da lua, nuvens macias, **água com espuma na beira** das ilhas e caminho de
brilho do sol, terreno com transição suave entre areia/grama/pedra e mais
detalhe no chão (flores, pedrinhas, conchinhas).

Nas **Configurações** (ou na pausa) dá pra escolher a qualidade:
**baixa / média / alta / automática** (padrão). A automática mede o FPS do
aparelho e ajusta sozinha resolução da cena 3D, quantidade de detalhe e
partículas pra manter o jogo liso; o HUD fica sempre nítido. Quem tinha
escolhido "gráficos no baixo" na versão anterior continua no baixo. O padrão
completo está em [MELHORIAS.md](MELHORIAS.md).

## v1.9.3 — caverna subterrânea (só web)

- O usuário pediu: "podia ser subterrâneo". Sem penhasco nem morro de
  cobertura: a boca da **Caverna Cristal** é um **buraco na grama** com
  borda de pedras, caminho de terra até ela e **rampa com degraus de
  pedra descendo** entre paredes de terra/pedra, com toras de
  sustentação e tochas onde o teto de pedra começa.
- O piso desce **~7m** em curva suave; túnel e câmara (lago, cristais,
  baú, ferro) ficam **inteiros abaixo da superfície** — por cima da
  câmara a ilha é normal, com grama e palmeiras. A luz do dia entra
  pela boca e vai apagando conforme desce; sair é subir a mesma rampa.
- **Gruta da ilha 2** idem, menor (~5m de descida). Saves, multiplayer
  e objetivos intactos; quem estava dentro da caverna acorda no piso
  novo. Android/APK intocados (só web por enquanto).

## v1.9.2 — caverna refeita de verdade (só web)

- **Boca natural no morro**: penhasco irregular de pedra com estratos,
  musgo e cipós pendurados, entulho de pedras angulares e placa — nada
  de túnel quadrado saindo da encosta nem bolas enfeitando.
- **Interior orgânico**: túnel de paredes curvas e irregulares, câmara
  em cúpula de pedra, piso com caminho pisado, lago interno, colunas
  tortas, estalactites/estalagmites afuniladas e cristais facetados
  brilhando. O terreno é escavado por baixo e coberto por um morro que
  acompanha a encosta, então nada atravessa a caverna por dentro.
- Gruta da ilha 2 com o mesmo tratamento. Por enquanto só web/PWA.

## v1.9.1 — caverna de verdade (só web)

- **Caverna Cristal refeita**: túnel e câmara mais largos e altos, pedra
  em faixas com relevo, teto arqueado, caminho claro no piso, **lago
  interno**, colunas, estalactites/estalagmites e **baú de tesouro** na
  alcova. Boca com arco de pedra, musgo e placa com cristalzinho.
- **Luz de verdade lá dentro**: clarão da boca derramado no piso,
  cristais ciano/roxo acendendo o túnel e a câmara (com piscina de luz
  no chão e pulso de brilho), tocha com clarão quente maior e um
  preenchimento suave na personagem — nunca mais preto chapado.
- **Clima**: morceguinhos voando no teto, poeira flutuando no clarão,
  goteira com eco e névoa azul de profundidade.
- Por enquanto o jogo é **só web/PWA** (sem APK novo).

## v1.9 — ilhas maiores, câmera nova, escavar, minerar e caverna

- **Ilhas ainda maiores** (~1,5× de novo): mais morros, vales, coqueiros,
  recursos e animais espalhados, canoa mais rápida e minimapa no tamanho
  novo. Progresso antigo é remapeado pra mesma ilha, sem perder nada.
- **Câmera em terceira pessoa refeita**: segue suave, não atravessa o
  chão nem os coqueiros, zoom com pinça/rodinha, aproxima sozinha na
  caverna, ombro centro/direita e sensibilidade/inverter Y nas
  Configurações.
- **Escavar e aterrar** (botão de ferramenta ✋/⛏/🧱, tecla T na web):
  cave buracos de verdade no chão em qualquer lugar da ilha, junte
  **terra** e aterre de volta. As mudanças ficam salvas — e no
  multiplayer os amigos veem o buraco que tu cavou.
- **Minerar**: veios de **pedra**, **ferro** e **cristal** nas encostas e
  na caverna. Faz uma **picareta** no Construir (2 madeiras + 3 pedras) e
  depois a de ferro, mais rápida.
- **Caverna Cristal** na encosta norte da ilha 1 (marcador roxo no
  minimapa): túnel e câmara com cristais brilhando, estalactites e veios
  de ferro. Lá dentro é escuro — leva a tocha! Na web a gruta da ilha 2
  também dá pra entrar.
- Otimizado: terreno em pedaços (só remonta onde tu cavou), qualidade
  automática e tetos de edição pra continuar liso no celular.

## v1.8 — PWA horizontal, multiplayer e ilhas maiores

- **Ilhas bem maiores** (mundo aberto): as três ilhas cresceram, com mais
  coqueiros, recursos e animais, canoa mais rápida pras travessias e
  lugares novos pra descobrir — **lagoa** de água doce pra beber,
  **mirante** com bandeira no alto, **gruta** com tesouro e **destroços
  de barco** com loot. Progresso antigo é remapeado pro mapa novo.
- **PWA**: a versão web instala como aplicativo (ícone, tela cheia na
  horizontal, offline depois da primeira visita) e avisa quando tem
  versão nova.
- **Multiplayer aberto na web/PWA**: sala por código/link, até 8 amigos
  no mesmo mundo, personagem e nome de cada um, emotes e frases rápidas.
  Conexão direta entre os celulares (WebRTC), sem conta. Android solo
  por enquanto, com a explicação na tela Multiplayer do menu.
- Inclui a personagem fofinha e as folhas de coqueiro da v1.7.

## v1.7 — personagem fofinha e folhas de coqueiro de verdade

- **Personagem nova, sem cara estranha**: olho escuro oval com brilhinho
  (nada de olho branco arregalado), cílios, sobrancelha suave, bochecha
  rosada, sorriso leve, cabelo esculpido em camadas com franja ondulada
  e corpo todo arredondado. Pele/cabelo/roupa/flor da criação continuam
  valendo, e o rosto aparece bem até à noite.
- **Folhas de coqueiro de verdade**: cada folha tem nervura curva com
  folíolos dos dois lados, em dois andares de copa (cima mais em pé,
  baixo caindo), verde vivo com ponta ensolarada e balanço no vento.
  A quantidade de folíolos acompanha a qualidade gráfica.
- **Areia clara e nuvem branca**: encosta nunca mais fica preta no sol
  (piso de luz, areia molhada quente, normais suaves) e nuvem é branca
  e macia, sem virar pedra marrom.

## v1.6.2 — lua, coqueiro e noite

- Halo da lua e do sol sem quadrado em volta (alfa radial que zera na
  borda), lua redondinha com crateras sutis.
- Tronco do coqueiro lisinho: tubo contínuo e curvo, sem parecer madeira
  empilhada.
- Noite mais clara, com luar azul-prateado pra enxergar a ilha, e chuva
  mais leve/translúcida.

## v1.6 — refinamento gráfico

- Texturas em tudo (atlas procedural), luz e grade de cor novas, sombras
  suaves, água com espuma/brilho, céu em gradiente, nuvens macias e terreno
  mais suave e detalhado — ver "Gráficos e qualidade" acima.
- Qualidade **baixa/média/alta/automática** com resolução dinâmica: o jogo
  se ajusta ao celular pra ficar liso sem perder a beleza.
- Jogabilidade, menu, perfil, personagem e progresso salvo: iguais.

## v1.5 — novo nome: Náufraga + menu e personagem

- O jogo trocou de nome (antes Ilha Viva: Sobrevivência). Nome no celular, menu, telas de atualização e versão web atualizados; progresso salvo continua valendo.
- **Menu inicial novo** (Android e web): Continuar/Novo jogo, Personagem, Como jogar, Configurações, atualização/download e perfil no canto.
- **Perfil local**: na primeira vez pede teu nome de jogador (pode pular com "Jogar sem conta"). Fica salvo só no aparelho — sem servidor, sem e-mail, sem senha.
- **Criação de personagem**: nome da náufraga, tom de pele, cor e estilo do cabelo (longo/coque/curto), roupa e flor, com prévia ao vivo. Dá pra mudar depois sem perder o progresso.
- Repositório, pacote (`com.tpoll.ilhaviva`), nome do APK da release e links **não** mudaram — é o que mantém a atualização dentro do jogo funcionando.

## v1.3
- Corrigido o jogo fechando sozinho (concorrência entre thread de desenho e toque, som liberado com segurança, save saneado, diálogos de atualização protegidos).
- Boneca nova com volume: rosto completo, cabelo longo com balanço, flor, colar de conchas, braços e pernas articulados (cotovelo/joelho) e animações suaves de andar, correr, pular, cortar, cavar, pescar e remar.

## v1.4 — o jogo engrandeceu

- **Terceira ilha (ilha do farol)**: pico com craterinha, pedras escuras, flores
  vermelhas, cristais 💎 e farol com feixe de luz; a jornada continua depois do sinal
- **Clima dinâmico**: sol, nublado, chuva e tempestade com vento, relâmpago,
  trovão, canoa derivando e indicador no HUD
- **Tubarões** circulando no mar fundo: batem na canoa se ficar por lá
- **Construir (botão ⚒)**: folhas de palmeira 🍃 como recurso novo; tocha com
  luz à noite, lança de pesca, **cabana** (recupera vida e protege da chuva)
  e **rede** pra dormir e pular a noite
- **Vida animal**: caranguejos andando e fugindo na praia, tartaruga nadando,
  pássaros em círculos e peixe pulando
- **Sons procedurais**: mar, vento, passos, splash, gaivota e trovão
  (botão de som na pausa)
- **Minimapa**, mochila e configurações (som/qualidade) na pausa, estrelas
  à noite, pegadas na areia
- Atualizador mais robusto: confere tamanho e validade do APK baixado e
  tenta de novo sozinho se o download vier incompleto
