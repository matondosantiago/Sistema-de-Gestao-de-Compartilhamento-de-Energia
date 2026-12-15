package ao.ucan.energy.common;

/** Relógio simulado: por omissão 1 hora simulada = 20 segundos reais. */
public final class SimClock {
    private SimClock() {}

    public static int hour(long secondsPerHour) {
        return (int) ((System.currentTimeMillis() / 1000 / secondsPerHour) % 24);
    }
}
