package com.piggymi.cello;

final class PitchDetector {
    private static final float THRESHOLD = .15f;
    private final int rate, window;
    private final float[] difference;
    private final int minLag;
    private final int maxLag;

    PitchDetector(int rate) {
        this.rate = rate;
        window = rate * 2 / 25;
        minLag = rate / 950;
        maxLag = rate / 48;
        difference = new float[maxLag + 2];
    }

    int sampleCount() { return window + maxLag + 1; }

    float estimate(float[] audio) {
        float mean = 0;
        float power = 0;
        for (int i = 0; i < window; i++) {
            mean += audio[i];
            power += audio[i] * audio[i];
        }
        mean /= window;
        if (power / window - mean * mean < .000003f) return 0;
        float total = 0;
        for (int lag = 1; lag <= maxLag + 1; lag++) {
            float sum = 0;
            for (int j = 0; j < window; j++) {
                float delta = audio[j] - audio[j + lag];
                sum += delta * delta;
            }
            total += sum;
            difference[lag] = total > 0 ? sum * lag / total : 1;
        }
        int best = -1;
        float bestDepth = .27f, bestOffset = 0;
        for (int lag = minLag; lag <= maxLag; lag++) {
            float left = difference[lag - 1], center = difference[lag], right = difference[lag + 1];
            if (center > left || center > right) continue;
            float curvature = left + right - 2 * center;
            float offset = curvature > .000001f ? (left - right) / (2 * curvature) : 0;
            float depth = center - .5f * curvature * offset * offset;
            if (depth < THRESHOLD) return rate / (lag + offset);
            if (depth < bestDepth) {
                best = lag;
                bestDepth = depth;
                bestOffset = offset;
            }
        }
        return best < 0 ? 0 : rate / (best + bestOffset);
    }
}
