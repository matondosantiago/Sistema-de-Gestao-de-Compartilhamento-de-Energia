package ao.ucan.energy.common;

import java.util.concurrent.atomic.AtomicLong;

/** Número estritamente crescente, também após reiniciar o processo (baseado no relógio). */
public final class Sequence {
    private static final AtomicLong LAST = new AtomicLong();

    private Sequence() {}

    public static long next() {
        return LAST.updateAndGet(last -> Math.max(last + 1, System.currentTimeMillis()));
    }
}
