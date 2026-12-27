package com.tpoll.ilhaviva;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.text.InputType;
import android.widget.EditText;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import java.util.HashMap;
import java.util.Map;

/** HUD 2D + controles touch: joystick, câmera por arrastar e botões. */
public class HudView extends View {
    private final Game game;
    private final UpdateChecker updater;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<Integer, String> pointers = new HashMap<Integer, String>();
    private float joyBaseX, joyBaseY, joyKnobX, joyKnobY;
    private boolean joyActive = false;
    private float lastCamX, lastCamY;
    private int pressedBtn = -1;
    // Pinça de zoom: dois dedos de câmera ao mesmo tempo
    private int pinchId1 = -1, pinchId2 = -1;
    private float pinchStartDist = 0f, pinchStartCamDist = 11.5f;

    // botões: 0 AÇÃO 1 PULAR 2 COMER 3 BEBER 4 pausa 5 construir 6 ferramenta
    private final RectF[] btns = new RectF[7];
    private final RectF[] menuBtns = new RectF[7];
    private final RectF[] craftBtns = new RectF[7];
    private final RectF btnMain = new RectF(), btnSecond = new RectF();
    private final RectF btnUpdate = new RectF();
    // Menu inicial (v1.5): botões principais, perfil, personagem, ajuda, config
    private final RectF[] mainBtns = new RectF[7];
    private final RectF[] profBtns = new RectF[3];
    private final RectF[] setBtns = new RectF[7];
    private final RectF[] charL = new RectF[6];
    private final RectF[] charR = new RectF[6];
    private final RectF[] charRow = new RectF[6];
    private final RectF chipRect = new RectF(), backRect = new RectF();
    private final RectF tmpRect = new RectF();

    public HudView(Context ctx, Game game, UpdateChecker updater) {
        super(ctx);
        this.game = game;
        this.updater = updater;
        setFocusable(true);
    }

    private void layoutButtons(int w, int h) {
        float r = Math.min(w, h) * 0.085f;
        for (int i = 0; i < btns.length; i++) if (btns[i] == null) btns[i] = new RectF();
        btns[0].set(w - r * 2.5f, h - r * 2.5f, w - r * 0.5f, h - r * 0.5f);            // AÇÃO
        btns[1].set(w - r * 4.9f, h - r * 2.3f, w - r * 3.1f, h - r * 0.5f);            // PULAR
        btns[2].set(w - r * 2.5f, h - r * 4.9f, w - r * 0.7f, h - r * 3.1f);            // COMER
        btns[3].set(w - r * 4.7f, h - r * 4.7f, w - r * 2.9f, h - r * 2.9f);            // BEBER
        btns[4].set(w - r * 1.5f, r * 0.35f, w - r * 0.35f, r * 1.5f);                  // pausa
        btns[5].set(r * 0.35f, h * 0.40f, r * 2.6f, h * 0.40f + r * 1.25f);              // construir
        btns[6].set(r * 0.35f, h * 0.40f + r * 1.45f, r * 2.6f, h * 0.40f + r * 2.7f);   // ferramenta
        for (int i = 0; i < menuBtns.length; i++) {
            if (menuBtns[i] == null) menuBtns[i] = new RectF();
            float mw = Math.min(w * 0.40f, 440f), mh = Math.min(h * 0.105f, 80f);
            int col = i % 2, row = i / 2;
            float mx = w / 2f + (col == 0 ? -mw - 12f : 12f);
            if (i == 6) mx = w / 2f - mw / 2f;
            menuBtns[i].set(mx, h * 0.40f + row * (mh + 14f), mx + mw, h * 0.40f + row * (mh + 14f) + mh);
        }
        for (int i = 0; i < craftBtns.length; i++) {
            if (craftBtns[i] == null) craftBtns[i] = new RectF();
            float cw = Math.min(w * 0.56f, 680f), ch = Math.min(h * 0.088f, 72f);
            craftBtns[i].set(w / 2f - cw / 2f, h * 0.265f + i * (ch + 9f), w / 2f + cw / 2f, h * 0.265f + i * (ch + 9f) + ch);
        }
        float bw = Math.min(w * 0.42f, 460f), bh = Math.min(h * 0.13f, 92f);
        btnMain.set(w / 2f - bw / 2, h * 0.56f, w / 2f + bw / 2, h * 0.56f + bh);
        btnSecond.set(w / 2f - bw / 2, h * 0.56f + bh * 1.25f, w / 2f + bw / 2, h * 0.56f + bh * 2.25f);
        float uw = Math.min(w * 0.30f, 420f), uh = Math.min(h * 0.11f, 84f);
        btnUpdate.set(w * 0.02f, h * 0.03f, w * 0.02f + uw, h * 0.03f + uh);
        // menu principal: coluna central de botões
        float mw2 = Math.min(w * 0.44f, 520f), mh2 = Math.min(h * 0.105f, 78f);
        for (int i = 0; i < mainBtns.length; i++) {
            if (mainBtns[i] == null) mainBtns[i] = new RectF();
            float mh3 = Math.min(h * 0.078f, 64f);
            mainBtns[i].set(w / 2f - mw2 / 2, h * 0.325f + i * (mh3 + h * 0.011f),
                    w / 2f + mw2 / 2, h * 0.325f + i * (mh3 + h * 0.011f) + mh3);
        }
        chipRect.set(w - Math.min(w * 0.34f, 400f) - w * 0.02f, h * 0.03f, w - w * 0.02f, h * 0.03f + uh);
        // perfil / configurações: coluna central
        for (int i = 0; i < profBtns.length; i++) {
            if (profBtns[i] == null) profBtns[i] = new RectF();
            profBtns[i].set(w / 2f - mw2 / 2, h * 0.46f + i * (mh2 + h * 0.02f),
                    w / 2f + mw2 / 2, h * 0.46f + i * (mh2 + h * 0.02f) + mh2);
        }
        for (int i = 0; i < setBtns.length; i++) {
            if (setBtns[i] == null) setBtns[i] = new RectF();
            float sh = Math.min(h * 0.082f, 66f);
            setBtns[i].set(w / 2f - mw2 / 2, h * 0.315f + i * (sh + h * 0.012f),
                    w / 2f + mw2 / 2, h * 0.315f + i * (sh + h * 0.012f) + sh);
        }
        // personagem: painel à direita com linhas ◀ valor ▶
        float px0 = w * 0.52f, pw2 = w * 0.45f, rh = Math.min(h * 0.105f, 76f);
        for (int i = 0; i < 6; i++) {
            if (charRow[i] == null) { charRow[i] = new RectF(); charL[i] = new RectF(); charR[i] = new RectF(); }
            float ry = h * 0.20f + i * (rh + h * 0.014f);
            charRow[i].set(px0, ry, px0 + pw2, ry + rh);
            charL[i].set(px0 + pw2 * 0.52f, ry, px0 + pw2 * 0.68f, ry + rh);
            charR[i].set(px0 + pw2 * 0.84f, ry, px0 + pw2, ry + rh);
        }
        backRect.set(w * 0.02f, h * 0.86f, w * 0.02f + uw, h * 0.86f + uh);
    }

