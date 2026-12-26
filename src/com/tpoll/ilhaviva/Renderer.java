package com.tpoll.ilhaviva;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.util.Log;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Render 3D estilizado em OpenGL ES 2.0: ilhas, mar animado, palmeiras, ciclo do dia.
 *
 * v1.6 — refinamento gráfico com padrão pensado pra celular (ver MELHORIAS.md,
 * "Padrão gráfico"): um único atlas de texturas gerado por código em runtime
 * (sem arquivos binários), luz hemisférica + sol quente + especular, sombras
 * suaves "blob", água com espuma/brilho, céu em gradiente e 4 níveis de
 * qualidade (baixa/média/alta/automática) com resolução dinâmica.
 * Vértice: posição(3) normal(3) cor(3) uv(2) tile(1) = 12 floats, stride 48.
 */
public class Renderer implements GLSurfaceView.Renderer {
    private final Game game;
    private int prog, progWater;
    private int aPos, aNor, aCol, aUv, aTile, uMVP, uModel, uLightDir, uFogColor, uFogDensity,
            uCamPos, uFirePos, uFireI, uAlpha, uTint, uTex, uSunColor, uSkyAmb, uGroundAmb,
            uSpec, uTileOv, uUnlit, uTimeU, uDusk, uNight, uSkyHor, uSkyZen;
    private int wPos, wMVP, wTime, wCamPos, wFogColor, wFogDensity, wSunDir, wTint,
            wTex, wSunColor, wSkyHor, wRain, wAmp;
    private int texId = 0, texSize = 0;
    // Tiles do atlas 4x4 (índice = linha*4 + coluna)
    static final int TILE_PLAIN = 0, TILE_SAND = 1, TILE_GRASS = 2, TILE_BARK = 3,
            TILE_LEAF = 4, TILE_ROCK = 5, TILE_WOOD = 6, TILE_THATCH = 7,
            TILE_FABRIC = 8, TILE_WATER = 9, TILE_BLOB = 10, TILE_SAIL = 11,
            TILE_DIRT = 12, TILE_CRYSTAL = 13, TILE_STONE = 14, TILE_SOFT = 15;
    // Qualidade efetiva 0 baixa / 1 média / 2 alta (automático ajusta autoLevel)
    private int eff = 1, autoLevel = 1, lastSetting = -1;
    private float fpsEma = 60f, lowT = 0f, highT = 0f, coolT = 0f, lastScale = -1f;
    public interface ScaleListener { void onRenderScale(float scale); }
    private ScaleListener scaleListener;
    public void setScaleListener(ScaleListener l) { scaleListener = l; }
    private final float[] proj = new float[16], view = new float[16], vp = new float[16],
            model = new float[16], mvp = new float[16], tmp = new float[16],
            baseM = new float[16], localM = new float[16];
    private final float[] tgtReuse = new float[2];
    private Mesh terrain, cube, sphere, sphereLow, cone, starMesh, disc, skyDome;
    private Mesh[] detailChunks;      // grama/flores/pedrinhas, 1 chunk por ilha
    private Mesh[] waterMeshes;       // grade da água por nível de qualidade
    private java.util.List<Mesh> palmMeshes, rocksMeshes; // 1 mesh por palmeira (pra poder cair)
    private long lastNs = 0;
    private float time = 0f;
    private int width = 1, height = 1;

    private static class Mesh {
        FloatBuffer vb; ShortBuffer ib; int count;
        float cx, cz, rad; // centro/raio no plano XZ (culling por distância)
        Mesh(float[] verts, short[] idx) {
            vb = ByteBuffer.allocateDirect(verts.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            vb.put(verts); vb.position(0);
            ib = ByteBuffer.allocateDirect(idx.length * 2).order(ByteOrder.nativeOrder()).asShortBuffer();
            ib.put(idx); ib.position(0);
            count = idx.length;
            float minX = 1e9f, maxX = -1e9f, minZ = 1e9f, maxZ = -1e9f;
            for (int i = 0; i + 2 < verts.length; i += 12) {
                if (verts[i] < minX) minX = verts[i];
                if (verts[i] > maxX) maxX = verts[i];
                if (verts[i + 2] < minZ) minZ = verts[i + 2];
                if (verts[i + 2] > maxZ) maxZ = verts[i + 2];
            }
            cx = (minX + maxX) / 2f; cz = (minZ + maxZ) / 2f;
            rad = Math.max(maxX - minX, maxZ - minZ) / 2f;
        }
    }

    /** Construtor de geometria: posição(3) normal(3) cor(3) uv(2) tile(1).
        UV automática planar pela normal dominante; tile/escala por builder. */
    private static class Builder {
        final List<Float> v = new ArrayList<Float>();
        final List<Short> idx = new ArrayList<Short>();
        int base = 0;
        int tile = TILE_PLAIN;
        float uvScale = 0.35f;
        void setTile(int t, float scale) { tile = t; uvScale = scale; }
        void vert(float x, float y, float z, float nx, float ny, float nz, float r, float g, float b) {
            float u, w;
            float ax = Math.abs(nx), ay = Math.abs(ny), az = Math.abs(nz);
            if (ay >= ax && ay >= az) { u = x; w = z; }
            else if (ax >= az) { u = z; w = y; }
            else { u = x; w = y; }
            vertUV(x, y, z, nx, ny, nz, r, g, b, u * uvScale, w * uvScale, tile);
        }
        void vertUV(float x, float y, float z, float nx, float ny, float nz,
                    float r, float g, float b, float u, float w, int t) {
            v.add(x); v.add(y); v.add(z); v.add(nx); v.add(ny); v.add(nz);
            v.add(r); v.add(g); v.add(b); v.add(u); v.add(w); v.add((float) t);
        }
        /** Quad com cor por vértice (transição suave do terreno). */
        void quadCols(float[] p1, float[] p2, float[] p3, float[] p4,
                      float[] c1, float[] c2, float[] c3, float[] c4) {
            float[] n = normal(p1, p2, p3);
            vert(p1[0], p1[1], p1[2], n[0], n[1], n[2], c1[0], c1[1], c1[2]);
            vert(p2[0], p2[1], p2[2], n[0], n[1], n[2], c2[0], c2[1], c2[2]);
            vert(p3[0], p3[1], p3[2], n[0], n[1], n[2], c3[0], c3[1], c3[2]);
            vert(p4[0], p4[1], p4[2], n[0], n[1], n[2], c4[0], c4[1], c4[2]);
            tri(0, 1, 2); tri(0, 2, 3); base += 4;
        }
        void tri(int a, int b, int c) { idx.add((short) (base + a)); idx.add((short) (base + b)); idx.add((short) (base + c)); }
        void quad(float[] p1, float[] p2, float[] p3, float[] p4, float r, float g, float b) {
            float[] n = normal(p1, p2, p3);
            vert(p1[0], p1[1], p1[2], n[0], n[1], n[2], r, g, b);
            vert(p2[0], p2[1], p2[2], n[0], n[1], n[2], r, g, b);
            vert(p3[0], p3[1], p3[2], n[0], n[1], n[2], r, g, b);
            vert(p4[0], p4[1], p4[2], n[0], n[1], n[2], r, g, b);
            tri(0, 1, 2); tri(0, 2, 3); base += 4;
        }
        void triShape(float[] p1, float[] p2, float[] p3, float r, float g, float b) {
            float[] n = normal(p1, p2, p3);
            vert(p1[0], p1[1], p1[2], n[0], n[1], n[2], r, g, b);
            vert(p2[0], p2[1], p2[2], n[0], n[1], n[2], r, g, b);
            vert(p3[0], p3[1], p3[2], n[0], n[1], n[2], r, g, b);
            tri(0, 1, 2); base += 3;
        }
        static float[] normal(float[] a, float[] b, float[] c) {
            float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
            float vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
            float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
            float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (l < 0.0001f) return new float[]{0, 1, 0};
            return new float[]{nx / l, ny / l, nz / l};
        }
        Mesh build() {
            float[] verts = new float[v.size()];
            for (int i = 0; i < v.size(); i++) verts[i] = v.get(i);
            short[] ii = new short[idx.size()];
            for (int i = 0; i < idx.size(); i++) ii[i] = idx.get(i);
            return new Mesh(verts, ii);
        }
    }

    public Renderer(Game game) { this.game = game; }

    private static final String VS =
        "attribute vec3 aPos; attribute vec3 aNor; attribute vec3 aCol;\n" +
        "attribute vec2 aUv; attribute float aTile;\n" +
        "uniform mat4 uMVP; uniform mat4 uModel;\n" +
        "varying vec3 vCol; varying vec3 vNor; varying vec3 vWorld;\n" +
        "varying vec2 vUv; varying float vTile; varying vec2 vClip;\n" +
        "void main(){ vec4 w = uModel * vec4(aPos,1.0); vWorld = w.xyz;\n" +
        " vNor = normalize(mat3(uModel) * aNor); vCol = aCol; vUv = aUv; vTile = aTile;\n" +
        " gl_Position = uMVP * vec4(aPos,1.0);\n" +
        " vClip = gl_Position.xy / max(gl_Position.w, 0.001); }\n";
    // Luz: ambiente hemisférico (céu/chão) + sol quente com difuso "wrap" suave,
    // especular Blinn, rim fresnel sutil, fogueira com queda suave, neblina casada
    // com o horizonte, grade de cor (saturação/contraste, pôr do sol, noite azul)
    // e vinheta leve. Textura do atlas entra como multiplicador (tile via fract,
    // com respiro nas bordas pra não vazar tile vizinho nos mipmaps).
    private static final String FS =
        "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n" +
        "varying vec3 vCol; varying vec3 vNor; varying vec3 vWorld;\n" +
        "varying vec2 vUv; varying float vTile; varying vec2 vClip;\n" +
        "uniform sampler2D uTex;\n" +
        "uniform vec3 uLightDir; uniform vec3 uFogColor; uniform float uFogDensity;\n" +
        "uniform vec3 uCamPos; uniform vec3 uFirePos; uniform float uFireI;\n" +
        "uniform float uAlpha; uniform vec3 uTint;\n" +
        "uniform vec3 uSunColor; uniform vec3 uSkyAmb; uniform vec3 uGroundAmb;\n" +
        "uniform float uSpec; uniform float uTileOv; uniform float uUnlit;\n" +
        "uniform float uTime; uniform float uDusk; uniform float uNight;\n" +
        "uniform vec3 uSkyHor; uniform vec3 uSkyZen;\n" +
        "vec2 atlasUV(float tile, vec2 uv){\n" +
        " vec2 cell = vec2(mod(tile, 4.0), floor(tile / 4.0));\n" +
        " return (cell + 0.045 + fract(uv) * 0.91) / 4.0; }\n" +
        "vec3 grade(vec3 col){\n" +
        " float lum = dot(col, vec3(0.299, 0.587, 0.114));\n" +
        " col = mix(vec3(lum), col, 1.05 + uDusk * 0.05);\n" +
        " col = (col - 0.5) * 1.02 + 0.5;\n" +
        " col = mix(col, vec3(lum) * vec3(0.72, 0.85, 1.25), uNight * 0.16);\n" +
        " col += vec3(0.10, 0.035, 0.0) * uDusk;\n" +
        " float vig = 1.0 - 0.12 * smoothstep(0.55, 1.45, length(vClip * vec2(0.85, 1.0)));\n" +
        " return col * vig; }\n" +
        "void main(){\n" +
        " float tile = uTileOv >= 0.0 ? uTileOv : vTile;\n" +
        " vec4 tex = texture2D(uTex, atlasUV(tile, vUv));\n" +
        " vec3 base = vCol * uTint * tex.rgb;\n" +
        " float alpha = uAlpha * tex.a;\n" +
        " vec3 col;\n" +
        " if (uUnlit > 0.5 && uUnlit < 1.5) { // cúpula do céu: gradiente + brilho do sol\n" +
        "   float t = clamp(vCol.r, 0.0, 1.0);\n" +
        "   col = mix(uSkyHor, uSkyZen, pow(t, 0.72));\n" +
        "   vec3 dir = normalize(vWorld - uCamPos);\n" +
        "   float g = max(dot(dir, normalize(uLightDir)), 0.0);\n" +
        "   col += uSunColor * (pow(g, 14.0) * 0.30 + pow(g, 80.0) * 0.45) * (1.0 - uNight);\n" +
        "   alpha = 1.0;\n" +
        " } else if (uUnlit > 1.5) { // sol/lua/sombra blob/estrelas: sem luz nem neblina\n" +
        "   col = base;\n" +
        "   if (tile > 9.5 && tile < 10.5 || tile > 14.5) { // blob/brilho: alfa radial do UV, zero na borda\n" +
        "     float rr = length(vUv - 0.5) * 2.0;\n" +
        "     float fall = 1.0 - smoothstep(0.35, 1.0, rr); alpha = uAlpha * fall * fall; }\n" +
        "   if (uUnlit > 2.5) alpha *= 0.62 + 0.38 * sin(uTime * 3.1 + vWorld.x * 1.7 + vWorld.z * 2.3);\n" +
        " } else {\n" +
        "   vec3 n = normalize(vNor);\n" +
        "   vec3 l = normalize(uLightDir);\n" +
        "   vec3 vdir = normalize(uCamPos - vWorld);\n" +
        "   vec3 hemi = mix(uGroundAmb, uSkyAmb, n.y * 0.5 + 0.5);\n" +
        "   float wrap = clamp((dot(n, l) + 0.38) / 1.38, 0.0, 1.0);\n" +
        "   float diff = wrap * wrap * (3.0 - 2.0 * wrap);\n" +
        "   col = base * (hemi + uSunColor * diff);\n" +
        "   float specMask = 1.0;\n" +
        "   if (tile > 0.5 && tile < 1.5) specMask = 1.25;       // areia molhada brilha\n" +
        "   else if (tile > 12.5 && tile < 13.5) specMask = 2.2; // cristal\n" +
        "   else if (tile > 7.5 && tile < 8.5) specMask = 0.25;  // tecido fosco\n" +
        "   else if (tile > 3.5 && tile < 4.5) specMask = 0.5;   // folha\n" +
        "   vec3 hv = normalize(l + vdir);\n" +
        "   float spec = pow(max(dot(n, hv), 0.0), 44.0) * uSpec * specMask;\n" +
        "   col += uSunColor * spec * (0.30 + 0.70 * diff);\n" +
        "   float fres = pow(clamp(1.0 - max(dot(n, vdir), 0.0), 0.0, 1.0), 3.0);\n" +
        "   col += (uSkyAmb * 1.35 + uSunColor * uDusk * 0.7) * fres * 0.20 * base;\n" +
        "   vec3 fd = uFirePos - vWorld; float fd2 = dot(fd, fd);\n" +
        "   float fwrap = clamp((dot(n, fd / max(sqrt(fd2), 0.001)) + 0.45) / 1.45, 0.0, 1.0);\n" +
        "   float fire = uFireI * fwrap / (1.0 + fd2 * 0.10);\n" +
        "   col += base * vec3(1.0, 0.52, 0.20) * fire;\n" +
        "   col = grade(col);\n" +
        "   float dist = length(uCamPos - vWorld);\n" +
        "   float fog = 1.0 - exp(-uFogDensity * uFogDensity * dist * dist);\n" +
        "   col = mix(col, uFogColor, clamp(fog, 0.0, 1.0));\n" +
        "   gl_FragColor = vec4(col, alpha); return;\n" +
        " }\n" +
        " float vig2 = 1.0 - 0.12 * smoothstep(0.55, 1.45, length(vClip * vec2(0.85, 1.0)));\n" +
        " gl_FragColor = vec4(col * vig2, alpha); }\n";
    private static final String VS_W =
        "attribute vec3 aPos;\n" +
        "uniform mat4 uMVP; uniform float uTime; uniform float uAmp;\n" +
        "varying vec3 vWorld; varying vec2 vClip;\n" +
        "void main(){ vec3 p = aPos;\n" +
        " p.y += (sin(p.x * 0.35 + uTime * 1.6) * 0.09 + cos(p.z * 0.3 + uTime * 1.25) * 0.09) * uAmp;\n" +
        " vWorld = p; gl_Position = uMVP * vec4(p, 1.0);\n" +
        " vClip = gl_Position.xy / max(gl_Position.w, 0.001); }\n";
    // Água: 2 camadas de textura rolando, espuma animada na beira das 3 ilhas,
    // raso transparente, caminho de brilho do sol e anéis de chuva.
    private static final String FS_W =
        "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n" +
        "varying vec3 vWorld; varying vec2 vClip;\n" +
        "uniform sampler2D uTex;\n" +
        "uniform float uTime; uniform vec3 uCamPos; uniform vec3 uFogColor; uniform float uFogDensity;\n" +
        "uniform vec3 uSunDir; uniform vec3 uTint; uniform vec3 uSunColor; uniform vec3 uSkyHor;\n" +
        "uniform float uRain;\n" +
        "vec2 atlasUV(vec2 uv){ return (vec2(1.0, 2.0) + 0.045 + fract(uv) * 0.91) / 4.0; }\n" + // tile 9
        "void main(){\n" +
        // coords giradas nas 2 camadas: sem grade alinhada aos eixos
        " vec2 w1 = vec2(vWorld.x * 0.94 - vWorld.z * 0.34, vWorld.x * 0.34 + vWorld.z * 0.94);\n" +
        " vec2 w2 = vec2(vWorld.x * 0.71 + vWorld.z * 0.71, -vWorld.x * 0.71 + vWorld.z * 0.71);\n" +
        " float l1 = texture2D(uTex, atlasUV(w1 * 0.042 + vec2(uTime * 0.016, uTime * 0.011))).r;\n" +
        " float l2 = texture2D(uTex, atlasUV(w2 * 0.098 + vec2(-uTime * 0.023, uTime * 0.017))).r;\n" +
        " float d = min(min(length(vWorld.xz) - 24.5, length(vWorld.xz - vec2(0.0, -130.0)) - 15.9),\n" +
        "               length(vWorld.xz - vec2(58.0, -198.0)) - 20.4);\n" +
        " float shore = 1.0 - smoothstep(0.0, 26.0, d);\n" +
        " vec3 deep = vec3(0.015, 0.34, 0.55); vec3 shallow = vec3(0.10, 0.78, 0.76);\n" +
        " vec3 col = mix(deep, shallow, clamp(shore * 0.85 + (l1 - 0.96) * 0.9, 0.0, 1.0)) * uTint;\n" +
        " vec3 n = normalize(vec3((l1 - 0.96) * 2.1 + (l2 - 0.96) * 1.3, 1.0,\n" +
        "                         (l2 - 0.96) * 2.1 - (l1 - 0.96) * 1.15));\n" +
        " vec3 vdir = normalize(uCamPos - vWorld);\n" +
        " float fres = pow(clamp(1.0 - max(dot(n, vdir), 0.0), 0.0, 1.0), 3.0);\n" +
        " col = mix(col, uSkyHor, fres * 0.30);\n" +
        " vec3 hv = normalize(normalize(uSunDir) + vdir);\n" +
        " float glitter = pow(max(dot(n, hv), 0.0), 90.0) * (0.35 + l2 * 0.4);\n" +
        " col += uSunColor * glitter * 0.55;\n" +
        " float foamLine = sin(uTime * 1.35 - d * 0.85) * 0.6;\n" +
        " float foam = (1.0 - smoothstep(0.0, 1.7, abs(d - foamLine))) * (0.30 + 0.45 * l2)\n" +
        "            + (1.0 - smoothstep(0.0, 1.4, abs(d - 3.6 - foamLine))) * 0.20 * l1;\n" +
        " foam *= smoothstep(-2.5, -0.5, d) * (1.0 - smoothstep(4.5, 7.0, d)); // espuma so na beira\n" +
        " col = mix(col, vec3(0.97, 0.99, 1.0) * uTint, clamp(foam, 0.0, 1.0) * 0.75);\n" +
        " float ripple = smoothstep(0.90, 1.0, sin((vWorld.x + vWorld.z) * 4.1 + uTime * 10.0)\n" +
        "              * sin((vWorld.x - vWorld.z) * 3.7 - uTime * 8.0)) * uRain;\n" +
        " col += vec3(0.75, 0.85, 1.0) * ripple * 0.12;\n" +
        " float alpha = mix(0.55, 0.93, smoothstep(0.0, 18.0, d));\n" +
        " alpha = max(alpha, clamp(foam, 0.0, 1.0) * 0.95);\n" +
        " float dist = length(uCamPos - vWorld);\n" +
        " float fog = 1.0 - exp(-uFogDensity * uFogDensity * dist * dist);\n" +
        " col = mix(col, uFogColor, clamp(fog, 0.0, 1.0));\n" +
        " float vig = 1.0 - 0.12 * smoothstep(0.55, 1.45, length(vClip * vec2(0.85, 1.0)));\n" +
        " gl_FragColor = vec4(col * vig, alpha); }\n";

