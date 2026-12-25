package com.tpoll.ilhaviva;

import android.app.Activity;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.FrameLayout;

public class MainActivity extends Activity {
    private GLSurfaceView glView;
    private Game game;
    private UpdateChecker updater;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        game = new Game(this);
        glView = new GLSurfaceView(this);
        glView.setEGLContextClientVersion(2);
        glView.setPreserveEGLContextOnPause(true);
        glView.setRenderer(new Renderer(game));
        glView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        updater = new UpdateChecker(this, game);
        FrameLayout root = new FrameLayout(this);
        root.addView(glView);
        root.addView(new HudView(this, game, updater));
        setContentView(root);
        game.som.setMuted(!game.somOn);
        game.som.start();
        updater.checkOnLaunch(); // em segundo plano, não trava o jogo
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
