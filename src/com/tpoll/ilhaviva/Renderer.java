package com.tpoll.ilhaviva;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Render 3D estilizado em OpenGL ES 2.0: ilhas, mar animado, palmeiras, ciclo do dia. */
public class Renderer implements GLSurfaceView.Renderer {
    private final Game game;
    private int prog, progWater;
    private int aPos, aNor, aCol, uMVP, uModel, uLightDir, uAmbient, uFogColor, uFogDensity,
            uCamPos, uFirePos, uFireI, uAlpha, uTint;
    private int wPos, wMVP, wTime, wCamPos, wFogColor, wFogDensity, wSunDir, wTint;
    private final float[] proj = new float[16], view = new float[16], vp = new float[16],
            model = new float[16], mvp = new float[16], tmp = new float[16],
            baseM = new float[16], localM = new float[16];
    private final float[] tgtReuse = new float[2];
    private Mesh terrain, grassMesh, water, cube, sphere, cone, starMesh;
    private java.util.List<Mesh> palmMeshes, rocksMeshes; // 1 mesh por palmeira (pra poder cair)
    private long lastNs = 0;
    private float time = 0f;
    private int width = 1, height = 1;

    private static class Mesh {
        FloatBuffer vb; ShortBuffer ib; int count;
        Mesh(float[] verts, short[] idx) {
            vb = ByteBuffer.allocateDirect(verts.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            vb.put(verts); vb.position(0);
            ib = ByteBuffer.allocateDirect(idx.length * 2).order(ByteOrder.nativeOrder()).asShortBuffer();
            ib.put(idx); ib.position(0);
            count = idx.length;
        }
    }

    /** Construtor de geometria: posição(3) normal(3) cor(3). */
    private static class Builder {
        final List<Float> v = new ArrayList<Float>();
        final List<Short> idx = new ArrayList<Short>();
        int base = 0;
        void vert(float x, float y, float z, float nx, float ny, float nz, float r, float g, float b) {
            v.add(x); v.add(y); v.add(z); v.add(nx); v.add(ny); v.add(nz); v.add(r); v.add(g); v.add(b);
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
        "uniform mat4 uMVP; uniform mat4 uModel;\n" +
        "varying vec3 vCol; varying vec3 vNor; varying vec3 vWorld;\n" +
        "void main(){ vec4 w = uModel * vec4(aPos,1.0); vWorld = w.xyz;\n" +
        " vNor = normalize(mat3(uModel) * aNor); vCol = aCol;\n" +
        " gl_Position = uMVP * vec4(aPos,1.0); }\n";
    private static final String FS =
        "precision mediump float;\n" +
        "varying vec3 vCol; varying vec3 vNor; varying vec3 vWorld;\n" +
        "uniform vec3 uLightDir; uniform float uAmbient; uniform vec3 uFogColor; uniform float uFogDensity;\n" +
        "uniform vec3 uCamPos; uniform vec3 uFirePos; uniform float uFireI; uniform float uAlpha; uniform vec3 uTint;\n" +
        "void main(){ vec3 n = normalize(vNor);\n" +
        " float diff = max(dot(n, normalize(uLightDir)), 0.0);\n" +
        " vec3 col = vCol * uTint * (uAmbient + diff * 0.85);\n" +
        " vec3 fd = uFirePos - vWorld; float fd2 = dot(fd, fd);\n" +
        " float fire = uFireI * max(dot(n, normalize(fd)), 0.0) / (1.0 + fd2 * 0.14);\n" +
        " col += vCol * vec3(1.0, 0.55, 0.22) * fire;\n" +
        " float dist = length(uCamPos - vWorld);\n" +
        " float fog = 1.0 - exp(-uFogDensity * uFogDensity * dist * dist);\n" +
        " col = mix(col, uFogColor, clamp(fog, 0.0, 1.0));\n" +
        " gl_FragColor = vec4(col, uAlpha); }\n";
    private static final String VS_W =
        "attribute vec3 aPos;\n" +
        "uniform mat4 uMVP; uniform float uTime;\n" +
        "varying vec3 vWorld;\n" +
        "void main(){ vec3 p = aPos;\n" +
        " p.y += sin(p.x * 0.35 + uTime * 1.6) * 0.09 + cos(p.z * 0.3 + uTime * 1.25) * 0.09;\n" +
        " vWorld = p; gl_Position = uMVP * vec4(p, 1.0); }\n";
    private static final String FS_W =
        "precision mediump float;\n" +
        "varying vec3 vWorld;\n" +
        "uniform float uTime; uniform vec3 uCamPos; uniform vec3 uFogColor; uniform float uFogDensity;\n" +
        "uniform vec3 uSunDir; uniform vec3 uTint;\n" +
        "void main(){\n" +
        " float wave = sin(vWorld.x * 0.9 + uTime * 2.0) * sin(vWorld.z * 0.8 - uTime * 1.6);\n" +
        " float sparkle = smoothstep(0.86, 1.0, wave) * 0.55;\n" +
        " vec3 deep = vec3(0.02, 0.32, 0.52); vec3 shallow = vec3(0.15, 0.72, 0.78);\n" +
        " float shore = 1.0 - smoothstep(12.0, 34.0, min(min(length(vWorld.xz), length(vWorld.xz - vec2(0.0,-130.0))), length(vWorld.xz - vec2(58.0,-198.0))));\n" +
        " vec3 col = mix(deep, shallow, shore * 0.75 + wave * 0.08) * uTint;\n" +
        " col += vec3(1.0, 0.97, 0.88) * sparkle * max(uSunDir.y, 0.0);\n" +
        " float dist = length(uCamPos - vWorld);\n" +
        " float fog = 1.0 - exp(-uFogDensity * uFogDensity * dist * dist);\n" +
        " col = mix(col, uFogColor, clamp(fog, 0.0, 1.0));\n" +
        " gl_FragColor = vec4(col, 0.86); }\n";

    private int compile(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src); GLES20.glCompileShader(s);
        return s;
    }
    private int program(String vs, String fs) {
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, compile(GLES20.GL_VERTEX_SHADER, vs));
        GLES20.glAttachShader(p, compile(GLES20.GL_FRAGMENT_SHADER, fs));
        GLES20.glLinkProgram(p);
        return p;
    }

