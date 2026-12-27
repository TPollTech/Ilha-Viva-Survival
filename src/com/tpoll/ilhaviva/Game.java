package com.tpoll.ilhaviva;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.ToneGenerator;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Estado e regras do jogo Náufraga (protótipo original; antes Ilha Viva). */
public class Game {
    public static final int MENU = 0, PLAY = 1, PAUSED = 2, OVER = 3, WIN = 4, CRAFT = 5;
    public int state = MENU;

    // Mundo v1.8 (mesmo mapa da versão web/PWA): ilhas maiores e mais longe.
    // Ilha 1 centro (0,0) sigma30 amp7.2; ilha 2 (10,-175) sigma22 amp6.2;
    // ilha 3 (135,-125) sigma19 amp9.8 com craterinha no pico.
    public static final float ISLE1_X = 0f, ISLE1_Z = 0f;
    public static final float ISLE2_X = 10f, ISLE2_Z = -175f;
    public static final float ISLE3_X = 135f, ISLE3_Z = -125f;
    public static final float SPAWN_X = 0f, SPAWN_Z = 35f;   // praia sul da ilha 1
    public static final float BOAT_HOME_X = 4f, BOAT_HOME_Z = -46f; // praia norte
    public float px = SPAWN_X, pz = SPAWN_Z, py = 0f;      // jogador
    public float vy = 0f;
    public boolean grounded = true;
    public float facing = (float) Math.PI;        // olhando para -Z (mar/ilhas)
    public float camYaw = 0f, camPitch = 0.42f;
    public float walkCycle = 0f, speedNow = 0f;
    public boolean inBoat = false;
    public float boatX = BOAT_HOME_X, boatZ = BOAT_HOME_Z, boatYaw = (float) Math.PI, boatSpeed = 0f;

    // Sobrevivência
    public float vida = 100f, fome = 82f, sede = 78f;
    public int cocos = 0, madeira = 0, peixeCru = 0, peixeCozido = 0, conchas = 0;
    public int caranguejos = 0, garrafas = 0;
    public int folhas = 0, cristais = 0;
    public boolean temTocha = false, tochaAcesa = false, temLanca = false;
    public boolean cabanaPronta = false, redePronta = false;
    public float tochaTempo = 0f;
    public final float cabanaX = -5f, cabanaZ = 26f, redeX = -8.5f, redeZ = 29.5f;
    public final float farolX = ISLE3_X, farolZ = ISLE3_Z + 3f;
    // Pontos de interesse (v1.8, iguais aos da web)
    public final float lagoaX = 15f, lagoaZ = 10f;          // água doce, ilha 1
    public final float miranteX = 0f, miranteZ = 0f;        // topo da ilha 1
    public final float grutaX = -6f, grutaZ = -169f;        // arco de pedra, ilha 2
    public final float destrocosX = 111f, destrocosZ = -135f; // barco encalhado, ilha 3
    public boolean grutaLoot = false, destrocosLoot = false;
    private int poiPerto = 0; // toast de chegada uma vez por visita
    // Clima: 0 sol, 1 nublado, 2 chuva, 3 tempestade
    public int clima = 0; public float climaT = 55f, chuva = 0f, vento = 0f;
    public float relampagoT = 0f, trovaoT = 0f;
    public boolean somOn = true;
    // Qualidade gráfica (v1.6): 0 baixa, 1 média, 2 alta, 3 automática (padrão).
    // qualidadeEfetiva (0..2) é o nível que o Renderer está usando de fato —
    // no automático ele sobe/desce sozinho conforme o FPS do aparelho.
    public int qualidade = 3;
    public volatile int qualidadeEfetiva = 1;
    public static final String[] QUALIDADE_NOMES = {"baixa", "média", "alta", "automática"};
    /** Teto de partículas pelo nível efetivo (chuva, fogo, explosões). */
    public int capParticulas() { return qualidadeEfetiva == 0 ? 120 : qualidadeEfetiva == 1 ? 180 : 240; }
    /** Lê a qualidade salva migrando do formato antigo (0 baixa / 1 alta):
        quem tinha escolhido "baixo" continua no baixo; o resto vai pro automático. */
    static int lerQualidade(SharedPreferences s) {
        if (s.contains("qualidadeV2")) return clampInt(s.getInt("qualidadeV2", 3), 0, 3);
        if (s.contains("qualidade")) return s.getInt("qualidade", 1) == 0 ? 0 : 3;
        return 3;
    }
    // Perfil local + personagem (v1.5): tudo salvo só neste aparelho,
    // sem servidor, sem e-mail e sem senha.
    public int menuScreen = 0; // 0 menu 1 perfil 2 personagem 3 como jogar 4 configurações 5 multiplayer
    public String perfilNome = ""; public boolean perfilCriado = false, perfilPerguntado = false;
    public String charNome = "Náufraga";
    public int pele = 1, cabeloCor = 0, cabeloEstilo = 0, roupa = 0, flor = 0;
    public static final String[] PELE_NOMES = {"Clara", "Morena", "Bronzeada", "Negra"};
    public static final float[][] PELES = {{0.92f,0.72f,0.55f},{0.72f,0.48f,0.33f},{0.58f,0.36f,0.23f},{0.40f,0.25f,0.16f}};
    public static final String[] CABELO_NOMES = {"Preto", "Castanho", "Loiro", "Ruivo"};
    public static final float[][] CABELOS = {{0.13f,0.08f,0.06f},{0.36f,0.20f,0.10f},{0.85f,0.66f,0.32f},{0.72f,0.30f,0.12f}};
    public static final String[] ESTILO_NOMES = {"Longo", "Coque", "Curto"};
    public static final String[] ROUPA_NOMES = {"Turquesa e laranja", "Rosa e roxo", "Verde e amarelo"};
    // roupa: {blusa, faixa, saia, saia2, manga}
    public static final float[][][] ROUPAS = {
        {{0.05f,0.58f,0.60f},{0.88f,0.30f,0.28f},{0.88f,0.38f,0.20f},{0.95f,0.55f,0.22f},{0.88f,0.30f,0.28f}},
        {{0.92f,0.40f,0.62f},{0.48f,0.28f,0.72f},{0.55f,0.32f,0.80f},{0.75f,0.45f,0.90f},{0.48f,0.28f,0.72f}},
        {{0.16f,0.62f,0.34f},{0.98f,0.80f,0.20f},{0.95f,0.75f,0.18f},{0.55f,0.80f,0.30f},{0.98f,0.80f,0.20f}}};
    public static final String[] FLOR_NOMES = {"Rosa", "Amarela", "Branca", "Vermelha"};
    public static final float[][] FLORES = {{1f,0.45f,0.65f},{1f,0.85f,0.25f},{0.98f,0.97f,0.94f},{0.92f,0.22f,0.20f}};
    public void loadProfile() {
        try {
            SharedPreferences s = ctx.getSharedPreferences("ilha", Context.MODE_PRIVATE);
            perfilNome = s.getString("perfilNome", "");
            perfilCriado = s.getBoolean("perfilCriado", false);
            perfilPerguntado = s.getBoolean("perfilPerguntado", false);
            charNome = s.getString("charNome", "Náufraga");
            pele = clampInt(s.getInt("pele", 1), 0, PELES.length - 1);
            cabeloCor = clampInt(s.getInt("cabeloCor", 0), 0, CABELOS.length - 1);
            cabeloEstilo = clampInt(s.getInt("cabeloEstilo", 0), 0, ESTILO_NOMES.length - 1);
            roupa = clampInt(s.getInt("roupa", 0), 0, ROUPAS.length - 1);
            flor = clampInt(s.getInt("flor", 0), 0, FLORES.length - 1);
            somOn = s.getBoolean("somOn", true);
            qualidade = lerQualidade(s);
            if (!perfilPerguntado) menuScreen = 1; // primeira vez: cria o perfil (pode pular)
        } catch (Exception e) { }
    }
    private static int clampInt(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
    public void saveProfile() {
        try {
            SharedPreferences.Editor e = ctx.getSharedPreferences("ilha", Context.MODE_PRIVATE).edit();
            e.putString("perfilNome", perfilNome);
            e.putBoolean("perfilCriado", perfilCriado);
            e.putBoolean("perfilPerguntado", perfilPerguntado);
            e.putString("charNome", charNome);
            e.putInt("pele", pele); e.putInt("cabeloCor", cabeloCor);
            e.putInt("cabeloEstilo", cabeloEstilo);
            e.putInt("roupa", roupa); e.putInt("flor", flor);
            e.putInt("qualidadeV2", qualidade);
            e.putInt("qualidade", qualidade == 0 ? 0 : 1); // compat. com versão antiga
            e.apply();
        } catch (Exception ex) { }
    }
    public final SoundEngine som = new SoundEngine();
    private float gullT = 18f;
    public int totalCocosPegos = 0;

    // Progresso
    public int objetivo = 0; // 0 cocos,1 fogueira,2 peixe,3 canoa,4 navegar,5 conchas,6 sinal,7 fim
    public boolean fogueiraPronta = false, canoaPronta = false, sinalAceso = false;
    public float dayTime = 0.32f; // 0..1, ciclo de 240s
    public float tempoJogo = 0f;
    public String toast = "";
    public float toastT = 0f;
    public String prompt = "";
    public String banner = ""; public float bannerT = 0f;
    public float pulseT = 0f; // pulso da mochila no HUD ao pegar item
    // Animação de ação: 0 nenhuma 1 cortar 2 cavar 3 pegar 4 pescar
    public int animTipo = 0; public float animT = 0f, animDur = 0.45f;
    public boolean correndo = false;
    public int contexto = 0; // 0 nenhum 1 coco 2 palmeira 3 fogueira 4 canoa 5 pescar 6 sinal 7 desembarcar 8 cavar 9 lagoa 10 loot POI 11 mirante
    public float shakeT = 0f;
    // Cooldown amigável das ações: tempinho entre uma ação e outra, casando
    // com a animação. Toque um pouquinho adiantado fica guardado (buffer) e
    // dispara sozinho quando libera; segurar AÇÃO repete cortar/cavar.
    public float acaoCd = 0f, acaoCdMax = 0.55f;   // restante / total (pro HUD desenhar)
    public float comerCd = 0f, beberCd = 0f, craftCd = 0f;
    public float prontoT = 0f;                     // "pop" do botão quando libera
    private boolean acaoBuffer = false, acaoSegurando = false;

    // Pesca
    public int pescaEstado = 0; // 0 nao, 1 esperando, 2 fisgou
    public float pescaT = 0f;

    // Entradas (preenchidas pelo HUD)
    public float joyX = 0f, joyY = 0f;

    public static class Palm { public float x, z, h, lean, rot; public int hp = 3; public float regrow = 0f, shake = 0f;
        public int estado = 0; // 0 em pé 1 caindo 2 caída 3 brotando
        public float fallT = 0f, fallDx = 1f, fallDz = 0f, fallAngle = 0f, sprout = 1f; }
    public static class Rock { public float x, z, s, rot; }
    public static class Item { public float x, z; public boolean ativo = true; public float respawn = 0f; public float fase; }
    public static class Drop { public float x, z; public int tipo; public float fase, pop = 0f; } // 0 coco 1 tronco
    public static class DigSpot { public float x, z; public boolean ativo = true; public float respawn = 0f; public int progresso = 0; public float fase; }
    public static class Crab { public float x,z,dir,t; public float hx,hz,hr; } // hx/hz/hr: praia de casa
    public static class Shark { public float cx,cz,r,ang,vel,cool; public float x,z; }
    public static class Foot { public float x,z,rot,life; }
    public static class Particle { public float x,y,z,vx,vy,vz,life,maxLife,r,g,b,size,grav; }

    public final List<Palm> palms = new ArrayList<Palm>();
    public final List<Rock> rocks = new ArrayList<Rock>();
    public final List<Item> coconutItems = new ArrayList<Item>();
    public final List<Item> shells = new ArrayList<Item>();
    public final List<Particle> particles = new ArrayList<Particle>();
    public final List<Drop> drops = new ArrayList<Drop>();
    public final List<DigSpot> digSpots = new ArrayList<DigSpot>();
    public final List<Item> crystals = new ArrayList<Item>();
    public final List<Crab> crabs = new ArrayList<Crab>();
    public final List<Shark> sharks = new ArrayList<Shark>();
    public final List<Foot> footprints = new ArrayList<Foot>();

    public final float fireX = 3.5f, fireZ = 30f;         // fogueira ilha 1
    public final float signalX = ISLE2_X, signalZ = ISLE2_Z + 7f; // sinal ilha 2

    private ToneGenerator tone;
    private volatile boolean toneReleased = false;
    private final Context ctx;
    private float saveT = 0f, fireParticleT = 0f, stepT = 0f, sparkleT = 0f;
    private final Random rnd = new Random(42);

    public Game(Context ctx) {
        this.ctx = ctx;
        buildWorld();
        loadProfile();
        py = terrainHeight(px, pz);
        try { tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 55); } catch (Exception e) { tone = null; }
    }