    @Override protected void onDraw(Canvas c) {
        synchronized (game) { drawHud(c); }
    }
    private void drawHud(Canvas c) {
        int w = getWidth(), h = getHeight();
        layoutButtons(w, h);
        float u = Math.min(w, h) / 100f;

        if (game.state == Game.MENU) { drawMenu(c, w, h, u); postInvalidateDelayed(50); return; }

        // Barras de sobrevivência
        drawBar(c, u * 2, u * 2.2f, u * 30, u * 3.4f, game.vida / 100f, 0xFFE5484D, "Vida");
        drawBar(c, u * 2, u * 6.4f, u * 30, u * 3.4f, game.fome / 100f, 0xFFF59E0B, "Fome");
        drawBar(c, u * 2, u * 10.6f, u * 30, u * 3.4f, game.sede / 100f, 0xFF38BDF8, "Sede");

        // Mochila (pulsa quando pega item)
        float pulse = game.pulseT > 0 ? 1f + (game.pulseT / 0.45f) * 0.16f : 1f;
        paint.setColor(0xAA06222E);
        float bw2 = u * 78 * pulse, bh2 = u * 9.6f * pulse;
        c.drawRoundRect(new RectF(u * 2, u * 15.2f, u * 2 + bw2, u * 15.2f + bh2), u * 2, u * 2, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setTextSize(u * 3.6f * pulse);
        paint.setTextAlign(Paint.Align.LEFT);
        c.drawText("🥥 " + game.cocos + "  🪵 " + game.madeira + "  🍃 " + game.folhas
                + "  🐟 " + game.peixeCru + "  🍽 " + game.peixeCozido + "  🦀 " + game.caranguejos
                + "  💧 " + game.garrafas + "  🐚 " + game.conchas + "  💎 " + game.cristais,
                u * 3.4f, u * 15.2f + bh2 * 0.42f, paint);
        paint.setColor(0xFFFFE9A8);
        c.drawText("🟫 " + game.terra + " terra  🪨 " + game.pedra + " pedra  🔩 " + game.ferro + " ferro"
                + (game.picaretaFerro ? "  ⛏ picareta de ferro" : game.temPicareta ? "  ⛏ picareta" : ""),
                u * 3.4f, u * 15.2f + bh2 * 0.86f, paint);

        // Objetivo
        String obj = game.objetivoTexto();
        paint.setTextSize(u * 3.7f);
        float tw = paint.measureText(obj);
        paint.setColor(0xAA06222E);
        c.drawRoundRect(new RectF(w / 2f - tw / 2 - u * 2.5f, u * 2, w / 2f + tw / 2 + u * 2.5f, u * 8.2f), u * 2.5f, u * 2.5f, paint);
        paint.setColor(0xFFFFE9A8);
        paint.setTextAlign(Paint.Align.CENTER);
        c.drawText(obj, w / 2f, u * 6.4f, paint);

        // Relógio do dia
        paint.setTextSize(u * 3.4f);
        paint.setColor(0xFFFFFFFF);
        float dt = game.dayTime;
        String hora = (dt > 0.02f && dt < 0.48f) ? "☀ Dia" : (dt >= 0.48f && dt < 0.58f ? "🌅 Entardecer" : "🌙 Noite");
        paint.setTextAlign(Paint.Align.RIGHT);
        c.drawText(hora + "  " + game.climaTexto(), w - u * 13f, u * 6.2f, paint);
        drawMinimap(c, w, h, u);

        // Prompt de contexto
        if (game.prompt.length() > 0) {
            paint.setTextSize(u * 4.1f);
            float pw = paint.measureText(game.prompt);
            paint.setColor(0xBB06222E);
            c.drawRoundRect(new RectF(w / 2f - pw / 2 - u * 2.5f, h - u * 13.5f, w / 2f + pw / 2 + u * 2.5f, h - u * 7.6f), u * 2.5f, u * 2.5f, paint);
            paint.setColor(0xFFFFFFFF);
            paint.setTextAlign(Paint.Align.CENTER);
            c.drawText(game.prompt, w / 2f, h - u * 9.3f, paint);
        }
        // Banner de objetivo completo
        if (game.bannerT > 0 && game.banner.length() > 0) {
            float frac = Math.min(1f, game.bannerT / 0.4f);
            paint.setTextSize(u * 5f);
            paint.setTextAlign(Paint.Align.CENTER);
            float btw = paint.measureText(game.banner);
            paint.setColor((int) (0xCC * frac) << 24 | 0x14532D);
            c.drawRoundRect(new RectF(w / 2f - btw / 2 - u * 3, h * 0.13f, w / 2f + btw / 2 + u * 3, h * 0.13f + u * 8f), u * 3, u * 3, paint);
            paint.setColor((int) (0xFF * frac) << 24 | 0xFFFFFF);
            c.drawText(game.banner, w / 2f, h * 0.13f + u * 5.6f, paint);
        }
        // Toast
        if (game.toastT > 0 && game.toast.length() > 0) {
            paint.setTextSize(u * 4.3f);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(0xDDFFFFFF);
            paint.setShadowLayer(u * 0.5f, 0, u * 0.3f, 0xAA000000);
            c.drawText(game.toast, w / 2f, h * 0.24f, paint);
            paint.setShadowLayer(0, 0, 0, 0);
        }
        // Alerta de fome/sede
        if (game.state == Game.PLAY && (game.fome < 18 || game.sede < 18)) {
            paint.setTextSize(u * 4f);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(0xFFFF6B6B);
            c.drawText(game.sede < 18 ? "⚠ Você está com sede!" : "⚠ Você está com fome!", w / 2f, h * 0.31f, paint);
        }

        // Joystick
        if (joyActive) {
            paint.setColor(0x5540C8D8);
            c.drawCircle(joyBaseX, joyBaseY, u * 11f, paint);
            paint.setColor(0xCCFFFFFF);
            c.drawCircle(joyKnobX, joyKnobY, u * 5f, paint);
        } else if (game.state == Game.PLAY) {
            paint.setColor(0x3340C8D8);
            c.drawCircle(u * 15f, h - u * 15f, u * 11f, paint);
            paint.setColor(0x88FFFFFF);
            paint.setTextSize(u * 3.2f);
            paint.setTextAlign(Paint.Align.CENTER);
            c.drawText("mover", u * 15f, h - u * 13.8f, paint);
        }

        // Botões (AÇÃO/COMER/BEBER mostram o cooldown enchendo de volta)
        drawBtn(c, btns[0], "AÇÃO", 0xE6F59E0B, u, pressedBtn == 0);
        drawCooldown(c, btns[0], game.acaoCd, game.acaoCdMax, game.prontoT, u);
        drawBtn(c, btns[1], "PULAR", 0xE60EA5B7, u, pressedBtn == 1);
        drawBtn(c, btns[2], "COMER", 0xE622C55E, u, pressedBtn == 2);
        drawCooldown(c, btns[2], game.comerCd, 0.4f, 0f, u);
        drawBtn(c, btns[3], "BEBER", 0xE638BDF8, u, pressedBtn == 3);
        drawCooldown(c, btns[3], game.beberCd, 0.4f, 0f, u);
        drawBtn(c, btns[4], "❚❚", 0xAA06222E, u, pressedBtn == 4);
        drawBtn(c, btns[5], "⚒ Construir", 0xE67C4D12, u * 0.92f, pressedBtn == 5);
        drawBtn(c, btns[6], Game.FERRAMENTA_NOMES[game.ferramenta],
                game.ferramenta == 0 ? 0xE6475690 : 0xE6B45309, u * 0.92f, pressedBtn == 6);

        if (game.state == Game.CRAFT) drawCraft(c, w, h, u);
        else if (game.state == Game.PAUSED) drawPause(c, w, h, u);
        else if (game.state == Game.OVER) drawOverlay(c, w, h, u, "Você não sobreviveu...", "Tentar de novo", "Menu");
        else if (game.state == Game.WIN) drawOverlay(c, w, h, u, "🗼 Farol aceso! Você venceu!",
                "Continuar explorando", "Menu");
        postInvalidateDelayed(50);
    }

    private void drawMinimap(Canvas c, int w, int h, float u) {
        float r = u * 13f, cx = w - r - u * 2f, cy = u * 22f;
        paint.setColor(0x880B3D5C);
        c.drawCircle(cx, cy, r, paint);
        paint.setColor(0xFF9ADBE8); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(u * 0.45f);
        c.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.FILL);
        // mundo v1.9 x[-95,275] z[-345,95] (span 440, centro 90,-125)
        float[][] ilhas = {{0,0,62},{Game.ISLE2_X,Game.ISLE2_Z,43},{Game.ISLE3_X,Game.ISLE3_Z,41}};
        paint.setColor(0xFF7ED957);
        for (float[] il : ilhas) {
            float mx = cx + (il[0] - 90f) / 440f * r * 2f;
            float my = cy + (il[1] + 125f) / 440f * r * 2f;
            c.drawCircle(mx, my, il[2] / 440f * r * 2f, paint);
        }
        dot(c, cx, cy, r, game.lagoaX, game.lagoaZ, 0xFF38BDF8, u * 0.8f);
        dot(c, cx, cy, r, game.miranteX, game.miranteZ, 0xFFFFFFFF, u * 0.7f);
        dot(c, cx, cy, r, Game.CAV_X, Game.CAV_Z, 0xFFB388FF, u * 1.05f); // Caverna Cristal
        if (!game.grutaLoot) dot(c, cx, cy, r, game.grutaX, game.grutaZ, 0xFFFFD166, u * 0.8f);
        if (!game.destrocosLoot) dot(c, cx, cy, r, game.destrocosX, game.destrocosZ, 0xFFFFD166, u * 0.8f);
        dot(c, cx, cy, r, game.signalX, game.signalZ, 0xFFFF8A3D, u * 0.75f);
        dot(c, cx, cy, r, game.farolX, game.farolZ, 0xFFFFFFFF, u * 0.85f);
        dot(c, cx, cy, r, game.boatX, game.boatZ, 0xFFFFFFFF, u * 0.9f);
        if (game.fogueiraPronta) dot(c, cx, cy, r, game.fireX, game.fireZ, 0xFFFF8A3D, u * 0.9f);
        if (game.cabanaPronta) dot(c, cx, cy, r, game.cabanaX, game.cabanaZ, 0xFFFFD166, u * 0.9f);
        dot(c, cx, cy, r, game.px, game.pz, 0xFFFFE600, u * 1.25f);
        paint.setColor(0xFFFFFFFF); paint.setTextSize(u * 3.2f); paint.setTextAlign(Paint.Align.CENTER);
        c.drawText("N", cx, cy - r - u * 0.8f, paint);
    }
    private void dot(Canvas c, float cx, float cy, float r, float wx, float wz, int color, float rad) {
        float mx = cx + (wx - 90f) / 440f * r * 2f;
        float my = cy + (wz + 125f) / 440f * r * 2f;
        paint.setColor(color);
        c.drawCircle(Math.max(cx - r, Math.min(cx + r, mx)), Math.max(cy - r, Math.min(cy + r, my)), rad, paint);
    }

