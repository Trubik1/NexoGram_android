package com.radolyn.ayugram.nexogram;

final class NexogramGhostMotion {
    private NexogramGhostMotion() {}

    static String description(boolean enabled) {
        return enabled ? "Режим призрака включён" : "Режим призрака выключен";
    }

    static float radius(float time, float distance, float thickness) {
        // Decelerate without stalling before the far corner.
        return (distance + thickness) * time * (1.45f - 0.45f * time);
    }

    static float opacity(float time) {
        float rise = Math.min(1f, time / 0.09f);
        float fall = Math.min(1f, (1f - time) / 0.36f);
        return rise * fall * fall * (3f - 2f * fall);
    }
}
