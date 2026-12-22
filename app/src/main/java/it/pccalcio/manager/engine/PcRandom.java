package it.pccalcio.manager.engine;

public final class PcRandom {
    private static final long MASK_32 = 0xFFFF_FFFFL;
    private static final long MULTIPLIER = 0x015A4E35L;

    private long seed;

    public PcRandom(long seed) {
        this.seed = seed & MASK_32;
    }

    public int next15() {
        seed = (seed * MULTIPLIER + 1L) & MASK_32;
        return (int) ((seed >>> 16) & 0x7FFFL);
    }

    public int bounded(int bound) {
        if (bound <= 0) {
            throw new IllegalArgumentException("bound must be positive");
        }
        return (int) (((long) next15() * bound) / 0x8000L);
    }

    public long seed() {
        return seed;
    }
}