    private int compile(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src); GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) Log.e("Naufraga", "shader: " + GLES20.glGetShaderInfoLog(s));
        return s;
    }
    private int program(String vs, String fs) {
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, compile(GLES20.GL_VERTEX_SHADER, vs));
        GLES20.glAttachShader(p, compile(GLES20.GL_FRAGMENT_SHADER, fs));
        GLES20.glLinkProgram(p);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) Log.e("Naufraga", "programa: " + GLES20.glGetProgramInfoLog(p));
        return p;
    }

    // ---------- atlas de texturas procedural (sem arquivos binários) ----------
    // Um atlas só (512x512, ou 256 no nível baixo): 16 tiles de 128px (ou 64px).
    // Cada tile é um padrão em tons de cinza ao redor de ~0.9 que multiplica a
    // cor do vértice/tint — assim a paleta do jogo continua mandando e a textura
    // entra como detalhe de superfície. Ruído determinístico e "tileável"
    // (o padrão casa nas bordas, então pode repetir sem emenda).
    private final float[] texTmp = new float[2]; // {brilho, alpha}

    private static float hashf(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 1442695041;
        h = (h ^ (h >> 13)) * 1274126177;
        h ^= h >> 16;
        return (h & 0xffff) / 65535f;
    }
    /** Ruído de valor tileável: grade com período inteiro, interpolação suave. */
    private static float vnoise(float u, float v, int period, int seed) {
        float x = u * period, y = v * period;
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        float fx = x - ix, fy = y - iy;
        fx = fx * fx * (3f - 2f * fx); fy = fy * fy * (3f - 2f * fy);
        int x0 = ((ix % period) + period) % period, x1 = (x0 + 1) % period;
        int y0 = ((iy % period) + period) % period, y1 = (y0 + 1) % period;
        float a = hashf(x0, y0, seed), b = hashf(x1, y0, seed);
        float c = hashf(x0, y1, seed), d = hashf(x1, y1, seed);
        return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
    }
    private static float fbm(float u, float v, int period, int seed) {
        return vnoise(u, v, period, seed) * 0.55f
             + vnoise(u, v, period * 2, seed + 7) * 0.30f
             + vnoise(u, v, period * 4, seed + 13) * 0.15f;
    }
    private static float clampf(float x, float a, float b) { return Math.max(a, Math.min(b, x)); }
    private static float smooth(float a, float b, float x) {
        float t = clampf((x - a) / (b - a), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    /** Brilho/alpha de um pixel do tile em (u,v) 0..1. Resultado em texTmp. */
    private void tilePixel(int tile, float u, float v, int px, int py) {
        float s = 0.95f, a = 1f;
        switch (tile) {
            case TILE_SAND: { // areia: grão fino e quente, sem listra nem ponto escuro
                float grain = hashf(px, py, 31);
                s = 0.945f + fbm(u, v, 6, 3) * 0.045f + (grain - 0.5f) * 0.035f;
                break; }
            case TILE_GRASS: { // grama: manchas suaves, sem risquinho contrastante
                float blade = vnoise(u, v * 0.35f, 18, 5);
                s = 0.915f + fbm(u, v, 5, 9) * 0.06f + blade * 0.025f;
                break; }
            case TILE_BARK: { // casca: anéis do tronco + rachaduras
                float ring = (float) Math.sin((v * 7f + fbm(u, v, 4, 11) * 0.7f) * 6.283f);
                float crack = vnoise(u * 0.25f, v, 28, 17);
                s = 0.935f + ring * 0.014f + (crack - 0.5f) * 0.035f;
                break; }
            case TILE_LEAF: { // folha: nervura central + veias diagonais
                float vein = Math.abs(((u + v) * 5f) % 1f - 0.5f);
                float vein2 = Math.abs(((u - v) * 5f + 1f) % 1f - 0.5f);
                s = 0.93f + fbm(u, v, 6, 19) * 0.05f
                  - smooth(0.10f, 0.0f, Math.min(vein, vein2)) * 0.035f
                  - smooth(0.045f, 0.0f, Math.abs(u - 0.5f)) * 0.045f;
                break; }
            case TILE_ROCK: { // pedra: camadas + trincas
                float strata = (float) Math.sin((v * 5f + fbm(u, v, 4, 23) * 1.1f) * 6.283f);
                s = 0.92f + strata * 0.02f + (fbm(u, v, 8, 29) - 0.5f) * 0.07f;
                break; }
            case TILE_WOOD: { // madeira: tábuas com veio
                float plank = (v * 3f) % 1f;
                float grain = (float) Math.sin((u * 22f + fbm(u, v, 5, 37) * 3f) * 6.283f);
                s = 0.93f + grain * 0.025f + (fbm(u, v, 6, 41) - 0.5f) * 0.06f
                  - smooth(0.05f, 0.0f, Math.min(plank, 1f - plank)) * 0.09f;
                break; }
            case TILE_THATCH: { // palha do telhado: fios descendo em fileiras
                float strand = vnoise(u, v * 0.22f, 44, 43);
                float row = (v * 4f) % 1f;
                s = 0.915f + strand * 0.06f - smooth(0.16f, 0.0f, row) * 0.05f;
                break; }
            case TILE_FABRIC: { // tecido: trama xadrez fininha + listras suaves
                float weave = (float) (Math.sin(u * 201f) * Math.sin(v * 201f));
                float stripe = (float) Math.sin(v * 18.85f);
                s = 0.955f + weave * 0.015f + stripe * 0.015f + (fbm(u, v, 4, 47) - 0.5f) * 0.03f;
                break; }
            case TILE_WATER: { // brilho da água (2 camadas rolando no shader)
                float n = fbm(u, v, 7, 53);
                s = 0.93f + n * 0.06f + smooth(0.78f, 0.95f, n) * 0.01f; // centro ~0.96 no shader
                break; }
            case TILE_BLOB: case TILE_SOFT: { // sombra suave / brilho: gradiente radial
                float dx = u - 0.5f, dy = v - 0.5f;
                float r = (float) Math.sqrt(dx * dx + dy * dy) * 2f;
                s = 1f; a = 1f - smooth(0.25f, 1.0f, r);
                a *= a;
                break; }
            case TILE_SAIL: { // vela: lona com costuras e remendo
                float weave = (float) (Math.sin(u * 151f) * Math.sin(v * 151f));
                float seam = Math.min(Math.abs(u - 0.33f), Math.abs(u - 0.66f));
                s = 0.96f + weave * 0.012f - smooth(0.012f, 0.0f, seam) * 0.07f
                  + (fbm(u, v, 4, 59) - 0.5f) * 0.035f;
                if (u > 0.58f && u < 0.82f && v > 0.55f && v < 0.80f) s *= 0.96f; // remendo
                break; }
            case TILE_DIRT: { // terra: torrões e pedrinhas
                float n = fbm(u, v, 9, 61);
                s = 0.905f + n * 0.08f;
                if (hashf(px / 2, py / 2, 67) > 0.93f) s *= 1.03f;
                break; }
            case TILE_CRYSTAL: { // cristal: facetas triangulares
                float cell = hashf((int) (u * 5f), (int) (v * 5f), 71);
                float diag = Math.abs(((u + v) * 5f) % 1f - 0.5f);
                s = 0.91f + cell * 0.07f - smooth(0.06f, 0.0f, diag) * 0.05f
                  + smooth(0.30f, 0.5f, diag) * 0.02f;
                break; }
            case TILE_STONE: { // pedra do farol: blocos com junta
                float row = (float) Math.floor(v * 4f);
                float off = (row % 2f) * 0.25f;
                float bx = ((u + off) * 2f) % 1f, by = (v * 4f) % 1f;
                float mortar = Math.min(Math.min(bx, 1f - bx) * 2f, Math.min(by, 1f - by) * 4f);
                s = 0.94f + (fbm(u, v, 7, 73) - 0.5f) * 0.06f
                  - smooth(0.07f, 0.0f, mortar) * 0.12f;
                break; }
            default: // TILE_PLAIN: pele/rosto — praticamente liso
                s = 0.985f + fbm(u, v, 5, 79) * 0.015f;
                break;
        }
        texTmp[0] = clampf(s, 0.82f, 1.0f); // multiplicador cinza suave, nunca escurece forte
        texTmp[1] = clampf(a, 0f, 1f);
    }

    private void buildAtlas(int size) {
        if (texId != 0) {
            int[] old = {texId};
            GLES20.glDeleteTextures(1, old, 0);
            texId = 0;
        }
        int tilePx = size / 4;
        ByteBuffer buf = ByteBuffer.allocateDirect(size * size * 4).order(ByteOrder.nativeOrder());
        for (int y = 0; y < size; y++) {
            int tileRow = y / tilePx;
            float v = (y % tilePx + 0.5f) / tilePx;
            for (int x = 0; x < size; x++) {
                int tile = tileRow * 4 + x / tilePx;
                float u = (x % tilePx + 0.5f) / tilePx;
                tilePixel(tile, u, v, x % tilePx, y % tilePx);
                int g = (int) (texTmp[0] * 255f);
                int al = (int) (texTmp[1] * 255f);
                buf.put((byte) g); buf.put((byte) g); buf.put((byte) g); buf.put((byte) al);
            }
        }
        buf.position(0);
        int[] ids = new int[1];
        GLES20.glGenTextures(1, ids, 0);
        texId = ids[0]; texSize = size;
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        // LINEAR_MIPMAP_NEAREST: um nível de mip por vez (sem misturar dois
        // níveis, que nos mips profundos já trazem cor do tile vizinho do
        // atlas); o respiro de 0.045 no atlasUV cobre o resto do vazamento.
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER,
                GLES20.GL_LINEAR_MIPMAP_NEAREST);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, size, size, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf);
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
        // Anisotropia leve se o aparelho suportar (chão de longe mais nítido)
        try {
            String ext = GLES20.glGetString(GLES20.GL_EXTENSIONS);
            if (ext != null && ext.contains("GL_EXT_texture_filter_anisotropic")) {
                GLES20.glTexParameterf(GLES20.GL_TEXTURE_2D, 0x84FE, 2f); // aniso 2: 4 puxava amostra do tile vizinho no chão rasante
            }
        } catch (Exception e) { /* sem anisotropia, segue o jogo */ }
    }

    // ---------- qualidade / resolução dinâmica ----------
    /**
     * Níveis: baixa = 60% da resolução, atlas 256, menos detalhe/partículas;
     * média = 80%, atlas 512; alta = 100% nativo e tudo no máximo.
     * Automática: mede o FPS (média móvel); abaixo de 45 sustentado desce um
     * nível, acima de 57 sustentado sobe — com espera entre trocas pra não
     * ficar oscilando. O HUD continua sempre na resolução nativa.
     */
    private void updateQuality(float rawDt) {
        int setting = Math.max(0, Math.min(3, game.qualidade));
        if (setting != lastSetting) {
            lastSetting = setting;
            lowT = highT = 0f;
            if (setting == 3) autoLevel = eff; // automático continua de onde está
        }
        if (setting == 3 && rawDt > 0.001f && rawDt < 0.20f
                && (game.state == Game.PLAY || game.state == Game.MENU)) {
            float fps = Math.min(120f, 1f / rawDt);
            fpsEma += (fps - fpsEma) * Math.min(1f, rawDt * 1.5f);
            if (coolT > 0f) coolT -= rawDt;
            lowT = fpsEma < 45f ? lowT + rawDt : Math.max(0f, lowT - rawDt * 2f);
            highT = fpsEma > 57f ? highT + rawDt : Math.max(0f, highT - rawDt * 2f);
            if (coolT <= 0f && lowT > 2.5f && autoLevel > 0) {
                autoLevel--; lowT = 0f; coolT = 3f;
            } else if (coolT <= 0f && highT > 4f && autoLevel < 2) {
                autoLevel++; highT = 0f; coolT = 3f;
            }
        }
        eff = setting == 3 ? autoLevel : setting;
        game.qualidadeEfetiva = eff;
        float scale = eff == 0 ? 0.6f : eff == 1 ? 0.8f : 1.0f;
        if (scale != lastScale) {
            lastScale = scale;
            if (scaleListener != null) scaleListener.onRenderScale(scale);
        }
        int wantTex = eff == 0 ? 256 : 512;
        if (texId != 0 && wantTex != texSize) buildAtlas(wantTex);
    }

    @Override public void onSurfaceCreated(GL10 gl, EGLConfig cfg) {
        prog = program(VS, FS);
        aPos = GLES20.glGetAttribLocation(prog, "aPos");
        aNor = GLES20.glGetAttribLocation(prog, "aNor");
        aCol = GLES20.glGetAttribLocation(prog, "aCol");
        aUv = GLES20.glGetAttribLocation(prog, "aUv");
        aTile = GLES20.glGetAttribLocation(prog, "aTile");
        uMVP = GLES20.glGetUniformLocation(prog, "uMVP");
        uModel = GLES20.glGetUniformLocation(prog, "uModel");
        uLightDir = GLES20.glGetUniformLocation(prog, "uLightDir");
        uTex = GLES20.glGetUniformLocation(prog, "uTex");
        uSunColor = GLES20.glGetUniformLocation(prog, "uSunColor");
        uSkyAmb = GLES20.glGetUniformLocation(prog, "uSkyAmb");
        uGroundAmb = GLES20.glGetUniformLocation(prog, "uGroundAmb");
        uSpec = GLES20.glGetUniformLocation(prog, "uSpec");
        uTileOv = GLES20.glGetUniformLocation(prog, "uTileOv");
        uUnlit = GLES20.glGetUniformLocation(prog, "uUnlit");
        uTimeU = GLES20.glGetUniformLocation(prog, "uTime");
        uDusk = GLES20.glGetUniformLocation(prog, "uDusk");
        uNight = GLES20.glGetUniformLocation(prog, "uNight");
        uSkyHor = GLES20.glGetUniformLocation(prog, "uSkyHor");
        uSkyZen = GLES20.glGetUniformLocation(prog, "uSkyZen");
        uFogColor = GLES20.glGetUniformLocation(prog, "uFogColor");
        uFogDensity = GLES20.glGetUniformLocation(prog, "uFogDensity");
        uCamPos = GLES20.glGetUniformLocation(prog, "uCamPos");
        uFirePos = GLES20.glGetUniformLocation(prog, "uFirePos");
        uFireI = GLES20.glGetUniformLocation(prog, "uFireI");
        uAlpha = GLES20.glGetUniformLocation(prog, "uAlpha");
        uTint = GLES20.glGetUniformLocation(prog, "uTint");

        progWater = program(VS_W, FS_W);
        wPos = GLES20.glGetAttribLocation(progWater, "aPos");
        wMVP = GLES20.glGetUniformLocation(progWater, "uMVP");
        wTime = GLES20.glGetUniformLocation(progWater, "uTime");
        wCamPos = GLES20.glGetUniformLocation(progWater, "uCamPos");
        wFogColor = GLES20.glGetUniformLocation(progWater, "uFogColor");
        wFogDensity = GLES20.glGetUniformLocation(progWater, "uFogDensity");
        wSunDir = GLES20.glGetUniformLocation(progWater, "uSunDir");
        wTint = GLES20.glGetUniformLocation(progWater, "uTint");
        wTex = GLES20.glGetUniformLocation(progWater, "uTex");
        wSunColor = GLES20.glGetUniformLocation(progWater, "uSunColor");
        wSkyHor = GLES20.glGetUniformLocation(progWater, "uSkyHor");
        wRain = GLES20.glGetUniformLocation(progWater, "uRain");
        wAmp = GLES20.glGetUniformLocation(progWater, "uAmp");

        eff = game.qualidade == 3 ? autoLevel : Math.max(0, Math.min(2, game.qualidade));
        game.qualidadeEfetiva = eff;
        lastScale = -1f; // força pedir a escala de resolução de novo
        buildAtlas(eff == 0 ? 256 : 512);
        terrain = buildTerrain();
        palmMeshes = buildPalmMeshes();
        rocksMeshes = buildRocks();
        detailChunks = buildDetail();
        waterMeshes = new Mesh[]{buildWater(16f), buildWater(11f), buildWater(8f)};
        cube = buildCube();
        sphere = buildSphere(16, 12); // esfera mais lisa (personagem ganha muito)
        sphereLow = buildSphere(10, 8); // nuvens/animais/sol: longe, não precisa
        cone = buildCone();
        starMesh = buildStars();
        disc = buildDisc();
        skyDome = buildSkyDome();
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        lastNs = System.nanoTime();
    }

    @Override public void onSurfaceChanged(GL10 gl, int w, int h) {
        width = w; height = h;
        GLES20.glViewport(0, 0, w, h);
        Matrix.perspectiveM(proj, 0, 62f, (float) w / Math.max(1, h), 0.1f, 420f);
    }

    // ---------- geometria estática ----------
    private Mesh buildTerrain() {
        Builder b = new Builder();
        // Grade mais fina (2,5m): ~30,5 mil vértices, dentro do limite de
        // índices de 16 bits (65.535). Cor por vértice = transição suave.
        float x0 = -72, x1 = 96, z0 = -238, z1 = 48, step = 2.5f;
        int nx = (int) ((x1 - x0) / step), nz = (int) ((z1 - z0) / step);
        Random r = new Random(3);
        float[][] noise = new float[nx + 1][nz + 1];
        for (int i = 0; i <= nx; i++) for (int j = 0; j <= nz; j++) noise[i][j] = r.nextFloat() * 0.08f;
        for (int i = 0; i < nx; i++) for (int j = 0; j < nz; j++) {
            float xa = x0 + i * step, xb = xa + step, za = z0 + j * step, zb = za + step;
            float[] p1 = {xa, Game.terrainHeight(xa, za), za};
            float[] p2 = {xb, Game.terrainHeight(xb, za), za};
            float[] p3 = {xb, Game.terrainHeight(xb, zb), zb};
            float[] p4 = {xa, Game.terrainHeight(xa, zb), zb};
            float hAvg = (p1[1] + p2[1] + p3[1] + p4[1]) / 4f;
            boolean ilha3 = Game.dist((xa + xb) / 2f, (za + zb) / 2f, Game.ISLE3_X, Game.ISLE3_Z) < 26f;
            int tile;
            if (hAvg < -0.15f) tile = TILE_DIRT;
            else if (hAvg < 0.5f) tile = TILE_SAND;
            else if (ilha3 && hAvg >= 3.2f) tile = TILE_STONE;
            else if (hAvg >= 2.8f) tile = TILE_ROCK;
            else if (hAvg < 1.15f && noise[i][j] > 0.055f) tile = TILE_DIRT; // manchas de terra
            else tile = TILE_GRASS;
            b.setTile(tile, 0.22f);
            b.quadCols(p1, p4, p3, p2,
                    terrainColor(p1[1], noise[i][j], xa, za),
                    terrainColor(p4[1], noise[i][j + 1], xa, zb),
                    terrainColor(p3[1], noise[i + 1][j + 1], xb, zb),
                    terrainColor(p2[1], noise[i + 1][j], xb, za));
        }
        return b.build();
    }
    /** Cor do terreno com mistura suave por altura + areia molhada na beira. */
    private float[] terrainColor(float h, float n, float x, float z) {
        boolean ilha3 = Game.dist(x, z, Game.ISLE3_X, Game.ISLE3_Z) < 26f;
        float[] c;
        if (ilha3) {
            c = blendStops(h,
                new float[]{-1.2f, 0.0f, 0.4f, 1.4f, 3.4f, 5.5f},
                new float[][]{{0.45f,0.42f,0.38f},{0.82f,0.70f,0.52f},{0.92f,0.80f,0.60f},
                              {0.45f,0.60f,0.34f},{0.42f,0.40f,0.42f},{0.30f,0.29f,0.33f}});
        } else {
            c = blendStops(h,
                new float[]{-1.2f, 0.0f, 0.4f, 1.05f, 2.3f, 3.8f},
                new float[][]{{0.58f,0.52f,0.38f},{0.88f,0.75f,0.53f},{0.98f,0.87f,0.62f},
                              {0.58f,0.78f,0.36f},{0.30f,0.65f,0.30f},{0.20f,0.53f,0.27f}});
        }
        // faixa de areia molhada escurecida bem na linha d'água
        float wet = 1f - 0.16f * (1f - smooth(0.0f, 0.30f, Math.abs(h - 0.02f)));
        float v = (0.98f + n * 0.5f) * wet;
        c[0] *= v; c[1] *= v; c[2] *= v;
        return c;
    }
    private float[] blendStops(float h, float[] stops, float[][] colors) {
        if (h <= stops[0]) return colors[0].clone();
        for (int i = 1; i < stops.length; i++) {
            if (h <= stops[i]) {
                float t = smooth(stops[i - 1], stops[i], h);
                return new float[]{
                    colors[i - 1][0] + (colors[i][0] - colors[i - 1][0]) * t,
                    colors[i - 1][1] + (colors[i][1] - colors[i - 1][1]) * t,
                    colors[i - 1][2] + (colors[i][2] - colors[i - 1][2]) * t};
            }
        }
        return colors[colors.length - 1].clone();
    }

    /** Uma mesh por palmeira, em coordenadas locais (base na origem) — assim ela pode tombar. */
    private java.util.List<Mesh> buildPalmMeshes() {
        java.util.List<Mesh> out = new ArrayList<Mesh>();
        for (Game.Palm p : game.palms) {
            Builder b = new Builder();
            b.setTile(TILE_BARK, 0.9f);
            float leanX = (float) Math.sin(p.rot) * p.lean, leanZ = (float) Math.cos(p.rot) * p.lean;
            float px = 0, py = 0, pz = 0;
            int segs = 9; // tubo contínuo curvo, sem degrau entre segmentos
            for (int sg = 0; sg < segs; sg++) {
                float t0 = (float) sg / segs, t1 = (float) (sg + 1) / segs;
                float xA = leanX * t0 * t0 * p.h * 0.55f, zA = leanZ * t0 * t0 * p.h * 0.55f, yA = p.h * t0;
                float xB = leanX * t1 * t1 * p.h * 0.55f, zB = leanZ * t1 * t1 * p.h * 0.55f, yB = p.h * t1;
                float rA = 0.27f - t0 * 0.12f + 0.06f * (float) Math.exp(-t0 * 8f);
                float rB = 0.27f - t1 * 0.12f + 0.06f * (float) Math.exp(-t1 * 8f);
                // cor única e quente (antes alternava por segmento: parecia
                // madeira empilhada uma na outra)
                addCylinder(b, xA, yA, zA, rA, xB, yB, zB, rB, 0.60f, 0.43f, 0.27f);
                px = xB; py = yB; pz = zB;
            }
            b.setTile(TILE_LEAF, 0.55f);
            for (int i = 0; i < 8; i++) {
                float a = p.rot + i * 0.785f;
                float dx = (float) Math.cos(a), dz = (float) Math.sin(a);
                float len = 2.5f + (i % 3) * 0.35f;
                float[] base = {px, py + 0.15f, pz};
                float[] mid = {px + dx * len * 0.55f, py + 0.75f, pz + dz * len * 0.55f};
                float[] tip = {px + dx * len, py - 0.55f, pz + dz * len};
                float[] side = {-dz * 0.34f, 0, dx * 0.34f};
                float g = 0.58f + (i % 3) * 0.07f;
                b.triShape(new float[]{base[0] + side[0], base[1], base[2] + side[2]}, mid,
                        new float[]{base[0] - side[0], base[1], base[2] - side[2]}, 0.18f, g, 0.28f);
                b.triShape(new float[]{mid[0] + side[0] * 0.7f, mid[1], mid[2] + side[2] * 0.7f}, tip,
                        new float[]{mid[0] - side[0] * 0.7f, mid[1], mid[2] - side[2] * 0.7f}, 0.21f, g + 0.05f, 0.31f);
            }
            b.setTile(TILE_PLAIN, 0.6f);
            for (int i = 0; i < 3; i++) {
                float a = p.rot + i * 2.1f;
                addSphereAt(b, px + (float) Math.cos(a) * 0.35f, py - 0.15f, pz + (float) Math.sin(a) * 0.35f,
                        0.22f, 0.35f, 0.55f, 0.22f);
            }
            out.add(b.build());
        }
        return out;
    }

    private void drawPalms() {
        if (palmMeshes == null) return;
        float palmCull = eff == 0 ? 125f : eff == 1 ? 160f : 200f;
        for (int i = 0; i < game.palms.size() && i < palmMeshes.size(); i++) {
            Game.Palm p = game.palms.get(i);
            float pdx = p.x - camX, pdz = p.z - camZ;
            if (pdx * pdx + pdz * pdz > palmCull * palmCull) continue;
            float gy = Game.terrainHeight(p.x, p.z);
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, p.x, gy - 0.05f, p.z);
            if (p.estado == 1 || p.estado == 2) {
                // tomba na direção da queda (eixo perpendicular à direção)
                Matrix.rotateM(model, 0, p.fallAngle * 57.2958f, p.fallDz, 0f, -p.fallDx);
            } else if (p.shake > 0) {
                float wob = (float) Math.sin(time * 42f) * p.shake * 0.09f;
                Matrix.rotateM(model, 0, wob * 57.2958f, 1f, 0f, 0.4f);
            }
            if (p.estado == 3) Matrix.scaleM(model, 0, p.sprout, p.sprout, p.sprout);
            drawMesh(palmMeshes.get(i), model);
            // toquinho que fica quando cai
            if (p.estado == 2)
                drawPrimT(cube, p.x, gy + 0.22f, p.z, 0.55f, 0.5f, 0.55f, p.rot, 0, 0.55f, 0.4f, 0.24f, TILE_BARK, 0.05f);
        }
    }

    private void drawDigSpots() {
        for (Game.DigSpot ds : game.digSpots) {
            if (!ds.ativo) continue;
            float y = Game.terrainHeight(ds.x, ds.z);
            float pulse = 1f + (float) Math.sin(time * 3.2f + ds.fase) * 0.08f;
            // montinho de areia mais escura
            drawPrimT(sphere, ds.x, y + 0.05f, ds.z, 1.7f * pulse, 0.42f, 1.7f * pulse, ds.fase, 0, 0.78f, 0.62f, 0.38f, TILE_SAND, 0.12f);
            // X marcado com gravetos
            drawPrimT(cube, ds.x, y + 0.3f, ds.z, 0.14f, 0.1f, 1.25f, ds.fase + 0.78f, 0, 0.45f, 0.3f, 0.16f, TILE_WOOD, 0.04f);
            drawPrimT(cube, ds.x, y + 0.32f, ds.z, 0.14f, 0.1f, 1.25f, ds.fase - 0.78f, 0, 0.45f, 0.3f, 0.16f, TILE_WOOD, 0.04f);
            // brilhinho flutuando
            float bob = (float) Math.sin(time * 2.6f + ds.fase) * 0.14f;
            drawPrim(sphere, ds.x, y + 0.85f + bob, ds.z, 0.22f, 0.22f, 0.22f, 0, 0, 1.3f, 1.15f, 0.55f);
        }
    }

    private void drawDrops() {
        for (Game.Drop d : game.drops) {
            float y = Math.max(Game.terrainHeight(d.x, d.z), -0.1f);
            float pop = 0.4f + 0.6f * d.pop;
            float bob = (float) Math.sin(time * 3f + d.fase) * 0.05f;
            if (d.tipo == 1) { // tronco
                drawPrimT(cube, d.x, y + 0.24f + bob, d.z, 0.42f * pop, 0.42f * pop, 1.25f * pop, d.fase, 0, 0.55f, 0.38f, 0.2f, TILE_BARK, 0.05f);
                float fx = (float) Math.sin(d.fase), fz = (float) Math.cos(d.fase);
                drawPrimT(sphere, d.x + fx * 0.62f, y + 0.24f + bob, d.z + fz * 0.62f, 0.4f * pop, 0.4f * pop, 0.18f, d.fase, 0, 0.85f, 0.68f, 0.45f, TILE_WOOD, 0.04f);
                drawPrimT(sphere, d.x - fx * 0.62f, y + 0.24f + bob, d.z - fz * 0.62f, 0.4f * pop, 0.4f * pop, 0.18f, d.fase, 0, 0.85f, 0.68f, 0.45f, TILE_WOOD, 0.04f);
            } else { // coco
                drawPrim(sphere, d.x, y + 0.3f + bob, d.z, 0.58f * pop, 0.58f * pop, 0.58f * pop, d.fase, 0, 0.4f, 0.62f, 0.25f);
                drawPrim(sphere, d.x, y + 0.54f + bob, d.z, 0.2f, 0.18f, 0.2f, 0, 0, 0.25f, 0.4f, 0.18f);
            }
        }
    }

    private void addCylinder(Builder b, float x1, float y1, float z1, float r1,
                             float x2, float y2, float z2, float r2, float cr, float cg, float cb) {
        // Normais radiais suaves + UV ao redor/ao longo: o tronco lê como
        // uma peça só, sem faceta nem emenda entre os anéis da curva.
        int sides = 9;
        float vA = y1 * 0.55f, vB = y2 * 0.55f;
        for (int i = 0; i < sides; i++) {
            float a1 = i * 6.283f / sides, a2 = (i + 1) * 6.283f / sides;
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float c2 = (float) Math.cos(a2), s2 = (float) Math.sin(a2);
            float u1 = i * 2f / sides, u2 = (i + 1) * 2f / sides;
            b.vertUV(x1 + c1 * r1, y1, z1 + s1 * r1, c1, 0.12f, s1, cr, cg, cb, u1, vA, b.tile);
            b.vertUV(x1 + c2 * r1, y1, z1 + s2 * r1, c2, 0.12f, s2, cr, cg, cb, u2, vA, b.tile);
            b.vertUV(x2 + c2 * r2, y2, z2 + s2 * r2, c2, 0.12f, s2, cr, cg, cb, u2, vB, b.tile);
            b.vertUV(x2 + c1 * r2, y2, z2 + s1 * r2, c1, 0.12f, s1, cr, cg, cb, u1, vB, b.tile);
            b.tri(0, 1, 2); b.tri(0, 2, 3); b.base += 4;
        }
    }

    private void addSphereAt(Builder b, float cx, float cy, float cz, float r, float cr, float cg, float cb) {
        int lat = 6, lon = 8;
        for (int i = 0; i < lat; i++) {
            float t1 = (float) Math.PI * i / lat, t2 = (float) Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                float a1 = 6.283f * j / lon, a2 = 6.283f * (j + 1) / lon;
                float[] p1 = sph(cx, cy, cz, r, t1, a1), p2 = sph(cx, cy, cz, r, t1, a2);
                float[] p3 = sph(cx, cy, cz, r, t2, a2), p4 = sph(cx, cy, cz, r, t2, a1);
                b.quad(p1, p2, p3, p4, cr, cg, cb);
            }
        }
    }
    private float[] sph(float cx, float cy, float cz, float r, float t, float a) {
        return new float[]{cx + r * (float) (Math.sin(t) * Math.cos(a)), cy + r * (float) Math.cos(t),
                cz + r * (float) (Math.sin(t) * Math.sin(a))};
    }

    private java.util.List<Mesh> buildRocks() {
        java.util.List<Mesh> out = new ArrayList<Mesh>();
        Builder b = new Builder();
        b.setTile(TILE_ROCK, 0.35f);
        Random r = new Random(11);
        for (Game.Rock rk : game.rocks) {
            float gy = Math.max(Game.terrainHeight(rk.x, rk.z), -0.7f);
            float g = 0.50f + r.nextFloat() * 0.16f;
            // pedra = esfera achatada e irregular (2 esferas)
            addSphereAt(b, rk.x, gy + rk.s * 0.32f, rk.z, rk.s, g, g, g * 1.04f);
            addSphereAt(b, rk.x + rk.s * 0.55f, gy + rk.s * 0.2f, rk.z + rk.s * 0.3f, rk.s * 0.6f, g * 0.9f, g * 0.9f, g * 0.94f);
            if (b.base > 18000) { out.add(b.build()); b = new Builder(); b.setTile(TILE_ROCK, 0.35f); }
        }
        // Círculos de pedras das fogueiras
        addFireRing(b, game.fireX, game.fireZ);
        addFireRing(b, game.signalX, game.signalZ);
        out.add(b.build());
        return out;
    }
    private void addFireRing(Builder b, float cx, float cz) {
        float gy = Game.terrainHeight(cx, cz);
        for (int i = 0; i < 9; i++) {
            float a = i * 0.698f;
            addSphereAt(b, cx + (float) Math.cos(a) * 1.05f, gy + 0.18f, cz + (float) Math.sin(a) * 1.05f,
                    0.3f, 0.45f, 0.45f, 0.48f);
        }
    }

    /** Detalhe do chão em 3 chunks (1 por ilha): grama, flores, pedrinhas e
        conchinhas. Ordem aleatória de propósito: desenhar só uma fração dos
        índices (qualidade baixa/média) espalha a redução pelo chunk inteiro,
        e chunk longe da câmera nem é desenhado. */
    private Mesh[] buildDetail() {
        Mesh[] out = new Mesh[3];
        float[][] centers = {{0f, 0f, 24f}, {0f, Game.ISLE2_Z, 17f}, {Game.ISLE3_X, Game.ISLE3_Z, 20f}};
        int[] attempts = {950, 650, 650};
        for (int isl = 0; isl < 3; isl++) {
            Builder b = new Builder();
            Random r = new Random(23 + isl * 101);
            for (int i = 0; i < attempts[isl]; i++) {
                float a = r.nextFloat() * 6.283f;
                float d = (float) Math.sqrt(r.nextFloat()) * centers[isl][2];
                float x = centers[isl][0] + (float) Math.cos(a) * d;
                float z = centers[isl][1] + (float) Math.sin(a) * d;
                float h = Game.terrainHeight(x, z);
                float pick = r.nextFloat();
                if (pick < 0.70f) { // tufo de grama
                    if (h < 0.45f) continue;
                    float sz = 0.35f + r.nextFloat() * 0.45f;
                    float g = 0.58f + r.nextFloat() * 0.24f;
                    float rot = r.nextFloat() * 6.283f;
                    b.setTile(TILE_LEAF, 0.8f);
                    for (int k = 0; k < 2; k++) {
                        float dx = (float) Math.cos(rot + k * 1.57f) * sz * 0.5f;
                        float dz = (float) Math.sin(rot + k * 1.57f) * sz * 0.5f;
                        b.triShape(new float[]{x - dx, h, z - dz}, new float[]{x, h + sz, z},
                                new float[]{x + dx, h, z + dz}, 0.24f, g, 0.30f);
                    }
                } else if (pick < 0.80f) { // florzinha (vermelha na ilha 3)
                    if (h < 0.6f) continue;
                    float sz = 0.4f + r.nextFloat() * 0.3f;
                    b.setTile(TILE_LEAF, 0.8f);
                    b.triShape(new float[]{x - 0.05f, h, z}, new float[]{x, h + sz, z},
                            new float[]{x + 0.05f, h, z}, 0.24f, 0.62f, 0.30f);
                    b.setTile(TILE_PLAIN, 0.8f);
                    boolean ilha3 = isl == 2;
                    addSphereLow(b, x, h + sz, z, 0.13f, 0.11f, 0.13f,
                            0.95f, ilha3 ? 0.22f : 0.45f + r.nextFloat() * 0.3f,
                            ilha3 ? 0.25f : 0.6f);
                } else if (pick < 0.91f) { // pedrinha
                    if (h < 0.08f) continue;
                    float sz = 0.14f + r.nextFloat() * 0.22f;
                    float g = 0.45f + r.nextFloat() * 0.25f;
                    b.setTile(TILE_ROCK, 0.7f);
                    addSphereLow(b, x, h + sz * 0.4f, z, sz, sz * 0.65f, sz * 0.85f, g, g, g * 1.05f);
                } else { // conchinha na areia
                    if (h < 0.02f || h > 0.55f) continue;
                    b.setTile(TILE_PLAIN, 1.2f); // conchinha lisa
                    float tone = r.nextFloat();
                    addSphereLow(b, x, h + 0.05f, z, 0.17f, 0.08f, 0.14f,
                            0.96f, 0.78f + tone * 0.14f, 0.72f + tone * 0.2f);
                }
            }
            out[isl] = b.build();
        }
        return out;
    }
    /** Esfera baratinha (4x6) pra detalhe pequeno, com escala por eixo. */
    private void addSphereLow(Builder b, float cx, float cy, float cz,
                              float rx, float ry, float rz, float cr, float cg, float cb) {
        int lat = 4, lon = 6;
        for (int i = 0; i < lat; i++) {
            float t1 = (float) Math.PI * i / lat, t2 = (float) Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                float a1 = 6.283f * j / lon, a2 = 6.283f * (j + 1) / lon;
                float[] p1 = sphS(cx, cy, cz, rx, ry, rz, t1, a1);
                float[] p2 = sphS(cx, cy, cz, rx, ry, rz, t1, a2);
                float[] p3 = sphS(cx, cy, cz, rx, ry, rz, t2, a2);
                float[] p4 = sphS(cx, cy, cz, rx, ry, rz, t2, a1);
                b.quad(p1, p2, p3, p4, cr, cg, cb);
            }
        }
    }
    private float[] sphS(float cx, float cy, float cz, float rx, float ry, float rz, float t, float a) {
        return new float[]{cx + rx * (float) (Math.sin(t) * Math.cos(a)), cy + ry * (float) Math.cos(t),
                cz + rz * (float) (Math.sin(t) * Math.sin(a))};
    }

    private Mesh buildWater(float step) {
        Builder b = new Builder();
        b.setTile(TILE_WATER, 0.05f);
        float x0 = -210, x1 = 230, z0 = -360, z1 = 150;
        for (float x = x0; x < x1; x += step) for (float z = z0; z < z1; z += step) {
            b.quad(new float[]{x, 0, z}, new float[]{x, 0, z + step},
                    new float[]{x + step, 0, z + step}, new float[]{x + step, 0, z}, 1, 1, 1);
        }
        return b.build();
    }

    private Mesh buildCube() {
        Builder b = new Builder();
        b.setTile(TILE_PLAIN, 2.2f);
        float[][][] faces = {
            {{-0.5f,-0.5f,0.5f},{0.5f,-0.5f,0.5f},{0.5f,0.5f,0.5f},{-0.5f,0.5f,0.5f}},
            {{0.5f,-0.5f,-0.5f},{-0.5f,-0.5f,-0.5f},{-0.5f,0.5f,-0.5f},{0.5f,0.5f,-0.5f}},
            {{-0.5f,-0.5f,-0.5f},{-0.5f,-0.5f,0.5f},{-0.5f,0.5f,0.5f},{-0.5f,0.5f,-0.5f}},
            {{0.5f,-0.5f,0.5f},{0.5f,-0.5f,-0.5f},{0.5f,0.5f,-0.5f},{0.5f,0.5f,0.5f}},
            {{-0.5f,0.5f,0.5f},{0.5f,0.5f,0.5f},{0.5f,0.5f,-0.5f},{-0.5f,0.5f,-0.5f}},
            {{-0.5f,-0.5f,-0.5f},{0.5f,-0.5f,-0.5f},{0.5f,-0.5f,0.5f},{-0.5f,-0.5f,0.5f}},
        };
        for (float[][] f : faces) b.quad(f[0], f[1], f[2], f[3], 1, 1, 1);
        return b.build();
    }

    private Mesh buildSphere(int lon, int lat) {
        Builder b = new Builder();
        b.setTile(TILE_PLAIN, 3f);
        for (int i = 0; i < lat; i++) {
            float t1 = (float) Math.PI * i / lat, t2 = (float) Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                float a1 = 6.283f * j / lon, a2 = 6.283f * (j + 1) / lon;
                b.quad(sph(0, 0, 0, 0.5f, t1, a1), sph(0, 0, 0, 0.5f, t1, a2),
                        sph(0, 0, 0, 0.5f, t2, a2), sph(0, 0, 0, 0.5f, t2, a1), 1, 1, 1);
            }
        }
        return b.build();
    }

    private Mesh buildCone() {
        Builder b = new Builder();
        b.setTile(TILE_PLAIN, 2f);
        int sides = 14;
        for (int i = 0; i < sides; i++) {
            float a1 = i * 6.283f / sides, a2 = (i + 1) * 6.283f / sides;
            b.triShape(new float[]{(float) Math.cos(a1) * 0.5f, -0.5f, (float) Math.sin(a1) * 0.5f},
                    new float[]{0, 0.5f, 0},
                    new float[]{(float) Math.cos(a2) * 0.5f, -0.5f, (float) Math.sin(a2) * 0.5f}, 1, 1, 1);
        }
        return b.build();
    }

    /** Disco unitário (raio 0,5) com UV radial — sombra blob e brilhos. */
    private Mesh buildDisc() {
        Builder b = new Builder();
        int sides = 36;
        b.vertUV(0, 0, 0, 0, 1, 0, 1, 1, 1, 0.5f, 0.5f, TILE_BLOB);
        for (int i = 0; i <= sides; i++) {
            float a = i * 6.283f / sides;
            float cx = (float) Math.cos(a), cz = (float) Math.sin(a);
            b.vertUV(cx * 0.5f, 0, cz * 0.5f, 0, 1, 0, 1, 1, 1,
                    0.5f + cx * 0.5f, 0.5f + cz * 0.5f, TILE_BLOB);
        }
        for (int i = 0; i < sides; i++) {
            b.idx.add((short) 0); b.idx.add((short) (i + 2)); b.idx.add((short) (i + 1));
        }
        b.base = sides + 2;
        return b.build();
    }

    /** Cúpula do céu: cor do vértice = fator do gradiente (0 horizonte, 1 topo). */
    private Mesh buildSkyDome() {
        Builder b = new Builder();
        b.setTile(TILE_PLAIN, 0.01f);
        int lat = 10, lon = 20;
        float rad = 380f;
        for (int i = 0; i < lat; i++) {
            float t1 = (float) Math.PI * i / lat, t2 = (float) Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                float a1 = 6.283f * j / lon, a2 = 6.283f * (j + 1) / lon;
                float[][] pts = {sph(0, 0, 0, rad, t1, a1), sph(0, 0, 0, rad, t1, a2),
                                 sph(0, 0, 0, rad, t2, a2), sph(0, 0, 0, rad, t2, a1)};
                float[] n = Builder.normal(pts[0], pts[1], pts[2]);
                for (float[] pt : pts) {
                    float t = clampf(pt[1] / (rad * 0.55f), 0f, 1f);
                    b.vert(pt[0], pt[1], pt[2], n[0], n[1], n[2], t, t, t);
                }
                b.tri(0, 1, 2); b.tri(0, 2, 3); b.base += 4;
            }
        }
        return b.build();
    }

    // ---------- desenho ----------
    private float sunX, sunY, sunZ, ambient;
    private float[] sky = new float[3], fog = new float[3], tint = new float[3];
    // Cores de luz do dia (v1.6): sol quente, ambiente hemisférico, céu em gradiente
    private final float[] sunCol = new float[3], skyAmb = new float[3], gndAmb = new float[3],
            zenith = new float[3];
    private float dayF = 1f, duskF = 0f, nightF = 0f;

    private void computeDay() {
        float t = game.dayTime; // 0 amanhecer, 0.25 meio-dia, 0.5 entardecer, 0.75 meia-noite
        float ang = t * 6.283f;
        sunX = (float) Math.cos(ang) * 0.8f;
        sunY = (float) Math.sin(ang);
        sunZ = 0.35f;
        float day = clamp01(sunY * 1.6f + 0.25f);
        float dusk = clamp01(1f - Math.abs(sunY) * 3.2f);
        // céu: noite -> dia, com toque laranja no entardecer
        sky[0] = lerp(0.07f, 0.36f, day) + dusk * 0.62f;
        sky[1] = lerp(0.12f, 0.66f, day) + dusk * 0.26f;
        sky[2] = lerp(0.27f, 0.92f, day) - dusk * 0.1f;
        fog[0] = lerp(0.09f, 0.62f, day) + dusk * 0.3f;
        fog[1] = lerp(0.14f, 0.78f, day) + dusk * 0.12f;
        fog[2] = lerp(0.30f, 0.9f, day);
        tint[0] = lerp(0.55f, 1f, day) + dusk * 0.12f;
        tint[1] = lerp(0.62f, 1f, day);
        tint[2] = lerp(0.85f, 1f, day);
        ambient = lerp(0.55f, 0.58f, day);
        dayF = day; duskF = dusk; nightF = 1f - day;
        // topo do céu (gradiente) e horizonte (= cor da neblina, casam no longe)
        zenith[0] = lerp(0.04f, 0.15f, day) + dusk * 0.18f;
        zenith[1] = lerp(0.08f, 0.44f, day) + dusk * 0.05f;
        zenith[2] = lerp(0.24f, 0.88f, day) - dusk * 0.12f;
        // sol: branco quente de dia, laranja no entardecer, luar azul à noite
        float warm = clamp01(sunY * 2.4f);
        float sunI = 0.12f + 1.02f * clamp01(sunY * 2.0f + 0.18f);
        sunCol[0] = lerp(1.25f, 1.06f, warm) * sunI;
        sunCol[1] = lerp(0.52f, 0.98f, warm) * sunI;
        sunCol[2] = lerp(0.24f, 0.87f, warm) * sunI;
        float moonF = clamp01((-sunY - 0.02f) * 4f);
        // luar azul-prateado forte o bastante pra enxergar a ilha à noite
        sunCol[0] = lerp(sunCol[0], 0.34f, moonF);
        sunCol[1] = lerp(sunCol[1], 0.42f, moonF);
        sunCol[2] = lerp(sunCol[2], 0.62f, moonF);
        // ambiente hemisférico: céu por cima, areia rebatendo por baixo
        skyAmb[0] = lerp(0.20f, 0.44f, day) + dusk * 0.10f;
        skyAmb[1] = lerp(0.26f, 0.57f, day) + dusk * 0.03f;
        skyAmb[2] = lerp(0.42f, 0.68f, day);
        float gndI = 0.30f + 0.70f * day;
        gndAmb[0] = lerp(0.16f, 0.40f, day) * gndI + 0.03f;
        gndAmb[1] = lerp(0.18f, 0.35f, day) * gndI + 0.03f;
        gndAmb[2] = lerp(0.26f, 0.23f, day) * gndI + 0.03f;
        float storm = game.chuva; // chuva/tempestade escurece tudo
        float dim = 1f - storm * 0.45f;
        sky[0] = sky[0] * dim + storm * 0.16f; sky[1] = sky[1] * dim + storm * 0.18f;
        sky[2] = sky[2] * dim + storm * 0.20f;
        fog[0] = fog[0] * dim + storm * 0.22f; fog[1] = fog[1] * dim + storm * 0.24f;
        fog[2] = fog[2] * dim + storm * 0.26f;
        tint[0] *= (1f - storm * 0.28f); tint[1] *= (1f - storm * 0.24f); tint[2] *= (1f - storm * 0.12f);
        ambient *= (1f - storm * 0.25f);
        float sunDim = 1f - storm * 0.58f;
        sunCol[0] *= sunDim; sunCol[1] *= sunDim; sunCol[2] *= sunDim;
        zenith[0] = zenith[0] * dim + storm * 0.14f;
        zenith[1] = zenith[1] * dim + storm * 0.16f;
        zenith[2] = zenith[2] * dim + storm * 0.19f;
        float ambDim = 1f - storm * 0.30f;
        skyAmb[0] *= ambDim; skyAmb[1] *= ambDim; skyAmb[2] *= ambDim;
        gndAmb[0] *= ambDim; gndAmb[1] *= ambDim; gndAmb[2] *= ambDim;
        if (game.relampagoT > 0) { // clarão do relâmpago
            float fl = Math.min(1f, game.relampagoT / 0.16f) * 0.85f;
            sky[0] += fl; sky[1] += fl; sky[2] += fl;
            zenith[0] += fl; zenith[1] += fl; zenith[2] += fl;
            fog[0] += fl * 0.8f; fog[1] += fl * 0.8f; fog[2] += fl * 0.85f;
            skyAmb[0] += fl * 0.8f; skyAmb[1] += fl * 0.8f; skyAmb[2] += fl * 0.9f;
            tint[0] += fl * 0.7f; tint[1] += fl * 0.7f; tint[2] += fl * 0.8f;
        }
    }
    private float clamp01(float v) { return Math.max(0, Math.min(1, v)); }
    private float lerp(float a, float b, float t) { return a + (b - a) * t; }

    private float camX, camY, camZ;
    private float smTx = 0f, smTy = 3f, smTz = 0f, smYaw = 0f; private boolean camInit = false;

    @Override public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        float rawDt = (now - lastNs) / 1e9f;
        float dt = rawDt;
        if (Float.isNaN(dt) || dt <= 0f) dt = 0.016f;
        if (dt > 0.05f) dt = 0.05f;
        lastNs = now;
        time += dt;
        // Frame inteiro sob o mesmo lock do toque (HudView): sem isso a UI
        // modifica particles/drops/palms enquanto o GL itera -> crash.
        synchronized (game) {
        updateQuality(rawDt); // nível efetivo antes do update (tetos de partículas)
        game.update(dt);
        computeDay();

        // Câmera atrás do jogador (ou órbita lenta no menu)
        float tx, ty, tz, yaw, pitch, dist;
        if (game.state == Game.MENU && game.menuScreen == 2) {
            // Prévia da personagem: câmera perto, girando de leve na praia
            tx = -4.5f; ty = Game.terrainHeight(-4.5f, 14f) + 1.35f; tz = 14f;
            yaw = (float) Math.PI + (float) Math.sin(time * 0.45f) * 0.55f; pitch = 0.16f; dist = 5.6f;
        } else if (game.state == Game.MENU) {
            tx = 0; ty = 3f; tz = 0; yaw = time * 0.07f; pitch = 0.5f; dist = 34f;
        } else {
            tx = game.px; ty = game.py + 1.7f; tz = game.pz;
            yaw = game.camYaw; pitch = game.camPitch; dist = game.inBoat ? 15f : 11.5f;
        }
        if (!camInit || game.state == Game.MENU) { smTx = tx; smTy = ty; smTz = tz; smYaw = yaw; camInit = true; }
        float k = Math.min(1f, dt * 5.5f);
        smTx += (tx - smTx) * k; smTy += (ty - smTy) * k; smTz += (tz - smTz) * k;
        float dyaw = yaw - smYaw;
        while (dyaw > Math.PI) dyaw -= 6.283f;
        while (dyaw < -Math.PI) dyaw += 6.283f;
        smYaw += dyaw * Math.min(1f, dt * 9f);
        tx = smTx; ty = smTy; tz = smTz; yaw = smYaw;
        float fx = (float) Math.sin(yaw), fz = (float) -Math.cos(yaw);
        camX = tx - fx * dist * (float) Math.cos(pitch);
        camZ = tz - fz * dist * (float) Math.cos(pitch);
        camY = ty + dist * (float) Math.sin(pitch);
        if (game.shakeT > 0) {
            float sh = game.shakeT * 0.55f;
            camX += (float) Math.sin(time * 71f) * sh;
            camY += (float) Math.cos(time * 83f) * sh * 0.7f;
        }
        float minY = Game.terrainHeight(camX, camZ) + 1.2f;
        if (camY < minY) camY = minY;
        if (camY < 1.4f) camY = 1.4f;
        Matrix.setLookAtM(view, 0, camX, camY, camZ, tx, ty, tz, 0, 1, 0);
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0);

        GLES20.glClearColor(sky[0], sky[1], sky[2], 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);

        GLES20.glUseProgram(prog);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId);
        GLES20.glUniform1i(uTex, 0);
        // à noite a luz vem da lua (lado oposto do sol), não do sol enterrado
        float moonMix = clamp01((-sunY + 0.05f) * 3f);
        GLES20.glUniform3f(uLightDir,
                lerp(sunX, -sunX, moonMix),
                Math.max(0.12f, lerp(sunY, Math.max(-sunY, 0.45f), moonMix)),
                lerp(sunZ, -0.55f, moonMix));
        GLES20.glUniform3f(uSunColor, sunCol[0], sunCol[1], sunCol[2]);
        GLES20.glUniform3f(uSkyAmb, skyAmb[0], skyAmb[1], skyAmb[2]);
        GLES20.glUniform3f(uGroundAmb, gndAmb[0], gndAmb[1], gndAmb[2]);
        GLES20.glUniform3f(uSkyHor, fog[0], fog[1], fog[2]);
        GLES20.glUniform3f(uSkyZen, zenith[0], zenith[1], zenith[2]);
        GLES20.glUniform1f(uDusk, duskF * (1f - game.chuva * 0.8f));
        GLES20.glUniform1f(uNight, nightF);
        GLES20.glUniform1f(uTimeU, time);
        GLES20.glUniform1f(uSpec, 0.06f);
        GLES20.glUniform1f(uTileOv, -1f);
        GLES20.glUniform1f(uUnlit, 0f);
        GLES20.glUniform3f(uFogColor, fog[0], fog[1], fog[2]);
        GLES20.glUniform1f(uFogDensity, 0.0042f + game.chuva * 0.006f);
        GLES20.glUniform3f(uCamPos, camX, camY, camZ);
        GLES20.glUniform3f(uTint, tint[0], tint[1], tint[2]);
        GLES20.glUniform1f(uAlpha, 1f);
        // Luz da fogueira mais próxima / sinal
        float fireI = 0f; float fxp = game.fireX, fyp = Game.terrainHeight(game.fireX, game.fireZ) + 1f, fzp = game.fireZ;
        float night = 1f - clamp01(sunY * 1.6f + 0.25f);
        if (game.fogueiraPronta) fireI = 0.55f + night * 1.5f + (float) Math.sin(time * 11f) * 0.12f;
        if (game.sinalAceso && game.pz < -80) {
            fxp = game.signalX; fzp = game.signalZ; fyp = Game.terrainHeight(fxp, fzp) + 1.4f;
            fireI = 0.8f + night * 1.8f;
        }
        if (game.tochaAcesa && night > 0.25f) { // tocha na mão ilumina ao redor
            fxp = game.px; fyp = game.py + 1.8f; fzp = game.pz;
            fireI = Math.max(fireI, 1.5f + (float) Math.sin(time * 12f) * 0.2f);
        }
        GLES20.glUniform3f(uFirePos, fxp, fyp, fzp);
        GLES20.glUniform1f(uFireI, fireI);

        // Céu em gradiente primeiro (sem escrever profundidade)
        GLES20.glDepthMask(false);
        GLES20.glUniform1f(uUnlit, 1f);
        GLES20.glUniform3f(uTint, 1f, 1f, 1f);
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, camX, 0, camZ);
        drawMesh(skyDome, model);
        GLES20.glDepthMask(true);
        GLES20.glUniform1f(uUnlit, 0f);
        GLES20.glUniform3f(uTint, tint[0], tint[1], tint[2]);

        GLES20.glUniform1f(uSpec, 0.30f); // areia molhada ganha brilho (máscara no shader)
        drawMesh(terrain, identity());
        GLES20.glUniform1f(uSpec, 0.06f);
        drawPalms();
        for (Mesh m : rocksMeshes) {
            float ddx = m.cx - camX, ddz = m.cz - camZ;
            float lim = 190f + m.rad;
            if (ddx * ddx + ddz * ddz < lim * lim) drawMesh(m, identity());
        }
        GLES20.glDisable(GLES20.GL_CULL_FACE);
        drawBlobShadows();
        if (detailChunks != null) {
            float frac = eff == 0 ? 0.35f : eff == 1 ? 0.65f : 1f;
            float cull = eff == 0 ? 80f : eff == 1 ? 125f : 175f;
            for (Mesh m : detailChunks) {
                float ddx = m.cx - camX, ddz = m.cz - camZ;
                float lim = cull + m.rad;
                if (ddx * ddx + ddz * ddz < lim * lim)
                    drawMeshCount(m, identity(), (int) (m.count * frac));
            }
        }
        drawSunMoonClouds();
        drawItems();
        drawDigSpots();
        drawDrops();
        drawShelter();
        drawAnimals();
        drawFootprints();
        drawCanoe();
        drawFires();
        drawPlayer(); // no menu ela aparece na praia; na criação, em prévia
        drawParticles();

        // Água transparente por último
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);
        GLES20.glUseProgram(progWater);
        GLES20.glUniform1i(wTex, 0);
        Matrix.setIdentityM(model, 0);
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(wMVP, 1, false, mvp, 0);
        GLES20.glUniform1f(wTime, time);
        GLES20.glUniform3f(wCamPos, camX, camY, camZ);
        GLES20.glUniform3f(wFogColor, fog[0], fog[1], fog[2]);
        GLES20.glUniform1f(wFogDensity, 0.0042f + game.chuva * 0.006f);
        GLES20.glUniform3f(wSunDir, lerp(sunX, -sunX, moonMix),
                Math.max(0.10f, lerp(sunY, Math.max(-sunY, 0.45f), moonMix)),
                lerp(sunZ, -0.55f, moonMix));
        GLES20.glUniform3f(wTint, tint[0], tint[1], tint[2]);
        GLES20.glUniform3f(wSunColor, sunCol[0], sunCol[1], sunCol[2]);
        GLES20.glUniform3f(wSkyHor, fog[0], fog[1], fog[2]);
        GLES20.glUniform1f(wRain, game.chuva);
        GLES20.glUniform1f(wAmp, 1f + game.chuva * 1.6f);
        Mesh water = waterMeshes[eff];
        water.vb.position(0);
        GLES20.glEnableVertexAttribArray(wPos);
        GLES20.glVertexAttribPointer(wPos, 3, GLES20.GL_FLOAT, false, 48, water.vb);
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, water.count, GLES20.GL_UNSIGNED_SHORT, water.ib);
        GLES20.glDisableVertexAttribArray(wPos);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
        } // synchronized (game)
    }

    private float[] identity() { Matrix.setIdentityM(model, 0); return model; }

    private void bindMesh(Mesh m, float[] modelM) {
        Matrix.multiplyMM(mvp, 0, vp, 0, modelM, 0);
        GLES20.glUniformMatrix4fv(uMVP, 1, false, mvp, 0);
        GLES20.glUniformMatrix4fv(uModel, 1, false, modelM, 0);
        m.vb.position(0);
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 48, m.vb);
        m.vb.position(3);
        GLES20.glEnableVertexAttribArray(aNor);
        GLES20.glVertexAttribPointer(aNor, 3, GLES20.GL_FLOAT, false, 48, m.vb);
        m.vb.position(6);
        GLES20.glEnableVertexAttribArray(aCol);
        GLES20.glVertexAttribPointer(aCol, 3, GLES20.GL_FLOAT, false, 48, m.vb);
        m.vb.position(9);
        GLES20.glEnableVertexAttribArray(aUv);
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 48, m.vb);
        m.vb.position(11);
        GLES20.glEnableVertexAttribArray(aTile);
        GLES20.glVertexAttribPointer(aTile, 1, GLES20.GL_FLOAT, false, 48, m.vb);
    }
    private void unbindMesh() {
        GLES20.glDisableVertexAttribArray(aPos);
        GLES20.glDisableVertexAttribArray(aNor);
        GLES20.glDisableVertexAttribArray(aCol);
        GLES20.glDisableVertexAttribArray(aUv);
        GLES20.glDisableVertexAttribArray(aTile);
    }
    private void drawMesh(Mesh m, float[] modelM) {
        if (m == null || prog == 0) return;
        bindMesh(m, modelM);
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, m.count, GLES20.GL_UNSIGNED_SHORT, m.ib);
        unbindMesh();
    }
    private void drawMeshCount(Mesh m, float[] modelM, int count) {
        if (m == null || prog == 0) return;
        bindMesh(m, modelM);
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, Math.min(count, m.count),
                GLES20.GL_UNSIGNED_SHORT, m.ib);
        unbindMesh();
    }

    private Mesh buildStars() {
        Builder b = new Builder();
        b.setTile(TILE_PLAIN, 1f);
        Random r = new Random(77);
        for (int i = 0; i < 260; i++) {
            float a = r.nextFloat() * 6.283f, el = 0.25f + r.nextFloat() * 1.2f;
            float x = (float) (Math.cos(a) * Math.cos(el)) * 300f;
            float y = (float) Math.sin(el) * 300f;
            float z = (float) (Math.sin(a) * Math.cos(el)) * 300f;
            float s = 0.9f + r.nextFloat() * 1.4f;
            b.triShape(new float[]{x - s, y, z}, new float[]{x, y + s, z}, new float[]{x + s, y, z}, 1f, 1f, 1f);
        }
        return b.build();
    }

    private void drawPrim(Mesh m, float x, float y, float z, float sx, float sy, float sz,
                          float rotY, float rotX, float r, float g, float b) {
        drawPrimT(m, x, y, z, sx, sy, sz, rotY, rotX, r, g, b, TILE_PLAIN, 0.06f);
    }
    /** Primitivo com tile do atlas e força de brilho próprios (madeira, vela...). */
    private void drawPrimT(Mesh m, float x, float y, float z, float sx, float sy, float sz,
                           float rotY, float rotX, float r, float g, float b, int tile, float spec) {
        // cor via tint temporário: multiplica vértice branco
        GLES20.glUniform3f(uTint, tint[0] * r, tint[1] * g, tint[2] * b);
        GLES20.glUniform1f(uTileOv, tile);
        GLES20.glUniform1f(uSpec, spec);
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, x, y, z);
        if (rotY != 0) Matrix.rotateM(model, 0, rotY * 57.2958f, 0, 1, 0);
        if (rotX != 0) Matrix.rotateM(model, 0, rotX * 57.2958f, 1, 0, 0);
        Matrix.scaleM(model, 0, sx, sy, sz);
        drawMesh(m, model);
        GLES20.glUniform3f(uTint, tint[0], tint[1], tint[2]);
        GLES20.glUniform1f(uTileOv, -1f);
        GLES20.glUniform1f(uSpec, 0.06f);
    }

    // ---------- sombras suaves (blob, sem shadow map) ----------
    private float shadowStrength() {
        return dayF * (1f - game.chuva * 0.78f);
    }
    /** Um disco de sombra: rx/rz são os raios, rotY orienta o eixo longo. */
    private void drawBlob(float x, float y, float z, float rx, float rz, float rotY, float alpha) {
        if (alpha < 0.015f) return;
        GLES20.glUniform1f(uAlpha, alpha);
        GLES20.glUniform3f(uTint, 0.03f, 0.05f, 0.08f);
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, x, y, z);
        if (rotY != 0) Matrix.rotateM(model, 0, rotY * 57.2958f, 0, 1, 0);
        Matrix.scaleM(model, 0, rx * 2f, 1f, rz * 2f);
        drawMesh(disc, model);
    }
    private void drawBlobShadows() {
        float strength = shadowStrength();
        if (strength < 0.04f || disc == null) return;
        float base = 0.36f * strength;
        // direção em que a sombra cai (longe do sol) e quanto ela estica
        float sl = (float) Math.sqrt(sunX * sunX + sunZ * sunZ);
        float dirX = sl > 0.01f ? -sunX / sl : 0f, dirZ = sl > 0.01f ? -sunZ / sl : 1f;
        float elong = 1f + (1f - clamp01(sunY)) * 1.6f;
        float rot = (float) Math.atan2(dirX, dirZ);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);
        GLES20.glUniform1f(uUnlit, 2f);
        GLES20.glUniform1f(uTileOv, TILE_BLOB);
        float dist = eff == 0 ? 48f : eff == 1 ? 75f : 115f;
        int budget = eff == 0 ? 26 : eff == 1 ? 44 : 72;
        int used = 0;
        for (Game.Palm p : game.palms) {
            if (used >= budget) break;
            if (p.estado == 1 || p.estado == 2) continue; // caída: sem copa no alto
            float dx = p.x - camX, dz = p.z - camZ;
            if (dx * dx + dz * dz > dist * dist) continue;
            float sc = p.estado == 3 ? p.sprout : 1f;
            float gy = Math.max(Game.terrainHeight(p.x, p.z), 0.03f);
            float off = p.h * 0.30f * elong * sc;
            drawBlob(p.x + dirX * off, gy + 0.07f, p.z + dirZ * off,
                    1.7f * sc, 2.4f * elong * sc, rot, base * 0.85f);
            used++;
        }
        // cabana e farol
        if (game.cabanaPronta) {
            float gy = Game.terrainHeight(game.cabanaX, game.cabanaZ);
            drawBlob(game.cabanaX + dirX * 0.9f * elong, gy + 0.07f, game.cabanaZ + dirZ * 0.9f * elong,
                    2.7f, 2.5f * elong, rot, base);
        }
        {
            float dx = game.farolX - camX, dz = game.farolZ - camZ;
            if (dx * dx + dz * dz < dist * dist * 2.2f) {
                float gy = Game.terrainHeight(game.farolX, game.farolZ);
                drawBlob(game.farolX + dirX * 1.6f * elong, gy + 0.07f, game.farolZ + dirZ * 1.6f * elong,
                        1.8f, 2.6f * elong, rot, base);
            }
        }
        // canoa sobre a água
        drawBlob(game.boatX + dirX * 0.5f, 0.05f, game.boatZ + dirZ * 0.5f,
                1.15f, 3.0f * (0.7f + 0.3f * elong), game.boatYaw, base * 0.8f);
        // caranguejos
        for (Game.Crab cb : game.crabs) {
            float dx = cb.x - camX, dz = cb.z - camZ;
            if (dx * dx + dz * dz > 40f * 40f) continue;
            float gy = Math.max(Game.terrainHeight(cb.x, cb.z), 0.03f);
            drawBlob(cb.x + dirX * 0.15f, gy + 0.05f, cb.z + dirZ * 0.15f,
                    0.5f, 0.5f * elong, rot, base * 0.9f);
        }
        GLES20.glUniform1f(uTileOv, -1f);
        GLES20.glUniform1f(uUnlit, 0f);
        GLES20.glUniform1f(uAlpha, 1f);
        GLES20.glUniform3f(uTint, tint[0], tint[1], tint[2]);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    /** Halo radial virado pra câmera (disco com alfa que zera na borda),
        blending aditivo: sem quadrado nem silhueta facetada em volta. */
    private void drawGlowDisc(float x, float y, float z, float size,
                              float r, float g, float b, float alpha) {
        if (disc == null || alpha < 0.01f) return;
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE);
        GLES20.glUniform1f(uAlpha, alpha);
        GLES20.glUniform3f(uTint, r, g, b);
        GLES20.glUniform1f(uTileOv, TILE_SOFT);
        float yaw = (float) Math.atan2(camX - x, camZ - z);
        float dx = camX - x, dy = camY - y, dz = camZ - z;
        float pitch = (float) Math.atan2(dy, Math.sqrt(dx * dx + dz * dz));
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, x, y, z);
        Matrix.rotateM(model, 0, yaw * 57.2958f, 0, 1, 0);
        Matrix.rotateM(model, 0, (-1.5708f + pitch) * 57.2958f, 1, 0, 0);
        Matrix.scaleM(model, 0, size, 1f, size);
        drawMesh(disc, model);
        GLES20.glUniform1f(uTileOv, -1f);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
    }

    private void drawSunMoonClouds() {
        float nightF2 = nightF;
        if (nightF2 > 0.35f && starMesh != null) {
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
            GLES20.glDepthMask(false);
            GLES20.glUniform1f(uUnlit, 3f); // estrelas piscando de leve
            GLES20.glUniform1f(uAlpha, (nightF2 - 0.35f) / 0.65f * (1f - game.chuva * 0.9f));
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, camX, 0, camZ);
            GLES20.glUniform3f(uTint, 1.2f, 1.2f, 1.25f);
            drawMesh(starMesh, model);
            GLES20.glUniform3f(uTint, tint[0], tint[1], tint[2]);
            GLES20.glUniform1f(uAlpha, 1f);
            GLES20.glUniform1f(uUnlit, 0f);
            GLES20.glDepthMask(true);
            GLES20.glDisable(GLES20.GL_BLEND);
        }
        // Sol com halo em camadas / lua com brilho
        float sx = camX + sunX * 260f, sy = Math.max(-30f, sunY * 260f), sz = camZ + sunZ * 260f - 120f;
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);
        GLES20.glUniform1f(uUnlit, 2f);
        if (sunY > -0.12f) {
            float glowA = (1f - game.chuva * 0.75f);
            drawGlowDisc(sx, sy + 30f, sz, 150f,
                    1.05f, 0.78f - duskF * 0.28f, 0.50f - duskF * 0.22f, 0.34f * glowA);
            drawGlowDisc(sx, sy + 30f, sz, 74f,
                    1.15f, 0.92f - duskF * 0.32f, 0.62f - duskF * 0.28f, 0.42f * glowA);
            GLES20.glUniform1f(uAlpha, 1f);
            drawPrim(sphere, sx, sy + 30f, sz, 23, 23, 23, 0, 0,
                    1.42f, 1.22f - duskF * 0.38f, 0.82f - duskF * 0.34f);
        } else {
            float mx = camX - sunX * 240f, mz = camZ - 160f;
            drawGlowDisc(mx, 150f, mz, 72f, 0.62f, 0.72f, 1.0f,
                    0.38f * (1f - game.chuva * 0.8f));
            GLES20.glUniform1f(uAlpha, 1f);
            // lua redondinha (esfera lisa) com crateras sutis
            drawPrim(sphere, mx, 150f, mz, 14, 14, 14, 0, 0, 0.98f, 1.0f, 1.08f);
            float fx = camX - mx, fy = camY - 150f, fz = camZ - mz;
            float fl = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
            fx /= fl; fy /= fl; fz /= fl;
            float rx = -fz, rz = fx;
            float rl = (float) Math.sqrt(rx * rx + rz * rz);
            if (rl > 0.001f) { rx /= rl; rz /= rl; }
            float ux = fy * rz, uy = fz * rx - fx * rz, uz = -fy * rx;
            float[][] crateras = {{-2.2f, 1.5f, 2.4f}, {1.9f, -1.2f, 3.0f}, {0.5f, 2.9f, 1.8f}};
            for (float[] cr : crateras) {
                float dep = (float) Math.sqrt(Math.max(49f - cr[0] * cr[0] - cr[1] * cr[1], 1f)) - 0.5f;
                drawPrim(sphere, mx + rx * cr[0] + ux * cr[1] + fx * dep,
                        150f + uy * cr[1] + fy * dep,
                        mz + rz * cr[0] + uz * cr[1] + fz * dep,
                        cr[2], cr[2], cr[2], 0, 0, 0.86f, 0.90f, 1.0f);
            }
        }
        GLES20.glUniform1f(uUnlit, 0f);
        GLES20.glUniform1f(uAlpha, 1f);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
        // Nuvens macias: vários "pompons" translúcidos (quantidade por qualidade)
        int nClouds = eff == 0 ? 5 : eff == 1 ? 7 : 9;
        int puffs = eff == 0 ? 2 : eff == 1 ? 3 : 4;
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);
        GLES20.glUniform1f(uAlpha, 0.80f - game.chuva * 0.12f);
        for (int i = 0; i < nClouds; i++) {
            float cx = ((i * 67f + time * (1.1f + game.vento * 2.2f)) % 340f) - 170f;
            float cz = -40f - i * 22f;
            float cy = 42f + (i % 3) * 7f;
            float sz2 = 9f + (i % 4) * 3f;
            float cl = 1.08f - game.chuva * 0.58f;
            float warm = duskF * 0.35f;
            for (int k = 0; k < puffs; k++) {
                float off = (k - (puffs - 1) / 2f) * sz2 * 0.85f;
                float lift = (float) Math.sin(i * 2.3f + k * 1.7f) * 1.1f + (k % 2) * 1.0f;
                float ps = sz2 * (1.55f - Math.abs(k - (puffs - 1) / 2f) * 0.28f);
                drawPrim(sphereLow, cx + off, cy + lift, cz + (k % 2) * 2.2f,
                        ps * 1.5f, ps * 0.40f, ps * 0.85f, 0, 0,
                        cl + warm, cl + warm * 0.35f, cl + 0.04f - warm * 0.4f);
            }
        }
        GLES20.glUniform1f(uAlpha, 1f);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private void drawItems() {
        for (Game.Item it : game.coconutItems) {
            if (!it.ativo) continue;
            float y = Game.terrainHeight(it.x, it.z);
            float bob = (float) Math.sin(time * 2.4f + it.fase) * 0.07f;
            drawPrim(sphere, it.x, y + 0.3f + bob, it.z, 0.55f, 0.55f, 0.55f, it.fase, 0, 0.4f, 0.62f, 0.25f);
            drawPrim(sphere, it.x, y + 0.52f + bob, it.z, 0.2f, 0.18f, 0.2f, 0, 0, 0.25f, 0.4f, 0.18f);
        }
        for (Game.Item it : game.shells) {
            if (!it.ativo) continue;
            float y = Game.terrainHeight(it.x, it.z);
            float bob = (float) Math.sin(time * 3f + it.fase) * 0.16f;
            float glow = 1.15f + (float) Math.sin(time * 4f + it.fase) * 0.35f;
            drawPrimT(sphere, it.x, y + 0.65f + bob, it.z, 0.85f, 0.5f, 0.85f, time * 1.6f + it.fase, 0,
                    1.1f * glow, 0.8f * glow, 0.95f * glow, TILE_FABRIC, 0.55f);
            drawPrim(cone, it.x, y + 0.95f + bob, it.z, 0.5f, 0.55f, 0.5f, time * 1.6f + it.fase, 0,
                    1.15f * glow, 0.9f * glow, 0.55f * glow);
        }
        for (Game.Item it : game.crystals) {
            if (!it.ativo) continue;
            float y = Game.terrainHeight(it.x, it.z);
            float bob = (float) Math.sin(time * 2.8f + it.fase) * 0.15f;
            float glow = 1.2f + (float) Math.sin(time * 5f + it.fase) * 0.4f;
            drawPrimT(cone, it.x, y + 0.9f + bob, it.z, 0.75f, 1.6f, 0.75f, time * 1.8f + it.fase, 0,
                    0.45f * glow, 0.85f * glow, 1.25f * glow, TILE_CRYSTAL, 0.9f);
            drawPrimT(cone, it.x + 0.4f, y + 0.6f + bob, it.z + 0.2f, 0.45f, 1.0f, 0.45f, -time * 2.2f, 0.3f,
                    0.7f * glow, 0.5f * glow, 1.2f * glow, TILE_CRYSTAL, 0.9f);
        }
        // Marcador do objetivo (feixe de luz suave)
        float[] tgt = objectiveTarget();
        if (tgt != null && game.state == Game.PLAY) {
            float y = Math.max(Game.terrainHeight(tgt[0], tgt[1]), 0f);
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE);
            GLES20.glUniform1f(uAlpha, 0.13f + (float) Math.sin(time * 3f) * 0.04f);
            drawPrim(cube, tgt[0], y + 5f, tgt[1], 0.7f, 10f, 0.7f, time, 0, 1.2f, 1.05f, 0.45f);
            GLES20.glUniform1f(uAlpha, 1f);
            GLES20.glDisable(GLES20.GL_BLEND);
        }
    }

    private float[] objectiveTarget() {
        switch (game.objetivo) {
            case 0:
                for (Game.Item it : game.coconutItems) if (it.ativo) { tgtReuse[0]=it.x; tgtReuse[1]=it.z; return tgtReuse; }
                return null;
            case 1: tgtReuse[0]=game.fireX; tgtReuse[1]=game.fireZ; return tgtReuse;
            case 2: tgtReuse[0]=game.peixeCru>0?game.fireX:0f; tgtReuse[1]=game.peixeCru>0?game.fireZ:-22f; return tgtReuse;
            case 3: case 4: tgtReuse[0]=game.inBoat?0f:game.boatX; tgtReuse[1]=game.inBoat?Game.ISLE2_Z+16f:game.boatZ; return tgtReuse;
            case 5:
                for (Game.Item it : game.shells) if (it.ativo) { tgtReuse[0]=it.x; tgtReuse[1]=it.z; return tgtReuse; }
                return null;
            case 6: tgtReuse[0]=game.signalX; tgtReuse[1]=game.signalZ; return tgtReuse;
            case 7:
                for (Game.Item it : game.crystals) if (it.ativo) { tgtReuse[0]=it.x; tgtReuse[1]=it.z; return tgtReuse; }
                tgtReuse[0]=Game.ISLE3_X; tgtReuse[1]=Game.ISLE3_Z; return tgtReuse;
            case 8: tgtReuse[0]=game.farolX; tgtReuse[1]=game.farolZ; return tgtReuse;
            default: return null;
        }
    }

    private void drawShelter() {
        // Cabana perto da fogueira
        if (game.cabanaPronta) {
            float x = game.cabanaX, z = game.cabanaZ, y = Game.terrainHeight(x, z);
            for (int i = -1; i <= 1; i += 2) {
                drawPrimT(cube, x + i * 1.5f, y + 1.1f, z - 1.3f, 0.24f, 2.2f, 0.24f, 0, 0, 0.5f, 0.36f, 0.2f, TILE_WOOD, 0.04f);
                drawPrimT(cube, x + i * 1.5f, y + 1.1f, z + 1.3f, 0.24f, 2.2f, 0.24f, 0, 0, 0.5f, 0.36f, 0.2f, TILE_WOOD, 0.04f);
                drawPrimT(cube, x + i * 1.62f, y + 1.0f, z, 0.14f, 2.0f, 2.7f, 0, 0, 0.72f, 0.58f, 0.34f, TILE_WOOD, 0.04f);
            }
            drawPrimT(cube, x, y + 1.0f, z - 1.42f, 3.2f, 2.0f, 0.14f, 0, 0, 0.76f, 0.62f, 0.36f, TILE_WOOD, 0.04f);
            // telhado de folhas (duas águas)
            drawPrimT(cube, x - 0.95f, y + 2.55f, z, 2.5f, 0.18f, 3.5f, 0, 0, 0.42f, 0.56f, 0.24f, TILE_THATCH, 0.03f);
            Matrix.setIdentityM(model, 0); // (rotação do telhado via prim abaixo)
            drawPrimT(cube, x + 0.95f, y + 2.55f, z, 2.5f, 0.18f, 3.5f, 0, 0, 0.38f, 0.52f, 0.22f, TILE_THATCH, 0.03f);
            drawPrimT(cube, x, y + 0.35f, z + 0.4f, 1.6f, 0.35f, 1.1f, 0, 0, 0.88f, 0.45f, 0.30f, TILE_FABRIC, 0.02f); // tapete/cama
        } else {
            // marca onde a cabana vai ficar
            float y = Game.terrainHeight(game.cabanaX, game.cabanaZ);
            drawPrim(sphere, game.cabanaX, y + 0.08f, game.cabanaZ, 3.6f, 0.14f, 3.2f, 0, 0, 0.85f, 0.72f, 0.45f);
        }
        // Rede entre palmeiras
        if (game.redePronta) {
            float x = game.redeX, z = game.redeZ, y = Game.terrainHeight(x, z);
            float sway = (float) Math.sin(time * 1.3f) * 0.06f;
            drawPrim(cube, x - 1.6f, y + 1.0f, z, 0.22f, 2.0f, 0.22f, 0, 0.18f, 0.5f, 0.36f, 0.2f);
            drawPrim(cube, x + 1.6f, y + 1.0f, z, 0.22f, 2.0f, 0.22f, 0, -0.18f, 0.5f, 0.36f, 0.2f);
            drawPrimT(cube, x, y + 0.95f + sway, z, 3.0f, 0.14f, 1.15f, 0, sway, 0.95f, 0.55f, 0.30f, TILE_FABRIC, 0.02f);
            drawPrimT(cube, x, y + 1.02f + sway, z, 3.0f, 0.10f, 0.5f, 0, sway, 0.98f, 0.80f, 0.45f, TILE_FABRIC, 0.02f);
        }
        // Farol no topo da ilha 3
        {
            float x = game.farolX, z = game.farolZ, y = Game.terrainHeight(x, z);
            for (int i = 0; i < 4; i++) {
                float r = i % 2 == 0 ? 0.95f : 0.82f;
                drawPrimT(cube, x, y + 0.8f + i * 1.55f, z, 1.7f, 1.55f, 1.7f, i * 0.2f, 0,
                        r, i % 2 == 0 ? 0.92f : 0.30f, i % 2 == 0 ? 0.88f : 0.28f, TILE_STONE, 0.05f);
            }
            drawPrimT(cube, x, y + 7.0f, z, 1.25f, 1.1f, 1.25f, 0, 0, 0.25f, 0.25f, 0.30f, TILE_STONE, 0.08f);
            boolean aceso = game.objetivo >= 9;
            float glow = aceso ? 1.5f : 0.55f + (float) Math.sin(time * 2.5f) * 0.15f;
            drawPrim(sphere, x, y + 7.0f, z, 0.85f, 0.85f, 0.85f, 0, 0, 1.3f * glow, 1.1f * glow, 0.55f * glow);
            drawPrimT(cone, x, y + 7.95f, z, 1.7f, 1.1f, 1.7f, 0, 0, 0.75f, 0.25f, 0.22f, TILE_THATCH, 0.03f);
            if (aceso) { // feixe girando
                float a = time * 0.7f;
                GLES20.glEnable(GLES20.GL_BLEND);
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE);
                GLES20.glUniform1f(uAlpha, 0.11f);
                drawPrim(cube, x + (float) Math.cos(a) * 14f, y + 7.0f, z + (float) Math.sin(a) * 14f,
                        26f, 1.1f, 2.2f, -a, 0, 1.3f, 1.15f, 0.6f);
                GLES20.glUniform1f(uAlpha, 1f);
                GLES20.glDisable(GLES20.GL_BLEND);
            }
        }
    }

    private void drawAnimals() {
        // Caranguejos
        for (Game.Crab cb : game.crabs) {
            float y = Math.max(Game.terrainHeight(cb.x, cb.z), -0.05f);
            float wig = (float) Math.sin(time * 14f + cb.x) * 0.05f;
            drawPrim(sphereLow, cb.x, y + 0.22f, cb.z, 0.62f, 0.36f, 0.5f, cb.dir, 0, 0.92f, 0.38f, 0.22f);
            float fx = (float) Math.sin(cb.dir), fz = (float) Math.cos(cb.dir);
            float rx = fz, rz = -fx;
            drawPrim(sphereLow, cb.x + fx * 0.34f + rx * 0.34f, y + 0.28f + wig, cb.z + fz * 0.34f + rz * 0.34f,
                    0.3f, 0.24f, 0.3f, 0, 0, 0.98f, 0.48f, 0.28f);
            drawPrim(sphereLow, cb.x + fx * 0.34f - rx * 0.34f, y + 0.28f - wig, cb.z + fz * 0.34f - rz * 0.34f,
                    0.3f, 0.24f, 0.3f, 0, 0, 0.98f, 0.48f, 0.28f);
            for (int i = -1; i <= 1; i++) {
                drawPrim(cube, cb.x + rx * 0.42f + fx * i * 0.22f, y + 0.12f, cb.z + rz * 0.42f + fz * i * 0.22f,
                        0.5f, 0.08f, 0.08f, cb.dir + 1.57f, 0.4f, 0.85f, 0.34f, 0.2f);
                drawPrim(cube, cb.x - rx * 0.42f + fx * i * 0.22f, y + 0.12f, cb.z - rz * 0.42f + fz * i * 0.22f,
                        0.5f, 0.08f, 0.08f, cb.dir + 1.57f, -0.4f, 0.85f, 0.34f, 0.2f);
            }
        }
        // Tubarões: barbatana + corpo sob a água
        for (Game.Shark sh : game.sharks) {
            float dir = (float) Math.atan2(sh.cx - sh.x, sh.cz - sh.z);
            float bob = (float) Math.sin(time * 2.2f + sh.ang * 3f) * 0.08f;
            drawPrim(cone, sh.x, 0.42f + bob, sh.z, 0.55f, 1.05f, 0.95f, dir, 0.25f, 0.32f, 0.38f, 0.45f);
            drawPrim(sphereLow, sh.x, -0.25f, sh.z, 1.1f, 0.8f, 3.4f, dir, 0, 0.30f, 0.38f, 0.46f);
            drawPrim(cone, sh.x - (float) Math.sin(dir) * 1.9f, 0.15f, sh.z - (float) Math.cos(dir) * 1.9f,
                    0.9f, 0.8f, 0.5f, dir, 0, 0.32f, 0.38f, 0.45f);
        }
        // Tartaruga nadando perto da praia
        {
            float a = time * 0.11f;
            float x = (float) Math.cos(a) * 30f, z = (float) Math.sin(a) * 30f;
            float dir = a + 1.57f;
            float bob = (float) Math.sin(time * 1.8f) * 0.07f;
            drawPrimT(sphereLow, x, 0.02f + bob, z, 1.5f, 0.55f, 1.9f, -dir, 0, 0.30f, 0.55f, 0.35f, TILE_STONE, 0.35f);
            drawPrim(sphereLow, x + (float) Math.sin(-dir) * 1.15f, 0.22f + bob, z + (float) Math.cos(-dir) * 1.15f,
                    0.5f, 0.45f, 0.5f, 0, 0, 0.45f, 0.68f, 0.42f);
            float flap = (float) Math.sin(time * 3.2f) * 0.35f;
            for (int sg = -1; sg <= 1; sg += 2)
                drawPrim(cube, x + sg * 0.95f, -0.05f + bob, z, 0.85f, 0.12f, 0.45f, -dir, sg * flap,
                        0.38f, 0.62f, 0.40f);
        }
        // Pássaros em círculos
        for (int i = 0; i < 6; i++) {
            float a = time * (0.22f + i * 0.02f) + i * 1.05f;
            float cx = (i % 3 - 1) * 18f, cz = -20f - i * 16f;
            float x = cx + (float) Math.cos(a) * (13f + i * 2f);
            float z = cz + (float) Math.sin(a) * (13f + i * 2f);
            float y = 17f + (i % 3) * 3.5f + (float) Math.sin(time * 1.7f + i) * 0.8f;
            float flap = (float) Math.sin(time * 9f + i * 2f) * 0.65f;
            drawPrim(sphereLow, x, y, z, 0.5f, 0.38f, 0.95f, -a, 0, 0.96f, 0.96f, 0.98f);
            drawPrim(cube, x - 0.85f, y + flap * 0.4f, z, 1.5f, 0.07f, 0.55f, -a, flap, 0.92f, 0.92f, 0.95f);
            drawPrim(cube, x + 0.85f, y + flap * 0.4f, z, 1.5f, 0.07f, 0.55f, -a, -flap, 0.92f, 0.92f, 0.95f);
            drawPrim(cone, x, y, z + 0.62f, 0.22f, 0.4f, 0.22f, 0, 1.57f, 0.98f, 0.62f, 0.2f);
        }
        // Peixe pulando de vez em quando
        {
            float cycle = (time % 9f);
            if (cycle < 1.1f) {
                float t = cycle / 1.1f;
                float x = 16f + (float) Math.sin(time * 0.13f) * 8f, z = -34f;
                float y = (float) Math.sin(t * Math.PI) * 1.7f;
                drawPrim(sphereLow, x, y, z, 0.42f, 0.5f, 1.15f, 0.6f, (t - 0.5f) * 1.6f, 0.55f, 0.8f, 0.95f);
                drawPrim(cone, x, y, z - 0.75f, 0.55f, 0.6f, 0.3f, 0, -1.57f, 0.4f, 0.7f, 0.9f);
            }
        }
    }

    private void drawFootprints() {
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        for (Game.Foot f : game.footprints) {
            float y = Game.terrainHeight(f.x, f.z);
            GLES20.glUniform1f(uAlpha, Math.min(0.4f, f.life / 14f * 0.4f));
            drawPrim(sphere, f.x, y + 0.04f, f.z, 0.34f, 0.06f, 0.52f, f.rot, 0, 0.55f, 0.42f, 0.26f);
        }
        GLES20.glUniform1f(uAlpha, 1f);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private void drawCanoe() {
        float x = game.boatX, z = game.boatZ;
        float y = 0.12f + (float) Math.sin(time * 1.7f + x * 0.2f) * 0.07f;
        float yaw = game.boatYaw;
        float rock = (float) Math.sin(time * 1.4f) * 0.05f;
        // casco
        drawPrimT(cube, x, y + 0.28f, z, 1.25f, 0.55f, 4.6f, yaw, rock, 0.52f, 0.34f, 0.18f, TILE_WOOD, 0.10f);
        drawPrimT(cube, x, y + 0.5f, z, 1.05f, 0.3f, 4.2f, yaw, rock, 0.66f, 0.45f, 0.26f, TILE_WOOD, 0.10f);
        float fx = (float) Math.sin(yaw), fz = (float) Math.cos(yaw);
        drawPrimT(cone, x + fx * 2.55f, y + 0.42f, z + fz * 2.55f, 1.15f, 0.7f, 1.4f, yaw, 1.35f, 0.58f, 0.38f, 0.2f, TILE_WOOD, 0.10f);
        drawPrimT(cone, x - fx * 2.55f, y + 0.42f, z - fz * 2.55f, 1.15f, 0.7f, 1.4f, yaw, -1.35f, 0.58f, 0.38f, 0.2f, TILE_WOOD, 0.10f);
        // banco + vela simples quando consertada
        drawPrimT(cube, x - fx * 0.6f, y + 0.68f, z - fz * 0.6f, 1.0f, 0.14f, 0.5f, yaw, 0, 0.75f, 0.55f, 0.32f, TILE_WOOD, 0.08f);
        if (game.canoaPronta) {
            drawPrimT(cube, x + fx * 0.7f, y + 1.9f, z + fz * 0.7f, 0.12f, 2.6f, 0.12f, yaw, 0, 0.5f, 0.35f, 0.2f, TILE_WOOD, 0.06f);
            drawPrimT(cube, x + fx * 0.15f, y + 2.0f, z + fz * 0.15f, 0.06f, 1.9f, 1.5f, yaw, 0, 0.96f, 0.9f, 0.78f, TILE_SAIL, 0.02f);
        }
    }

    private void drawFireAt(float x, float z, boolean lit, float scale) {
        float y = Game.terrainHeight(x, z);
        // troncos
        for (int i = 0; i < 4; i++) {
            float a = i * 1.57f + 0.4f;
            drawPrimT(cube, x + (float) Math.cos(a) * 0.3f, y + 0.22f, z + (float) Math.sin(a) * 0.3f,
                    0.22f, 0.22f, 1.15f, a, 0.25f, 0.42f, 0.27f, 0.15f, TILE_BARK, 0.03f);
        }
        if (!lit) return;
        float flick = 1f + (float) Math.sin(time * 13f + x) * 0.16f + (float) Math.sin(time * 23f) * 0.08f;
        drawPrim(cone, x, y + 0.85f * scale, z, 1.15f * scale * flick, 1.7f * scale * flick, 1.15f * scale * flick,
                time * 2f, 0, 1.25f, 0.5f, 0.14f);
        drawPrim(cone, x, y + 0.95f * scale, z, 0.7f * scale * flick, 1.25f * scale * flick, 0.7f * scale * flick,
                -time * 2.6f, 0, 1.35f, 0.85f, 0.3f);
        drawPrim(cone, x, y + 0.8f * scale, z, 0.38f * scale, 0.8f * scale * flick, 0.38f * scale,
                time * 3.4f, 0, 1.4f, 1.2f, 0.65f);
    }

    private void drawFires() {
        drawFireAt(game.fireX, game.fireZ, game.fogueiraPronta, 1f);
        drawFireAt(game.signalX, game.signalZ, game.sinalAceso, 1.5f);
        // vara de pesca
        if (game.pescaEstado != 0) {
            float fx = (float) Math.sin(game.facing), fz = (float) Math.cos(game.facing);
            float bend = game.pescaEstado == 2 ? 0.5f : 0.12f;
            drawPrim(cube, game.px + fx * 0.9f, game.py + 1.55f, game.pz + fz * 0.9f,
                    0.07f, 0.07f, 2.4f, game.facing, -0.55f - bend, 0.5f, 0.38f, 0.22f);
            float splash = game.pescaEstado == 2 ? 0.5f + (float) Math.sin(time * 18f) * 0.2f : 0.22f;
            drawPrim(sphere, game.px + fx * 3.4f, 0.08f, game.pz + fz * 3.4f, splash, 0.16f, splash, 0, 0, 0.9f, 0.97f, 1f);
        }
    }

    // ---------- boneca (modelo estilizado com volume, sem palitos) ----------
    private float smSwing = 0f, smLean = 0f, smArmSwing = 0f;
    // cores vêm da criação de personagem (Game.PELES/CABELOS/ROUPAS/FLORES)

    /** Parte no espaço local da boneca: +X direita, +Y cima, +Z frente. */
    private void part(Mesh m, float lx, float ly, float lz, float rotX, float rotZ,
                      float ox, float oy, float oz,
                      float sx, float sy, float sz, float r, float g, float b) {
        partT(m, lx, ly, lz, rotX, rotZ, ox, oy, oz, sx, sy, sz, r, g, b, TILE_PLAIN, 0.10f);
    }
    /** Parte da boneca com tile/brilho próprios (tecido da roupa, brilho do cabelo). */
    private void partT(Mesh m, float lx, float ly, float lz, float rotX, float rotZ,
                       float ox, float oy, float oz,
                       float sx, float sy, float sz, float r, float g, float b, int tile, float spec) {
        GLES20.glUniform3f(uTint, tint[0] * r, tint[1] * g, tint[2] * b);
        GLES20.glUniform1f(uTileOv, tile);
        GLES20.glUniform1f(uSpec, spec);
        Matrix.setIdentityM(localM, 0);
        Matrix.translateM(localM, 0, lx, ly, lz);
        if (rotX != 0) Matrix.rotateM(localM, 0, rotX * 57.2958f, 1, 0, 0);
        if (rotZ != 0) Matrix.rotateM(localM, 0, rotZ * 57.2958f, 0, 0, 1);
        Matrix.translateM(localM, 0, ox, oy, oz);
        Matrix.scaleM(localM, 0, sx, sy, sz);
        Matrix.multiplyMM(model, 0, baseM, 0, localM, 0);
        drawMesh(m, model);
        GLES20.glUniform3f(uTint, tint[0], tint[1], tint[2]);
        GLES20.glUniform1f(uTileOv, -1f);
        GLES20.glUniform1f(uSpec, 0.06f);
    }
    private void part(Mesh m, float lx, float ly, float lz,
                      float sx, float sy, float sz, float r, float g, float b) {
        part(m, lx, ly, lz, 0, 0, 0, 0, 0, sx, sy, sz, r, g, b);
    }
    private void partT(Mesh m, float lx, float ly, float lz,
                       float sx, float sy, float sz, float r, float g, float b, int tile, float spec) {
        partT(m, lx, ly, lz, 0, 0, 0, 0, 0, sx, sy, sz, r, g, b, tile, spec);
    }
    /** Segmento de membro a partir da junta; pitch>0 = pra frente. Retorna junta seguinte em out[3]. */
    private void limb(float jx, float jy, float jz, float pitch, float roll, float len, float thick,
                      float r, float g, float b, float[] out) {
        part(cube, jx, jy, jz, -pitch, roll, 0, -len / 2f, 0, thick, len, thick, r, g, b);
        // esfera na junta pra não abrir buraco ao dobrar
        part(sphere, jx, jy, jz, thick * 1.05f, thick * 1.05f, thick * 1.05f, r, g, b);
        out[0] = jx + (float) Math.sin(roll) * len * 0.9f;
        out[1] = jy - (float) Math.cos(pitch) * len;
        out[2] = jz + (float) Math.sin(pitch) * len;
    }
    private final float[] jnt = new float[3], jnt2 = new float[3];

    private void drawPlayer() {
        boolean preview = game.state == Game.MENU && game.menuScreen == 2;
        boolean menuIdle = game.state == Game.MENU && !preview;
        float x = preview ? -4.5f : (menuIdle ? 0f : game.px);
        float z = preview || menuIdle ? 14f : game.pz;
        float[] peleC = Game.PELES[game.pele];
        float SKIN_R = peleC[0], SKIN_G = peleC[1], SKIN_B = peleC[2];
        float[] cabeloC = Game.CABELOS[game.cabeloCor];
        float HAIR_R = cabeloC[0], HAIR_G = cabeloC[1], HAIR_B = cabeloC[2];
        float[][] roupaC = Game.ROUPAS[game.roupa];
        float[] florC = Game.FLORES[game.flor];
        boolean inBoat = !preview && !menuIdle && game.inBoat;
        float speedF = preview || menuIdle ? 0f : Math.min(1f, game.speedNow / 6f);
        float animP = (preview || menuIdle) ? 0f : game.animTipo != 0 ? Math.min(1f, game.animT / Math.max(0.01f, game.animDur)) : 0f;
        float animSin = (float) Math.sin(animP * Math.PI);
        float crouch = game.animTipo == 2 ? 0.30f * animSin
                : game.animTipo == 3 ? 0.24f * animSin : 0f;
        boolean airborne = !preview && !menuIdle && !inBoat && !game.grounded;
        float bob = inBoat ? 0f
                : Math.abs((float) Math.sin(game.walkCycle)) * 0.07f * speedF
                + (speedF < 0.1f && !airborne ? (float) Math.sin(time * 2.2f) * 0.018f : 0f);
        float y = (preview || menuIdle ? Game.terrainHeight(x, z) : game.py) + bob + (inBoat ? 0.42f : 0f) - crouch;

        // sombra suave blob, esticando conforme o sol baixa
        {
            float strength = shadowStrength();
            float gy = Math.max(Game.terrainHeight(x, z), 0.02f);
            float airH = Math.max(0f, y - gy);
            float sl = (float) Math.sqrt(sunX * sunX + sunZ * sunZ);
            float dirX = sl > 0.01f ? -sunX / sl : 0f, dirZ = sl > 0.01f ? -sunZ / sl : 1f;
            float elong = 1f + (1f - clamp01(sunY)) * 1.3f;
            float fade = 1f / (1f + airH * 0.55f); // pulando, a sombra clareia
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
            GLES20.glDepthMask(false);
            GLES20.glUniform1f(uUnlit, 2f);
            GLES20.glUniform1f(uTileOv, TILE_BLOB);
            drawBlob(x + dirX * (0.35f * elong + airH * 0.3f), gy + 0.06f,
                    z + dirZ * (0.35f * elong + airH * 0.3f),
                    0.62f / fade, 0.72f * elong / fade,
                    (float) Math.atan2(dirX, dirZ),
                    Math.max(0.10f, 0.38f * strength) * fade + nightF * 0.05f);
            GLES20.glUniform1f(uTileOv, -1f);
            GLES20.glUniform1f(uUnlit, 0f);
            GLES20.glUniform1f(uAlpha, 1f);
            GLES20.glUniform3f(uTint, tint[0], tint[1], tint[2]);
            GLES20.glDepthMask(true);
            GLES20.glDisable(GLES20.GL_BLEND);
        }

        // poses suavizadas (sem tranco)
        float swingT = inBoat || airborne ? 0f
                : (float) Math.sin(game.walkCycle) * (0.55f + 0.45f * speedF) * Math.min(1f, game.speedNow / 4f);
        float leanT = inBoat ? 0.08f : (game.correndo ? 0.24f : 0.10f * speedF)
                + (game.animTipo == 2 || game.animTipo == 3 ? 0.38f * animSin : 0f)
                + (game.animTipo == 1 ? 0.22f * animSin : 0f);
        smSwing += (swingT - smSwing) * 0.45f;
        smLean += (leanT - smLean) * 0.18f;
        smArmSwing += ((inBoat ? 0f : -smSwing * 0.8f) - smArmSwing) * 0.45f;
        float swing = smSwing;

        Matrix.setIdentityM(baseM, 0);
        Matrix.translateM(baseM, 0, x, y, z);
        Matrix.rotateM(baseM, 0, (preview ? (float) Math.PI + (float) Math.sin(time * 0.45f) * 0.55f : menuIdle ? (float) Math.PI : game.facing) * 57.2958f, 0, 1, 0);
        Matrix.rotateM(baseM, 0, smLean * 57.2958f, 1, 0, 0);

        float hairSway = (float) Math.sin(game.walkCycle * 0.9f) * 0.10f * speedF
                + (game.correndo ? 0.30f : 0.06f * speedF);
        float skirtSway = (float) Math.sin(game.walkCycle) * 0.13f * speedF;

        // ----- pernas: coxa + canela + pé -----
        if (inBoat) { // sentada remando
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                limb(sgn * 0.16f, 0.52f, 0.05f, 1.25f, 0, 0.42f, 0.20f, SKIN_R, SKIN_G, SKIN_B, jnt);
                limb(jnt[0], jnt[1], jnt[2], 0.25f, 0, 0.40f, 0.155f, SKIN_R, SKIN_G, SKIN_B, jnt2);
                part(cube, jnt2[0], jnt2[1] + 0.03f, jnt2[2] + 0.09f, 0.15f, 0.09f, 0.30f, SKIN_R * 0.92f, SKIN_G * 0.92f, SKIN_B * 0.92f);
            }
        } else {
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                float hip = sgn > 0 ? swing : -swing;
                float knee = airborne ? 0.75f : Math.max(0f, (sgn > 0 ? -swing : swing)) * 0.85f + 0.06f;
                if (airborne && sgn < 0) { hip = -0.35f; knee = 0.35f; }
                limb(sgn * 0.16f, 0.92f, 0f, hip, sgn * 0.03f, 0.46f, 0.215f, SKIN_R, SKIN_G, SKIN_B, jnt);
                limb(jnt[0], jnt[1], jnt[2], hip - knee, sgn * 0.02f, 0.44f, 0.165f, SKIN_R, SKIN_G, SKIN_B, jnt2);
                part(cube, jnt2[0], Math.max(0.05f, jnt2[1]) , jnt2[2] + 0.08f,
                        0.16f, 0.10f, 0.32f, SKIN_R * 0.92f, SKIN_G * 0.92f, SKIN_B * 0.92f);
            }
        }

        // ----- saia com movimento + cinto -----
        float skirtY = inBoat ? 0.62f : 0.98f;
        partT(cone, 0, skirtY, -0.02f, 3.14159f + skirtSway * 0.4f, skirtSway,
                0, 0, 0, 0.88f, 0.52f, 0.88f, roupaC[2][0], roupaC[2][1], roupaC[2][2], TILE_FABRIC, 0.03f);
        partT(cone, 0, skirtY - 0.16f, -0.02f, 3.14159f + skirtSway * 0.55f, skirtSway * 1.3f,
                0, 0, 0, 0.96f, 0.30f, 0.96f, roupaC[3][0], roupaC[3][1], roupaC[3][2], TILE_FABRIC, 0.03f);
        partT(cube, 0, skirtY + 0.24f, 0, 0.60f, 0.16f, 0.42f, 0.98f, 0.72f, 0.25f, TILE_FABRIC, 0.03f); // faixa na cintura

        // ----- torso: blusa com faixa e estampa -----
        float torsoY = inBoat ? 0.92f : 1.28f;
        partT(cube, 0, torsoY, 0, 0.58f, 0.60f, 0.36f, roupaC[0][0], roupaC[0][1], roupaC[0][2], TILE_FABRIC, 0.03f);
        partT(cube, 0, torsoY + 0.20f, 0.01f, 0.60f, 0.20f, 0.38f, roupaC[1][0], roupaC[1][1], roupaC[1][2], TILE_FABRIC, 0.03f); // faixa
        for (int i = -1; i <= 1; i++)
            part(sphere, i * 0.17f, torsoY - 0.10f, 0.19f, 0.09f, 0.09f, 0.05f, 0.98f, 0.85f, 0.45f);
        // colar de conchinhas + pingente
        for (int i = 0; i < 7; i++) {
            float a = -0.9f + i * 0.3f;
            part(sphere, (float) Math.sin(a) * 0.20f, torsoY + 0.33f - (float) Math.cos(a) * 0.10f,
                    0.16f + (float) Math.cos(a) * 0.06f, 0.07f, 0.07f, 0.07f, 0.97f, 0.93f, 0.85f);
        }
        part(sphere, 0, torsoY + 0.16f, 0.24f, 0.13f, 0.16f, 0.07f, 0.99f, 0.80f, 0.72f);

        // ----- braços: ombro + antebraço + mão, com cotovelo -----
        float shY = torsoY + 0.24f;
        float row = inBoat && game.speedNow > 0.6f ? (float) Math.sin(time * 4.2f) : 0f;
        for (int sgn = -1; sgn <= 1; sgn += 2) {
            float shoulder, elbow;
            boolean tool = false;
            boolean torchHand = game.tochaAcesa && sgn > 0 && game.animTipo == 0;
            if (game.animTipo == 1) {           // cortar: sobe e desce com força
                float golpe = (float) Math.sin(animP * Math.PI * 1.15f);
                shoulder = -2.0f * golpe + 0.85f * animSin;
                elbow = 0.55f * (1f - animSin) + 0.15f;
                tool = sgn > 0;
            } else if (game.animTipo == 2) {    // cavar: alterna pra baixo
                float esc = (float) Math.sin(animP * Math.PI * 2f) * sgn;
                shoulder = 0.95f + esc * 0.4f; elbow = 0.35f - esc * 0.2f;
                tool = sgn > 0;
            } else if (game.animTipo == 3) {    // pegar: braço direito até o chão
                shoulder = sgn > 0 ? 1.25f * animSin : -0.3f * animSin;
                elbow = sgn > 0 ? 0.15f : 0.4f;
            } else if (game.animTipo == 4 || game.pescaEstado != 0) { // segurar a vara
                shoulder = sgn > 0 ? 0.85f : 0.65f; elbow = 0.45f;
            } else if (inBoat) {           // remar
                shoulder = 0.55f + row * 0.55f; elbow = 0.5f - row * 0.3f;
            } else if (airborne) {              // pulando: braços abertos pra cima
                shoulder = -1.9f; elbow = 0.35f;
            } else {                            // andar/correr/parada
                shoulder = (sgn > 0 ? smArmSwing : -smArmSwing)
                        + (speedF < 0.1f ? (float) Math.sin(time * 2.2f + sgn) * 0.05f : 0f);
                elbow = 0.35f + speedF * 0.55f;
            }
            float roll = sgn * (airborne ? 0.55f : 0.16f);
            // manga no ombro
            partT(sphere, sgn * 0.35f, shY + 0.02f, 0, 0.27f, 0.27f, 0.27f, roupaC[4][0], roupaC[4][1], roupaC[4][2], TILE_FABRIC, 0.03f);
            limb(sgn * 0.37f, shY, 0f, shoulder, roll, 0.34f, 0.175f, SKIN_R, SKIN_G, SKIN_B, jnt);
            limb(jnt[0], jnt[1], jnt[2], shoulder + elbow, roll * 0.7f, 0.32f, 0.145f, SKIN_R, SKIN_G, SKIN_B, jnt2);
            part(sphere, jnt2[0], jnt2[1], jnt2[2], 0.20f, 0.22f, 0.20f,
                    SKIN_R * 1.05f, SKIN_G * 1.05f, SKIN_B * 1.05f); // mão
            if (torchHand) { // tocha acesa na mão
                part(cube, jnt2[0], jnt2[1] + 0.28f, jnt2[2] + 0.05f, 0.5f, 0.62f, 0.09f, 0.50f, 0.36f, 0.20f);
                float fl = 1f + (float) Math.sin(time * 14f) * 0.18f;
                part(cone, jnt2[0], jnt2[1] + 0.72f, jnt2[2] + 0.05f, 0.34f * fl, 0.62f * fl, 0.34f * fl, 1.3f, 0.55f, 0.16f);
                part(cone, jnt2[0], jnt2[1] + 0.78f, jnt2[2] + 0.05f, 0.19f * fl, 0.42f * fl, 0.19f * fl, 1.4f, 0.95f, 0.45f);
            }
            if (tool) { // machadinha/pá de pedra
                partT(cube, jnt2[0], jnt2[1] + 0.16f, jnt2[2] + 0.10f, -shoulder * 0.6f, 0,
                        0, 0, 0, 0.09f, 0.80f, 0.09f, 0.50f, 0.36f, 0.20f, TILE_WOOD, 0.04f);
                partT(cube, jnt2[0], jnt2[1] + 0.46f, jnt2[2] + 0.30f, -shoulder * 0.6f, 0,
                        0, 0, 0, 0.36f, 0.30f, 0.13f, 0.55f, 0.57f, 0.60f, TILE_ROCK, 0.15f);
            }
        }

        // ----- cabeça com rosto -----
        float headY = torsoY + 0.62f;
        part(cube, 0, headY - 0.30f, 0, 0.20f, 0.22f, 0.20f, SKIN_R, SKIN_G, SKIN_B); // pescoço
        part(sphere, 0, headY, 0, 0.60f, 0.66f, 0.58f, SKIN_R, SKIN_G, SKIN_B);
        part(sphere, 0, headY - 0.16f, 0.10f, 0.44f, 0.36f, 0.42f, SKIN_R, SKIN_G, SKIN_B); // queixo/bochechas
        for (int sgn = -1; sgn <= 1; sgn += 2) {
            part(sphere, sgn * 0.115f, headY + 0.045f, 0.255f, 0.105f, 0.13f, 0.06f, 1f, 1f, 1f); // olho branco
            part(sphere, sgn * 0.115f, headY + 0.04f, 0.29f, 0.055f, 0.075f, 0.04f, 0.10f, 0.06f, 0.05f); // pupila
            part(sphere, sgn * 0.10f, headY + 0.075f, 0.315f, 0.025f, 0.025f, 0.02f, 1f, 1f, 1f); // brilho
            part(cube, sgn * 0.12f, headY + 0.16f, 0.27f, 0, sgn * -0.18f, 0, 0, 0,
                    0.13f, 0.035f, 0.04f, HAIR_R, HAIR_G, HAIR_B); // sobrancelha
            part(sphere, sgn * 0.20f, headY - 0.10f, 0.21f, 0.13f, 0.09f, 0.06f, 0.96f, 0.55f, 0.45f); // bochecha rosada
            part(sphere, sgn * 0.30f, headY - 0.02f, 0, 0.09f, 0.14f, 0.09f, SKIN_R, SKIN_G, SKIN_B); // orelha
        }
        part(sphere, 0, headY - 0.045f, 0.30f, 0.09f, 0.11f, 0.09f, SKIN_R * 0.94f, SKIN_G * 0.94f, SKIN_B * 0.94f); // nariz
        // sorriso (3 pedacinhos em arco)
        part(cube, 0, headY - 0.175f, 0.265f, 0.14f, 0.035f, 0.04f, 0.62f, 0.25f, 0.22f);
        part(cube, -0.085f, headY - 0.15f, 0.25f, 0, 0.5f, 0, 0, 0, 0.08f, 0.035f, 0.04f, 0.62f, 0.25f, 0.22f);
        part(cube, 0.085f, headY - 0.15f, 0.25f, 0, -0.5f, 0, 0, 0, 0.08f, 0.035f, 0.04f, 0.62f, 0.25f, 0.22f);

        // ----- cabelo longo ondulado com balanço -----
        partT(sphere, 0, headY + 0.14f, -0.07f, 0.68f, 0.60f, 0.68f, HAIR_R, HAIR_G, HAIR_B, TILE_PLAIN, 0.35f); // topo
        partT(sphere, 0, headY + 0.24f, 0.13f, 0.60f, 0.34f, 0.44f, HAIR_R, HAIR_G, HAIR_B, TILE_PLAIN, 0.35f); // franja
        if (game.cabeloEstilo == 1) // coque no topo
            partT(sphere, 0, headY + 0.52f, -0.16f, 0.34f, 0.34f, 0.34f, HAIR_R, HAIR_G, HAIR_B, TILE_PLAIN, 0.35f);
        int camadas = game.cabeloEstilo == 0 ? 3 : 1; // longo / coque / curto
        for (int i = 0; i < camadas; i++) { // costas em camadas
            float yy = headY - 0.18f - i * 0.34f;
            float zz = -0.30f - i * 0.07f - hairSway * (0.25f + i * 0.22f);
            partT(sphere, (float) Math.sin(time * 2.6f + i * 1.2f) * 0.03f * (1f + speedF * 2f), yy, zz,
                    0.62f - i * 0.06f, 0.46f, 0.34f, HAIR_R, HAIR_G, HAIR_B, TILE_PLAIN, 0.35f);
        }
        for (int sgn = -1; sgn <= 1; sgn += 2) { // mechas laterais
            float lateral = game.cabeloEstilo == 0 ? 0.62f : 0.34f;
            partT(sphere, sgn * 0.31f, headY - 0.22f, -0.04f - hairSway * 0.15f,
                    0.20f, lateral, 0.30f, HAIR_R, HAIR_G, HAIR_B, TILE_PLAIN, 0.35f);
            if (game.cabeloEstilo == 0)
                partT(sphere, sgn * 0.29f, headY - 0.62f, -0.10f - hairSway * 0.3f,
                        0.17f, 0.44f, 0.24f, HAIR_R, HAIR_G, HAIR_B, TILE_PLAIN, 0.35f);
        }
        // flor no cabelo
        float fx2 = 0.30f, fy2 = headY + 0.26f, fz2 = 0.16f;
        for (int i = 0; i < 5; i++) {
            float a = i * 1.257f;
            part(sphere, fx2 + (float) Math.cos(a) * 0.085f, fy2 + (float) Math.sin(a) * 0.085f, fz2,
                    0.11f, 0.11f, 0.06f, florC[0], florC[1], florC[2]);
        }
        part(sphere, fx2, fy2, fz2 + 0.03f, 0.09f, 0.09f, 0.07f, 1f, 0.85f, 0.35f);
    }

    private void drawParticles() {
        for (Game.Particle p : game.particles) {
            if (p.vy < -10f) continue; // chuva vai no passe translúcido abaixo
            float a = Math.max(0f, p.life / p.maxLife);
            drawPrim(cube, p.x, p.y, p.z, p.size * 2, p.size * 2, p.size * 2, p.life * 6f, p.life * 4f,
                    p.r * (0.5f + a), p.g * (0.5f + a), p.b * (0.5f + a));
        }
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);
        GLES20.glUniform1f(uAlpha, 0.38f);
        for (Game.Particle p : game.particles) {
            if (p.vy >= -10f) continue;
            // gota fina e curta caindo (antes: cubinho girando = risco estranho)
            drawPrim(cube, p.x, p.y, p.z, 0.025f, 0.34f, 0.025f, 0, 0.18f,
                    p.r, p.g, p.b);
        }
        GLES20.glUniform1f(uAlpha, 1f);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
    }
}
