package com.tpoll.ilhaviva;

import android.app.Activity;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

public class MainActivity extends Activity implements Renderer.ScaleListener {
    private GLSurfaceView glView;
    private Game game;
    private UpdateChecker updater;
    // Resolução dinâmica (v1.6): o Renderer pede uma escala conforme o nível
    // de qualidade e aqui aplicamos no SurfaceHolder, na thread de UI. A
    // superfície menor é ampliada pra tela cheia pelo sistema; o HUD (View
    // por cima) continua na resolução nativa, bem nítido.
    private float pendingScale = 0.8f;
    private int baseW = 0, baseH = 0, appliedW = 0, appliedH = 0;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        aplicarImersivo(); // tela cheia de verdade (sem barra de status/navegação)
        game = new Game(this);
        glView = new GLSurfaceView(this);
        glView.setEGLContextClientVersion(2);
        glView.setPreserveEGLContextOnPause(true);
        Renderer renderer = new Renderer(game);
        renderer.setScaleListener(this);
        glView.setRenderer(renderer);
        glView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        glView.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                                                 int ol, int ot, int orr, int ob) {
                int w = r - l, h = b - t;
                if (w > 0 && h > 0 && (w != baseW || h != baseH)) {
                    baseW = w; baseH = h;
                    applyScale();
                }
            }
        });
        updater = new UpdateChecker(this, game);
        FrameLayout root = new FrameLayout(this);
        root.addView(glView);
        root.addView(new HudView(this, game, updater));
        setContentView(root);
        game.som.setMuted(!game.somOn);
        game.som.start();
        updater.checkOnLaunch(); // em segundo plano, não trava o jogo
    }

    /** Chamado pelo Renderer (thread GL) quando o nível efetivo muda. */
    @Override public void onRenderScale(final float scale) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                pendingScale = scale;
                applyScale();
            }
        });
    }

    private void applyScale() {
        if (glView == null || baseW <= 0 || baseH <= 0) return;
        int w = Math.max(320, Math.round(baseW * pendingScale));
        int h = Math.max(180, Math.round(baseH * pendingScale));
        if (w == appliedW && h == appliedH) return; // já está nesse tamanho
        appliedW = w; appliedH = h;
        glView.getHolder().setFixedSize(w, h);
    }

    /** Imersivo fixo: esconde as barras do sistema; arrastar da borda mostra por um instante. */
    private void aplicarImersivo() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) aplicarImersivo();
    }

    @Override protected void onPause() {
        super.onPause();
        if (game != null) {
            synchronized (game) {
                if (game.state == Game.PLAY) game.state = Game.PAUSED;
                game.save();
            }
        }
        if (glView != null) glView.onPause();
        if (game != null) game.som.stop();
    }

    @Override protected void onResume() {
        super.onResume();
        if (glView != null) glView.onResume();
        if (game != null) { game.som.setMuted(!game.somOn); game.som.start(); }
        if (updater != null) updater.onResumeRetry();
    }

    @Override protected void onDestroy() {
        if (glView != null) glView.onPause(); // para a thread GL antes de liberar som/save
        if (game != null) synchronized (game) { game.release(); }
        super.onDestroy();
    }
}
