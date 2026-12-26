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
- [ ] Texturas nas superfícies (areia, madeira, pedra)
- [ ] Sombras de verdade das palmeiras
- [ ] Modelos 3D de verdade (Unity/Godot) — salto grande, fica pra depois

## 🎒 Interface / Qualidade de vida

- [x] Objetivo sempre visível + feixe de luz marcando o alvo
- [x] **Mochila na pausa** com todos os itens e construções (v1.4)
- [x] **Configurações**: som e qualidade gráfica baixa/alta (v1.4)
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
- [ ] Teste automático de fumaça antes de publicar
- [ ] Publicar na Play Store (precisa conta de desenvolvedor)
