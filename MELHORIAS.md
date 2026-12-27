# ✅ Checklist de melhorias — Náufraga

Lista viva do que já foi feito e do que pode vir nas próximas versões.
Prioridade: primeiro o que deixa o jogo maior e mais gostoso de jogar,
sem quebrar a estabilidade.

## 🌍 Mundo / Exploração

- [x] Ilha principal com praia, coqueiros, pedras e grama
- [x] Segunda ilha com conchas brilhantes e sinal de fogo
- [x] **Terceira ilha (ilha do farol)**: pico com craterinha, pedras escuras,
      flores vermelhas, cristais colecionáveis e farol no topo (v1.4)
- [x] Minimapa com ilhas, canoa, fogueira, cabana e jogador (v1.4)
- [x] Pegadas temporárias na areia (v1.4)
- [x] **Ilhas maiores / mundo aberto** (v1.8): três ilhas bem maiores, mais
      coqueiros/recursos/animais, canoa mais rápida, save antigo remapeado
- [x] **Lugares pra descobrir** (v1.8): lagoa de água doce, mirante com
      bandeira, gruta com tesouro, destroços de barco com loot
- [ ] Quarta ilha menor com caverna e tesouro
- [ ] Mergulhar/nadar em água rasa com fôlego
- [ ] Mapa do tesouro com X gigante e recompensa rara

## 🔥 Sobrevivência / Crafting

- [x] Vida, fome e sede; comer e beber
- [x] Derrubar coqueiro (cai de verdade), troncos e cocos no chão
- [x] Cavar na areia (caranguejo, água, coco, madeira, folhas)
- [x] Fogueira e peixe cozido; pesca com timing
- [x] **Folhas de palmeira** como recurso novo (v1.4)
- [x] **Tela ⚒ Construir**: tocha, lança de pesca, cabana e rede (v1.4)
- [x] **Cabana**: recupera vida e protege na tempestade (v1.4)
- [x] **Rede**: dormir à noite e acordar de manhã recuperada (v1.4)
- [x] **Tocha** com luz à noite; **lança** deixa a pesca mais fácil (v1.4)
- [ ] Plantar sementes e colher frutas
- [ ] Panela pra sopa (peixe + coco = refeição completa)
- [ ] Mochila maior (limite de itens com upgrade)

## 🦀 Vida / Animais

- [x] **Caranguejos andando na praia** — fogem de você, dá pra pegar (v1.4)
- [x] **Tubarões na travessia**: barbatana circulando, batem na canoa no mar fundo (v1.4)
- [x] **Tartaruga marinha** nadando perto da praia (v1.4)
- [x] **Pássaros** voando em círculos com asa batendo (v1.4)
- [x] **Peixe pulando** fora da água de vez em quando (v1.4)
- [ ] Macaco que rouba coco e foge pra árvore
- [ ] Galinha da ilha (ovo = comida)
- [ ] Vagalumes à noite perto da mata

## ⛈ Clima / Sons

- [x] Ciclo dia/noite com entardecer e luz da fogueira
- [x] **Clima dinâmico**: sol → nublado → chuva → tempestade (v1.4)
- [x] Chuva com partículas, vento, ondas maiores e canoa derivando (v1.4)
- [x] **Relâmpago + trovão** na tempestade (v1.4)
- [x] **Sons procedurais** (sem arquivos): mar, vento, passos, splash,
      gaivota, trovão e baque do tubarão (v1.4)
- [x] Botão de som ligado/desligado na pausa (v1.4)
- [ ] Arco-íris depois da chuva
- [ ] Música ambiente calma (violão/ukulele sintetizado)

## ✨ Visual

- [x] Mar animado com brilho, neblina, nuvens, sol e lua
- [x] Boneca com rosto, cabelo, roupa e animações articuladas
- [x] **Estrelas à noite** e pôr do sol mais forte (v1.4)
- [x] Flores variadas (vermelhas na ilha do farol) (v1.4)
- [x] Feixe de luz do farol girando depois de aceso (v1.4)
- [x] **Texturas nas superfícies** (v1.6): atlas procedural gerado por código — areia, grama, casca, folha, pedra, madeira, palha, tecido, vela, terra, cristal e pedra do farol, sem nenhum arquivo de imagem
- [x] **Sombras suaves das palmeiras** (v1.6): sombra "blob" que estica conforme o sol baixa (personagem, palmeiras, canoa, cabana, caranguejos) — leve, sem shadow map
- [x] **Personagem fofinha + folhas de coqueiro de verdade** (v1.7): rosto
      novo sem olho branco arregalado (olho escuro oval com brilho, cílios,
      bochecha rosada, sorriso suave), cabelo esculpido em camadas sem
      placas, corpo arredondado; coqueiro com folhas pinadas de verdade —
      nervura curva com folíolos dos dois lados, dois andares de copa,
      verde vivo com ponta ensolarada e balanço no vento. Areia/encosta
      nunca mais preta (piso de luz + areia molhada quente) e nuvem
      branca macia, nunca marrom
