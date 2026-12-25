package com.tpoll.ilhaviva;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.TextView;
import android.widget.Toast;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.zip.ZipFile;
import org.json.JSONObject;

/**
 * Atualização dentro do próprio jogo (sem Play Store).
 *
 * Fluxo: busca um version.json hospedado, compara o versionCode, avisa o
 * jogador, baixa o APK novo e abre a tela de instalação do Android.
 * O Android NÃO deixa instalar sozinho fora da Play Store: o jogador sempre
 * confirma tocando em "Instalar". E o APK novo precisa ser assinado com a
 * MESMA chave (debug.keystore) para instalar por cima da versão atual.
 */
public class UpdateChecker {
    // ===== URLs de hospedagem (trocar aqui se mudar de lugar) =====
    // version.json no repositório do GitHub:
    static final String MANIFEST_URL =
            "https://raw.githubusercontent.com/TPollTech/Ilha-Viva-Survival/main/version.json";
    // APK da release mais recente (usado se o version.json não trouxer apkUrl):
    static final String DEFAULT_APK_URL =
            "https://github.com/TPollTech/Ilha-Viva-Survival/releases/latest/download/Ilha-Viva-Survival.apk";

    private final Activity activity;
    private final Game game;
    private boolean checkedThisLaunch = false;
    private boolean dismissedThisSession = false;
    private volatile boolean downloadCancelled = false;
    private File pendingInstallFile = null; // aguardando permissão de instalar
    private boolean retriedAfterSettings = false;

    public UpdateChecker(Activity activity, Game game) {
        this.activity = activity;
        this.game = game;
    }

    /** Verificação automática ao abrir o jogo (no máximo 1x por abertura). */
    public void checkOnLaunch() {
        if (checkedThisLaunch) return;
        checkedThisLaunch = true;
        check(false);
    }

    /** Botão manual "Verificar atualização" (menu/pausa). */
    public void checkManual() {
        dismissedThisSession = false;
        toast("Procurando atualização...");
        check(true);
    }

    /** Chamado no onResume: se voltou das configurações com permissão, instala. */
    public void onResumeRetry() {
        if (pendingInstallFile != null && !retriedAfterSettings && canInstall()) {
            retriedAfterSettings = true;
            File f = pendingInstallFile;
            pendingInstallFile = null;
            launchInstall(f);
        }
    }