    private void drawPause(Canvas c, int w, int h, float u) {
        paint.setColor(0x9906222E); c.drawRect(0, 0, w, h, paint);
        paint.setTextAlign(Paint.Align.CENTER); paint.setColor(0xFFFFFFFF); paint.setTextSize(u * 7f);
        c.drawText("Pausado", w / 2f, h * 0.17f, paint);
        paint.setTextSize(u * 4.1f); paint.setColor(0xFFFFE9A8);
        c.drawText("🎒 Mochila: 🥥" + game.cocos + " 🪵" + game.madeira + " 🍃" + game.folhas
                + " 🐟" + game.peixeCru + " 🍽" + game.peixeCozido + " 🦀" + game.caranguejos
                + " 💧" + game.garrafas + " 🐚" + game.conchas + " 💎" + game.cristais
                + " 🟫" + game.terra + " 🪨" + game.pedra + " 🔩" + game.ferro, w / 2f, h * 0.27f, paint);
        paint.setTextSize(u * 3.8f); paint.setColor(0xFFFFFFFF);
        c.drawText((game.temTocha ? "🔦 Tocha " : "") + (game.temLanca ? "🎣 Lança " : "")
                + (game.picaretaFerro ? "⛏ Picareta de ferro " : game.temPicareta ? "⛏ Picareta " : "")
                + (game.cabanaPronta ? "🏠 Cabana " : "") + (game.redePronta ? "🌙 Rede" : ""), w / 2f, h * 0.345f, paint);
        String[] labels = {"▶ Continuar", "⚒ Construir", game.somOn ? "🔊 Som: ligado" : "🔇 Som: desligado",
                "✨ Gráficos: " + Game.QUALIDADE_NOMES[game.qualidade],
                "⟳ Atualização", "↺ Recomeçar", "Menu"};
        for (int i = 0; i < labels.length; i++)
            drawBtn(c, menuBtns[i], labels[i], i == 0 ? 0xE622C55E : 0xE60EA5B7, u * 1.05f, false);
    }