    @Override public void onSurfaceCreated(GL10 gl, EGLConfig cfg) {
        prog = program(VS, FS);
        aPos = GLES20.glGetAttribLocation(prog, "aPos");
        aNor = GLES20.glGetAttribLocation(prog, "aNor");
        aCol = GLES20.glGetAttribLocation(prog, "aCol");
        uMVP = GLES20.glGetUniformLocation(prog, "uMVP");
        uModel = GLES20.glGetUniformLocation(prog, "uModel");
        uLightDir = GLES20.glGetUniformLocation(prog, "uLightDir");
        uAmbient = GLES20.glGetUniformLocation(prog, "uAmbient");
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

        terrain = buildTerrain();
        palmMeshes = buildPalmMeshes();
        rocksMeshes = buildRocks();
        grassMesh = buildGrass();
        water = buildWater();
        cube = buildCube();
        sphere = buildSphere(10, 8);
        cone = buildCone();
        starMesh = buildStars();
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
        float x0 = -72, x1 = 96, z0 = -238, z1 = 48, step = 3f;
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
            float h = (p1[1] + p3[1]) / 2f;
            float[] c = terrainColor(h, noise[i][j], (xa+xb)/2f, (za+zb)/2f);
            b.quad(p1, p4, p3, p2, c[0], c[1], c[2]);
        }
        return b.build();
    }
    private float[] terrainColor(float h, float n, float x, float z) {
        float d3 = Game.dist(x, z, Game.ISLE3_X, Game.ISLE3_Z);
        if (d3 < 26f) { // ilha do farol: pedra escura e flores vermelhas no alto
            if (h < -0.5f) return new float[]{0.42f + n, 0.38f + n, 0.34f};
            if (h < 0.35f) return new float[]{0.82f, 0.70f + n, 0.52f};
            if (h < 1.4f) return new float[]{0.38f + n, 0.52f, 0.30f};
            if (h < 3.4f) return new float[]{0.34f, 0.32f + n, 0.34f};
            return new float[]{0.24f, 0.22f + n, 0.26f};
        }
        if (h < -0.5f) return new float[]{0.55f + n, 0.48f + n, 0.32f};
        if (h < 0.35f) return new float[]{0.93f, 0.82f + n, 0.58f};
        if (h < 1.1f) return new float[]{0.55f + n, 0.72f, 0.34f};
        if (h < 2.6f) return new float[]{0.24f, 0.58f + n, 0.28f};
        return new float[]{0.16f, 0.46f + n, 0.24f};
    }