    public static float terrainHeight(float x, float z) {
        float d1 = (float) Math.sqrt(x * x + z * z);
        float h1 = 7.2f * (float) Math.exp(-Math.pow(d1 / 30.0, 2)) - 1.25f;
        // depressão da lagoa de água doce (ilha 1, em 15,10)
        float dl = (float) Math.sqrt((x - 15f) * (x - 15f) + (z - 10f) * (z - 10f));
        h1 -= 2.6f * (float) Math.exp(-Math.pow(dl / 6.5, 2));
        float dx = x - ISLE2_X, dz = z - ISLE2_Z;
        float d2 = (float) Math.sqrt(dx * dx + dz * dz);
        float h2 = 6.2f * (float) Math.exp(-Math.pow(d2 / 22.0, 2)) - 1.25f;
        float ex = x - ISLE3_X, ez = z - ISLE3_Z;
        float d3 = (float) Math.sqrt(ex * ex + ez * ez);
        float h3 = 9.8f * (float) Math.exp(-Math.pow(d3 / 19.0, 2)) - 1.3f
                - 1.1f * (float) Math.exp(-Math.pow(d3 / 4.5, 2)); // pico com craterinha
        return Math.max(-2.4f, Math.max(h1, Math.max(h2, h3)));
    }

    /** Longe dos pontos importantes (pra palmeira/pedra não nascer em cima). */
    private boolean livreDePoi(float x, float z, float raio) {
        return dist(x, z, fireX, fireZ) > raio && dist(x, z, cabanaX, cabanaZ) > raio
                && dist(x, z, redeX, redeZ) > raio && dist(x, z, SPAWN_X, SPAWN_Z) > raio
                && dist(x, z, lagoaX, lagoaZ) > raio + 3.5f && dist(x, z, miranteX, miranteZ) > raio
                && dist(x, z, signalX, signalZ) > raio && dist(x, z, grutaX, grutaZ) > raio + 2f
                && dist(x, z, farolX, farolZ) > raio + 1f && dist(x, z, destrocosX, destrocosZ) > raio + 2f
                && dist(x, z, BOAT_HOME_X, BOAT_HOME_Z) > raio;
    }
    private void addPalms(Random r, float cx, float cz, int tentativas,
                          float dMin, float dMax, float hMax) {
        for (int i = 0; i < tentativas; i++) {
            float a = r.nextFloat() * 6.283f, d = dMin + r.nextFloat() * (dMax - dMin);
            float x = cx + (float) Math.cos(a) * d, z = cz + (float) Math.sin(a) * d;
            float h = terrainHeight(x, z);
            if (h < 0.25f || h > hMax) continue;
            if (!livreDePoi(x, z, 4f)) continue;
            boolean perto = false; // espaçamento: nada de palmeira colada
            for (Palm p : palms) if (dist(x, z, p.x, p.z) < 4.2f) { perto = true; break; }
            if (perto) continue;
            Palm p = new Palm(); p.x = x; p.z = z; p.h = 4.6f + r.nextFloat() * 1.9f;
            p.lean = (r.nextFloat() - 0.5f) * 0.5f; p.rot = r.nextFloat() * 6.283f;
            palms.add(p);
        }
    }
    private void addRocks(Random r, float cx, float cz, int n,
                          float dMin, float dMax, float sMax) {
        for (int i = 0; i < n; i++) {
            float a = r.nextFloat() * 6.283f, d = dMin + r.nextFloat() * (dMax - dMin);
            float x = cx + (float) Math.cos(a) * d, z = cz + (float) Math.sin(a) * d;
            if (!livreDePoi(x, z, 3.2f)) continue;
            Rock rk = new Rock(); rk.x = x; rk.z = z;
            rk.s = 0.5f + r.nextFloat() * sMax; rk.rot = r.nextFloat() * 6.283f; rocks.add(rk);
        }
    }
    private void addDigSpots(Random r, float cx, float cz, int quer, float dMin, float dMax) {
        int colocados = 0, tentativas = 0;
        while (colocados < quer && tentativas < 400) {
            tentativas++;
            float a = r.nextFloat() * 6.283f, d = dMin + r.nextFloat() * (dMax - dMin);
            float x = cx + (float) Math.cos(a) * d, z = cz + (float) Math.sin(a) * d;
            float h = terrainHeight(x, z);
            if (h < 0.05f || h > 0.8f) continue;
            if (!livreDePoi(x, z, 4f)) continue;
            DigSpot ds = new DigSpot(); ds.x = x; ds.z = z; ds.fase = r.nextFloat() * 6.283f;
            digSpots.add(ds); colocados++;
        }
    }
    private void addItems(Random r, List<Item> lista, float cx, float cz, int quer,
                          float dMin, float dMax, float hMin) {
        int colocados = 0, tentativas = 0;
        while (colocados < quer && tentativas < 400) {
            tentativas++;
            float a = r.nextFloat() * 6.283f, d = dMin + r.nextFloat() * (dMax - dMin);
            float x = cx + (float) Math.cos(a) * d, z = cz + (float) Math.sin(a) * d;
            if (terrainHeight(x, z) < hMin) continue;
            if (!livreDePoi(x, z, 3f)) continue;
            Item it = new Item(); it.x = x; it.z = z; it.fase = r.nextFloat() * 6.283f;
            lista.add(it); colocados++;
        }
    }

    private void buildWorld() {
        Random r = new Random(7);
        // Palmeiras: 44/28/20 tentativas com espaçamento (ilhas maiores)
        addPalms(r, ISLE1_X, ISLE1_Z, 44, 8f, 38f, 99f);
        addPalms(r, ISLE2_X, ISLE2_Z, 28, 5f, 27f, 99f);
        addPalms(r, ISLE3_X, ISLE3_Z, 20, 8f, 26f, 4.2f);
        // Pedras espalhadas pelas três ilhas (e no raso)
        addRocks(r, ISLE1_X, ISLE1_Z, 42, 10f, 48f, 1.3f);
        addRocks(r, ISLE2_X, ISLE2_Z, 30, 6f, 34f, 1.5f);
        addRocks(r, ISLE3_X, ISLE3_Z, 34, 5f, 32f, 1.7f);
        // Cocos no chão perto de palmeiras
        int n = 0;
        for (Palm p : palms) {
            if (n >= 18) break;
            if (r.nextFloat() < 0.4f) continue;
            Item it = new Item();
            it.x = p.x + (r.nextFloat() - 0.5f) * 3f; it.z = p.z + (r.nextFloat() - 0.5f) * 3f;
            it.fase = r.nextFloat() * 6.283f;
            if (terrainHeight(it.x, it.z) > 0.05f && livreDePoi(it.x, it.z, 2f)) {
                coconutItems.add(it); n++;
            }
        }
        // Conchas brilhantes ilha 2 (8, precisa de 3) e cristais ilha 3 (9/3)
        addItems(r, shells, ISLE2_X, ISLE2_Z, 8, 9f, 25f, 0.0f);
        addItems(r, crystals, ISLE3_X, ISLE3_Z, 9, 9f, 24f, 0.1f);
        // Pontos de cavar na areia (X na praia), nas três ilhas
        addDigSpots(r, ISLE1_X, ISLE1_Z, 14, 27f, 44f);
        addDigSpots(r, ISLE2_X, ISLE2_Z, 6, 17f, 30f);
        addDigSpots(r, ISLE3_X, ISLE3_Z, 6, 17f, 30f);
        // Caranguejos nas praias das três ilhas (anel na linha d'água)
        float[][] praias = {{ISLE1_X, ISLE1_Z, 39f, 6}, {ISLE2_X, ISLE2_Z, 27f, 2},
                            {ISLE3_X, ISLE3_Z, 26f, 2}};
        for (float[] praia : praias) {
            for (int i = 0; i < (int) praia[3]; i++) {
                Crab cb = new Crab();
                float a = r.nextFloat() * 6.283f;
                cb.hx = praia[0]; cb.hz = praia[1]; cb.hr = praia[2];
                cb.x = praia[0] + (float) Math.cos(a) * praia[2];
                cb.z = praia[1] + (float) Math.sin(a) * praia[2];
                cb.dir = r.nextFloat() * 6.283f; cb.t = r.nextFloat() * 4f; crabs.add(cb);
            }
        }
        // Tubarões no mar fundo, entre as ilhas
        float[][] sharkSpots = {{5,-92},{-20,-82},{30,-108},{72,-150},{55,-130},{96,-168}};
        for (int i = 0; i < sharkSpots.length; i++) {
            Shark sh = new Shark(); sh.cx = sharkSpots[i][0]; sh.cz = sharkSpots[i][1];
            sh.r = 13f + (i % 3) * 3f; sh.ang = i * 2.1f; sh.vel = 0.16f + (i % 3) * 0.03f;
            sh.x = sh.cx + sh.r; sh.z = sh.cz;
            sharks.add(sh);
        }
    }

