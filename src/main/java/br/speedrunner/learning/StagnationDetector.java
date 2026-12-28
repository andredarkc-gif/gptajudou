package br.speedrunner.learning;

import java.util.*;

/** Detecta parado no lugar, vai-e-volta entre posições e falta de progresso. Uma amostra a cada 10 ticks. */
public class StagnationDetector {
    private static final int STILL = 30, OSCILLATION = 16, NO_PROGRESS = 360;
    private final Deque<long[]> window = new ArrayDeque<>();
    private long lastSignature;
    private int idleSamples;

    public enum Kind { NONE, STUCK, OSCILLATING, NO_PROGRESS }

    public void reset() {
        window.clear();
        idleSamples = 0;
    }

    /** busy = atividade em que ficar parado é normal (minerar, comer, craftar...). */
    public Kind sample(int x, int y, int z, long signature, boolean busy) {
        if (signature != lastSignature || busy) {
            lastSignature = signature;
            reset();
            return Kind.NONE;
        }
        idleSamples++;
        window.addLast(new long[]{x, y, z});
        while (window.size() > STILL) window.removeFirst();
        Kind kind = Kind.NONE;
        if (window.size() >= OSCILLATION && oscillating()) kind = Kind.OSCILLATING;
        else if (window.size() >= STILL && span() <= 2) kind = Kind.STUCK;
        else if (idleSamples >= NO_PROGRESS && span() <= 8) kind = Kind.NO_PROGRESS;
        if (kind != Kind.NONE) reset();
        return kind;
    }

    private long span() {
        long best = 0;
        long[] first = window.getFirst();
        for (long[] p : window)
            best = Math.max(best, Math.abs(p[0] - first[0]) + Math.abs(p[2] - first[2]) + Math.abs(p[1] - first[1]) / 2);
        return best;
    }

    /** Poucas posições distintas, visitadas repetidamente (ignora a altura dos pulos). */
    private boolean oscillating() {
        List<long[]> recent = new ArrayList<>(window).subList(window.size() - OSCILLATION, window.size());
        Set<String> cells = new HashSet<>();
        String last = null;
        int changes = 0;
        for (long[] p : recent) {
            String cell = p[0] + "," + p[2];
            cells.add(cell);
            if (last != null && !cell.equals(last)) changes++;
            last = cell;
        }
        return cells.size() >= 2 && cells.size() <= 3 && changes >= 5;
    }
}