    private void drawCraft(Canvas c, int w, int h, float u) {
        paint.setColor(0x9906222E); c.drawRect(0, 0, w, h, paint);
        paint.setTextAlign(Paint.Align.CENTER); paint.setColor(0xFFFFFFFF); paint.setTextSize(u * 6.4f);
        c.drawText("⚒ Construir", w / 2f, h * 0.16f, paint);
        paint.setTextSize(u * 4f); paint.setColor(0xFFFFE9A8);
        c.drawText("Você tem: 🪵 " + game.madeira + " • 🍃 " + game.folhas + " • 🪨 " + game.pedra
                + " • 🔩 " + game.ferro + " • 🟫 " + game.terra, w / 2f, h * 0.235f, paint);
        String[] labels = {
            game.temTocha ? (game.tochaAcesa ? "🔦 Apagar a tocha" : "🔦 Acender a tocha") : "🔦 Tocha (1 🪵 + 1 🍃)",
            game.temLanca ? "🎣 Lança de pesca ✔" : "🎣 Lança de pesca (2 🪵)",
            game.picaretaFerro ? "⛏ Picareta de ferro ✔" : game.temPicareta ? "⛏ Picareta de pedra ✔" : "⛏ Picareta (2 🪵 + 3 🪨)",
            game.picaretaFerro ? "⛏ Picareta de ferro ✔" : "⛏ Picareta de ferro (2 🔩 + 2 🪵)",
            game.cabanaPronta ? "🏠 Cabana ✔" : "🏠 Cabana (10 🪵 + 5 🍃)",
            game.redePronta ? "🌙 Rede ✔" : "🌙 Rede pra dormir (3 🪵 + 4 🍃)",
            "← Voltar"};
        for (int i = 0; i < labels.length; i++) {
            drawBtn(c, craftBtns[i], labels[i], i == 6 ? 0xE60EA5B7 : 0xE67C4D12, u * 1.0f, false);
            if (i < 6) drawCooldown(c, craftBtns[i], game.craftCd, 0.7f, 0f, u);
        }
        if (game.toastT > 0 && game.toast.length() > 0) {
            paint.setTextSize(u * 4.1f); paint.setColor(0xFFFFFFFF);
            c.drawText(game.toast, w / 2f, h * 0.95f, paint);
        }
    }

    private void drawBar(Canvas c, float x, float y, float w, float h, float frac, int color, String label) {
        frac = Math.max(0, Math.min(1, frac));
        paint.setColor(0xAA06222E);
        tmpRect.set(x, y, x + w, y + h); c.drawRoundRect(tmpRect, h / 2, h / 2, paint);
        paint.setColor(color);
        if (frac > 0.02f) { tmpRect.set(x + 3, y + 3, x + 3 + (w - 6) * frac, y + h - 3); c.drawRoundRect(tmpRect, h / 2, h / 2, paint); }
        paint.setColor(0xFFFFFFFF);
        paint.setTextSize(h * 0.78f);
        paint.setTextAlign(Paint.Align.LEFT);
        c.drawText(label, x + h * 0.45f, y + h * 0.8f, paint);
    }