    static float dist(float x1, float z1, float x2, float z2) {
        float dx = x1 - x2, dz = z1 - z2;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    public void beep(int freqMs) {
        // Chamado da thread GL e da UI: sincronizar evita uso apos release (crash nativo).
        synchronized (this) {
            if (tone == null || toneReleased) return;
            try { tone.startTone(ToneGenerator.TONE_PROP_BEEP, freqMs); } catch (Exception e) { }
        }
    }
    private static float sane(float v, float def, float lo, float hi) {
        if (Float.isNaN(v) || Float.isInfinite(v)) return def;
        return Math.max(lo, Math.min(hi, v));
    }

    public void showToast(String s) { toast = s; toastT = 3.2f; }
    public void showBanner(String s) { banner = s; bannerT = 3.4f; beep(240); }
    private void startAnim(int tipo, float dur) { animTipo = tipo; animT = 0f; animDur = dur; }

    public void newGame() {
        px = SPAWN_X; pz = SPAWN_Z; py = terrainHeight(px, pz); vy = 0; facing = (float) Math.PI;
        camYaw = 0; inBoat = false; boatX = BOAT_HOME_X; boatZ = BOAT_HOME_Z; boatYaw = (float) Math.PI;
        grutaLoot = destrocosLoot = false; poiPerto = 0;
        vida = 100; fome = 82; sede = 78;
        cocos = madeira = peixeCru = peixeCozido = conchas = totalCocosPegos = 0;
        caranguejos = garrafas = 0; folhas = cristais = 0;
        temTocha = tochaAcesa = temLanca = cabanaPronta = redePronta = false; tochaTempo = 0;
        clima = 0; climaT = 55f; chuva = 0; vento = 0;
        objetivo = 0; fogueiraPronta = canoaPronta = sinalAceso = false;
        dayTime = 0.32f; tempoJogo = 0; pescaEstado = 0;
        for (Item it : coconutItems) { it.ativo = true; it.respawn = 0; }
        for (Item it : shells) it.ativo = true;
        for (Item it : crystals) it.ativo = true;
        footprints.clear();
        for (Palm p : palms) { p.hp = 3; p.regrow = 0; p.estado = 0; p.fallT = 0; p.fallAngle = 0; p.sprout = 1f; }
        for (DigSpot ds : digSpots) { ds.ativo = true; ds.respawn = 0; ds.progresso = 0; }
        drops.clear(); animTipo = 0; banner = ""; bannerT = 0;
        acaoCd = comerCd = beberCd = craftCd = prontoT = 0f; acaoBuffer = acaoSegurando = false;
        particles.clear();
        state = PLAY;
        showToast(charNome + ", explore a ilha! Siga o objetivo no topo.");
        save();
    }

    public boolean hasSave() {
        return ctx.getSharedPreferences("ilha", Context.MODE_PRIVATE).getBoolean("tem", false);
    }

    public void save() {
      try {
        SharedPreferences.Editor e = ctx.getSharedPreferences("ilha", Context.MODE_PRIVATE).edit();
        e.putBoolean("tem", true);
        e.putInt("mundoV", 2); // 2 = mapa v1.8 (ilhas maiores)
        e.putFloat("px", px); e.putFloat("pz", pz); e.putFloat("vida", vida);
        e.putFloat("fome", fome); e.putFloat("sede", sede); e.putFloat("dia", dayTime);
        e.putInt("cocos", cocos); e.putInt("madeira", madeira);
        e.putInt("peixeCru", peixeCru); e.putInt("peixeCozido", peixeCozido);
        e.putInt("conchas", conchas); e.putInt("objetivo", objetivo);
        e.putInt("totalCocos", totalCocosPegos);
        e.putBoolean("fogueira", fogueiraPronta); e.putBoolean("canoa", canoaPronta);
        e.putBoolean("barco", inBoat); e.putFloat("bx", boatX); e.putFloat("bz", boatZ);
        e.putInt("caranguejos", caranguejos); e.putInt("garrafas", garrafas);
        e.putInt("folhas", folhas); e.putInt("cristais", cristais);
        e.putBoolean("tocha", temTocha); e.putBoolean("lanca", temLanca);
        e.putBoolean("cabana", cabanaPronta); e.putBoolean("rede", redePronta);
        e.putBoolean("sinal", sinalAceso);
        e.putBoolean("grutaLoot", grutaLoot); e.putBoolean("destrocosLoot", destrocosLoot);
        e.putBoolean("somOn", somOn); e.putInt("qualidadeV2", qualidade); e.putInt("qualidade", qualidade == 0 ? 0 : 1);
        e.putString("perfilNome", perfilNome); e.putBoolean("perfilCriado", perfilCriado);
        e.putBoolean("perfilPerguntado", perfilPerguntado); e.putString("charNome", charNome);
        e.putInt("pele", pele); e.putInt("cabeloCor", cabeloCor); e.putInt("cabeloEstilo", cabeloEstilo);
        e.putInt("roupa", roupa); e.putInt("flor", flor);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < palms.size(); i++) {
            Palm p = palms.get(i);
            if (p.estado == 2 || p.estado == 3) {
                if (sb.length() > 0) sb.append(';');
                sb.append(i).append(',').append(p.estado).append(',')
                  .append((int) p.regrow).append(',')
                  .append(String.format(java.util.Locale.US, "%.2f,%.2f", p.fallDx, p.fallDz));
            }
        }
        e.putString("palmeirasCaidas", sb.toString());
        StringBuilder sd = new StringBuilder();
        for (Drop d : drops) {
            if (sd.length() > 0) sd.append(';');
            sd.append(d.tipo).append(',').append(String.format(java.util.Locale.US, "%.1f,%.1f", d.x, d.z));
        }
        e.putString("drops", sd.toString());
        e.apply();
      } catch (Exception ex) { /* salvar nunca pode derrubar o jogo */ }
    }

    public void load() {
        SharedPreferences s = ctx.getSharedPreferences("ilha", Context.MODE_PRIVATE);
        if (!s.getBoolean("tem", false)) { newGame(); return; }
        px = s.getFloat("px", SPAWN_X); pz = s.getFloat("pz", SPAWN_Z);
        vida = s.getFloat("vida", 100); fome = s.getFloat("fome", 82); sede = s.getFloat("sede", 78);
        dayTime = s.getFloat("dia", 0.32f);
        cocos = s.getInt("cocos", 0); madeira = s.getInt("madeira", 0);
        peixeCru = s.getInt("peixeCru", 0); peixeCozido = s.getInt("peixeCozido", 0);
        conchas = s.getInt("conchas", 0); objetivo = s.getInt("objetivo", 0);
        totalCocosPegos = s.getInt("totalCocos", 0);
        fogueiraPronta = s.getBoolean("fogueira", false);
        canoaPronta = s.getBoolean("canoa", false);
        inBoat = s.getBoolean("barco", false);
        boatX = s.getFloat("bx", BOAT_HOME_X); boatZ = s.getFloat("bz", BOAT_HOME_Z);
        caranguejos = s.getInt("caranguejos", 0); garrafas = s.getInt("garrafas", 0);
        folhas = s.getInt("folhas", 0); cristais = s.getInt("cristais", 0);
        temTocha = s.getBoolean("tocha", false); temLanca = s.getBoolean("lanca", false);
        cabanaPronta = s.getBoolean("cabana", false); redePronta = s.getBoolean("rede", false);
        sinalAceso = s.getBoolean("sinal", false);
        grutaLoot = s.getBoolean("grutaLoot", false);
        destrocosLoot = s.getBoolean("destrocosLoot", false);
        boolean mundoAntigo = s.getInt("mundoV", 1) < 2; // save da v1.7 ou anterior
        somOn = s.getBoolean("somOn", true); qualidade = lerQualidade(s);
        som.setMuted(!somOn);
        // Palmeiras caídas / brotando (save antigo sem isso = tudo em pé)
        for (Palm p : palms) { p.estado = 0; p.hp = 3; p.fallAngle = 0; p.sprout = 1f; }
        try {
            String pc = mundoAntigo ? "" : s.getString("palmeirasCaidas", "");
            if (pc != null && pc.length() > 0) for (String parte : pc.split(";")) {
                String[] f = parte.split(",");
                int idx = Integer.parseInt(f[0]);
                if (idx < 0 || idx >= palms.size()) continue;
                Palm p = palms.get(idx);
                p.estado = Math.max(0, Math.min(3, Integer.parseInt(f[1])));
                p.regrow = Float.parseFloat(f[2]);
                p.fallDx = Float.parseFloat(f[3]); p.fallDz = Float.parseFloat(f[4]);
                p.hp = 0;
                p.fallAngle = p.estado == 2 ? 1.43f : 0f;
                p.sprout = p.estado == 3 ? 0.3f : 1f;
            }
        } catch (Exception ex) { }
        drops.clear();
        try {
            String dd = s.getString("drops", "");
            if (dd != null && dd.length() > 0) for (String parte : dd.split(";")) {
                String[] f = parte.split(",");
                Drop d = new Drop();
                d.tipo = Integer.parseInt(f[0]);
                d.x = Float.parseFloat(f[1]); d.z = Float.parseFloat(f[2]);
                d.fase = rnd.nextFloat() * 6.283f; d.pop = 1f;
                drops.add(d);
            }
        } catch (Exception ex) { }
        // Sanear save antigo/corrompido: NaN aqui = tela preta / crash.
        px = sane(px, SPAWN_X, -90, 205); pz = sane(pz, SPAWN_Z, -260, 80);
        boatX = sane(boatX, BOAT_HOME_X, -90, 205); boatZ = sane(boatZ, BOAT_HOME_Z, -260, 80);
        if (mundoAntigo) {
            // Mapa mudou (ilhas maiores/mais longe): leva jogador e canoa pra
            // posição equivalente na mesma ilha, sem perder o progresso.
            float[] np = remapearPonto(px, pz); px = np[0]; pz = np[1];
            float[] nb = remapearPonto(boatX, boatZ); boatX = nb[0]; boatZ = nb[1];
            // drops do mapa antigo caem em lugar errado: limpa
            drops.clear();
        }
        // Drops em água funda são inalcançáveis: fora.
        for (int i = drops.size() - 1; i >= 0; i--)
            if (terrainHeight(drops.get(i).x, drops.get(i).z) < -0.3f) drops.remove(i);
        corrigirCanoa();
        if (!inBoat) corrigirJogador();
        else { px = boatX; pz = boatZ; }
        // Objetivos sempre completáveis depois da troca de mapa
        if (objetivo >= 4 && !canoaPronta) canoaPronta = true;
        if (objetivo == 6 && sinalAceso) objetivo = 7;
        if (objetivo == 5 && conchas >= 3) objetivo = 6;
        vida = sane(vida, 100, 1, 100); fome = sane(fome, 82, 0, 100); sede = sane(sede, 78, 0, 100);
        dayTime = sane(dayTime, 0.32f, 0, 0.999f);
        objetivo = Math.max(0, Math.min(9, objetivo));
        if (objetivo == 7 && sinalAceso && cristais < 3) { /* save antigo venceu: continua explorando */ }
        folhas = Math.max(0, folhas); cristais = Math.max(0, cristais);
        qualidade = Math.max(0, Math.min(3, qualidade));
        cocos = Math.max(0, cocos); madeira = Math.max(0, madeira);
        peixeCru = Math.max(0, peixeCru); peixeCozido = Math.max(0, peixeCozido);
        conchas = Math.max(0, conchas); caranguejos = Math.max(0, caranguejos);
        garrafas = Math.max(0, garrafas); totalCocosPegos = Math.max(0, totalCocosPegos);
        py = inBoat ? 0.25f : terrainHeight(px, pz);
        state = PLAY;
        showToast("Progresso carregado. Bom jogo!");
    }

