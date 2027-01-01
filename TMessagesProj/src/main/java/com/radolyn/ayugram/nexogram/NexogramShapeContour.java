package com.radolyn.ayugram.nexogram;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Static, single-contour Material silhouettes shipped in res/raw. Each six floats describe a cubic. */
final class NexogramShapeContour {
    private NexogramShapeContour() {}

    static float[] parse(String json) {
        JsonObject data = JsonParser.parseString(json).getAsJsonObject()
                .getAsJsonArray("layers").get(0).getAsJsonObject()
                .getAsJsonArray("shapes").get(0).getAsJsonObject()
                .getAsJsonArray("it").get(0).getAsJsonObject()
                .getAsJsonObject("ks").getAsJsonObject("k");
        JsonArray vertices = data.getAsJsonArray("v");
        JsonArray in = data.getAsJsonArray("i"), out = data.getAsJsonArray("o");
        int count = vertices.size();
        if (!data.get("c").getAsBoolean() || count < 3 || count > 512 || in.size() != count || out.size() != count) {
            throw new IllegalArgumentException("Invalid closed contour");
        }
        float[] curves = new float[count * 6];
        for (int i = 0; i < count; i++) {
            int j = (i + 1) % count;
            for (int axis = 0; axis < 2; axis++) {
                float end = get(vertices, j, axis);
                int start = i * 6 + axis;
                curves[start] = get(vertices, i, axis) + get(out, i, axis);
                curves[start + 2] = end + get(in, j, axis);
                curves[start + 4] = end;
            }
        }
        return curves;
    }

    private static float get(JsonArray points, int index, int axis) {
        float value = points.get(index).getAsJsonArray().get(axis).getAsFloat();
        if (!(Math.abs(value) <= 4096)) throw new IllegalArgumentException("Invalid coordinate");
        return value;
    }
}