- [ ] Modelos 3D de verdade (Unity/Godot) — salto grande, fica pra depois

## 🎒 Interface / Qualidade de vida

- [x] Objetivo sempre visível + feixe de luz marcando o alvo
- [x] **Mochila na pausa** com todos os itens e construções (v1.4)
- [x] **Configurações**: som e qualidade gráfica (v1.4; v1.6 virou baixa/média/alta/automática)
- [x] Indicador de clima ao lado do relógio do dia (v1.4)
- [x] Continuar explorando depois de vencer (v1.4)
- [x] **Cooldown amigável das ações** (v1.4.1 + web): tempinho entre uma
      ação e outra casando com a animação, botão enchendo de volta, toque
      um pouquinho adiantado fica guardado e dispara sozinho, segurar
      AÇÃO repete cortar/cavar — sem castigo pra quem aperta cedo
- [ ] Botões de comer/beber escolhendo o item
- [ ] Diário de objetivos com histórico
- [ ] Opção de câmera mais perto/longe

## ⚙️ Técnico

- [x] Atualização dentro do jogo (version.json + releases no GitHub)
- [x] Correção do fechamento sozinho (threads sincronizadas) (v1.3)
- [x] **Atualizador confere o download** (tamanho + validade do APK)
      e tenta de novo sozinho se vier incompleto (v1.4)
- [x] Save compatível entre versões (itens novos começam do zero)
- [x] Tetos de partículas/animais e qualidade baixa pra celular fraco
- [x] **Menu inicial novo + perfil local + criação de personagem** (v1.5,
      Android e web): nome do jogador sem servidor/senha, personagem com
      pele/cabelo/roupa/flor editável e prévia ao vivo
- [x] **Novo nome: Náufraga** (v1.5; antes Ilha Viva) — só o nome que o
      jogador vê; repo/pacote/links iguais pra não quebrar o atualizador
- [x] **Versão web jogável no navegador** (`docs/index.html`, arquivo único
      WebGL sem dependências): jogar sem instalar, com botão pra baixar o
      APK completo — porta de entrada enquanto a Play Store não libera
- [x] **Refinamento gráfico completo** (v1.6): luz hemisférica + sol quente, brilho especular, céu em gradiente com halo do sol/lua, nuvens macias, água com espuma na beira e brilho do sol, terreno com transição suave e areia molhada, mais detalhe no chão (flores, pedrinhas, conchinhas)
- [x] **PWA horizontal** (v1.8, web): instala como app, tela cheia na
      horizontal, offline depois da primeira visita, aviso de versão nova
- [x] **Multiplayer aberto** (v1.8, web/PWA): sala por código/link, até 8
      jogadores no mesmo mundo (WebRTC direto, sem conta/servidor nosso),
      personagem/nome/emotes de cada um; Android solo por enquanto
- [x] **Ilhas ainda maiores + câmera 3ª pessoa nova** (v1.9): mundo
      ~1,5× maior, câmera suave com colisão/zoom/ombro/sensibilidade
- [x] **Escavar/aterrar** (v1.9): buraco de verdade no chão, terra como
      recurso, edições salvas e sincronizadas no multiplayer web
- [x] **Minerar + picaretas** (v1.9): veios de pedra/ferro/cristal,
      picareta de pedra e de ferro no Construir
- [x] **Caverna Cristal** (v1.9): túnel e câmara exploráveis na ilha 1,
      escuro com tocha, cristais e ferro (gruta da ilha 2 também na web)
- [x] **Caverna refeita** (v1.9.1, só web): mais larga/alta, pedra em
      faixas com relevo, lago interno, baú, luz de cristal/tocha/boca,
      morcegos, poeira e goteira — nunca preto chapado
