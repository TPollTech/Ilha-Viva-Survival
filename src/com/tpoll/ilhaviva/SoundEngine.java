package com.tpoll.ilhaviva;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import java.util.Random;

/** Sons procedurais (sem arquivos): mar, vento, trovão, gaivota, passos e splash.
 *  Uma única thread de áudio, com start/stop seguros para o ciclo de vida. */
public class SoundEngine {
    private volatile boolean running = false;
    private volatile boolean muted = false;
    private volatile float weather = 0f;      // 0 calmo .. 1 tempestade
    private volatile int trigger = 0;         // 1 trovão 2 gaivota 3 passo 4 splash 5 tubarão 6 minerar 7 escavar 8 aterrar
    private Thread thread;
    private final Random rnd = new Random(99);

    public void setMuted(boolean m) { muted = m; }
    public boolean isMuted() { return muted; }
    public void setWeather(float w) { weather = Math.max(0f, Math.min(1f, w)); }
    public void trigger(int t) { if (!muted) trigger = t; }

    public synchronized void start() {
        if (running) return;
        running = true;
        thread = new Thread(new Runnable() {
            @Override public void run() { loop(); }
        }, "ilha-som");
        thread.setDaemon(true);
        try { thread.start(); } catch (Exception e) { running = false; }
    }

    public synchronized void stop() {
        running = false;
        Thread t = thread; thread = null;
        if (t != null) { try { t.interrupt(); } catch (Exception e) { } }
    }

    private void loop() {
        final int rate = 22050;
        AudioTrack track = null;
        try {
            int minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            if (minBuf <= 0) minBuf = 4096;
            track = new AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(minBuf, 8192), AudioTrack.MODE_STREAM);
            track.play();
            short[] buf = new short[1024];
            double lp = 0, lp2 = 0, phase = 0;
            long sample = 0;
            int effectLeft = 0, effectType = 0;
            double effPhase = 0;
            while (running) {
                int tr = trigger;
                if (tr != 0) { trigger = 0; effectType = tr; effectLeft = rate * (tr == 1 ? 2 : 1) / (tr >= 3 ? 3 : 1); effPhase = 0; }
                float w = weather;
                for (int i = 0; i < buf.length; i++) {
                    sample++;
                    double t = sample / (double) rate;
                    // Mar: ruído filtrado com vai-e-vem lento das ondas
                    double noise = rnd.nextDouble() * 2 - 1;
                    lp += 0.035 * (noise - lp);
                    lp2 += 0.008 * (lp - lp2);
                    double wave = 0.55 + 0.45 * Math.sin(t * 0.45) * Math.sin(t * 0.13 + 1.7);
                    double v = lp2 * 2.6 * wave * (0.5 + w * 0.9);
                    // Vento: ruído mais agudo modulado
                    double windNoise = noise - lp;
                    v += windNoise * (0.015 + w * 0.16) * (0.6 + 0.4 * Math.sin(t * 0.7 + Math.sin(t * 0.23) * 2));
                    // Efeitos pontuais
                    if (effectLeft > 0) {
                        effectLeft--;
                        double et = effPhase; effPhase += 1.0 / rate;
                        if (effectType == 1) { // trovão: grave longo com queda
                            double env = Math.min(1, et * 6) * Math.exp(-et * 1.6);
                            v += (lp * 2.2 + Math.sin(et * 2 * Math.PI * 48) * 0.35) * env * 0.9;
                        } else if (effectType == 2) { // gaivota: assobio descendente
                            double f = 1500 - et * 900;
                            double env = Math.sin(Math.min(1, et * 3) * Math.PI);
                            v += Math.sin(et * 2 * Math.PI * f) * 0.10 * env;
                        } else if (effectType == 3) { // passo na areia
                            double env = Math.exp(-et * 28);
                            v += (noise - lp) * 0.30 * env;
                        } else if (effectType == 4) { // splash
                            double env = Math.exp(-et * 9);
                            v += (noise * 0.5 + lp) * 0.45 * env;
                        } else if (effectType == 5) { // tubarão: baque grave
                            double env = Math.exp(-et * 7);
                            v += Math.sin(et * 2 * Math.PI * 70) * 0.55 * env + lp * env;
                        } else if (effectType == 6) { // picareta na pedra: clink metálico
                            double env = Math.exp(-et * 45);
                            v += (Math.sin(et * 2 * Math.PI * 2100) * 0.22
                                + Math.sin(et * 2 * Math.PI * 3300) * 0.12
                                + (noise - lp) * 0.18) * env;
                        } else if (effectType == 7) { // pá na terra: baque fofo
                            double env = Math.exp(-et * 16);
                            v += (lp * 1.4 + Math.sin(et * 2 * Math.PI * 95) * 0.22) * env;
                        } else if (effectType == 8) { // terra caindo: baque mais leve
                            double env = Math.exp(-et * 20);
                            v += (lp * 1.1 + Math.sin(et * 2 * Math.PI * 130) * 0.14) * env;
                        }
                    }
                    if (muted) v = 0;
                    v = Math.max(-0.92, Math.min(0.92, v));
                    buf[i] = (short) (v * 32767 * 0.55);
                }
                int written = track.write(buf, 0, buf.length);
                if (written < 0) break;
            }
        } catch (Exception e) {
            // Som nunca pode derrubar o jogo.
        } finally {
            if (track != null) {
                try { track.pause(); } catch (Exception e) { }
                try { track.flush(); } catch (Exception e) { }
                try { track.release(); } catch (Exception e) { }
            }
            running = false;
        }
    }
}
