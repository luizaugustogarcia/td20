package br.unb.cic.td20.reduction;

import lombok.val;

/**
 * Active Eriksson two-sided reduction followed by one further move.
 * Source and target are interchangeable because their sorting distance is
 * symmetric. A target-side move is a source-side move on (omega^-1, rho).
 * A move on either side costs one in the resulting triangle-inequality bound.
 *
 * <p>First seek an immediate gain >=2 on either side. Otherwise enumerate every
 * first transposition (including gain zero), every second transposition leaving
 * at least three fixed symbols, and a third creating at least two more. Two
 * moves leaving >=4 fixed symbols already close by the paper's diameters.
 * Contract fixed points before every subsequent fixed-point-free move test.
 * No assumption that the first two moves are qualifying 2-moves is made.
 */
public final class ThreeTranspositionReduction {

    private ThreeTranspositionReduction() {
    }

    private record State(int[] omega, int[] beta) {
    }

    public static boolean admitsReductionOrKnownBound(final int[] omega, final int[] beta) {
        // Validates fixed-point-free input arrays.
        CyclicTargetTranspositions.transpositionsWithGainAtLeastTwo(omega, beta);
        if (!CyclicTargetTranspositions.isRealizable(omega, beta)) {
            throw new IllegalArgumentException("Expected a valid cyclic-target pair");
        }

        return admitsReductionOrKnownBoundUnchecked(omega, beta, false);
    }

    static boolean admitsReductionOrKnownBoundUnchecked(final int[] omega, final int[] beta, final boolean allCurrentExcluded) {
        val root = new State(omega, beta);
        // Eriksson Lemma 5.1 excludes the reverse permutation. Theorem 4.2
        // independently gives ceil(N/2), which fits the configured root budget.
        if (omega.length == KnownDiameters.ROOT_SYMBOLS && (omega.length + 1) / 2 <= KnownDiameters.ROOT_ALLOWANCE && isReversePermutation(root)) {
            return true;
        }

        final State inverse = interchangeEndpoints(root);
        if (hasTranspositionWithGainAtLeastTwo(root) || hasTranspositionWithGainAtLeastTwo(inverse)) {
            return true;
        }
        for (int firstSide = 0; firstSide < 2; firstSide++) {
            final State start = firstSide == 0 ? root : inverse;
            final int[] current = start.beta;
            for (int i = 0; i < current.length - 2; i++) {
                for (int j = i + 1; j < current.length - 1; j++) {
                    for (int k = j + 1; k < current.length; k++) {
                        val first = new CyclicTargetTranspositions.Transposition(current[i], current[j], current[k]);
                        final int firstGain = CyclicTargetTranspositions.gain(start.omega, first);
                        if (firstGain >= 2) {
                            return true;
                        }

                        final State next = applyAndContract(start, first);
                        for (int secondSide = 0; secondSide < 2; secondSide++) {
                            final State secondState = secondSide == 0 ? next : interchangeEndpoints(next);
                            for (val second : CyclicTargetTranspositions.transpositionsWithGainAtLeastTwo(secondState.omega, secondState.beta)) {
                                final int fixed = firstGain + CyclicTargetTranspositions.gain(secondState.omega, second);
                                if (fixed < 3) {
                                    continue;
                                }
                                if (fixed >= 4) {
                                    return true;
                                }

                                final State endpoint = applyAndContract(secondState, second);
                                if (!(allCurrentExcluded && firstSide == 0 && secondSide == 0) && hasTranspositionWithGainAtLeastTwo(endpoint)) {
                                    return true;
                                }
                                if (hasTranspositionWithGainAtLeastTwo(interchangeEndpoints(endpoint))) {
                                    return true;
                                }
                            }
                        }
                    }
                }
            }
        }

        return false;
    }

    private static State applyAndContract(final State state, final CyclicTargetTranspositions.Transposition move) {
        final int[] omega = CyclicTargetTranspositions.applyToAlgebraicPermutation(state.omega, move);
        final int[] beta = CyclicTargetTranspositions.applyToCurrentCycle(state.beta, move);
        val contracted = CyclicTargetTranspositions.contractFixedPoints(omega, beta);

        return new State(contracted.omega(), contracted.beta());
    }

    private static State interchangeEndpoints(final State state) {
        final int n = state.omega.length;
        final int[] inverse = new int[n], target = new int[n], cycle = new int[n];
        for (int x = 0; x < n; x++) {
            inverse[state.omega[x]] = x;
        }
        for (int i = 0; i < n; i++) {
            target[state.beta[i]] = state.omega[state.beta[(i + 1) % n]];
        }

        int x = 0;
        for (int i = 0; i < n; i++) {
            cycle[i] = x;
            x = target[x];
        }

        return new State(inverse, cycle);
    }

    private static boolean hasTranspositionWithGainAtLeastTwo(final State state) {
        final int n = state.omega.length;
        val position = new int[n];
        for (int i = 0; i < n; i++) {
            position[state.beta[i]] = i;
        }
        for (int a = 0; a < n; a++) {
            final int b = state.omega[a], c = state.omega[b];
            if (a == b || a == c || b == c) {
                continue;
            }
            if ((position[b] - position[a] + n) % n < (position[c] - position[a] + n) % n) {
                return true;
            }
        }

        return false;
    }

    private static boolean isReversePermutation(final State state) {
        final int n = state.omega.length;
        for (int i = 0; i < n; i++) {
            if (state.omega[state.beta[i]] != state.beta[(i + n - 2) % n]) {
                return false;
            }
        }

        return true;
    }
}
