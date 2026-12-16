package br.unb.cic.td20.reduction;

import br.unb.cic.td20.model.PrimitiveCyclicTargetPair;
import lombok.val;

import java.util.Objects;

/**
 * Budget-valid local support-clearing powers listed in the paper.
 */
public final class SupportClearing {

    private SupportClearing() {
    }

    public static boolean isSettledByBound(final PrimitiveCyclicTargetPair pair) {
        return supportClearedCycleLength(pair) != 0;
    }

    /**
     * Primitive production path, using beta positions as the cyclic support order.
     */
    public static int supportClearedCycleLength(final PrimitiveCyclicTargetPair pair) {
        Objects.requireNonNull(pair);

        final int n = pair.size();
        if (n != KnownDiameters.ROOT_SYMBOLS) {
            return 0;
        }
        if (!pair.isFixedPointFree()) {
            throw new IllegalArgumentException("Contract algebraic fixed points before testing root support clearing");
        }

        final int[] position = new int[n], omega = new int[n];
        for (int i = 0; i < n; i++) {
            position[pair.currentCycleSymbolAt(i)] = i;
        }
        for (int i = 0; i < n; i++) {
            omega[i] = position[pair.algebraicImage(pair.currentCycleSymbolAt(i))];
        }

        return supportClearedCycleLengthCanonicalUnchecked(omega);
    }

    /**
     * The caller supplies a validated fixed-point-free root with canonical beta.
     */
    static int supportClearedCycleLengthCanonicalUnchecked(final int[] omega) {
        int seen = 0;
        int chosen = 0;
        val support = new int[omega.length];
        for (int first = 0; first < omega.length; first++) {
            if ((seen & (1 << first)) != 0) {
                continue;
            }

            int x = first;
            int length = 0;
            int cycleMask = 0;
            do {
                cycleMask |= 1 << x;
                length++;
                x = omega[x];
            } while (x != first);

            seen |= cycleMask;
            if (length != 9 && length != 11 && length != 13 && length != 17 || chosen != 0 && chosen <= length) {
                continue;
            }

            int index = 0;
            for (int symbol = first; symbol < omega.length; symbol++) {
                if ((cycleMask & (1 << symbol)) != 0) {
                    support[index++] = symbol;
                }
            }
            if (isSupportClearingPower(omega, support, length)) {
                if ((length + 1) / 2 + KnownDiameters.knownDiameter(omega.length - length) > KnownDiameters.ROOT_ALLOWANCE) {
                    throw new IllegalStateException("Unsupported clearing budget");
                }

                chosen = length;
            }
        }

        return chosen;
    }

    static boolean isSupportClearingPower(final int[] omega, final int[] support, final int length) {
        return switch(length) {
            case 9 ->
                isPowerOnSupport(omega, support, length, 7);
            case 11 ->
                isPowerOnSupport(omega, support, length, 6);
            case 13 ->
                isPowerOnSupport(omega, support, length, 7)
                        || isPowerOnSupport(omega, support, length, 10)
                        || isPowerOnSupport(omega, support, length, 11);
            case 17 ->
                isPowerOnSupport(omega, support, length, 9)
                        || isPowerOnSupport(omega, support, length, 13)
                        || isPowerOnSupport(omega, support, length, 15);
            default ->
                false;
        };
    }

    private static boolean isPowerOnSupport(final int[] omega, final int[] support, final int length, final int exponent) {
        for (int rank = 0; rank < length; rank++) {
            if (omega[support[rank]] != support[(rank + exponent) % length]) {
                return false;
            }
        }

        return true;
    }

}