- [x] **Caverna refeita de verdade** (v1.9.2, só web): boca em penhasco
  irregular com musgo/cipós, túnel orgânico de anéis deslocados, câmara
  em cúpula, terreno escavado por baixo + morro de cobertura — sem caixa
  quadrada, sem esferas decorativas, sem terreno fatiando o interior
- [x] **Caverna subterrânea** (v1.9.3, só web): sem penhasco/morro —
  buraco na grama com borda de pedra, rampa com degraus descendo ~7m,
  toras+tochas na boca do túnel, câmara enterrada com ilha normal por
  cima; gruta da ilha 2 idem (~5m)
- [x] **Câmera 3ª pessoa refeita** (v1.9.4, só web): esfera de colisão
      com SDF da caverna (tubo/cúpula/estalactites/toras), assistência
      de ângulo no túnel/canto, fade da personagem de perto, distância
      automática no túnel/câmara, pitch contido e zoom até 3,5m
- [x] Construir blocos/paredes com pedra e terra (v1.9.4: bloco de pedra)
- [x] Fornalha pra fundir ferro bruto e fazer ferramentas melhores (v1.9.4)
- [ ] Multiplayer também no Android
- [ ] Teste automático de fumaça antes de publicar
- [ ] Publicar na Play Store (precisa conta de desenvolvedor)

## 🎨 Padrão gráfico (v1.6)

O padrão que o jogo segue pra ficar bonito **e** leve no celular. Vale pra
toda versão nova: se um efeito novo não cabe aqui, ele entra só no nível
alto ou não entra.

- **Meta: 60 fps num celular intermediário**, sem esquentar. O nível
  **Automática** (padrão) mede o FPS e sobe/desce de nível sozinho:
  abaixo de 45 fps sustentado desce, acima de 57 sustentado sobe, com
  espera entre trocas pra não oscilar.
- **4 níveis** (Configurações ou pausa): **baixa** (60% da resolução,
  atlas 256, 35% do detalhe do chão, teto de 120 partículas), **média**
  (80% da resolução, atlas 512, 65% do detalhe, 180 partículas), **alta**
  (resolução nativa, tudo no máximo, 240 partículas) e **automática**
  (começa na média e ajusta). O HUD fica sempre na resolução nativa.
- **Resolução dinâmica**: só a cena 3D encolhe (a superfície é ampliada
  pra tela cheia pelo sistema); texto e botões continuam nítidos.
- **Textura: um atlas só**, gerado por código ao abrir (sem arquivos de
  imagem no APK): 512×512 com mipmaps ≈ 1,4 MB na GPU (256 no nível
  baixo, ≈ 0,35 MB). Nada de textura nova por objeto — padrão novo entra
  como tile do atlas ou não entra.
- **Sem shadow map**: sombra é disco com gradiente ("blob"), com teto de
  quantidade e distância por nível; some à noite e na tempestade.
- **Culling por distância**: palmeiras, pedras e detalhe do chão (1 chunk
  por ilha) só desenham perto da câmera; detalhe ainda desenha só uma
  fração dos índices nos níveis menores.
- **Tetos de partículas** por nível (chuva, fogo, explosões) e grade da
  água mais grossa nos níveis menores.
- **Disciplina de draw calls**: geometria estática fundida em meshes
  (terreno, pedras, detalhe por ilha), primitivos compartilhados
  (cubo/esfera/cone) e **zero alocação por frame** no loop de desenho —
  objeto novo no frame é bug de performance.
- **Luz barata e bonita**: ambiente hemisférico + sol com difuso suave +
  especular Blinn + rim fresnel, tudo num shader só; grade de cor
  (saturação/contraste, pôr do sol quente, noite azul) e vinheta leve no
  mesmo passo. Sem pós-processamento com framebuffer extra.
- [x] **Correção das texturas** (v1.6.1): valores da textura web passavam de 1,0 e "davam a volta" no byte (roxo/listras no terreno e nas palmeiras); tiles redesenhados suaves nas duas versões, com regra dura valor/tint ≤ 1,0, menos vazamento entre tiles do atlas, areia/grama/água mais claras e turquesa de verdade
- [x] **Lua, coqueiro e noite** (v1.6.2): halo da lua/sol radial calculado no shader com alfa zero na borda (sem quadrado em volta) e blending aditivo, lua menor/redonda com crateras sutis; tronco do coqueiro virou tubo contínuo curvo de cor única (sem segmentos empilhados); noite mais clara com luar azul-prateado forte e chuva translúcida