    /** Posição do mapa antigo (v1.7) -> equivalente no mapa v1.8, mesma ilha. */
    private float[] remapearPonto(float x, float z) {
        float d1 = dist(x, z, 0, 0), d2 = dist(x, z, 0, -130), d3 = dist(x, z, 58, -198);
        if (d2 <= d1 && d2 <= d3)
            return new float[]{ISLE2_X + x * 1.15f, ISLE2_Z + (z + 130f) * 1.15f};
        if (d3 <= d1)
            return new float[]{ISLE3_X + (x - 58f) * 1.1f, ISLE3_Z + (z + 198f) * 1.1f};
        return new float[]{x * 1.55f, z * 1.55f};
    }
    /** Canoa em terra firme ou longe demais de tudo: empurra pro mar / volta pra praia norte. */
    private void corrigirCanoa() {
        float[][] centros = {{ISLE1_X, ISLE1_Z}, {ISLE2_X, ISLE2_Z}, {ISLE3_X, ISLE3_Z}};
        float[] perto = centros[0]; float bd = 1e9f;
        for (float[] c : centros) {
            float d = dist(boatX, boatZ, c[0], c[1]);
            if (d < bd) { bd = d; perto = c; }
        }
        if (bd > 130f) { boatX = BOAT_HOME_X; boatZ = BOAT_HOME_Z; return; }
        int guard = 0;
        while (terrainHeight(boatX, boatZ) > -0.55f && guard++ < 40) {
            float dx = boatX - perto[0], dz = boatZ - perto[1];
            float l = Math.max(0.1f, (float) Math.sqrt(dx * dx + dz * dz));
            boatX += dx / l * 1.5f; boatZ += dz / l * 1.5f;
        }
        if (terrainHeight(boatX, boatZ) > -0.55f) { boatX = BOAT_HOME_X; boatZ = BOAT_HOME_Z; }
    }
    /** Jogador em água funda/inválido (save antigo): puxa pra praia mais perto
        ou, se não der, acorda na praia da ilha 1. */
    private void corrigirJogador() {
        if (terrainHeight(px, pz) >= -0.6f) return;
        float[][] centros = {{ISLE1_X, ISLE1_Z}, {ISLE2_X, ISLE2_Z}, {ISLE3_X, ISLE3_Z}};
        float[] perto = centros[0]; float bd = 1e9f;
        for (float[] c : centros) {
            float d = dist(px, pz, c[0], c[1]);
            if (d < bd) { bd = d; perto = c; }
        }
        int guard = 0;
        while (terrainHeight(px, pz) < -0.4f && guard++ < 70) {
            float dx = perto[0] - px, dz = perto[1] - pz;
            float l = Math.max(0.1f, (float) Math.sqrt(dx * dx + dz * dz));
            if (l < 2f) break;
            px += dx / l * 2f; pz += dz / l * 2f;
        }
        if (terrainHeight(px, pz) < -0.6f) { px = SPAWN_X; pz = SPAWN_Z; }
    }

    public String objetivoTexto() {
        switch (objetivo) {
            case 0: return "Objetivo: pegue 3 cocos (" + Math.min(3, totalCocosPegos) + "/3)";
            case 1: return fogueiraPronta ? "Objetivo: monte a fogueira"
                    : "Objetivo: derrube coqueiros, pegue os troncos e monte a fogueira (" + Math.min(5, madeira) + "/5)";
            case 2: return peixeCru > 0 ? "Objetivo: cozinhe o peixe na fogueira"
                    : "Objetivo: pesque na beira da água (AÇÃO perto do mar)";
            case 3: return "Objetivo: junte 4 madeiras e conserte a canoa na praia (" + Math.min(4, madeira) + "/4)";
            case 4: return "Objetivo: navegue até a segunda ilha (ao norte)";
            case 5: return "Objetivo: pegue 3 conchas brilhantes (" + Math.min(3, conchas) + "/3)";
            case 6: return "Objetivo: acenda o sinal na fogueira da ilha 2";
            case 7: return "Objetivo: navegue até a ilha do farol (nordeste) e pegue 3 cristais (" + Math.min(3, cristais) + "/3)";
            case 8: return "Objetivo: acenda o farol no topo da terceira ilha";
            default: return "Você venceu! Explore livremente 🌴";
        }
    }

    private void burst(float x, float y, float z, float r, float g, float b, int n, float power) {
        int cap = capParticulas();
        for (int i = 0; i < n && particles.size() < cap; i++) {
            Particle p = new Particle();
            p.x = x; p.y = y; p.z = z;
            p.vx = (rnd.nextFloat() - 0.5f) * power; p.vz = (rnd.nextFloat() - 0.5f) * power;
            p.vy = 1.5f + rnd.nextFloat() * power * 0.7f;
            p.maxLife = p.life = 0.55f + rnd.nextFloat() * 0.5f;
            p.r = r; p.g = g; p.b = b; p.size = 0.09f + rnd.nextFloat() * 0.1f; p.grav = 6f;
            particles.add(p);
        }
    }

    public void jump() {
        if (state != PLAY || inBoat) return;
        if (grounded) { vy = 5.6f; grounded = false; beep(60); }
    }

    public void eat() {
        if (state != PLAY || comerCd > 0) return;
        comerCd = 0.4f; // evita comer dois itens num toque duplo sem querer
        if (peixeCozido > 0) { peixeCozido--; fome = Math.min(100, fome + 55); vida = Math.min(100, vida + 8); showToast("Peixe cozido: delícia! +fome"); }
        else if (caranguejos > 0) { caranguejos--; fome = Math.min(100, fome + 38); vida = Math.min(100, vida + 4); showToast("Caranguejo assado na brasa da praia! +fome"); }
        else if (cocos > 0) { cocos--; fome = Math.min(100, fome + 24); sede = Math.min(100, sede + 22); showToast("Coco comido. +fome +sede"); }
        else if (peixeCru > 0) { peixeCru--; fome = Math.min(100, fome + 12); vida = Math.max(1, vida - 4); showToast("Peixe cru... melhor cozinhar. +pouca fome"); }
        else { showToast("Nada para comer. Pegue cocos, pesque ou cave na areia."); return; }
        beep(90); burst(px, py + 1.4f, pz, 0.4f, 1f, 0.4f, 10, 2f);
    }

    public void drink() {
        if (state != PLAY || beberCd > 0) return;
        beberCd = 0.4f; // idem: um gole por vez
        float h = terrainHeight(px, pz);
        if (!inBoat && dist(px, pz, lagoaX, lagoaZ) < 6.5f) {
            sede = 100; showToast("Água doce da lagoa! Sede cheia 💧");
        }
        else if (garrafas > 0) { garrafas--; sede = Math.min(100, sede + 55); showToast("Garrafa de água fresca! +sede"); }
        else if (cocos > 0) { cocos--; sede = Math.min(100, sede + 38); fome = Math.min(100, fome + 6); showToast("Água de coco! +sede"); }
        else if (!inBoat && h < 0.45f) { sede = Math.min(100, sede + 16); showToast("Bebeu água da beira. +sede"); }
        else { showToast("Sem água. Pegue um coco ou cave na areia."); return; }
        beep(90); burst(px, py + 1.4f, pz, 0.35f, 0.7f, 1f, 10, 2f);
    }

    private Palm nearestPalm() {
        Palm best = null; float bd = 3.4f;
        for (Palm p : palms) {
            if (p.estado != 0) continue;
            float d = dist(px, pz, p.x, p.z); if (d < bd) { bd = d; best = p; }
        }
        return best;
    }

    private DigSpot nearestDig() {
        DigSpot best = null; float bd = 2.4f;
        for (DigSpot ds : digSpots) {
            if (!ds.ativo) continue;
            float d = dist(px, pz, ds.x, ds.z); if (d < bd) { bd = d; best = ds; }
        }
        return best;
    }

    private void faceToward(float x, float z) {
        facing = (float) Math.atan2(x - px, z - pz);
    }

    public String climaTexto() {
        switch (clima) { case 1: return "☁ Nublado"; case 2: return "🌧 Chuva";
            case 3: return "⛈ Tempestade"; default: return "☀ Sol"; }
    }
    /** Construir itens (tela ⚒). Retorna mensagem. */
    public void craft(int qual) {
        if (craftCd > 0) return; // construir também tem seu tempinho
        craftCd = 0.7f;
        if (qual == 0) { // tocha
            if (temTocha) { tochaAcesa = !tochaAcesa; if (tochaAcesa && tochaTempo <= 0) tochaTempo = 150f;
                showToast(tochaAcesa ? "Tocha acesa 🔦" : "Tocha apagada."); }
            else if (madeira >= 1 && folhas >= 1) { madeira--; folhas--; temTocha = true; tochaAcesa = true; tochaTempo = 150f;
                showToast("Tocha feita e acesa! 🔦 Luz à noite."); beep(180); }
            else showToast("Tocha precisa de 1 madeira + 1 folha 🍃 (folhas caem dos coqueiros).");
        } else if (qual == 1) { // lança de pesca
            if (temLanca) showToast("Você já tem a lança de pesca 🎣 Pescar ficou mais fácil.");
            else if (madeira >= 2) { madeira -= 2; temLanca = true;
                showToast("Lança de pesca feita! 🎣 Peixe fisga mais rápido."); beep(180); }
            else showToast("Lança precisa de 2 madeiras 🪵.");
        } else if (qual == 2) { // cabana
            if (cabanaPronta) showToast("Cabana pronta perto da fogueira 🏠 Descanse nela pra recuperar vida.");
            else if (madeira >= 10 && folhas >= 5) { madeira -= 10; folhas -= 5; cabanaPronta = true;
                showBanner("✔ Cabana construída! 🏠"); beep(220);
                burst(cabanaX, terrainHeight(cabanaX, cabanaZ) + 2f, cabanaZ, 0.8f, 0.65f, 0.35f, 36, 4f); }
            else showToast("Cabana precisa de 10 madeiras + 5 folhas (você tem " + madeira + "🪵 " + folhas + "🍃).");
        } else if (qual == 3) { // rede
            if (redePronta) showToast("Rede pronta entre as palmeiras. AÇÃO nela à noite pra dormir.");
            else if (madeira >= 3 && folhas >= 4) { madeira -= 3; folhas -= 4; redePronta = true;
                showBanner("✔ Rede montada! Durma nela à noite 🌙"); beep(220); }
            else showToast("Rede precisa de 3 madeiras + 4 folhas (você tem " + madeira + "🪵 " + folhas + "🍃).");
        }
        save();
    }
    public void dormir() {
        boolean noite = dayTime > 0.52f || dayTime < 0.02f;
        if (!noite) { showToast("Ainda é dia. Durma quando escurecer 🌙"); return; }
        dayTime = 0.06f; vida = Math.min(100, vida + 45);
        fome = Math.max(8, fome - 12); sede = Math.max(8, sede - 12);
        showBanner("☀ Bom dia! Você descansou na rede.");
        beep(200); save();
    }

