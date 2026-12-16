package br.unb.cic.td20.model;

import lombok.val;

import java.util.Arrays;
import java.util.Objects;

/**
 * Immutable emitter state on 1..21 symbols. Successors and cyclic orders use
 * compact byte vectors; mutable computation belongs to worker-owned int arrays.
 * No disjoint-cycle objects are created, including at canonical key boundaries.
 */
public final class PrimitiveCyclicTargetPair {

    public static final int MAX_SYMBOLS = 21;
    private static final ThreadLocal<PrimitiveCanonicalizer> CANONICALIZER = ThreadLocal.withInitial(PrimitiveCanonicalizer::new);
    private final byte[] omega, beta, rho;
    private final int fixedMask;
    private final boolean canonical;
    private volatile byte[] canonicalKey;
    private volatile PrimitiveCyclicTargetPair representative;

    private PrimitiveCyclicTargetPair(final byte[] omega, final byte[] beta, final byte[] rho, final boolean canonical) {
        this.omega = omega;
        this.beta = beta;
        this.rho = rho;
        this.canonical = canonical;

        int fixed = 0;
        for (int i = 0; i < omega.length; i++) {
            if (Byte.toUnsignedInt(omega[i]) == i) {
                fixed |= 1 << i;
            }
        }

        fixedMask = fixed;
        if (canonical) {
            representative = this;
        }
    }

    /**
     * Fully validates a normalized pair; canonicality is a proved caller invariant.
     */
    public static PrimitiveCyclicTargetPair fromNormalizedImages(final byte[] omega, final boolean canonical) {
        Objects.requireNonNull(omega);

        val beta = new byte[omega.length];
        for (int i = 0; i < beta.length; i++) {
            beta[i] = (byte) i;
        }

        return create(omega.clone(), beta, canonical);
    }

    private static PrimitiveCyclicTargetPair create(final byte[] omega, final byte[] beta, final boolean canonical) {
        final int n = omega.length;
        if (n < 1 || n > MAX_SYMBOLS || beta.length != n) {
            throw new IllegalArgumentException("Primitive pair domain must be 1..21");
        }

        int images = 0, symbols = 0;
        val target = new int[n];
        for (int i = 0; i < n; i++) {
            final int image = Byte.toUnsignedInt(omega[i]), symbol = Byte.toUnsignedInt(beta[i]);
            if (image >= n || symbol >= n || (images & (1 << image)) != 0 || (symbols & (1 << symbol)) != 0) {
                throw new IllegalArgumentException("Pair vectors must be domain bijections");
            }

            images |= 1 << image;
            symbols |= 1 << symbol;
        }
        for (int i = 0; i < n; i++) {
            target[Byte.toUnsignedInt(beta[i])] = Byte.toUnsignedInt(omega[Byte.toUnsignedInt(beta[(i + 1) % n])]);
        }

        val rho = new byte[n];
        int x = 0, visited = 0;
        for (int i = 0; i < n; i++) {
            if ((visited & (1 << x)) != 0) {
                throw new IllegalArgumentException("Target is not a full cycle");
            }

            visited |= 1 << x;
            rho[i] = (byte) x;
            x = target[x];
        }
        if (x != 0) {
            throw new IllegalArgumentException("Target cycle did not close");
        }

        return new PrimitiveCyclicTargetPair(omega, beta, rho, canonical);
    }

    public int size() {
        return omega.length;
    }

    public int algebraicImage(final int symbol) {
        return Byte.toUnsignedInt(omega[symbol]);
    }

    public int currentCycleSymbolAt(final int position) {
        return Byte.toUnsignedInt(beta[position]);
    }

    public int targetCycleSymbolAt(final int position) {
        return Byte.toUnsignedInt(rho[position]);
    }

    public int fixedMask() {
        return fixedMask;
    }

    public boolean isFixedPointFree() {
        return fixedMask == 0;
    }

    public byte[] algebraicPermutationBytes() {
        return omega.clone();
    }

    public byte[] currentCycleBytes() {
        return beta.clone();
    }

    public int[] algebraicImages() {
        return ints(omega);
    }