    /** Uma mesh por palmeira, em coordenadas locais (base na origem) — assim ela pode tombar. */
    private java.util.List<Mesh> buildPalmMeshes() {
        java.util.List<Mesh> out = new ArrayList<Mesh>();
        for (Game.Palm p : game.palms) {
            Builder b = new Builder();
            float leanX = (float) Math.sin(p.rot) * p.lean, leanZ = (float) Math.cos(p.rot) * p.lean;
            float px = 0, py = 0, pz = 0;
            int segs = 5;
            for (int sg = 0; sg < segs; sg++) {
                float t0 = (float) sg / segs, t1 = (float) (sg + 1) / segs;
                float xA = leanX * t0 * t0 * p.h * 0.55f, zA = leanZ * t0 * t0 * p.h * 0.55f, yA = p.h * t0;
                float xB = leanX * t1 * t1 * p.h * 0.55f, zB = leanZ * t1 * t1 * p.h * 0.55f, yB = p.h * t1;
                float rA = 0.24f - t0 * 0.1f, rB = 0.24f - t1 * 0.1f;
                float shade = 0.5f + (sg % 2) * 0.09f;
                addCylinder(b, xA, yA, zA, rA, xB, yB, zB, rB, shade, shade * 0.72f, shade * 0.45f);
                px = xB; py = yB; pz = zB;
            }
            for (int i = 0; i < 8; i++) {
                float a = p.rot + i * 0.785f;
                float dx = (float) Math.cos(a), dz = (float) Math.sin(a);
                float len = 2.5f + (i % 3) * 0.35f;
                float[] base = {px, py + 0.15f, pz};
                float[] mid = {px + dx * len * 0.55f, py + 0.75f, pz + dz * len * 0.55f};
                float[] tip = {px + dx * len, py - 0.55f, pz + dz * len};
                float[] side = {-dz * 0.34f, 0, dx * 0.34f};
                float g = 0.5f + (i % 3) * 0.08f;
                b.triShape(new float[]{base[0] + side[0], base[1], base[2] + side[2]}, mid,
                        new float[]{base[0] - side[0], base[1], base[2] - side[2]}, 0.14f, g, 0.24f);
                b.triShape(new float[]{mid[0] + side[0] * 0.7f, mid[1], mid[2] + side[2] * 0.7f}, tip,
                        new float[]{mid[0] - side[0] * 0.7f, mid[1], mid[2] - side[2] * 0.7f}, 0.17f, g + 0.06f, 0.27f);
            }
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
        for (int i = 0; i < game.palms.size() && i < palmMeshes.size(); i++) {
            Game.Palm p = game.palms.get(i);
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
                drawPrim(cube, p.x, gy + 0.22f, p.z, 0.55f, 0.5f, 0.55f, p.rot, 0, 0.55f, 0.4f, 0.24f);
        }
    }

    private void drawDigSpots() {
        for (Game.DigSpot ds : game.digSpots) {
            if (!ds.ativo) continue;
            float y = Game.terrainHeight(ds.x, ds.z);
            float pulse = 1f + (float) Math.sin(time * 3.2f + ds.fase) * 0.08f;
            // montinho de areia mais escura
            drawPrim(sphere, ds.x, y + 0.05f, ds.z, 1.7f * pulse, 0.42f, 1.7f * pulse, ds.fase, 0, 0.78f, 0.62f, 0.38f);
            // X marcado com gravetos
            drawPrim(cube, ds.x, y + 0.3f, ds.z, 0.14f, 0.1f, 1.25f, ds.fase + 0.78f, 0, 0.45f, 0.3f, 0.16f);
            drawPrim(cube, ds.x, y + 0.32f, ds.z, 0.14f, 0.1f, 1.25f, ds.fase - 0.78f, 0, 0.45f, 0.3f, 0.16f);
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
                drawPrim(cube, d.x, y + 0.24f + bob, d.z, 0.42f * pop, 0.42f * pop, 1.25f * pop, d.fase, 0, 0.55f, 0.38f, 0.2f);
                float fx = (float) Math.sin(d.fase), fz = (float) Math.cos(d.fase);
                drawPrim(sphere, d.x + fx * 0.62f, y + 0.24f + bob, d.z + fz * 0.62f, 0.4f * pop, 0.4f * pop, 0.18f, d.fase, 0, 0.85f, 0.68f, 0.45f);
                drawPrim(sphere, d.x - fx * 0.62f, y + 0.24f + bob, d.z - fz * 0.62f, 0.4f * pop, 0.4f * pop, 0.18f, d.fase, 0, 0.85f, 0.68f, 0.45f);
            } else { // coco
                drawPrim(sphere, d.x, y + 0.3f + bob, d.z, 0.58f * pop, 0.58f * pop, 0.58f * pop, d.fase, 0, 0.4f, 0.62f, 0.25f);
                drawPrim(sphere, d.x, y + 0.54f + bob, d.z, 0.2f, 0.18f, 0.2f, 0, 0, 0.25f, 0.4f, 0.18f);
            }
        }
    }