    /** Toque no botão AÇÃO: respeita o cooldown, mas guarda toque adiantado. */
    public void pressAction() {
        if (state != PLAY) return;
        acaoSegurando = true;
        if (pescaEstado == 2) { action(); return; } // fisgou: puxar é na hora, sem cooldown
        if (acaoCd <= 0) { executarAcaoComCooldown(); return; }
        if (acaoCd <= 0.25f) acaoBuffer = true;     // apertou um pouquinho antes: fica guardado
        // apertou cedo demais: ignora de boa, sem castigo nem barulho de erro
    }
    public void setActionHeld(boolean held) {
        acaoSegurando = held;
        if (!held) acaoBuffer = false;
    }
    private void executarAcaoComCooldown() {
        acaoCdMax = cooldownDoContexto();
        acaoCd = acaoCdMax;
        acaoBuffer = false;
        action();
    }
    /** Tempinho de cada ação, casando com a animação dela. */
    private float cooldownDoContexto() {
        if (pescaEstado == 1) return 0.30f;              // cancelar a pesca
        if (inBoat) return 0.60f;                        // desembarcar
        switch (contexto) {
            case 1: return 0.45f;                        // pegar coco/concha/cristal/caranguejo
            case 2: return 0.55f;                        // golpe no coqueiro
            case 8: return 0.55f;                        // cavada na areia
            case 5: return 0.50f;                        // lançar a pesca
            case 3: return (redePronta && dist(px, pz, redeX, redeZ) < 3.2f) ? 0.80f : 0.70f; // dormir / fogueira+cozinhar
            case 4: return canoaPronta ? 0.60f : 0.80f;  // entrar / consertar a canoa
            case 6: return 0.80f;                        // acender sinal/farol
            case 9: return 0.50f;                        // beber na lagoa
            case 10: return 0.70f;                       // pegar loot da gruta/destroços
            case 11: return 0.40f;                       // mirante
            case 7: return 0.60f;                        // desembarcar
            default:
                if (cabanaPronta && dist(px, pz, cabanaX, cabanaZ) < 3.6f && clima >= 2) return 0.80f; // descansar
                return 0.35f;                            // nada por perto (só o aviso)
        }
    }
    /** Avança os cooldowns; chamado do update (sob o mesmo lock do frame). */
    private void updateCooldowns(float dt) {
        if (comerCd > 0) comerCd -= dt;
        if (beberCd > 0) beberCd -= dt;
        if (craftCd > 0) craftCd -= dt;
        if (prontoT > 0) prontoT -= dt;
        if (state != PLAY) { acaoBuffer = false; acaoSegurando = false; return; }
        if (acaoCd > 0) {
            acaoCd -= dt;
            if (acaoCd <= 0) {
                acaoCd = 0;
                boolean repetir = acaoBuffer
                        || (acaoSegurando && (contexto == 2 || contexto == 8)); // segurar: cortar/cavar
                if (repetir && pescaEstado != 2) executarAcaoComCooldown();
                else { prontoT = 0.28f; beep(30); } // liberou: popzinho discreto no botão
            }
        }
    }