    /** Véu escuro que vai sumindo em volta do botão + anel enchendo; pop ao liberar. */
    private void drawCooldown(Canvas c, RectF r, float cd, float cdMax, float prontoT, float u) {
        if (cd > 0 && cdMax > 0) {
            float frac = Math.max(0f, Math.min(1f, cd / cdMax)); // 1 = acabou de usar
            float inset = u * 0.7f;
            tmpRect.set(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x59000000);
            c.drawArc(tmpRect, -90f, 360f * frac, true, paint);   // parte ainda "descansando"
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(u * 0.85f);
            paint.setColor(0xE6FFFFFF);
            c.drawArc(tmpRect, -90f, 360f * (1f - frac), false, paint); // anel enchendo
            paint.setStyle(Paint.Style.FILL);
        } else if (prontoT > 0) {
            float t = 1f - Math.min(1f, prontoT / 0.28f);        // 0..1 do pop
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(u * 0.8f);
            paint.setColor(((int) (0xCC * (1f - t))) << 24 | 0xFFFFFF);
            float grow = u * 2.2f * t;
            tmpRect.set(r.left - grow, r.top - grow, r.right + grow, r.bottom + grow);
            c.drawArc(tmpRect, 0f, 360f, false, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    private void drawBtn(Canvas c, RectF r, String label, int color, float u, boolean pressed) {
        paint.setColor(color);
        float rad = Math.min(r.width(), r.height()) / 2f;
        c.drawRoundRect(r, rad, rad, paint);
        if (pressed) { paint.setColor(0x55FFFFFF); c.drawRoundRect(r, rad, rad, paint); }
        paint.setColor(0xFFFFFFFF);
        paint.setTextSize(u * 3.6f);
        paint.setTextAlign(Paint.Align.CENTER);
        c.drawText(label, r.centerX(), r.centerY() + u * 1.25f, paint);
    }

    private int rgb(float[] c) {
        return 0xFF000000 | ((int) (c[0] * 255) << 16) | ((int) (c[1] * 255) << 8) | (int) (c[2] * 255);
    }
    private void drawAvatar(Canvas c, float cx, float cy, float r) {
        // rostinho com as cores escolhidas: cabelo, pele, flor
        paint.setColor(rgb(Game.CABELOS[game.cabeloCor]));
        c.drawCircle(cx, cy - r * 0.12f, r, paint);
        paint.setColor(rgb(Game.PELES[game.pele]));
        c.drawCircle(cx, cy + r * 0.10f, r * 0.78f, paint);
        paint.setColor(0xFF201510);
        c.drawCircle(cx - r * 0.28f, cy + r * 0.02f, r * 0.09f, paint);
        c.drawCircle(cx + r * 0.28f, cy + r * 0.02f, r * 0.09f, paint);
        paint.setColor(rgb(Game.FLORES[game.flor]));
        for (int i = 0; i < 5; i++) {
            float a = i * 1.257f;
            c.drawCircle(cx + r * 0.72f + (float) Math.cos(a) * r * 0.20f,
                    cy - r * 0.72f + (float) Math.sin(a) * r * 0.20f, r * 0.20f, paint);
        }
        paint.setColor(0xFFFFD166);
        c.drawCircle(cx + r * 0.72f, cy - r * 0.72f, r * 0.16f, paint);
    }
    private void drawChip(Canvas c, float u) {
        paint.setColor(0xAA06222E);
        float rad = chipRect.height() / 2f;
        c.drawRoundRect(chipRect, rad, rad, paint);
        drawAvatar(c, chipRect.left + rad, chipRect.centerY(), rad * 0.78f);
        paint.setColor(0xFFFFFFFF); paint.setTextSize(u * 3.5f); paint.setTextAlign(Paint.Align.LEFT);
        String nome = game.perfilCriado && game.perfilNome.length() > 0 ? game.perfilNome : "Sem perfil";
        c.drawText(nome, chipRect.left + rad * 2f + u * 1.5f, chipRect.centerY() + u * 1.2f, paint);
    }
    private void tituloMenu(Canvas c, int w, int h, float u, String sub) {
        paint.setColor(0x5506222E); c.drawRect(0, 0, w, h, paint);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(0xFFFFFFFF); paint.setTextSize(u * 10f);
        paint.setShadowLayer(u * 0.7f, 0, u * 0.4f, 0xAA000000);
        c.drawText("🌴 Náufraga 🌊", w / 2f, h * 0.20f, paint);
        paint.setShadowLayer(0, 0, 0, 0);
        paint.setTextSize(u * 4.2f); paint.setColor(0xFFFFE9A8);
        c.drawText(sub, w / 2f, h * 0.285f, paint);
    }
    private void rodapeMenu(Canvas c, int w, int h, float u) {
        paint.setTextAlign(Paint.Align.CENTER); paint.setTextSize(u * 3.1f); paint.setColor(0xFFDFF6FF);
        c.drawText("v1.9 • Um jogo de TPoll", w / 2f, h * 0.965f, paint);
    }

    private void drawMenu(Canvas c, int w, int h, float u) {
        if (game.menuScreen == 1) { drawPerfil(c, w, h, u); return; }
        if (game.menuScreen == 2) { drawPersonagem(c, w, h, u); return; }
        if (game.menuScreen == 3) { drawAjuda(c, w, h, u); return; }
        if (game.menuScreen == 4) { drawConfig(c, w, h, u); return; }
        if (game.menuScreen == 5) { drawMultiplayer(c, w, h, u); return; }
        tituloMenu(c, w, h, u, "Sobrevivência nas ilhas — " + game.charNome + " te espera");
        drawChip(c, u);
        String[] labels = {
            game.hasSave() ? "▶ Continuar" : "▶ Jogar",
            "🌱 Novo jogo",
            "🧍 Personagem: " + game.charNome,
            "🌐 Multiplayer",
            "❓ Como jogar",
            "⚙ Configurações",
            "⟳ Atualização"};
        int[] cores = {0xE622C55E, 0xE60EA5B7, 0xE6F59E0B, 0xE67C3AED, 0xE60EA5B7, 0xE6475690, 0xAA06222E};
        for (int i = 0; i < labels.length; i++)
            drawBtn(c, mainBtns[i], labels[i], cores[i], u * 1.15f, false);
        rodapeMenu(c, w, h, u);
    }

    private void drawPerfil(Canvas c, int w, int h, float u) {
        tituloMenu(c, w, h, u, "👤 Teu perfil");
        paint.setTextAlign(Paint.Align.CENTER); paint.setColor(0xFFFFFFFF); paint.setTextSize(u * 3.9f);
        c.drawText("Conta rápida, só neste aparelho: sem e-mail, sem senha,", w / 2f, h * 0.36f, paint);
        c.drawText("sem internet. É só pra o jogo te chamar pelo nome.", w / 2f, h * 0.415f, paint);
        drawBtn(c, profBtns[0], "✏ Nome do jogador: "
                + (game.perfilNome.length() > 0 ? game.perfilNome : "(toca pra escrever)"),
                0xE60EA5B7, u * 1.1f, false);
        drawBtn(c, profBtns[1], game.perfilCriado ? "✔ Salvar perfil" : "✔ Criar perfil", 0xE622C55E, u * 1.15f, false);
        drawBtn(c, profBtns[2], game.perfilPerguntado ? "← Voltar" : "Jogar sem conta", 0xAA06222E, u * 1.05f, false);
        rodapeMenu(c, w, h, u);
    }

    private void drawPersonagem(Canvas c, int w, int h, float u) {
        paint.setColor(0x4406222E); c.drawRect(0, 0, w, h, paint);
        paint.setTextAlign(Paint.Align.LEFT); paint.setColor(0xFFFFFFFF); paint.setTextSize(u * 6.4f);
        paint.setShadowLayer(u * 0.5f, 0, u * 0.3f, 0xAA000000);
        c.drawText("🧍 Tua náufraga", w * 0.04f, h * 0.12f, paint);
        paint.setShadowLayer(0, 0, 0, 0);
        paint.setTextSize(u * 4.6f); paint.setColor(0xFFFFE9A8);
        c.drawText(game.charNome, w * 0.04f, h * 0.19f, paint);
        String[] rotulos = {"Nome", "Pele", "Cabelo", "Estilo", "Roupa", "Flor"};
        String[] valores = {game.charNome, Game.PELE_NOMES[game.pele], Game.CABELO_NOMES[game.cabeloCor],
                Game.ESTILO_NOMES[game.cabeloEstilo], Game.ROUPA_NOMES[game.roupa], Game.FLOR_NOMES[game.flor]};
        float[][] amostras = {null, Game.PELES[game.pele], Game.CABELOS[game.cabeloCor], null,
                Game.ROUPAS[game.roupa][0], Game.FLORES[game.flor]};
        for (int i = 0; i < 6; i++) {
            paint.setColor(0xAA06222E);
            c.drawRoundRect(charRow[i], u * 2.4f, u * 2.4f, paint);
            paint.setColor(0xFFFFFFFF); paint.setTextSize(u * 3.7f); paint.setTextAlign(Paint.Align.LEFT);
            c.drawText(rotulos[i], charRow[i].left + u * 2.2f, charRow[i].centerY() + u * 1.25f, paint);
            if (amostras[i] != null) {
                paint.setColor(rgb(amostras[i]));
                c.drawCircle(charRow[i].left + charRow[i].width() * 0.44f, charRow[i].centerY(), u * 2.1f, paint);
            }
            paint.setColor(0xFFFFE9A8); paint.setTextAlign(Paint.Align.CENTER); paint.setTextSize(u * 3.4f);
            c.drawText(valores[i], charRow[i].left + charRow[i].width() * 0.76f, charRow[i].centerY() + u * 1.15f, paint);
            if (i > 0) {
                drawBtn(c, charL[i], "◀", 0xE60EA5B7, u, false);
                drawBtn(c, charR[i], "▶", 0xE60EA5B7, u, false);
            } else {
                drawBtn(c, charR[i], "✏", 0xE6F59E0B, u, false);
            }
        }
        drawBtn(c, backRect, "✔ Pronto", 0xE622C55E, u * 1.1f, false);
        paint.setTextAlign(Paint.Align.RIGHT); paint.setTextSize(u * 3.1f); paint.setColor(0xFFDFF6FF);
        c.drawText("Muda quando quiser — o progresso fica salvo.", w * 0.98f, h * 0.965f, paint);
    }

    private void drawAjuda(Canvas c, int w, int h, float u) {
        tituloMenu(c, w, h, u, "❓ Como jogar");
        String[] linhas = {
            "🕹 Joystick move — empurre tudo pra correr. Arraste gira a câmera.",
            "🟠 AÇÃO pega, corta, cava, pesca e usa. Segurar repete cortar/cavar.",
            "🥥 Pegue cocos, derrube coqueiros e junte madeira pra fogueira.",
            "🐟 Pesque na beira do mar e cozinhe o peixe na fogueira.",
            "🛶 Conserte a canoa e navegue: ilha das conchas e ilha do farol.",
            "🦈 Cuidado com tubarão e tempestade — a cabana protege.",
            "💧 Lagoa na ilha 1: AÇÃO bebe água doce. Explore mirante, gruta e destroços!",
            "🪨 AÇÃO perto de pedra minera. 3 pedras + 2 madeiras = picareta ⛏",
            "⛏ Botão de ferramenta: escavar ganha terra 🟫, aterrar levanta o chão.",
            "🕳 Caverna Cristal na encosta norte da ilha 1: ferro e cristal (leve tocha!).",
            "🤏 Pinça com dois dedos aproxima/afasta a câmera.",
            "❤ Cuide de vida, fome e sede: coma, beba e descanse."};
        paint.setTextAlign(Paint.Align.CENTER); paint.setColor(0xFFFFFFFF); paint.setTextSize(u * 4f);
        for (int i = 0; i < linhas.length; i++)
            c.drawText(linhas[i], w / 2f, h * (0.355f + i * 0.052f), paint);
        drawBtn(c, backRect, "← Voltar", 0xE60EA5B7, u * 1.1f, false);
        rodapeMenu(c, w, h, u);
    }

    private void drawMultiplayer(Canvas c, int w, int h, float u) {
        tituloMenu(c, w, h, u, "🌐 Multiplayer");
        // cartão central com a explicação, em palavras simples
        float cw = Math.min(w * 0.78f, 980f), ch = h * 0.44f;
        float cx0 = w / 2f - cw / 2f, cy0 = h * 0.34f;
        paint.setColor(0xCC06222E);
        c.drawRoundRect(new RectF(cx0, cy0, cx0 + cw, cy0 + ch), u * 3.5f, u * 3.5f, paint);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(u * 0.5f);
        paint.setColor(0xFF7C3AED);
        c.drawRoundRect(new RectF(cx0, cy0, cx0 + cw, cy0 + ch), u * 3.5f, u * 3.5f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(0xFFFFFFFF); paint.setTextSize(u * 4.6f);
        c.drawText("👥 Jogar junto com amigos", w / 2f, cy0 + h * 0.075f, paint);
        paint.setTextSize(u * 3.9f); paint.setColor(0xFFDFF6FF);
        String[] linhas = {
            "O multiplayer aberto está na versão web/PWA do jogo.",
            "É o mesmo mundo, com as três ilhas maiores.",
            "Abre no navegador do celular e instala como app:",
            "tpolltech.github.io/Ilha-Viva-Survival",
            "Aqui no Android, por enquanto, é solo —",
            "e o progresso daqui é separado do da web."};
        for (int i = 0; i < linhas.length; i++) {
            if (i == 3) { paint.setColor(0xFFFFE9A8); paint.setTextSize(u * 4.3f); }
            else { paint.setColor(0xFFDFF6FF); paint.setTextSize(u * 3.9f); }
            c.drawText(linhas[i], w / 2f, cy0 + h * (0.155f + i * 0.052f), paint);
        }
        drawBtn(c, backRect, "← Voltar", 0xE67C3AED, u * 1.1f, false);
        rodapeMenu(c, w, h, u);
    }

    private void drawConfig(Canvas c, int w, int h, float u) {
        tituloMenu(c, w, h, u, "⚙ Configurações");
        drawChip(c, u);
        String sens = game.camSens < 0.8f ? "baixa" : game.camSens > 1.2f ? "alta" : "normal";
        String[] labels = {
            game.somOn ? "🔊 Som: ligado" : "🔇 Som: desligado",
            "✨ Gráficos: " + Game.QUALIDADE_NOMES[game.qualidade],
            "🎥 Sensibilidade da câmera: " + sens,
            game.invertY ? "🎥 Inverter Y: ligado" : "🎥 Inverter Y: desligado",
            "🎥 Câmera no ombro: " + Game.OMBRO_NOMES[game.ombro],
            "👤 Perfil: " + (game.perfilCriado && game.perfilNome.length() > 0 ? game.perfilNome : "sem perfil"),
            "← Voltar"};
        for (int i = 0; i < labels.length; i++)
            drawBtn(c, setBtns[i], labels[i], i == 6 ? 0xE60EA5B7 : 0xE6475690, u * 1.02f, false);
        rodapeMenu(c, w, h, u);
    }

    /** Caixa de texto simples pra nome do jogador / da personagem. */
    private void pedirNome(final boolean daPersonagem) {
        final EditText campo = new EditText(getContext());
        campo.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        campo.setSingleLine(true);
        campo.setText(daPersonagem ? game.charNome : game.perfilNome);
        campo.setSelection(campo.getText().length());
        new AlertDialog.Builder(getContext())
                .setTitle(daPersonagem ? "Nome da náufraga" : "Teu nome de jogador")
                .setMessage("Fica salvo só neste aparelho.")
                .setView(campo)
                .setPositiveButton("Salvar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        String nome = campo.getText().toString().trim();
                        if (nome.length() > 18) nome = nome.substring(0, 18);
                        synchronized (game) {
                            if (daPersonagem) { if (nome.length() > 0) game.charNome = nome; }
                            else game.perfilNome = nome;
                            game.saveProfile();
                        }
                        invalidate();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void drawOverlay(Canvas c, int w, int h, float u, String title, String b1, String b2) {
        paint.setColor(0x9906222E);
        c.drawRect(0, 0, w, h, paint);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(0xFFFFFFFF);
        paint.setTextSize(u * 7f);
        c.drawText(title, w / 2f, h * 0.34f, paint);
        if (game.state == Game.WIN) {
            paint.setTextSize(u * 4.2f);
            paint.setColor(0xFFFFE9A8);
            int min = (int) (game.tempoJogo / 60), seg = (int) (game.tempoJogo % 60);
            c.drawText("Tempo: " + min + "min " + seg + "s • Cocos pegos: " + game.totalCocosPegos
                    + " • Conchas: " + game.conchas, w / 2f, h * 0.44f, paint);
        }
        drawBtn(c, btnMain, b1, 0xE622C55E, u * 1.2f, false);
        drawBtn(c, btnSecond, b2, 0xE60EA5B7, u * 1.2f, false);
        if (game.state == Game.PAUSED) drawBtn(c, btnUpdate, "⟳ Atualização", 0xAA06222E, u, false);
    }

    private int ciclo(int v, int dir, int n) { return (v + dir + n) % n; }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        int idx = e.getActionIndex();
        if (idx < 0 || idx >= e.getPointerCount()) return true;
        int id = e.getPointerId(idx);
        float x = e.getX(idx), y = e.getY(idx);
        int w = getWidth(), h = getHeight();
        layoutButtons(w, h);

        synchronized (game) {
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                if (game.state == Game.MENU) {
                    if (game.menuScreen == 1) { // perfil
                        if (profBtns[0].contains(x, y)) pedirNome(false);
                        else if (profBtns[1].contains(x, y)) {
                            if (game.perfilNome.length() == 0) pedirNome(false);
                            else {
                                game.perfilCriado = true; game.perfilPerguntado = true;
                                game.saveProfile(); game.menuScreen = 0;
                                game.showToast("Bem-vindo(a), " + game.perfilNome + "! 🌴");
                            }
                        } else if (profBtns[2].contains(x, y)) {
                            game.perfilPerguntado = true; game.saveProfile(); game.menuScreen = 0;
                        }
                    } else if (game.menuScreen == 2) { // personagem
                        if (backRect.contains(x, y)) { game.saveProfile(); game.menuScreen = 0; }
                        else if (charR[0].contains(x, y) || charRow[0].contains(x, y)) pedirNome(true);
                        else for (int i = 1; i < 6; i++) {
                            int dir = charL[i].contains(x, y) ? -1 : charR[i].contains(x, y) ? 1 : 0;
                            if (dir == 0) continue;
                            if (i == 1) game.pele = ciclo(game.pele, dir, Game.PELES.length);
                            else if (i == 2) game.cabeloCor = ciclo(game.cabeloCor, dir, Game.CABELOS.length);
                            else if (i == 3) game.cabeloEstilo = ciclo(game.cabeloEstilo, dir, Game.ESTILO_NOMES.length);
                            else if (i == 4) game.roupa = ciclo(game.roupa, dir, Game.ROUPAS.length);
                            else game.flor = ciclo(game.flor, dir, Game.FLORES.length);
                            game.saveProfile();
                            break;
                        }
                    } else if (game.menuScreen == 3 || game.menuScreen == 5) { // como jogar / multiplayer
                        if (backRect.contains(x, y)) game.menuScreen = 0;
                    } else if (game.menuScreen == 4) { // configurações
                        if (setBtns[0].contains(x, y)) { game.somOn = !game.somOn; game.som.setMuted(!game.somOn); game.save(); }
                        else if (setBtns[1].contains(x, y)) { game.qualidade = (game.qualidade + 1) % 4; game.save(); }
                        else if (setBtns[2].contains(x, y)) {
                            game.camSens = game.camSens < 0.8f ? 1f : game.camSens < 1.2f ? 1.4f : 0.6f;
                            game.saveProfile();
                        }
                        else if (setBtns[3].contains(x, y)) { game.invertY = !game.invertY; game.saveProfile(); }
                        else if (setBtns[4].contains(x, y)) { game.ombro = (game.ombro + 1) % 3; game.saveProfile(); }
                        else if (setBtns[5].contains(x, y) || chipRect.contains(x, y)) game.menuScreen = 1;
                        else if (setBtns[6].contains(x, y)) game.menuScreen = 0;
                    } else { // menu principal
                        if (chipRect.contains(x, y)) game.menuScreen = 1;
                        else if (mainBtns[0].contains(x, y)) { if (game.hasSave()) game.load(); else game.newGame(); }
                        else if (mainBtns[1].contains(x, y)) game.newGame();
                        else if (mainBtns[2].contains(x, y)) game.menuScreen = 2;
                        else if (mainBtns[3].contains(x, y)) game.menuScreen = 5;
                        else if (mainBtns[4].contains(x, y)) game.menuScreen = 3;
                        else if (mainBtns[5].contains(x, y)) game.menuScreen = 4;
                        else if (mainBtns[6].contains(x, y)) updater.checkManual();
                    }
                    return true;
                }
                if (game.state == Game.CRAFT) {
                    for (int i = 0; i < craftBtns.length; i++) if (craftBtns[i].contains(x, y)) {
                        if (i == 6) game.state = Game.PLAY; else game.craft(i);
                        break;
                    }
                    return true;
                }
                if (game.state == Game.PAUSED) {
                    for (int i = 0; i < menuBtns.length; i++) if (menuBtns[i].contains(x, y)) {
                        if (i == 0) game.state = Game.PLAY;
                        else if (i == 1) game.state = Game.CRAFT;
                        else if (i == 2) { game.somOn = !game.somOn; game.som.setMuted(!game.somOn); game.save(); }
                        else if (i == 3) { game.qualidade = (game.qualidade + 1) % 4; game.save();
                            game.showToast("Gráficos: " + Game.QUALIDADE_NOMES[game.qualidade] + " ✨"); }
                        else if (i == 4) updater.checkManual();
                        else if (i == 5) game.newGame();
                        else game.state = Game.MENU;
                        break;
                    }
                    return true;
                }
                if (game.state == Game.OVER || game.state == Game.WIN) {
                    if (btnMain.contains(x, y)) {
                        if (game.state == Game.WIN) { game.state = Game.PLAY; game.showToast("Explore livremente! 🌴"); }
                        else game.newGame();
                    } else if (btnSecond.contains(x, y)) game.state = Game.MENU;
                    return true;
                }
                // Botões primeiro
                for (int i = 0; i < btns.length; i++) {
                    if (btns[i].contains(x, y)) {
                        pointers.put(id, "btn" + i);
                        pressedBtn = i;
                        if (i == 0) game.pressAction();
                        else if (i == 1) game.jump();
                        else if (i == 2) game.eat();
                        else if (i == 3) game.drink();
                        else if (i == 4) { game.state = Game.PAUSED; game.save(); }
                        else if (i == 5) { game.state = Game.CRAFT; }
                        else if (i == 6) { game.ciclarFerramenta(); }
                        return true;
                    }
                }
                if (x < w * 0.45f && !pointers.containsValue("joy")) {
                    pointers.put(id, "joy");
                    joyActive = true;
                    joyBaseX = x; joyBaseY = y; joyKnobX = x; joyKnobY = y;
                    game.joyX = 0; game.joyY = 0;
                } else if (pointers.containsValue("cam") && pinchId1 < 0) {
                    // segundo dedo: começa a pinça de zoom com o dedo da câmera
                    for (Map.Entry<Integer, String> en : pointers.entrySet())
                        if ("cam".equals(en.getValue())) pinchId1 = en.getKey();
                    pinchId2 = id;
                    pointers.put(id, "pinch");
                    int i1 = e.findPointerIndex(pinchId1);
                    float ox = i1 >= 0 ? e.getX(i1) : x, oy = i1 >= 0 ? e.getY(i1) : y;
                    pinchStartDist = Math.max(24f, (float) Math.hypot(x - ox, y - oy));
                    pinchStartCamDist = game.camDist;
                } else if (pinchId1 >= 0) {
                    pointers.put(id, "extra"); // dedo a mais: ignora sem quebrar nada
                } else {
                    pointers.put(id, "cam");
                    lastCamX = x; lastCamY = y;
                }
                return true;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                if (pinchId1 >= 0) { // pinça: dedos afastando = câmera aproxima
                    int i1 = e.findPointerIndex(pinchId1), i2 = e.findPointerIndex(pinchId2);
                    if (i1 >= 0 && i2 >= 0) {
                        float d = (float) Math.hypot(e.getX(i1) - e.getX(i2),
                                e.getY(i1) - e.getY(i2));
                        if (d > 24f)
                            game.camDist = Math.max(6f, Math.min(20f,
                                    pinchStartCamDist * pinchStartDist / d));
                    }
                }
                for (int i = 0; i < e.getPointerCount(); i++) {
                    int pid = e.getPointerId(i);
                    String role = pointers.get(pid);
                    float px2 = e.getX(i), py2 = e.getY(i);
                    if ("joy".equals(role)) {
                        float dx = px2 - joyBaseX, dy = py2 - joyBaseY;
                        float max = Math.max(1f, Math.min(w, h) * 0.11f);
                        float len = (float) Math.sqrt(dx * dx + dy * dy);
                        if (len > max) { dx = dx / len * max; dy = dy / len * max; }
                        joyKnobX = joyBaseX + dx; joyKnobY = joyBaseY + dy;
                        game.joyX = Math.max(-1f, Math.min(1f, dx / max));
                        game.joyY = Math.max(-1f, Math.min(1f, dy / max));
                    } else if ("cam".equals(role) && pinchId1 < 0) {
                        game.camYaw -= (px2 - lastCamX) * 0.0052f * game.camSens;
                        game.camPitch += (py2 - lastCamY) * 0.0038f * game.camSens
                                * (game.invertY ? -1f : 1f);
                        game.camPitch = Math.max(0.08f, Math.min(1.05f, game.camPitch));
                        lastCamX = px2; lastCamY = py2;
                    }
                }
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP
                    || action == MotionEvent.ACTION_CANCEL) {
                String role = pointers.remove(id);
                if (id == pinchId1 || id == pinchId2) {
                    int outro = id == pinchId1 ? pinchId2 : pinchId1;
                    pinchId1 = pinchId2 = -1;
                    game.saveProfile(); // guarda o zoom escolhido
                    // o dedo que sobrou vira câmera de novo, sem pulo
                    if (pointers.containsKey(outro)) {
                        pointers.put(outro, "cam");
                        int oi = e.findPointerIndex(outro);
                        if (oi >= 0) { lastCamX = e.getX(oi); lastCamY = e.getY(oi); }
                    }
                }
                if ("joy".equals(role)) { joyActive = false; game.joyX = 0; game.joyY = 0; }
                if ("btn0".equals(role)) game.setActionHeld(false); // soltou o AÇÃO: para de repetir
                if (role != null && role.startsWith("btn")) pressedBtn = -1;
                if (action == MotionEvent.ACTION_CANCEL) {
                    pointers.clear(); joyActive = false; game.joyX = 0; game.joyY = 0; pressedBtn = -1;
                    pinchId1 = pinchId2 = -1;
                    game.setActionHeld(false);
                }
                return true;
            }
        }
        return true;
    }
}
