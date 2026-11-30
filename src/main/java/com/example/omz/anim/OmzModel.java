package com.example.omz.anim;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Skinned mesh + baked skeletal animations loaded from a ".omzmodel" file
 * (produced by tools/convert.py). Pure Java: no Minecraft imports, so it is safe to
 * load on both sides and easy to unit-test.
 *
 * Animation frames store, for each bone, the GLOBAL (model space) pose as
 * quaternion (x,y,z,w) + translation (x,y,z), sampled at {@link Anim#fps}.
 */
public final class OmzModel {

    public static final class Anim {
        public final String name;
        public final float fps;
        public final int frames;
        /** frames * boneCount * 7 floats: qx qy qz qw tx ty tz */
        public final float[] data;
        /** Duration of one cycle in seconds (last frame == first frame for looping clips). */
        public final float duration;

        Anim(String name, float fps, int frames, float[] data) {
            this.name = name;
            this.fps = fps;
            this.frames = frames;
            this.data = data;
            this.duration = (frames - 1) / fps;
        }
    }

    public final int boneCount;
    public final String[] boneNames;
    public final int[] boneParent;
    /** boneCount * 16, row-major 4x4 inverse bind matrices (column-vector convention). */
    private final float[] invBind;

    public final int vertexCount;
    public final float[] pos;      // 3 per vertex (bind pose)
    public final float[] nrm;      // 3 per vertex
    public final float[] uv;       // 2 per vertex (v already flipped for Minecraft)
    private final int[] boneIdx;   // 4 per vertex
    private final float[] weights; // 4 per vertex
    public final int[] indices;    // triangles (3 per tri)

    private final Map<String, Anim> anims = new LinkedHashMap<>();

    // ---- loading -----------------------------------------------------------------------------

    public static OmzModel load(InputStream in) throws IOException {
        byte[] raw = in.readAllBytes();
        return new OmzModel(ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN));
    }

    private static String readString(ByteBuffer b) {
        int len = b.getShort() & 0xFFFF;
        byte[] s = new byte[len];
        b.get(s);
        return new String(s, StandardCharsets.UTF_8);
    }

    private OmzModel(ByteBuffer b) throws IOException {
        if (b.get() != 'O' || b.get() != 'M' || b.get() != 'Z' || b.get() != '1')
            throw new IOException("Not an OMZ1 model file");
        boneCount = b.getInt();
        vertexCount = b.getInt();
        int indexCount = b.getInt();
        int animCount = b.getInt();

        boneNames = new String[boneCount];
        boneParent = new int[boneCount];
        invBind = new float[boneCount * 16];
        for (int i = 0; i < boneCount; i++) {
            boneNames[i] = readString(b);
            boneParent[i] = b.getInt();
            for (int j = 0; j < 16; j++) invBind[i * 16 + j] = b.getFloat();
        }

        pos = new float[vertexCount * 3];
        nrm = new float[vertexCount * 3];
        uv = new float[vertexCount * 2];
        boneIdx = new int[vertexCount * 4];
        weights = new float[vertexCount * 4];
        for (int v = 0; v < vertexCount; v++) {
            for (int j = 0; j < 3; j++) pos[v * 3 + j] = b.getFloat();
            for (int j = 0; j < 3; j++) nrm[v * 3 + j] = b.getFloat();
            for (int j = 0; j < 2; j++) uv[v * 2 + j] = b.getFloat();
            for (int j = 0; j < 4; j++) boneIdx[v * 4 + j] = b.get() & 0xFF;
            for (int j = 0; j < 4; j++) weights[v * 4 + j] = b.getFloat();
        }
        indices = new int[indexCount];
        for (int i = 0; i < indexCount; i++) indices[i] = b.getInt();

        for (int a = 0; a < animCount; a++) {
            String name = readString(b);
            float fps = b.getFloat();
            int frames = b.getInt();
            float[] data = new float[frames * boneCount * 7];
            for (int i = 0; i < data.length; i++) data[i] = b.getFloat();
            anims.put(name, new Anim(name, fps, frames, data));
        }
    }

    public Anim anim(String name) {
        Anim a = anims.get(name);
        if (a == null && !anims.isEmpty()) a = anims.values().iterator().next();
        return a;
    }

    public Iterable<String> animNames() { return anims.keySet(); }

    // ---- pose sampling -----------------------------------------------------------------------

    /** Number of floats needed for a pose buffer. */
    public int poseSize() { return boneCount * 7; }

    /**
     * Samples an animation at {@code time} seconds into {@code outPose} (boneCount*7 floats).
     * Looping clips wrap; non-looping clips clamp on the last frame.
     */
    public void samplePose(Anim a, float time, boolean loop, float[] outPose) {
        float t;
        if (a.duration <= 0f) t = 0f;
        else if (loop) { t = time % a.duration; if (t < 0f) t += a.duration; }
        else t = Math.max(0f, Math.min(time, a.duration));
        float f = t * a.fps;
        int i0 = (int) f;
        if (i0 > a.frames - 2) i0 = Math.max(0, a.frames - 2);
        float k = a.frames > 1 ? Math.min(1f, f - i0) : 0f;
        int i1 = Math.min(i0 + 1, a.frames - 1);
        int o0 = i0 * boneCount * 7, o1 = i1 * boneCount * 7;
        for (int bI = 0; bI < boneCount; bI++) {
            int p = bI * 7;
            float ax = a.data[o0 + p], ay = a.data[o0 + p + 1], az = a.data[o0 + p + 2], aw = a.data[o0 + p + 3];
            float bx = a.data[o1 + p], by = a.data[o1 + p + 1], bz = a.data[o1 + p + 2], bw = a.data[o1 + p + 3];
            if (ax * bx + ay * by + az * bz + aw * bw < 0f) { bx = -bx; by = -by; bz = -bz; bw = -bw; }
            float qx = ax + (bx - ax) * k, qy = ay + (by - ay) * k, qz = az + (bz - az) * k, qw = aw + (bw - aw) * k;
            float inv = 1f / (float) Math.sqrt(qx * qx + qy * qy + qz * qz + qw * qw);
            outPose[p] = qx * inv; outPose[p + 1] = qy * inv; outPose[p + 2] = qz * inv; outPose[p + 3] = qw * inv;
            for (int j = 4; j < 7; j++) outPose[p + j] = a.data[o0 + p + j] + (a.data[o1 + p + j] - a.data[o0 + p + j]) * k;
        }
    }

    /** Blends pose {@code from} -> {@code to} by weight w (0 = from, 1 = to) into {@code out}. May alias {@code to}. */
    public void blendPoses(float[] from, float[] to, float w, float[] out) {
        for (int bI = 0; bI < boneCount; bI++) {
            int p = bI * 7;
            float ax = from[p], ay = from[p + 1], az = from[p + 2], aw = from[p + 3];
            float bx = to[p], by = to[p + 1], bz = to[p + 2], bw = to[p + 3];
            if (ax * bx + ay * by + az * bz + aw * bw < 0f) { bx = -bx; by = -by; bz = -bz; bw = -bw; }
            float qx = ax + (bx - ax) * w, qy = ay + (by - ay) * w, qz = az + (bz - az) * w, qw = aw + (bw - aw) * w;
            float inv = 1f / (float) Math.sqrt(qx * qx + qy * qy + qz * qz + qw * qw);
            float tx = from[p + 4] + (to[p + 4] - from[p + 4]) * w;
            float ty = from[p + 5] + (to[p + 5] - from[p + 5]) * w;
            float tz = from[p + 6] + (to[p + 6] - from[p + 6]) * w;
            out[p] = qx * inv; out[p + 1] = qy * inv; out[p + 2] = qz * inv; out[p + 3] = qw * inv;
            out[p + 4] = tx; out[p + 5] = ty; out[p + 6] = tz;
        }
    }

    // ---- skinning ----------------------------------------------------------------------------

    /**
     * CPU skinning. Fills {@code outPos} (3/vertex) and {@code outNrm} (3/vertex) from a pose.
     * {@code skinMat} is scratch space of boneCount*12 floats (3x4 row-major per bone).
     */
    public void skin(float[] pose, float[] skinMat, float[] outPos, float[] outNrm) {
        skin(pose, skinMat, outPos, outNrm, null, null);
    }

    /** Vertices per parallel task. */
    private static final int CHUNK = 8192;

    /**
     * Same as above, but also applies a final transform in the same pass and splits the vertices
     * across CPU cores.
     *
     * @param xf  3x4 row-major affine transform for positions, or null
     * @param nxf 3x3 row-major transform for normals (required when xf is given)
     */
    public void skin(float[] pose, float[] skinMat, float[] outPos, float[] outNrm, float[] xf, float[] nxf) {
        for (int bI = 0; bI < boneCount; bI++) {
            int p = bI * 7;
            float x = pose[p], y = pose[p + 1], z = pose[p + 2], w = pose[p + 3];
            float tx = pose[p + 4], ty = pose[p + 5], tz = pose[p + 6];
            float r00 = 1 - 2 * (y * y + z * z), r01 = 2 * (x * y - z * w), r02 = 2 * (x * z + y * w);
            float r10 = 2 * (x * y + z * w), r11 = 1 - 2 * (x * x + z * z), r12 = 2 * (y * z - x * w);
            float r20 = 2 * (x * z - y * w), r21 = 2 * (y * z + x * w), r22 = 1 - 2 * (x * x + y * y);
            int ib = bI * 16, m = bI * 12;
            // M = G * invBind, with G = [R | t] and invBind's last row == (0,0,0,1)
            for (int j = 0; j < 4; j++) {
                float c0 = invBind[ib + j], c1 = invBind[ib + 4 + j], c2 = invBind[ib + 8 + j];
                skinMat[m + j]     = r00 * c0 + r01 * c1 + r02 * c2;
                skinMat[m + 4 + j] = r10 * c0 + r11 * c1 + r12 * c2;
                skinMat[m + 8 + j] = r20 * c0 + r21 * c1 + r22 * c2;
            }
            skinMat[m + 3] += tx; skinMat[m + 7] += ty; skinMat[m + 11] += tz;
        }
        // Each task writes only its own vertex range; skinMat is read-only from here on.
        IntStream.range(0, (vertexCount + CHUNK - 1) / CHUNK).parallel().forEach(c ->
                skinRange(c * CHUNK, Math.min(vertexCount, (c + 1) * CHUNK), skinMat, outPos, outNrm, xf, nxf));
    }

    private void skinRange(int from, int to, float[] skinMat, float[] outPos, float[] outNrm, float[] xf, float[] nxf) {
        for (int v = from; v < to; v++) {
            float px = pos[v * 3], py = pos[v * 3 + 1], pz = pos[v * 3 + 2];
            float nx = nrm[v * 3], ny = nrm[v * 3 + 1], nz = nrm[v * 3 + 2];
            float ox = 0, oy = 0, oz = 0, onx = 0, ony = 0, onz = 0;
            for (int j = 0; j < 4; j++) {
                float w = weights[v * 4 + j];
                if (w == 0f) continue;
                int m = boneIdx[v * 4 + j] * 12;
                ox += w * (skinMat[m] * px + skinMat[m + 1] * py + skinMat[m + 2] * pz + skinMat[m + 3]);
                oy += w * (skinMat[m + 4] * px + skinMat[m + 5] * py + skinMat[m + 6] * pz + skinMat[m + 7]);
                oz += w * (skinMat[m + 8] * px + skinMat[m + 9] * py + skinMat[m + 10] * pz + skinMat[m + 11]);
                onx += w * (skinMat[m] * nx + skinMat[m + 1] * ny + skinMat[m + 2] * nz);
                ony += w * (skinMat[m + 4] * nx + skinMat[m + 5] * ny + skinMat[m + 6] * nz);
                onz += w * (skinMat[m + 8] * nx + skinMat[m + 9] * ny + skinMat[m + 10] * nz);
            }
            float len = (float) Math.sqrt(onx * onx + ony * ony + onz * onz);
            if (len > 1e-6f) { onx /= len; ony /= len; onz /= len; }
            if (xf != null) {
                float x = ox, y = oy, z = oz;
                ox = xf[0] * x + xf[1] * y + xf[2] * z + xf[3];
                oy = xf[4] * x + xf[5] * y + xf[6] * z + xf[7];
                oz = xf[8] * x + xf[9] * y + xf[10] * z + xf[11];
                x = onx; y = ony; z = onz;
                onx = nxf[0] * x + nxf[1] * y + nxf[2] * z;
                ony = nxf[3] * x + nxf[4] * y + nxf[5] * z;
                onz = nxf[6] * x + nxf[7] * y + nxf[8] * z;
            }
            outPos[v * 3] = ox; outPos[v * 3 + 1] = oy; outPos[v * 3 + 2] = oz;
            outNrm[v * 3] = onx; outNrm[v * 3 + 1] = ony; outNrm[v * 3 + 2] = onz;
        }
    }
}