    public void action() {
        if (state != PLAY) return;
        // Pesca em andamento tem prioridade
        if (pescaEstado == 2) {
            pescaEstado = 0; peixeCru++;
            showToast("Pegou um peixe! Cozinhe na fogueira.");
            beep(160); burst(px, py + 1f, pz, 0.5f, 0.85f, 1f, 18, 3.5f);
            checkObjective(); return;
        }
        if (pescaEstado == 1) { pescaEstado = 0; showToast("Espantou o peixe... tente de novo."); return; }

        if (inBoat) {
            // Desembarcar perto de uma ilha
            if (terrainHeight(boatX, boatZ) > -1.1f) {
                inBoat = false;
                // desce um passo em direção ao centro da ilha mais perto
                float[][] centros = {{ISLE1_X, ISLE1_Z}, {ISLE2_X, ISLE2_Z}, {ISLE3_X, ISLE3_Z}};
                float[] perto = centros[0]; float bd = 1e9f;
                for (int i = 0; i < 3; i++) {
                    float d = dist(boatX, boatZ, centros[i][0], centros[i][1]);
                    if (d < bd) { bd = d; perto = centros[i]; }
                }
                float dx = perto[0] - boatX, dz = perto[1] - boatZ;
                float l = Math.max(0.1f, (float) Math.sqrt(dx * dx + dz * dz));
                px = boatX; pz = boatZ;
                for (float passo = 2.5f; passo <= 7f; passo += 1.5f) {
                    float tx2 = boatX + dx / l * passo, tz2 = boatZ + dz / l * passo;
                    if (terrainHeight(tx2, tz2) > -0.4f) { px = tx2; pz = tz2; break; }
                }
                py = Math.max(terrainHeight(px, pz), 0f);
                showToast("Desembarcou.");
                if (objetivo == 4 && perto[0] == ISLE2_X) { objetivo = 5; showBanner("✔ Segunda ilha! Pegue as conchas brilhantes 🐚"); }
                else if (perto[0] == ISLE3_X) showToast("Ilha do farol! Cuidado com o pico 🗼");
                beep(110);
            } else showToast("Chegue perto da praia para desembarcar.");
            return;
        }

        // Cristal ilha 3
        for (Item it : crystals) {
            if (it.ativo && dist(px, pz, it.x, it.z) < 2.8f) {
                it.ativo = false; cristais++;
                startAnim(3, 0.4f); pulseT = 0.45f; faceToward(it.x, it.z);
                showToast("Cristal brilhante! 💎 (" + cristais + "/3)");
                beep(220); burst(it.x, terrainHeight(it.x, it.z) + 1f, it.z, 0.55f, 0.9f, 1f, 26, 3.4f);
                checkObjective(); return;
            }
        }
        // Caranguejo andando na praia
        for (Crab cb : crabs) {
            if (dist(px, pz, cb.x, cb.z) < 2.2f) {
                caranguejos++; pulseT = 0.45f; startAnim(3, 0.4f); faceToward(cb.x, cb.z);
                float a = rnd.nextFloat() * 6.283f;
                cb.x = cb.hx + (float) Math.cos(a) * cb.hr; cb.z = cb.hz + (float) Math.sin(a) * cb.hr;
                showToast("Pegou o caranguejo! 🦀");
                beep(170); burst(px, py + 0.8f, pz, 1f, 0.55f, 0.3f, 16, 2.6f);
                return;
            }
        }
        // Rede pra dormir / cabana descansar
        if (redePronta && dist(px, pz, redeX, redeZ) < 3.2f) { dormir(); return; }
        if (cabanaPronta && dist(px, pz, cabanaX, cabanaZ) < 3.6f && clima >= 2) {
            vida = Math.min(100, vida + 18); showToast("Descansando na cabana, longe da chuva 🏠 +vida"); beep(140); return;
        }
        // Lagoa de água doce (ilha 1): AÇÃO bebe e enche a sede
        if (dist(px, pz, lagoaX, lagoaZ) < 6.5f) {
            startAnim(3, 0.4f); faceToward(lagoaX, lagoaZ);
            sede = 100;
            showToast("Água doce da lagoa! Sede cheia 💧");
            beep(120); burst(px, py + 1.2f, pz, 0.35f, 0.75f, 1f, 16, 2.4f);
            return;
        }
        // Gruta da ilha 2: baú escondido no arco de pedra
        if (!grutaLoot && dist(px, pz, grutaX, grutaZ) < 4.2f) {
            grutaLoot = true; garrafas += 2; madeira += 3; folhas += 2;
            startAnim(3, 0.45f); pulseT = 0.45f; faceToward(grutaX, grutaZ);
            showBanner("✔ Baú da gruta! +2 garrafas 💧 +3 madeiras 🪵 +2 folhas 🍃");
            beep(240); burst(grutaX, terrainHeight(grutaX, grutaZ) + 1.2f, grutaZ, 1f, 0.85f, 0.4f, 34, 3.6f);
            save(); return;
        }
        // Destroços do barco (ilha 3): o que sobrou do naufrágio
        if (!destrocosLoot && dist(px, pz, destrocosX, destrocosZ) < 4.6f) {
            destrocosLoot = true; madeira += 4; garrafas += 1; folhas += 2; cocos += 1;
            startAnim(3, 0.45f); pulseT = 0.45f; faceToward(destrocosX, destrocosZ);
            showBanner("✔ Destroços! +4 madeiras 🪵 +1 garrafa 💧 +2 folhas 🍃 +1 coco 🥥");
            beep(240); burst(destrocosX, terrainHeight(destrocosX, destrocosZ) + 1.2f, destrocosZ, 1f, 0.85f, 0.4f, 34, 3.6f);
            save(); return;
        }
        // Mirante (topo da ilha 1)
        if (dist(px, pz, miranteX, miranteZ) < 4.5f) {
            vida = Math.min(100, vida + 6);
            showToast("Mirante 🏝 Dá pra ver as três ilhas daqui! +vida");
            beep(150); return;
        }
        // Farol ilha 3 (final)
        if (dist(px, pz, farolX, farolZ) < 4.2f && objetivo >= 8) {
            objetivo = 9; state = WIN;
            burst(farolX, terrainHeight(farolX, farolZ) + 6f, farolZ, 1f, 0.9f, 0.45f, 70, 6f);
            beep(340); save(); return;
        }
        // Coco no chão
        for (Item it : coconutItems) {
            if (it.ativo && dist(px, pz, it.x, it.z) < 2.6f) {
                it.ativo = false; it.respawn = 35f; cocos++; totalCocosPegos++;
                startAnim(3, 0.4f); pulseT = 0.45f; faceToward(it.x, it.z);
                showToast("Coco pego! (" + cocos + " na mochila)");
                beep(120); burst(it.x, terrainHeight(it.x, it.z) + 0.6f, it.z, 0.55f, 0.9f, 0.35f, 14, 2.5f);
                checkObjective(); return;
            }
        }
        // Concha
        for (Item it : shells) {
            if (it.ativo && dist(px, pz, it.x, it.z) < 2.6f) {
                it.ativo = false; conchas++;
                startAnim(3, 0.4f); pulseT = 0.45f; faceToward(it.x, it.z);
                showToast("Concha brilhante! (" + conchas + "/3)");
                beep(180); burst(it.x, terrainHeight(it.x, it.z) + 0.8f, it.z, 1f, 0.85f, 0.4f, 20, 3f);
                checkObjective(); return;
            }
        }
        // Sinal ilha 2
        if (dist(px, pz, signalX, signalZ) < 3.6f && objetivo >= 6 && !sinalAceso) {
            sinalAceso = true; objetivo = 7;
            showBanner("✔ Sinal aceso! Agora a ilha do farol, a nordeste 🗼");
            burst(signalX, terrainHeight(signalX, signalZ) + 2f, signalZ, 1f, 0.6f, 0.2f, 60, 5f);
            beep(300); save(); return;
        }
        // Fogueira ilha 1
        if (dist(px, pz, fireX, fireZ) < 3.6f) {
            if (!fogueiraPronta) {
                if (madeira >= 5) {
                    madeira -= 5; fogueiraPronta = true;
                    showBanner("✔ Fogueira montada! Agora pesque um peixe 🎣");
                    beep(200); burst(fireX, terrainHeight(fireX, fireZ) + 1f, fireZ, 1f, 0.55f, 0.15f, 30, 3.5f);
                    if (objetivo < 2) objetivo = 2;
                } else showToast("Precisa de 5 madeiras (" + madeira + "/5). Derrube coqueiros e pegue os troncos.");
                return;
            }
            if (peixeCru > 0) {
                peixeCru--; peixeCozido++;
                showToast("Peixe cozido! Aperte COMER.");
                beep(200); burst(fireX, terrainHeight(fireX, fireZ) + 1.2f, fireZ, 1f, 0.7f, 0.3f, 18, 2.5f);
                checkObjective(); return;
            }
            showToast("Fogueira acesa. Traga um peixe cru para cozinhar.");
            return;
        }
        // Canoa
        if (dist(px, pz, boatX, boatZ) < 4.2f) {
            if (!canoaPronta) {
                if (madeira >= 4) {
                    madeira -= 4; canoaPronta = true;
                    showBanner("✔ Canoa consertada! AÇÃO de novo pra navegar 🛶");
                    beep(200); burst(boatX, 0.8f, boatZ, 0.8f, 0.6f, 0.35f, 24, 3f);
                    if (objetivo < 4) objetivo = 4;
                } else showToast("A canoa precisa de 4 madeiras (" + madeira + "/4).");
                return;
            }
            inBoat = true; px = boatX; pz = boatZ; py = 0.25f;
            showToast("Navegando! Mire na ilha ao norte.");
            beep(140); return;
        }
        // Cavar na areia (X na praia)
        DigSpot ds = nearestDig();
        if (ds != null) {
            faceToward(ds.x, ds.z);
            startAnim(2, 0.5f);
            ds.progresso++;
            burst(ds.x, terrainHeight(ds.x, ds.z) + 0.35f, ds.z, 0.93f, 0.8f, 0.52f, 16, 2.6f);
            beep(60);
            if (ds.progresso < 3) {
                showToast("Cavando... (" + ds.progresso + "/3)");
            } else {
                ds.ativo = false; ds.progresso = 0; ds.respawn = 75f + rnd.nextFloat() * 45f;
                pulseT = 0.45f;
                float sorte = rnd.nextFloat();
                if (sorte < 0.32f) { caranguejos++; showToast("Achou um caranguejo! 🦀 Aperte COMER quando tiver fome."); }
                else if (sorte < 0.58f) { garrafas++; showToast("Achou uma garrafa de água! 💧 Aperte BEBER quando tiver sede."); }
                else if (sorte < 0.8f) { cocos++; totalCocosPegos++; showToast("Achou um coco enterrado! 🥥"); checkObjective(); }
                else if (sorte < 0.92f) { madeira += 2; showToast("Achou madeira enterrada! 🪵 +2 madeiras"); }
                else { folhas += 2; showToast("Achou folhas boas pra construir! 🍃 +2 folhas"); }
                beep(190);
                burst(ds.x, terrainHeight(ds.x, ds.z) + 0.7f, ds.z, 1f, 0.9f, 0.5f, 24, 3.2f);
            }
            return;
        }
        // Cortar palmeira: no último golpe ela CAI
        Palm p = nearestPalm();
        if (p != null) {
            faceToward(p.x, p.z);
            startAnim(1, 0.45f);
            p.hp--; p.shake = 0.45f; shakeT = 0.12f;
            burst(p.x, terrainHeight(p.x, p.z) + 1.2f, p.z, 0.65f, 0.45f, 0.25f, 14, 2.8f);
            beep(70);
            if (p.hp <= 0) {
                float dx = p.x - px, dz = p.z - pz;
                float dl = (float) Math.sqrt(dx * dx + dz * dz);
                if (dl < 0.1f) { dx = 1; dz = 0; dl = 1; }
                p.fallDx = dx / dl; p.fallDz = dz / dl;
                p.estado = 1; p.fallT = 0f; p.fallAngle = 0f;
                showToast("TIMBER! O coqueiro está caindo... 🌴");
                beep(120);
            } else showToast("Cortando... (" + p.hp + (p.hp == 1 ? " golpe" : " golpes") + " pra derrubar)");
            return;
        }
        // Pescar na beira
        float h = terrainHeight(px, pz);
        if (h < 0.55f) {
            pescaEstado = 1; pescaT = temLanca ? 0.9f + rnd.nextFloat() * 1.2f : 1.6f + rnd.nextFloat() * 2.2f; startAnim(4, 0.55f);
            showToast("Pescando... espere o peixe fisgar!");
            beep(80); return;
        }
        showToast("Nada por perto. Chegue num coco, coqueiro, X na areia, fogueira, canoa ou beira do mar.");
    }

    private void checkObjective() {
        if (objetivo == 0 && totalCocosPegos >= 3) { objetivo = 1; showBanner("✔ Objetivo completo! Agora monte a fogueira 🔥"); }
        else if (objetivo == 2 && peixeCozido > 0) { objetivo = 3; showBanner("✔ Objetivo completo! Agora conserte a canoa 🛶"); }
        else if (objetivo == 7 && cristais >= 3) { objetivo = 8; showBanner("✔ Cristais pegos! Acenda o farol 🗼"); }
        else if (objetivo == 5 && conchas >= 3) { objetivo = 6; showBanner("✔ Conchas pegas! Acenda o sinal 🔥"); }
        save();
    }

    public void update(float dt) {
        if (Float.isNaN(dt) || Float.isInfinite(dt) || dt <= 0f) dt = 0.016f;
        if (dt > 0.05f) dt = 0.05f;
        joyX = sane(joyX, 0, -1, 1); joyY = sane(joyY, 0, -1, 1);
        if (Float.isNaN(px) || Float.isNaN(pz)) { px = SPAWN_X; pz = SPAWN_Z; py = terrainHeight(px, pz); }
        if (toastT > 0) toastT -= dt;
        if (bannerT > 0) bannerT -= dt;
        if (pulseT > 0) pulseT -= dt;
        if (shakeT > 0) shakeT -= dt;
        if (animTipo != 0) { animT += dt; if (animT >= animDur) animTipo = 0; }
        if (state == PLAY || state == CRAFT) updateCooldowns(dt);
        // Partículas sempre (menu também fica vivo)
        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle p = particles.get(i);
            p.life -= dt;
            if (p.life <= 0) { particles.remove(i); continue; }
            p.vy -= p.grav * dt; p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt;
            if (p.y < 0.05f) { p.y = 0.05f; p.vy = 0; }
        }
        if (state != PLAY) return;

        tempoJogo += dt;
        dayTime = (dayTime + dt / 240f) % 1f;
        updateWeather(dt);
        updateAnimals(dt);
        if (tochaAcesa) { tochaTempo -= dt; if (tochaTempo <= 0) { tochaAcesa = false; showToast("A tocha apagou. Faça outra no ⚒ Construir."); } }
        // Cabana: recupera vida e protege da tempestade
        boolean pertoCabana = cabanaPronta && dist(px, pz, cabanaX, cabanaZ) < 4.5f;
        if (pertoCabana && !inBoat) vida = Math.min(100, vida + dt * 1.6f);
        if (clima == 3 && !pertoCabana) vida -= dt * 0.35f; // tempestade castiga (de leve)
        gullT -= dt;
        if (gullT <= 0) { gullT = 14f + rnd.nextFloat() * 22f; if (clima < 2) som.trigger(2); }
        som.setWeather(clima / 3f);
        som.setMuted(!somOn);

        // Sobrevivência
        fome = Math.max(0, fome - dt * (correndo ? 0.34f : 0.22f));
        sede = Math.max(0, sede - dt * 0.32f);
        if (fome <= 0 || sede <= 0) vida -= dt * 1.1f;
        else if (fome > 35 && sede > 35) vida = Math.min(100, vida + dt * 0.7f);
        if (vida <= 0) { vida = 0; state = OVER; beep(400); save(); return; }

        // Pesca
        if (pescaEstado == 1) {
            pescaT -= dt;
            if (pescaT <= 0) { pescaEstado = 2; pescaT = temLanca ? 1.45f : 0.95f; showToast("FISGOU! Aperte AÇÃO agora!"); beep(220); }
        } else if (pescaEstado == 2) {
            pescaT -= dt;
            if (pescaT <= 0) { pescaEstado = 0; showToast("O peixe escapou... tente de novo."); }
        }