    public int[] currentCycleSymbols() {
        return ints(beta);
    }

    public void copyAlgebraicImages(final int[] destination) {
        copy(omega, destination);
    }

    public void copyCurrentCycle(final int[] destination) {
        copy(beta, destination);
    }

    private static int[] ints(final byte[] values) {
        val result = new int[values.length];
        copy(values, result);

        return result;
    }

    private static void copy(final byte[] values, final int[] destination) {
        if (destination.length < values.length) {
            throw new IllegalArgumentException("Incomplete destination vector");
        }
        for (int i = 0; i < values.length; i++) {
            destination[i] = Byte.toUnsignedInt(values[i]);
        }
    }

    /**
     * Existing five-bit intrinsic format, with independent owned bytes per caller.
     */
    public byte[] canonicalKey() {
        byte[] result = canonicalKey;
        if (result == null) {
            result = canonical ? normalizedKey() : CANONICALIZER.get().keyFor(algebraicImages(), currentCycleSymbols(), size());
            canonicalKey = result;
        }

        return result.clone();
    }

    public byte[] normalizedKey() {
        for (int i = 0; i < size(); i++) {
            if (currentCycleSymbolAt(i) != i) {
                throw new IllegalArgumentException("Certificate keys require normalized beta");
            }
        }

        val key = new byte[(5 * size() + 7) / 8];
        for (int i = 0; i < size(); i++) {
            final int bit = 5 * i, index = bit >>> 3, remainder = bit & 7, image = algebraicImage(i);
            if (remainder <= 3) {
                key[index] |= (byte) (image << (3 - remainder));
            } else {
                key[index] |= (byte) (image >>> (remainder - 3));
                key[index + 1] |= (byte) (image << (11 - remainder));
            }
        }

        return key;
    }

    public static PrimitiveCyclicTargetPair fromCanonicalKey(final byte[] key, final int n) {
        Objects.requireNonNull(key);
        if (n < 1 || n > MAX_SYMBOLS || key.length != (5 * n + 7) / 8) {
            throw new IllegalArgumentException("Malformed primitive certificate key");
        }

        final int padding = key.length * 8 - 5 * n;
        if (padding != 0 && (key[key.length - 1] & ((1 << padding) - 1)) != 0) {
            throw new IllegalArgumentException("Nonzero certificate key padding");
        }

        val omega = new byte[n];
        for (int i = 0; i < n; i++) {
            int value = 0;
            for (int offset = 0; offset < 5; offset++) {
                final int bit = 5 * i + offset;
                value = (value << 1) | ((key[bit >>> 3] >>> (7 - (bit & 7))) & 1);
            }

            omega[i] = (byte) value;
        }

        val result = fromNormalizedImages(omega, true);
        result.canonicalKey = key.clone();

        return result;
    }

    public PrimitiveCyclicTargetPair canonicalRepresentative() {
        PrimitiveCyclicTargetPair result = representative;
        if (result == null) {
            result = fromCanonicalKey(canonicalKey(), size());
            representative = result;
        }

        return result;
    }

    @Override
    public boolean equals(final Object other) {
        if (!(other instanceof PrimitiveCyclicTargetPair pair) || !Arrays.equals(omega, pair.omega)) {
            return false;
        }

        final int first = zeroPosition(), second = pair.zeroPosition();
        for (int i = 0; i < size(); i++) {
            if (currentCycleSymbolAt((first + i) % size()) != pair.currentCycleSymbolAt((second + i) % size())) {
                return false;
            }
        }

        return true;
    }

    private int zeroPosition() {
        int position = 0;
        while (beta[position] != 0) {
            position++;
        }

        return position;
    }

    @Override
    public int hashCode() {
        int cycleHash = 1, first = zeroPosition();
        for (int i = 0; i < size(); i++) {
            cycleHash = 31 * cycleHash + currentCycleSymbolAt((first + i) % size());
        }

        return 31 * Arrays.hashCode(omega) + cycleHash;
    }

    @Override
    public String toString() {
        return "PrimitivePair(" + size() + ",omega=" + Arrays.toString(omega) + ")";
    }
}