    private void addCylinder(Builder b, float x1, float y1, float z1, float r1,
                             float x2, float y2, float z2, float r2, float cr, float cg, float cb) {
        int sides = 7;
        for (int i = 0; i < sides; i++) {
            float a1 = i * 6.283f / sides, a2 = (i + 1) * 6.283f / sides;
            float[] p1 = {x1 + (float) Math.cos(a1) * r1, y1, z1 + (float) Math.sin(a1) * r1};
            float[] p2 = {x1 + (float) Math.cos(a2) * r1, y1, z1 + (float) Math.sin(a2) * r1};
            float[] p3 = {x2 + (float) Math.cos(a2) * r2, y2, z2 + (float) Math.sin(a2) * r2};
            float[] p4 = {x2 + (float) Math.cos(a1) * r2, y2, z2 + (float) Math.sin(a1) * r2};
            b.quad(p1, p2, p3, p4, cr, cg, cb);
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
        Random r = new Random(11);
        for (Game.Rock rk : game.rocks) {
            float gy = Math.max(Game.terrainHeight(rk.x, rk.z), -0.7f);
            float g = 0.42f + r.nextFloat() * 0.18f;
            // pedra = esfera achatada e irregular (2 esferas)
            addSphereAt(b, rk.x, gy + rk.s * 0.32f, rk.z, rk.s, g, g, g * 1.04f);
            addSphereAt(b, rk.x + rk.s * 0.55f, gy + rk.s * 0.2f, rk.z + rk.s * 0.3f, rk.s * 0.6f, g * 0.9f, g * 0.9f, g * 0.94f);
            if (b.base > 18000) { out.add(b.build()); b = new Builder(); }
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

    private Mesh buildGrass() {
        Builder b = new Builder();
        Random r = new Random(23);
        for (int i = 0; i < 760; i++) {
            float pick = r.nextFloat();
            float cx = pick < 0.55f ? 0f : pick < 0.8f ? 0f : Game.ISLE3_X;
            float island = pick < 0.55f ? 0f : pick < 0.8f ? Game.ISLE2_Z : Game.ISLE3_Z;
            float a = r.nextFloat() * 6.283f, d = r.nextFloat() * (island == 0 ? 23f : 17f);
            float x = cx + (float) Math.cos(a) * d, z = island + (float) Math.sin(a) * d;
            float h = Game.terrainHeight(x, z);
            if (h < 0.45f) continue;
            float s = 0.35f + r.nextFloat() * 0.4f;
            float g = 0.5f + r.nextFloat() * 0.25f;
            float rot = r.nextFloat() * 6.283f;
            for (int k = 0; k < 2; k++) {
                float dx = (float) Math.cos(rot + k * 1.57f) * s * 0.5f;
                float dz = (float) Math.sin(rot + k * 1.57f) * s * 0.5f;
                b.triShape(new float[]{x - dx, h, z - dz}, new float[]{x, h + s, z},
                        new float[]{x + dx, h, z + dz}, 0.2f, g, 0.26f);
            }
            if (r.nextFloat() < 0.10f) { // florzinha (vermelha na ilha 3)
                boolean ilha3 = Game.dist(x, z, Game.ISLE3_X, Game.ISLE3_Z) < 26f;
                addSphereAt(b, x, h + s * 0.85f, z, 0.12f,
                        ilha3 ? 0.95f : 0.95f, ilha3 ? 0.22f : 0.45f, ilha3 ? 0.25f : 0.6f);
            }
        }
        return b.build();
    }

    private Mesh buildWater() {
        Builder b = new Builder();
        float x0 = -210, x1 = 230, z0 = -360, z1 = 150, step = 12f;
        for (float x = x0; x < x1; x += step) for (float z = z0; z < z1; z += step) {
            b.quad(new float[]{x, 0, z}, new float[]{x, 0, z + step},
                    new float[]{x + step, 0, z + step}, new float[]{x + step, 0, z}, 1, 1, 1);
        }
        return b.build();
    }

    private Mesh buildCube() {
        Builder b = new Builder();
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
        int sides = 10;
        for (int i = 0; i < sides; i++) {
            float a1 = i * 6.283f / sides, a2 = (i + 1) * 6.283f / sides;
            b.triShape(new float[]{(float) Math.cos(a1) * 0.5f, -0.5f, (float) Math.sin(a1) * 0.5f},
                    new float[]{0, 0.5f, 0},
                    new float[]{(float) Math.cos(a2) * 0.5f, -0.5f, (float) Math.sin(a2) * 0.5f}, 1, 1, 1);
        }
        return b.build();
    }

    // ---------- desenho ----------
    private float sunX, sunY, sunZ, ambient;
    private float[] sky = new float[3], fog = new float[3], tint = new float[3];

    private void computeDay() {
        float t = game.dayTime; // 0 amanhecer, 0.25 meio-dia, 0.5 entardecer, 0.75 meia-noite
        float ang = t * 6.283f;
        sunX = (float) Math.cos(ang) * 0.8f;
        sunY = (float) Math.sin(ang);
        sunZ = 0.35f;
        float day = clamp01(sunY * 1.6f + 0.25f);
        float dusk = clamp01(1f - Math.abs(sunY) * 3.2f);
        // céu: noite -> dia, com toque laranja no entardecer
        sky[0] = lerp(0.03f, 0.36f, day) + dusk * 0.62f;
        sky[1] = lerp(0.05f, 0.66f, day) + dusk * 0.26f;
        sky[2] = lerp(0.14f, 0.92f, day) - dusk * 0.1f;
        fog[0] = lerp(0.05f, 0.62f, day) + dusk * 0.3f;
        fog[1] = lerp(0.08f, 0.78f, day) + dusk * 0.12f;
        fog[2] = lerp(0.18f, 0.9f, day);
        tint[0] = lerp(0.32f, 1f, day) + dusk * 0.12f;
        tint[1] = lerp(0.36f, 1f, day);
        tint[2] = lerp(0.55f, 1f, day);
        ambient = lerp(0.34f, 0.52f, day);
        float storm = game.chuva; // chuva/tempestade escurece tudo
        float dim = 1f - storm * 0.45f;
        sky[0] = sky[0] * dim + storm * 0.16f; sky[1] = sky[1] * dim + storm * 0.18f;
        sky[2] = sky[2] * dim + storm * 0.20f;
        fog[0] = fog[0] * dim + storm * 0.22f; fog[1] = fog[1] * dim + storm * 0.24f;
        fog[2] = fog[2] * dim + storm * 0.26f;
        tint[0] *= (1f - storm * 0.28f); tint[1] *= (1f - storm * 0.24f); tint[2] *= (1f - storm * 0.12f);
        ambient *= (1f - storm * 0.25f);
        if (game.relampagoT > 0) { // clarão do relâmpago
            float fl = Math.min(1f, game.relampagoT / 0.16f) * 0.85f;
            sky[0] += fl; sky[1] += fl; sky[2] += fl;
            tint[0] += fl * 0.7f; tint[1] += fl * 0.7f; tint[2] += fl * 0.8f;
        }
    }
    private float clamp01(float v) { return Math.max(0, Math.min(1, v)); }
    private float lerp(float a, float b, float t) { return a + (b - a) * t; }

    private float camX, camY, camZ;
    private float smTx = 0f, smTy = 3f, smTz = 0f, smYaw = 0f; private boolean camInit = false;

    @Override public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        float dt = (now - lastNs) / 1e9f;
        if (Float.isNaN(dt) || dt <= 0f) dt = 0.016f;
        if (dt > 0.05f) dt = 0.05f;
        lastNs = now;
        time += dt;
        // Frame inteiro sob o mesmo lock do toque (HudView): sem isso a UI
        // modifica particles/drops/palms enquanto o GL itera -> crash.
        synchronized (game) {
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
        GLES20.glUniform3f(uLightDir, sunX, Math.max(0.12f, sunY), sunZ);
        GLES20.glUniform1f(uAmbient, ambient);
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

        drawMesh(terrain, identity());
        drawPalms();
        for (Mesh m : rocksMeshes) drawMesh(m, identity());
        GLES20.glDisable(GLES20.GL_CULL_FACE);
        drawMeshCount(grassMesh, identity(), game.qualidade == 0 ? grassMesh.count / 2 : grassMesh.count);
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
        Matrix.setIdentityM(model, 0);
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(wMVP, 1, false, mvp, 0);
        GLES20.glUniform1f(wTime, time);
        GLES20.glUniform3f(wCamPos, camX, camY, camZ);
        GLES20.glUniform3f(wFogColor, fog[0], fog[1], fog[2]);
        GLES20.glUniform1f(wFogDensity, 0.0042f + game.chuva * 0.006f);
        GLES20.glUniform3f(wSunDir, sunX, sunY, sunZ);
        GLES20.glUniform3f(wTint, tint[0], tint[1], tint[2]);
        water.vb.position(0);
        GLES20.glEnableVertexAttribArray(wPos);
        GLES20.glVertexAttribPointer(wPos, 3, GLES20.GL_FLOAT, false, 36, water.vb);
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, water.count, GLES20.GL_UNSIGNED_SHORT, water.ib);
        GLES20.glDisableVertexAttribArray(wPos);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
        } // synchronized (game)
    }

    private float[] identity() { Matrix.setIdentityM(model, 0); return model; }

    private void drawMesh(Mesh m, float[] modelM) {
        if (m == null || prog == 0) return;
        Matrix.multiplyMM(mvp, 0, vp, 0, modelM, 0);
        GLES20.glUniformMatrix4fv(uMVP, 1, false, mvp, 0);
        GLES20.glUniformMatrix4fv(uModel, 1, false, modelM, 0);
        m.vb.position(0);
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 36, m.vb);
        m.vb.position(3);
        GLES20.glEnableVertexAttribArray(aNor);
        GLES20.glVertexAttribPointer(aNor, 3, GLES20.GL_FLOAT, false, 36, m.vb);
        m.vb.position(6);
        GLES20.glEnableVertexAttribArray(aCol);
        GLES20.glVertexAttribPointer(aCol, 3, GLES20.GL_FLOAT, false, 36, m.vb);
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, m.count, GLES20.GL_UNSIGNED_SHORT, m.ib);
        GLES20.glDisableVertexAttribArray(aPos);
        GLES20.glDisableVertexAttribArray(aNor);
        GLES20.glDisableVertexAttribArray(aCol);
    }

    /** Desenha um primitivo colorido (cube/sphere/cone) com posição/rotação/escala. */
    private void drawMeshCount(Mesh m, float[] modelM, int count) {
        if (m == null || prog == 0) return;
        Matrix.multiplyMM(mvp, 0, vp, 0, modelM, 0);
        GLES20.glUniformMatrix4fv(uMVP, 1, false, mvp, 0);
        GLES20.glUniformMatrix4fv(uModel, 1, false, modelM, 0);
        m.vb.position(0);
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 36, m.vb);
        m.vb.position(3);
        GLES20.glEnableVertexAttribArray(aNor);
        GLES20.glVertexAttribPointer(aNor, 3, GLES20.GL_FLOAT, false, 36, m.vb);
        m.vb.position(6);
        GLES20.glEnableVertexAttribArray(aCol);
        GLES20.glVertexAttribPointer(aCol, 3, GLES20.GL_FLOAT, false, 36, m.vb);
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, Math.min(count, m.count), GLES20.GL_UNSIGNED_SHORT, m.ib);
        GLES20.glDisableVertexAttribArray(aPos);
        GLES20.glDisableVertexAttribArray(aNor);
        GLES20.glDisableVertexAttribArray(aCol);
    }

    private Mesh buildStars() {
        Builder b = new Builder();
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
        // cor via tint temporário: multiplica vértice branco
        GLES20.glUniform3f(uTint, tint[0] * r, tint[1] * g, tint[2] * b);
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, x, y, z);
        if (rotY != 0) Matrix.rotateM(model, 0, rotY * 57.2958f, 0, 1, 0);
        if (rotX != 0) Matrix.rotateM(model, 0, rotX * 57.2958f, 1, 0, 0);
        Matrix.scaleM(model, 0, sx, sy, sz);
        drawMesh(m, model);
        GLES20.glUniform3f(uTint, tint[0], tint[1], tint[2]);
    }

    private void drawSunMoonClouds() {
        float nightF = 1f - clamp01(sunY * 1.6f + 0.25f);
        if (nightF > 0.35f && starMesh != null) {
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
            GLES20.glUniform1f(uAlpha, (nightF - 0.35f) / 0.65f * (1f - game.chuva * 0.9f));
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, camX, 0, camZ);
            GLES20.glUniform3f(uTint, 1.2f, 1.2f, 1.25f);
            drawMesh(starMesh, model);
            GLES20.glUniform3f(uTint, tint[0], tint[1], tint[2]);
            GLES20.glUniform1f(uAlpha, 1f);
            GLES20.glDisable(GLES20.GL_BLEND);
        }
        // Sol / lua
        float sx = camX + sunX * 260f, sy = Math.max(-30f, sunY * 260f), sz = camZ + sunZ * 260f - 120f;
        if (sunY > -0.12f) drawPrim(sphere, sx, sy + 30f, sz, 26, 26, 26, 0, 0, 1.35f, 1.2f, 0.75f);
        else drawPrim(sphere, camX - sunX * 240f, 150f, camZ - 160f, 15, 15, 15, 0, 0, 0.95f, 0.97f, 1.05f);
        // Nuvens
        for (int i = 0; i < 9; i++) {
            float cx = ((i * 67f + time * 1.1f) % 340f) - 170f;
            float cz = -40f - i * 22f;
            float cy = 42f + (i % 3) * 7f;
            float s = 9f + (i % 4) * 3f;
            float cl = 1.05f - game.chuva * 0.55f;
            drawPrim(sphere, cx, cy, cz, s * 1.9f, s * 0.42f, s, 0, 0, cl, cl, cl + 0.03f);
            drawPrim(sphere, cx + s * 0.7f, cy + 1.2f, cz + 2f, s * 1.2f, s * 0.38f, s * 0.8f, 0, 0, 1.0f, 1.0f, 1.04f);
        }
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
            drawPrim(sphere, it.x, y + 0.65f + bob, it.z, 0.85f, 0.5f, 0.85f, time * 1.6f + it.fase, 0,
                    1.1f * glow, 0.8f * glow, 0.95f * glow);
            drawPrim(cone, it.x, y + 0.95f + bob, it.z, 0.5f, 0.55f, 0.5f, time * 1.6f + it.fase, 0,
                    1.15f * glow, 0.9f * glow, 0.55f * glow);
        }
        for (Game.Item it : game.crystals) {
            if (!it.ativo) continue;
            float y = Game.terrainHeight(it.x, it.z);
            float bob = (float) Math.sin(time * 2.8f + it.fase) * 0.15f;
            float glow = 1.2f + (float) Math.sin(time * 5f + it.fase) * 0.4f;
            drawPrim(cone, it.x, y + 0.9f + bob, it.z, 0.75f, 1.6f, 0.75f, time * 1.8f + it.fase, 0,
                    0.45f * glow, 0.85f * glow, 1.25f * glow);
            drawPrim(cone, it.x + 0.4f, y + 0.6f + bob, it.z + 0.2f, 0.45f, 1.0f, 0.45f, -time * 2.2f, 0.3f,
                    0.7f * glow, 0.5f * glow, 1.2f * glow);
        }
        // Marcador do objetivo (feixe de luz suave)
        float[] tgt = objectiveTarget();
        if (tgt != null && game.state == Game.PLAY) {
            float y = Math.max(Game.terrainHeight(tgt[0], tgt[1]), 0f);
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
            GLES20.glUniform1f(uAlpha, 0.22f + (float) Math.sin(time * 3f) * 0.07f);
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
                drawPrim(cube, x + i * 1.5f, y + 1.1f, z - 1.3f, 0.24f, 2.2f, 0.24f, 0, 0, 0.5f, 0.36f, 0.2f);
                drawPrim(cube, x + i * 1.5f, y + 1.1f, z + 1.3f, 0.24f, 2.2f, 0.24f, 0, 0, 0.5f, 0.36f, 0.2f);
                drawPrim(cube, x + i * 1.62f, y + 1.0f, z, 0.14f, 2.0f, 2.7f, 0, 0, 0.72f, 0.58f, 0.34f);
            }
            drawPrim(cube, x, y + 1.0f, z - 1.42f, 3.2f, 2.0f, 0.14f, 0, 0, 0.76f, 0.62f, 0.36f);
            // telhado de folhas (duas águas)
            drawPrim(cube, x - 0.95f, y + 2.55f, z, 2.5f, 0.18f, 3.5f, 0, 0, 0.30f, 0.58f, 0.26f);
            Matrix.setIdentityM(model, 0); // (rotação do telhado via prim abaixo)
            drawPrim(cube, x + 0.95f, y + 2.55f, z, 2.5f, 0.18f, 3.5f, 0, 0, 0.26f, 0.52f, 0.23f);
            drawPrim(cube, x, y + 0.35f, z + 0.4f, 1.6f, 0.35f, 1.1f, 0, 0, 0.88f, 0.45f, 0.30f); // tapete/cama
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
            drawPrim(cube, x, y + 0.95f + sway, z, 3.0f, 0.14f, 1.15f, 0, sway, 0.95f, 0.55f, 0.30f);
            drawPrim(cube, x, y + 1.02f + sway, z, 3.0f, 0.10f, 0.5f, 0, sway, 0.98f, 0.80f, 0.45f);
        }
        // Farol no topo da ilha 3
        {
            float x = game.farolX, z = game.farolZ, y = Game.terrainHeight(x, z);
            for (int i = 0; i < 4; i++) {
                float r = i % 2 == 0 ? 0.95f : 0.82f;
                drawPrim(cube, x, y + 0.8f + i * 1.55f, z, 1.7f, 1.55f, 1.7f, i * 0.2f, 0,
                        r, i % 2 == 0 ? 0.92f : 0.30f, i % 2 == 0 ? 0.88f : 0.28f);
            }
            drawPrim(cube, x, y + 7.0f, z, 1.25f, 1.1f, 1.25f, 0, 0, 0.25f, 0.25f, 0.30f);
            boolean aceso = game.objetivo >= 9;
            float glow = aceso ? 1.5f : 0.55f + (float) Math.sin(time * 2.5f) * 0.15f;
            drawPrim(sphere, x, y + 7.0f, z, 0.85f, 0.85f, 0.85f, 0, 0, 1.3f * glow, 1.1f * glow, 0.55f * glow);
            drawPrim(cone, x, y + 7.95f, z, 1.7f, 1.1f, 1.7f, 0, 0, 0.75f, 0.25f, 0.22f);
            if (aceso) { // feixe girando
                float a = time * 0.7f;
                GLES20.glEnable(GLES20.GL_BLEND);
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
                GLES20.glUniform1f(uAlpha, 0.20f);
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
            drawPrim(sphere, cb.x, y + 0.22f, cb.z, 0.62f, 0.36f, 0.5f, cb.dir, 0, 0.92f, 0.38f, 0.22f);
            float fx = (float) Math.sin(cb.dir), fz = (float) Math.cos(cb.dir);
            float rx = fz, rz = -fx;
            drawPrim(sphere, cb.x + fx * 0.34f + rx * 0.34f, y + 0.28f + wig, cb.z + fz * 0.34f + rz * 0.34f,
                    0.3f, 0.24f, 0.3f, 0, 0, 0.98f, 0.48f, 0.28f);
            drawPrim(sphere, cb.x + fx * 0.34f - rx * 0.34f, y + 0.28f - wig, cb.z + fz * 0.34f - rz * 0.34f,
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
            drawPrim(sphere, sh.x, -0.25f, sh.z, 1.1f, 0.8f, 3.4f, dir, 0, 0.30f, 0.38f, 0.46f);
            drawPrim(cone, sh.x - (float) Math.sin(dir) * 1.9f, 0.15f, sh.z - (float) Math.cos(dir) * 1.9f,
                    0.9f, 0.8f, 0.5f, dir, 0, 0.32f, 0.38f, 0.45f);
        }
        // Tartaruga nadando perto da praia
        {
            float a = time * 0.11f;
            float x = (float) Math.cos(a) * 30f, z = (float) Math.sin(a) * 30f;
            float dir = a + 1.57f;
            float bob = (float) Math.sin(time * 1.8f) * 0.07f;
            drawPrim(sphere, x, 0.02f + bob, z, 1.5f, 0.55f, 1.9f, -dir, 0, 0.30f, 0.55f, 0.35f);
            drawPrim(sphere, x + (float) Math.sin(-dir) * 1.15f, 0.22f + bob, z + (float) Math.cos(-dir) * 1.15f,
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
            drawPrim(sphere, x, y, z, 0.5f, 0.38f, 0.95f, -a, 0, 0.96f, 0.96f, 0.98f);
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
                drawPrim(sphere, x, y, z, 0.42f, 0.5f, 1.15f, 0.6f, (t - 0.5f) * 1.6f, 0.55f, 0.8f, 0.95f);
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
        drawPrim(cube, x, y + 0.28f, z, 1.25f, 0.55f, 4.6f, yaw, rock, 0.52f, 0.34f, 0.18f);
        drawPrim(cube, x, y + 0.5f, z, 1.05f, 0.3f, 4.2f, yaw, rock, 0.66f, 0.45f, 0.26f);
        float fx = (float) Math.sin(yaw), fz = (float) Math.cos(yaw);
        drawPrim(cone, x + fx * 2.55f, y + 0.42f, z + fz * 2.55f, 1.15f, 0.7f, 1.4f, yaw, 1.35f, 0.58f, 0.38f, 0.2f);
        drawPrim(cone, x - fx * 2.55f, y + 0.42f, z - fz * 2.55f, 1.15f, 0.7f, 1.4f, yaw, -1.35f, 0.58f, 0.38f, 0.2f);
        // banco + vela simples quando consertada
        drawPrim(cube, x - fx * 0.6f, y + 0.68f, z - fz * 0.6f, 1.0f, 0.14f, 0.5f, yaw, 0, 0.75f, 0.55f, 0.32f);
        if (game.canoaPronta) {
            drawPrim(cube, x + fx * 0.7f, y + 1.9f, z + fz * 0.7f, 0.12f, 2.6f, 0.12f, yaw, 0, 0.5f, 0.35f, 0.2f);
            drawPrim(cube, x + fx * 0.15f, y + 2.0f, z + fz * 0.15f, 0.06f, 1.9f, 1.5f, yaw, 0, 0.96f, 0.9f, 0.78f);
        }
    }

    private void drawFireAt(float x, float z, boolean lit, float scale) {
        float y = Game.terrainHeight(x, z);
        // troncos
        for (int i = 0; i < 4; i++) {
            float a = i * 1.57f + 0.4f;
            drawPrim(cube, x + (float) Math.cos(a) * 0.3f, y + 0.22f, z + (float) Math.sin(a) * 0.3f,
                    0.22f, 0.22f, 1.15f, a, 0.25f, 0.42f, 0.27f, 0.15f);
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
        GLES20.glUniform3f(uTint, tint[0] * r, tint[1] * g, tint[2] * b);
        Matrix.setIdentityM(localM, 0);
        Matrix.translateM(localM, 0, lx, ly, lz);
        if (rotX != 0) Matrix.rotateM(localM, 0, rotX * 57.2958f, 1, 0, 0);
        if (rotZ != 0) Matrix.rotateM(localM, 0, rotZ * 57.2958f, 0, 0, 1);
        Matrix.translateM(localM, 0, ox, oy, oz);
        Matrix.scaleM(localM, 0, sx, sy, sz);
        Matrix.multiplyMM(model, 0, baseM, 0, localM, 0);
        drawMesh(m, model);
        GLES20.glUniform3f(uTint, tint[0], tint[1], tint[2]);
    }
    private void part(Mesh m, float lx, float ly, float lz,
                      float sx, float sy, float sz, float r, float g, float b) {
        part(m, lx, ly, lz, 0, 0, 0, 0, 0, sx, sy, sz, r, g, b);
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

        // sombra suave
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glUniform1f(uAlpha, 0.3f);
        float gy = Math.max(Game.terrainHeight(x, z), 0.02f);
        drawPrim(sphere, x, gy + 0.06f, z, 1.2f, 0.1f, 1.2f, 0, 0, 0.05f, 0.05f, 0.05f);
        GLES20.glUniform1f(uAlpha, 1f);
        GLES20.glDisable(GLES20.GL_BLEND);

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
        part(cone, 0, skirtY, -0.02f, 3.14159f + skirtSway * 0.4f, skirtSway,
                0, 0, 0, 0.88f, 0.52f, 0.88f, roupaC[2][0], roupaC[2][1], roupaC[2][2]);
        part(cone, 0, skirtY - 0.16f, -0.02f, 3.14159f + skirtSway * 0.55f, skirtSway * 1.3f,
                0, 0, 0, 0.96f, 0.30f, 0.96f, roupaC[3][0], roupaC[3][1], roupaC[3][2]);
        part(cube, 0, skirtY + 0.24f, 0, 0.60f, 0.16f, 0.42f, 0.98f, 0.72f, 0.25f); // faixa na cintura

        // ----- torso: blusa com faixa e estampa -----
        float torsoY = inBoat ? 0.92f : 1.28f;
        part(cube, 0, torsoY, 0, 0.58f, 0.60f, 0.36f, roupaC[0][0], roupaC[0][1], roupaC[0][2]);
        part(cube, 0, torsoY + 0.20f, 0.01f, 0.60f, 0.20f, 0.38f, roupaC[1][0], roupaC[1][1], roupaC[1][2]); // faixa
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
            part(sphere, sgn * 0.35f, shY + 0.02f, 0, 0.27f, 0.27f, 0.27f, roupaC[4][0], roupaC[4][1], roupaC[4][2]);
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
                part(cube, jnt2[0], jnt2[1] + 0.16f, jnt2[2] + 0.10f, -shoulder * 0.6f, 0,
                        0, 0, 0, 0.09f, 0.80f, 0.09f, 0.50f, 0.36f, 0.20f);
                part(cube, jnt2[0], jnt2[1] + 0.46f, jnt2[2] + 0.30f, -shoulder * 0.6f, 0,
                        0, 0, 0, 0.36f, 0.30f, 0.13f, 0.55f, 0.57f, 0.60f);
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
        part(sphere, 0, headY + 0.14f, -0.07f, 0.68f, 0.60f, 0.68f, HAIR_R, HAIR_G, HAIR_B); // topo
        part(sphere, 0, headY + 0.24f, 0.13f, 0.60f, 0.34f, 0.44f, HAIR_R, HAIR_G, HAIR_B); // franja
        if (game.cabeloEstilo == 1) // coque no topo
            part(sphere, 0, headY + 0.52f, -0.16f, 0.34f, 0.34f, 0.34f, HAIR_R, HAIR_G, HAIR_B);
        int camadas = game.cabeloEstilo == 0 ? 3 : 1; // longo / coque / curto
        for (int i = 0; i < camadas; i++) { // costas em camadas
            float yy = headY - 0.18f - i * 0.34f;
            float zz = -0.30f - i * 0.07f - hairSway * (0.25f + i * 0.22f);
            part(sphere, (float) Math.sin(time * 2.6f + i * 1.2f) * 0.03f * (1f + speedF * 2f), yy, zz,
                    0.62f - i * 0.06f, 0.46f, 0.34f, HAIR_R, HAIR_G, HAIR_B);
        }
        for (int sgn = -1; sgn <= 1; sgn += 2) { // mechas laterais
            float lateral = game.cabeloEstilo == 0 ? 0.62f : 0.34f;
            part(sphere, sgn * 0.31f, headY - 0.22f, -0.04f - hairSway * 0.15f,
                    0.20f, lateral, 0.30f, HAIR_R, HAIR_G, HAIR_B);
            if (game.cabeloEstilo == 0)
                part(sphere, sgn * 0.29f, headY - 0.62f, -0.10f - hairSway * 0.3f,
                        0.17f, 0.44f, 0.24f, HAIR_R, HAIR_G, HAIR_B);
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
            float a = Math.max(0f, p.life / p.maxLife);
            drawPrim(cube, p.x, p.y, p.z, p.size * 2, p.size * 2, p.size * 2, p.life * 6f, p.life * 4f,
                    p.r * (0.5f + a), p.g * (0.5f + a), p.b * (0.5f + a));
        }
    }
}