        // Respawn / queda das palmeiras / broto novo
        for (Item it : coconutItems) if (!it.ativo) { it.respawn -= dt; if (it.respawn <= 0) it.ativo = true; }
        for (Palm p : palms) {
            if (p.shake > 0) p.shake -= dt;
            if (p.estado == 1) { // caindo: acelera e bate no chão
                p.fallT += dt;
                float t = Math.min(1f, p.fallT / 1.15f);
                p.fallAngle = 1.43f * t * t * (0.6f + 0.4f * t);
                if (t >= 1f) {
                    p.estado = 2; p.regrow = 170f + rnd.nextFloat() * 60f; p.fallT = 0f;
                    float topoX = p.x + p.fallDx * p.h * 0.92f;
                    float topoZ = p.z + p.fallDz * p.h * 0.92f;
                    float topoY = Math.max(terrainHeight(topoX, topoZ), 0f);
                    burst(topoX, topoY + 0.5f, topoZ, 0.85f, 0.75f, 0.5f, 34, 4.2f);
                    burst(p.x, terrainHeight(p.x, p.z) + 0.4f, p.z, 0.7f, 0.6f, 0.4f, 16, 3f);
                    if (dist(px, pz, topoX, topoZ) < 13f) shakeT = 0.4f;
                    beep(320);
                    // Derruba troncos e cocos no chão pra pegar passando por cima
                    for (int i = 0; i < 2; i++) {
                        Drop d = new Drop(); d.tipo = 1;
                        float along = 0.35f + i * 0.4f;
                        d.x = p.x + p.fallDx * p.h * along + (rnd.nextFloat() - 0.5f) * 1.6f;
                        d.z = p.z + p.fallDz * p.h * along + (rnd.nextFloat() - 0.5f) * 1.6f;
                        d.fase = rnd.nextFloat() * 6.283f;
                        drops.add(d);
                    }
                    for (int i = 0; i < 2; i++) {
                        Drop d = new Drop(); d.tipo = 2;
                        d.x = topoX + (rnd.nextFloat() - 0.5f) * 3.2f;
                        d.z = topoZ + (rnd.nextFloat() - 0.5f) * 3.2f;
                        d.fase = rnd.nextFloat() * 6.283f;
                        drops.add(d);
                    }
                    int nc = 2 + (rnd.nextFloat() < 0.5f ? 1 : 0);
                    for (int i = 0; i < nc; i++) {
                        Drop d = new Drop(); d.tipo = 0;
                        d.x = topoX + (rnd.nextFloat() - 0.5f) * 2.6f;
                        d.z = topoZ + (rnd.nextFloat() - 0.5f) * 2.6f;
                        d.fase = rnd.nextFloat() * 6.283f;
                        drops.add(d);
                    }
                    // Não deixar drop em água funda (inalcançável a pé)
                    for (Drop d : drops) {
                        int guard = 0;
                        while (terrainHeight(d.x, d.z) < -0.3f && guard++ < 8) {
                            d.x += (p.x - d.x) * 0.25f; d.z += (p.z - d.z) * 0.25f;
                        }
                    }
                    while (drops.size() > 90) drops.remove(0);
                    showToast("Caiu! Pegue os troncos 🪵 e cocos 🥥 do chão.");
                    save();
                }
            } else if (p.estado == 2) { // caída: depois de um tempo brota de novo
                p.fallT += dt;
                p.fallAngle = 1.43f - (p.fallT < 0.5f ? (float) Math.sin(p.fallT * 12f) * 0.035f * (0.5f - p.fallT) : 0f);
                p.regrow -= dt;
                if (p.regrow <= 0) { p.estado = 3; p.sprout = 0.22f; p.fallAngle = 0f; p.regrow = 25f; }
            } else if (p.estado == 3) { // brotando
                p.regrow -= dt;
                p.sprout = Math.min(1f, p.sprout + dt / 25f * 0.8f);
                if (p.regrow <= 0 || p.sprout >= 1f) { p.estado = 0; p.hp = 3; p.sprout = 1f; }
            }
        }
        // Pontos de cavar: respawn + brilho
        for (DigSpot ds : digSpots) {
            if (!ds.ativo) { ds.respawn -= dt; if (ds.respawn <= 0) ds.ativo = true; }
        }
        sparkleT -= dt;
        if (sparkleT <= 0) {
            sparkleT = 0.35f;
            for (DigSpot ds : digSpots) {
                if (ds.ativo && dist(px, pz, ds.x, ds.z) < 26f)
                    burst(ds.x, terrainHeight(ds.x, ds.z) + 0.55f, ds.z, 1f, 0.92f, 0.55f, 2, 0.7f);
            }
        }
        // Drops: pegar passando por cima
        for (int i = drops.size() - 1; i >= 0; i--) {
            Drop d = drops.get(i);
            if (d.pop < 1f) d.pop = Math.min(1f, d.pop + dt * 3f);
            if (!inBoat && dist(px, pz, d.x, d.z) < 1.35f) {
                drops.remove(i);
                pulseT = 0.45f;
                float dy = Math.max(terrainHeight(d.x, d.z), 0f);
                if (d.tipo == 1) {
                    madeira++;
                    showToast("+1 madeira 🪵 (" + madeira + " no total)");
                    burst(d.x, dy + 0.6f, d.z, 0.75f, 0.55f, 0.3f, 12, 2.4f);
                } else if (d.tipo == 2) {
                    folhas++;
                    showToast("+1 folha de palmeira 🍃 (" + folhas + " no total)");
                    burst(d.x, dy + 0.6f, d.z, 0.35f, 0.85f, 0.35f, 12, 2.4f);
                } else {
                    cocos++; totalCocosPegos++;
                    showToast("+1 coco 🥥 (" + cocos + " na mochila)");
                    burst(d.x, dy + 0.6f, d.z, 0.55f, 0.9f, 0.35f, 12, 2.4f);
                    checkObjective();
                }
                beep(130);
            }
        }

        // Fogo gera partículas
        fireParticleT -= dt;
        if (fireParticleT <= 0) {
            fireParticleT = 0.09f;
            if (fogueiraPronta) spawnFire(fireX, terrainHeight(fireX, fireZ), fireZ);
            if (sinalAceso) spawnFire(signalX, terrainHeight(signalX, signalZ), signalZ);
        }

        // Movimento
        float fx = (float) Math.sin(camYaw), fz = (float) -Math.cos(camYaw);
        float rx = -fz, rz = fx;
        float mx = rx * joyX + fx * (-joyY);
        float mz = rz * joyX + fz * (-joyY);
        float len = (float) Math.sqrt(mx * mx + mz * mz);
        if (len > 1f) { mx /= len; mz /= len; len = 1f; }

        if (inBoat) {
            correndo = false;
            float target = len * 11f; // canoa mais rápida: travessias maiores
            boatSpeed += (target - boatSpeed) * Math.min(1f, dt * 1.6f);
            if (len > 0.12f) {
                float wantYaw = (float) Math.atan2(mx, mz);
                boatYaw = turnToward(boatYaw, wantYaw, dt * 1.8f);
            }
            float nx = boatX + (float) Math.sin(boatYaw) * boatSpeed * dt;
            float nz = boatZ + (float) Math.cos(boatYaw) * boatSpeed * dt;
            if (terrainHeight(nx, nz) < -0.55f) { boatX = nx; boatZ = nz; }
            else boatSpeed *= 0.4f;
            if (clima >= 2) { boatX += vento * dt * 1.6f; boatZ += vento * dt * 0.7f; }
            boatX = clamp(boatX, -90, 205); boatZ = clamp(boatZ, -260, 80);
            px = boatX; pz = boatZ; py = 0.25f; facing = boatYaw;
            speedNow = boatSpeed;
            if (objetivo == 4 && dist(boatX, boatZ, ISLE2_X, ISLE2_Z) < 42f) showToast("Quase lá! Encoste na praia e aperte AÇÃO.");
        } else {
            correndo = len > 0.92f;
            float speed = (correndo ? 9.4f : 6.4f) * len; // ilhas maiores, passo um pouco maior
            speedNow = speed;
            if (len > 0.08f) {
                float nx = px + mx * speed * dt;
                float nz = pz + mz * speed * dt;
                // Não entrar em água funda a pé
                if (terrainHeight(nx, nz) > -0.55f) { px = nx; pz = nz; }
                else if (terrainHeight(nx, pz) > -0.55f) px = nx;
                else if (terrainHeight(px, nz) > -0.55f) pz = nz;
                facing = turnToward(facing, (float) Math.atan2(mx, mz), dt * 12f);
                walkCycle += dt * speed * 1.9f;
                if (pescaEstado != 0) pescaEstado = 0;
                stepT -= dt;
                if (grounded && stepT <= 0) {
                    stepT = correndo ? 0.22f : 0.34f;
                    float th = terrainHeight(px, pz);
                    if (th < 0.3f) { burst(px, 0.18f, pz, 0.75f, 0.92f, 1f, 7, 1.7f); som.trigger(4); }
                    else { burst(px, py + 0.12f, pz, 0.88f, 0.82f, 0.62f, 4, 1.1f); som.trigger(3); }
                    if (th > 0.05f && th < 0.8f && footprints.size() < 42) {
                        Foot f = new Foot(); f.x = px; f.z = pz; f.rot = facing; f.life = 14f;
                        footprints.add(f);
                    }
                }
            }
            // Colisão simples com palmeiras e pedras grandes
            for (Palm p : palms) if (p.estado == 0) pushOut(p.x, p.z, 0.55f);
            for (Rock rk : rocks) if (rk.s > 0.9f) pushOut(rk.x, rk.z, rk.s * 0.75f);
            px = clamp(px, -80, 195); pz = clamp(pz, -250, 70);
            float ground = Math.max(terrainHeight(px, pz), -0.35f);
            if (!grounded || py > ground + 0.01f) {
                vy -= 15f * dt; py += vy * dt;
                if (py <= ground) { py = ground; vy = 0; grounded = true; burst(px, py + 0.15f, pz, 0.9f, 0.85f, 0.65f, 6, 1.6f); }
            } else { py = ground; grounded = true; }
        }

        // Toast de chegada nos pontos de interesse (uma vez por visita)
        int poi = 0;
        if (!inBoat) {
            if (dist(px, pz, lagoaX, lagoaZ) < 9f) poi = 1;
            else if (dist(px, pz, miranteX, miranteZ) < 7f) poi = 2;
            else if (dist(px, pz, grutaX, grutaZ) < 9f) poi = 3;
            else if (dist(px, pz, destrocosX, destrocosZ) < 10f) poi = 4;
        }
        if (poi != 0 && poi != poiPerto) {
            if (poi == 1) showToast("💧 Lagoa de água doce! AÇÃO aqui bebe e enche a sede.");
            else if (poi == 2) showToast("🏝 Mirante: o topo da ilha. Vista das três ilhas!");
            else if (poi == 3) showToast(grutaLoot ? "🪨 A gruta do arco de pedra." : "🪨 Uma gruta! Tem um baú aí dentro...");
            else showToast(destrocosLoot ? "⛵ Os destroços do barco." : "⛵ Destroços de um barco! Revire com AÇÃO.");
        }
        poiPerto = poi;

        updatePrompt();

