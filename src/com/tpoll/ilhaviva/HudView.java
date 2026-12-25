package com.tpoll.ilhaviva;

import android.content.Context;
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

    // botões: 0 AÇÃO 1 PULAR 2 COMER 3 BEBER 4 pausa
    private final RectF[] btns = new RectF[5];
    private final RectF btnMain = new RectF(), btnSecond = new RectF();
    private final RectF btnUpdate = new RectF();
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
        float bw = Math.min(w * 0.42f, 460f), bh = Math.min(h * 0.13f, 92f);
        btnMain.set(w / 2f - bw / 2, h * 0.56f, w / 2f + bw / 2, h * 0.56f + bh);
        btnSecond.set(w / 2f - bw / 2, h * 0.56f + bh * 1.25f, w / 2f + bw / 2, h * 0.56f + bh * 2.25f);
        float uw = Math.min(w * 0.30f, 420f), uh = Math.min(h * 0.11f, 84f);
        btnUpdate.set(w * 0.02f, h * 0.03f, w * 0.02f + uw, h * 0.03f + uh);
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
        float bw2 = u * 62 * pulse, bh2 = u * 5.2f * pulse;
        c.drawRoundRect(new RectF(u * 2, u * 15.2f, u * 2 + bw2, u * 15.2f + bh2), u * 2, u * 2, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setTextSize(u * 3.6f * pulse);
        paint.setTextAlign(Paint.Align.LEFT);
        c.drawText("🥥 " + game.cocos + "  🪵 " + game.madeira + "  🐟 " + game.peixeCru
                + "  🍽 " + game.peixeCozido + "  🦀 " + game.caranguejos
                + "  💧 " + game.garrafas + "  🐚 " + game.conchas, u * 3.4f, u * 15.2f + bh2 * 0.78f, paint);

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
        c.drawText(hora, w - u * 13f, u * 6.2f, paint);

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

        // Botões
        drawBtn(c, btns[0], "AÇÃO", 0xE6F59E0B, u, pressedBtn == 0);
        drawBtn(c, btns[1], "PULAR", 0xE60EA5B7, u, pressedBtn == 1);
        drawBtn(c, btns[2], "COMER", 0xE622C55E, u, pressedBtn == 2);
        drawBtn(c, btns[3], "BEBER", 0xE638BDF8, u, pressedBtn == 3);
        drawBtn(c, btns[4], "❚❚", 0xAA06222E, u, pressedBtn == 4);

        if (game.state == Game.PAUSED) drawOverlay(c, w, h, u, "Pausado", "Continuar", "Recomeçar do zero");
        else if (game.state == Game.OVER) drawOverlay(c, w, h, u, "Você não sobreviveu...", "Tentar de novo", "Menu");
        else if (game.state == Game.WIN) drawOverlay(c, w, h, u, "🔥 Sinal aceso! Você venceu!",
                "Jogar de novo", "Menu");
        postInvalidateDelayed(50);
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

    private void drawMenu(Canvas c, int w, int h, float u) {
        paint.setColor(0x6606222E);
        c.drawRect(0, h * 0.08f, w, h * 0.95f, paint);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(0xFFFFFFFF);
        paint.setTextSize(u * 9.5f);
        paint.setShadowLayer(u * 0.7f, 0, u * 0.4f, 0xAA000000);
        c.drawText("🌴 Ilha Viva 🌊", w / 2f, h * 0.24f, paint);
        paint.setTextSize(u * 5f);
        paint.setColor(0xFFFFE9A8);
        c.drawText("Sobrevivência", w / 2f, h * 0.33f, paint);
        paint.setShadowLayer(0, 0, 0, 0);
        paint.setTextSize(u * 3.8f);
        paint.setColor(0xFFFFFFFF);
        c.drawText("Derrube coqueiros, cave na areia, monte a fogueira,", w / 2f, h * 0.42f, paint);
        c.drawText("pesque, conserte a canoa e chegue na segunda ilha!", w / 2f, h * 0.475f, paint);
        drawBtn(c, btnUpdate, "⟳ Atualização", 0xAA06222E, u, false);
        drawBtn(c, btnMain, game.hasSave() ? "▶ Continuar" : "▶ Jogar", 0xE622C55E, u * 1.25f, false);
        if (game.hasSave()) drawBtn(c, btnSecond, "Novo jogo", 0xE60EA5B7, u * 1.25f, false);
        paint.setTextSize(u * 3.3f);
        paint.setColor(0xFFDFF6FF);
        c.drawText("Joystick move (empurre tudo pra correr) • arraste gira a câmera • AÇÃO interage", w / 2f, h * 0.93f, paint);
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
                    if (btnUpdate.contains(x, y)) updater.checkManual();
                    else if (btnMain.contains(x, y)) { if (game.hasSave()) game.load(); else game.newGame(); }
                    else if (game.hasSave() && btnSecond.contains(x, y)) game.newGame();
                    return true;
                }
                if (game.state == Game.PAUSED || game.state == Game.OVER || game.state == Game.WIN) {
                    if (game.state == Game.PAUSED && btnUpdate.contains(x, y)) updater.checkManual();
                    else if (btnMain.contains(x, y)) {
                        if (game.state == Game.PAUSED) game.state = Game.PLAY;
                        else game.newGame();
                    } else if (btnSecond.contains(x, y)) {
                        if (game.state == Game.PAUSED) game.newGame();
                        else game.state = Game.MENU;
                    }
                    return true;
                }
                // Botões primeiro
                for (int i = 0; i < btns.length; i++) {
                    if (btns[i].contains(x, y)) {
                        pointers.put(id, "btn" + i);
                        pressedBtn = i;
                        if (i == 0) game.action();
                        else if (i == 1) game.jump();
                        else if (i == 2) game.eat();
                        else if (i == 3) game.drink();
                        else if (i == 4) { game.state = Game.PAUSED; game.save(); }
                        return true;
                    }
                }
                if (x < w * 0.45f) {
                    pointers.put(id, "joy");
                    joyActive = true;
                    joyBaseX = x; joyBaseY = y; joyKnobX = x; joyKnobY = y;
                    game.joyX = 0; game.joyY = 0;
                } else {
                    pointers.put(id, "cam");
                    lastCamX = x; lastCamY = y;
                }
                return true;
            }
            if (action == MotionEvent.ACTION_MOVE) {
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
                    } else if ("cam".equals(role)) {
                        game.camYaw -= (px2 - lastCamX) * 0.0052f;
                        game.camPitch += (py2 - lastCamY) * 0.0038f;
                        game.camPitch = Math.max(0.08f, Math.min(1.05f, game.camPitch));
                        lastCamX = px2; lastCamY = py2;
                    }
                }
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP
                    || action == MotionEvent.ACTION_CANCEL) {
                String role = pointers.remove(id);
                if ("joy".equals(role)) { joyActive = false; game.joyX = 0; game.joyY = 0; }
                if (role != null && role.startsWith("btn")) pressedBtn = -1;
                if (action == MotionEvent.ACTION_CANCEL) {
                    pointers.clear(); joyActive = false; game.joyX = 0; game.joyY = 0; pressedBtn = -1;
                }
                return true;
            }
        }
        return true;
    }
}