    private void check(final boolean manual) {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    String body = fetchText(MANIFEST_URL);
                    JSONObject json = new JSONObject(body);
                    final int remoteCode = json.optInt("versionCode", 0);
                    final String remoteName = json.optString("versionName", "");
                    final String apkUrl = json.optString("apkUrl", DEFAULT_APK_URL);
                    final String notes = json.optString("notes", "");
                    final long remoteSize = json.optLong("size", 0);
                    final int localCode = localVersionCode();
                    activity.runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (remoteCode > localCode) {
                                if (manual || !dismissedThisSession) {
                                    showUpdateDialog(remoteName, notes, apkUrl, remoteSize);
                                }
                            } else if (manual) {
                                toast("Você já tem a versão mais nova. 🌴");
                            }
                        }
                    });
                } catch (final Exception e) {
                    // Sem internet / repositório ainda não publicado: nunca trava o jogo.
                    if (manual) {
                        activity.runOnUiThread(new Runnable() {
                            @Override public void run() {
                                toast("Sem conexão pra verificar atualização.");
                            }
                        });
                    }
                }
            }
        }).start();
    }

    private boolean alive() {
        return !activity.isFinishing()
                && !(android.os.Build.VERSION.SDK_INT >= 17 && activity.isDestroyed());
    }
    private void showUpdateDialog(String versionName, String notes, final String apkUrl, final long expectedSize) {
        if (!alive()) return;
        synchronized (game) {
            if (game.state == Game.PLAY) { game.state = Game.PAUSED; game.save(); }
        }
        String msg = "Nova versão disponível! v" + versionName;
        if (notes != null && notes.length() > 0) msg += "\n\n" + notes;
        new AlertDialog.Builder(activity)
                .setTitle("Atualização do Ilha Viva")
                .setMessage(msg)
                .setPositiveButton("Atualizar agora", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { download(apkUrl, expectedSize); }
                })
                .setNegativeButton("Depois", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        dismissedThisSession = true;
                    }
                })
                .show();
    }

    private void download(final String apkUrl, final long expectedSize) {
        if (!alive()) return;
        downloadCancelled = false;
        final TextView label = new TextView(activity);
        label.setText("Baixando atualização... 0%");
        label.setPadding(60, 50, 60, 30);
        label.setTextSize(17);
        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Atualizando")
                .setView(label)
                .setCancelable(false)
                .setNegativeButton("Cancelar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        downloadCancelled = true;
                    }
                })
                .show();
        new Thread(new Runnable() {
            @Override public void run() {
                for (int tentativa = 1; tentativa <= 2; tentativa++) {
                try {
                    File base = activity.getExternalFilesDir(null);
                    if (base == null) base = activity.getCacheDir();
                    File dir = new File(base, "updates");
                    if (!dir.exists()) dir.mkdirs();
                    final File out = new File(dir, "update.apk");
                    if (out.exists()) out.delete();
                    HttpURLConnection conn = open(apkUrl);
                    int total = conn.getContentLength();
                    InputStream in = conn.getInputStream();
                    FileOutputStream fos = new FileOutputStream(out);
                    byte[] buf = new byte[16384];
                    long done = 0;
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        if (downloadCancelled) {
                            fos.close(); in.close(); conn.disconnect();
                            out.delete();
                            activity.runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    dialog.dismiss();
                                    toast("Download cancelado.");
                                }
                            });
                            return;
                        }
                        fos.write(buf, 0, n);
                        done += n;
                        if (total > 0) {
                            final int pct = (int) (done * 100 / total);
                            activity.runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    label.setText("Baixando atualização... " + pct + "%");
                                }
                            });
                        }
                    }
                    fos.flush(); fos.close(); in.close(); conn.disconnect();
                    // Conferir o download ANTES de instalar (evita "app não instalado")
                    long esperado = expectedSize > 0 ? expectedSize : total;
                    boolean tamanhoOk = esperado <= 0 || done == esperado;
                    boolean apkOk = tamanhoOk && isValidApk(out);
                    if (!apkOk) {
                        out.delete();
                        if (tentativa == 1 && !downloadCancelled) {
                            activity.runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    label.setText("Download veio incompleto. Tentando de novo...");
                                }
                            });
                            continue;
                        }
                        activity.runOnUiThread(new Runnable() {
                            @Override public void run() {
                                dialog.dismiss();
                                toast("O download veio incompleto. Confere a internet e tenta de novo.");
                            }
                        });
                        return;
                    }
                    activity.runOnUiThread(new Runnable() {
                        @Override public void run() {
                            dialog.dismiss();
                            install(out);
                        }
                    });
                    return;
                } catch (Exception e) {
                    if (tentativa == 1 && !downloadCancelled) continue;
                    activity.runOnUiThread(new Runnable() {
                        @Override public void run() {
                            dialog.dismiss();
                            toast("Não consegui baixar a atualização. Confere a internet e tenta de novo.");
                        }
                    });
                    return;
                }
                }
            }
        }).start();
    }

    /** APK válido = zip com manifest e código dentro, tamanho razoável. */
    private boolean isValidApk(File f) {
        ZipFile zip = null;
        try {
            if (f == null || !f.exists() || f.length() < 20000) return false;
            zip = new ZipFile(f);
            return zip.getEntry("AndroidManifest.xml") != null
                    && zip.getEntry("classes.dex") != null;
        } catch (Exception e) {
            return false;
        } finally {
            if (zip != null) try { zip.close(); } catch (Exception e) { }
        }
    }

    private void install(File apk) {
        if (!alive()) return;
        if (!canInstall()) {
            pendingInstallFile = apk;
            retriedAfterSettings = false;
            new AlertDialog.Builder(activity)
                    .setTitle("Permissão pra instalar")
                    .setMessage("Pra atualizar, o Android pede pra permitir que o Ilha Viva "
                            + "instale atualizações. Ativa essa permissão e volta pro jogo "
                            + "que a instalação continua sozinha.")
                    .setPositiveButton("Abrir configurações", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) {
                            try {
                                Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                        Uri.parse("package:" + activity.getPackageName()));
                                activity.startActivity(i);
                            } catch (Exception e) {
                                toast("Abre as configurações do Android e permite instalar pelo Ilha Viva.");
                            }
                        }
                    })
                    .setNegativeButton("Depois", null)
                    .show();
            return;
        }
        launchInstall(apk);
    }

    private void launchInstall(File apk) {
        try {
            Uri uri = Uri.parse("content://" + ApkProvider.AUTHORITY + "/" + apk.getName());
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(i);
        } catch (Exception e) {
            toast("Não consegui abrir a instalação da atualização.");
        }
    }

    private boolean canInstall() {
        if (Build.VERSION.SDK_INT < 26) return true;
        return activity.getPackageManager().canRequestPackageInstalls();
    }

    private int localVersionCode() {
        try {
            PackageInfo info = activity.getPackageManager()
                    .getPackageInfo(activity.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= 28) return (int) info.getLongVersionCode();
            return info.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    private HttpURLConnection open(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(20000);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", "IlhaViva-UpdateChecker");
        return conn;
    }

    private String fetchText(String url) throws Exception {
        HttpURLConnection conn = open(url);
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) sb.append(line);
        reader.close();
        conn.disconnect();
        return sb.toString();
    }

    private void toast(final String msg) {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() {
                if (!alive()) return;
                try { Toast.makeText(activity, msg, Toast.LENGTH_LONG).show(); }
                catch (Exception e) { }
            }
        });
    }
}