        saveT += dt;
        if (saveT > 6f) { saveT = 0; save(); }
    }

    private void updateWeather(float dt) {
        climaT -= dt;
        if (climaT <= 0) {
            float r = rnd.nextFloat();
            int novo = r < 0.45f ? 0 : r < 0.68f ? 1 : r < 0.88f ? 2 : 3;
            if (novo != clima) {
                clima = novo;
                showToast(clima == 0 ? "☀ O céu abriu!" : clima == 1 ? "☁ Nuvens chegando..."
                        : clima == 2 ? "🌧 Começou a chover" : "⛈ TEMPESTADE! Procure a cabana!");
                if (clima == 3) beep(300);
            }
            climaT = 45f + rnd.nextFloat() * 55f;
        }
        float alvoChuva = clima == 2 ? 0.55f : clima == 3 ? 1f : 0f;
        chuva += (alvoChuva - chuva) * Math.min(1f, dt * 0.5f);
        vento += ((clima == 3 ? 1f : clima == 2 ? 0.45f : clima == 1 ? 0.18f : 0.05f) - vento) * Math.min(1f, dt * 0.5f);
        // Chuva ao redor do jogador (com teto de partículas)
        if (chuva > 0.05f && particles.size() < capParticulas() - 10) {
            int n = qualidadeEfetiva == 0 ? 1 : qualidadeEfetiva == 1 ? 3 : 5;
            for (int i = 0; i < n; i++) {
                Particle p = new Particle();
                p.x = px + (rnd.nextFloat() - 0.5f) * 34f;
                p.z = pz + (rnd.nextFloat() - 0.5f) * 34f;
                p.y = py + 11f + rnd.nextFloat() * 4f;
                p.vx = vento * 5f; p.vz = vento * 1.5f; p.vy = -13f;
                p.maxLife = p.life = 1.1f;
                p.r = 0.65f; p.g = 0.8f; p.b = 1f; p.size = 0.045f; p.grav = 0f;
                particles.add(p);
            }
        }
        if (relampagoT > 0) relampagoT -= dt;
        if (clima == 3 && rnd.nextFloat() < dt * 0.10f) {
            relampagoT = 0.16f; trovaoT = 0.7f + rnd.nextFloat();
        }
        if (trovaoT > 0) { trovaoT -= dt; if (trovaoT <= 0) som.trigger(1); }
    }

    private void updateAnimals(float dt) {
        // Caranguejos: andam de lado na praia e fogem do jogador
        for (Crab cb : crabs) {
            cb.t -= dt;
            float d = dist(px, pz, cb.x, cb.z);
            if (d < 4.5f && !inBoat) {
                float dx = cb.x - px, dz = cb.z - pz;
                float l = Math.max(0.1f, (float) Math.sqrt(dx * dx + dz * dz));
                cb.x += dx / l * dt * 3.4f; cb.z += dz / l * dt * 3.4f;
                cb.dir = (float) Math.atan2(dx, dz);
            } else {
                if (cb.t <= 0) { cb.t = 2f + rnd.nextFloat() * 3f; cb.dir = rnd.nextFloat() * 6.283f; }
                cb.x += (float) Math.sin(cb.dir) * dt * 0.9f;
                cb.z += (float) Math.cos(cb.dir) * dt * 0.9f;
            }
            float h = terrainHeight(cb.x, cb.z);
            if (h < -0.2f || h > 1.4f) { // volta pra faixa da praia dele
                float a = (float) Math.atan2(cb.x - cb.hx, cb.z - cb.hz);
                cb.x = cb.hx + (float) Math.sin(a) * cb.hr;
                cb.z = cb.hz + (float) Math.cos(a) * cb.hr;
            }
        }
        // Tubarões circulando no mar fundo
        for (Shark sh : sharks) {
            if (sh.cool > 0) sh.cool -= dt;
            float alvoX = sh.cx, alvoZ = sh.cz, vel = sh.vel;
            if (inBoat && terrainHeight(boatX, boatZ) < -1.2f
                    && dist(boatX, boatZ, sh.cx, sh.cz) < 55f) {
                alvoX = boatX; alvoZ = boatZ; vel = 0.55f; // farejou a canoa
            }
            sh.ang += dt * vel;
            float tx2 = alvoX + (float) Math.cos(sh.ang) * (alvoX == boatX ? 7f : sh.r);
            float tz2 = alvoZ + (float) Math.sin(sh.ang) * (alvoZ == boatZ ? 7f : sh.r);
            sh.x += (tx2 - sh.x) * Math.min(1f, dt * 0.8f);
            sh.z += (tz2 - sh.z) * Math.min(1f, dt * 0.8f);
            if (inBoat && sh.cool <= 0 && dist(boatX, boatZ, sh.x, sh.z) < 3.4f) {
                sh.cool = 9f;
                vida = Math.max(1, vida - 4f); shakeT = 0.55f;
                boatSpeed *= 0.35f;
                showToast("🦈 Um tubarão bateu na canoa! Saia do mar fundo!");
                som.trigger(5);
                burst(boatX, 0.5f, boatZ, 0.8f, 0.95f, 1f, 30, 4.5f);
                beep(260);
            }
        }
        // Pegadas somem com o tempo
        for (int i = footprints.size() - 1; i >= 0; i--) {
            footprints.get(i).life -= dt;
            if (footprints.get(i).life <= 0) footprints.remove(i);
        }
    }

    private void spawnFire(float x, float y, float z) {
        if (particles.size() > capParticulas() - 20) return;
        Particle p = new Particle();
        p.x = x + (rnd.nextFloat() - 0.5f) * 0.7f; p.z = z + (rnd.nextFloat() - 0.5f) * 0.7f;
        p.y = y + 0.45f;
        p.vx = (rnd.nextFloat() - 0.5f) * 0.4f; p.vz = (rnd.nextFloat() - 0.5f) * 0.4f;
        p.vy = 1.4f + rnd.nextFloat() * 1.1f;
        p.maxLife = p.life = 0.7f + rnd.nextFloat() * 0.5f;
        p.r = 1f; p.g = 0.45f + rnd.nextFloat() * 0.35f; p.b = 0.12f;
        p.size = 0.16f + rnd.nextFloat() * 0.14f; p.grav = -1.2f;
        particles.add(p);
    }

    private void pushOut(float x, float z, float r) {
        float dx = px - x, dz = pz - z;
        float d2 = dx * dx + dz * dz;
        if (d2 < r * r && d2 > 0.0001f) {
            float d = (float) Math.sqrt(d2);
            px = x + dx / d * r; pz = z + dz / d * r;
        }
    }

    static float clamp(float v, float a, float b) { return Math.max(a, Math.min(b, v)); }

    static float turnToward(float cur, float want, float maxStep) {
        float diff = want - cur;
        while (diff > Math.PI) diff -= 2 * Math.PI;
        while (diff < -Math.PI) diff += 2 * Math.PI;
        if (diff > maxStep) diff = maxStep;
        if (diff < -maxStep) diff = -maxStep;
        return cur + diff;
    }

    private void updatePrompt() {
        prompt = ""; contexto = 0;
        if (pescaEstado == 2) { prompt = "AÇÃO: puxar o peixe!"; contexto = 5; return; }
        if (pescaEstado == 1) { prompt = "Esperando o peixe..."; contexto = 5; return; }
        if (inBoat) {
            if (terrainHeight(boatX, boatZ) > -1.1f) { prompt = "AÇÃO: desembarcar"; contexto = 7; }
            else prompt = "Navegue com o joystick";
            return;
        }
        for (Item it : crystals) if (it.ativo && dist(px, pz, it.x, it.z) < 2.8f) { prompt = "AÇÃO: pegar cristal 💎"; contexto = 1; return; }
        for (Crab cb : crabs) if (dist(px, pz, cb.x, cb.z) < 2.2f) { prompt = "AÇÃO: pegar o caranguejo 🦀"; contexto = 1; return; }
        if (redePronta && dist(px, pz, redeX, redeZ) < 3.2f) { prompt = "AÇÃO: dormir na rede 🌙"; contexto = 3; return; }
        if (dist(px, pz, lagoaX, lagoaZ) < 6.5f) { prompt = "AÇÃO: beber água doce da lagoa 💧"; contexto = 9; return; }
        if (!grutaLoot && dist(px, pz, grutaX, grutaZ) < 4.2f) { prompt = "AÇÃO: abrir o baú da gruta 🪨"; contexto = 10; return; }
        if (!destrocosLoot && dist(px, pz, destrocosX, destrocosZ) < 4.6f) { prompt = "AÇÃO: revirar os destroços ⛵"; contexto = 10; return; }
        if (dist(px, pz, miranteX, miranteZ) < 4.5f) { prompt = "AÇÃO: descansar no mirante 🏝"; contexto = 11; return; }
        if (dist(px, pz, farolX, farolZ) < 4.2f && objetivo >= 8) { prompt = "AÇÃO: acender o farol! 🗼"; contexto = 6; return; }
        for (Item it : coconutItems) if (it.ativo && dist(px, pz, it.x, it.z) < 2.6f) { prompt = "AÇÃO: pegar coco"; contexto = 1; return; }
        for (Item it : shells) if (it.ativo && dist(px, pz, it.x, it.z) < 2.6f) { prompt = "AÇÃO: pegar concha brilhante"; contexto = 1; return; }
        if (dist(px, pz, signalX, signalZ) < 3.6f && objetivo >= 6) { prompt = "AÇÃO: acender o sinal!"; contexto = 6; return; }
        if (dist(px, pz, fireX, fireZ) < 3.6f) {
            prompt = !fogueiraPronta ? "AÇÃO: montar fogueira (5 madeiras)"
                    : (peixeCru > 0 ? "AÇÃO: cozinhar peixe" : "Fogueira acesa");
            contexto = 3; return;
        }
        if (dist(px, pz, boatX, boatZ) < 4.2f) {
            prompt = canoaPronta ? "AÇÃO: entrar na canoa" : "AÇÃO: consertar canoa (4 madeiras)";
            contexto = 4; return;
        }
        DigSpot ds = nearestDig();
        if (ds != null) {
            prompt = ds.progresso > 0 ? "AÇÃO: continuar cavando (" + ds.progresso + "/3)" : "AÇÃO: cavar na areia ⛏";
            contexto = 8; return;
        }
        Palm p = nearestPalm();
        if (p != null) { prompt = "AÇÃO: cortar o coqueiro (" + p.hp + (p.hp == 1 ? " golpe" : " golpes") + ")"; contexto = 2; return; }
        if (terrainHeight(px, pz) < 0.55f) { prompt = "AÇÃO: pescar"; contexto = 5; }
    }

    public void release() {
        som.stop();
        save();
        synchronized (this) {
            toneReleased = true;
            if (tone != null) { try { tone.release(); } catch (Exception e) { } tone = null; }
        }
    }
}
