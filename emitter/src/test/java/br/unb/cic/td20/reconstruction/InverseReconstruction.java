package br.unb.cic.td20.reconstruction;

import br.unb.cic.td20.reduction.CyclicTargetTranspositions.Transposition;
import br.unb.cic.td20.reduction.CyclicTargetTranspositions;
import br.unb.cic.td20.reduction.ThreeTranspositionReductionRule;
import br.unb.cic.td20.model.CyclicTargetPair;
import br.unb.cic.td20.permutation.Cycle;
import br.unb.cic.td20.permutation.MulticyclePermutation;
import lombok.val;

import java.util.Arrays;
import java.util.function.Consumer;

/**
 * Complete inverse gains 0..3 on both endpoints, with exact forward replay.
 */
public final class InverseReconstruction {

    private InverseReconstruction() {
    }

    public static void generatePredecessors(final CyclicTargetPair child, final int gain, final Consumer<CyclicTargetPair> output) {
        if (gain < 0 || gain > 3 || child.getCurrentCycle().size() + gain > ThreeTranspositionReductionRule.ROOT_SYMBOLS) {
            throw new IllegalArgumentException("Invalid inverse gain or domain");
        }
        for (final int x : child.getCurrentCycle().getSymbols()) {
            if (child.getAlgebraicPermutation().image(x) == x) {
                throw new IllegalArgumentException("Contract fixed points before reconstruction");
            }
        }

        reconstructOnCurrentCycle(child, gain, output);
        reconstructOnCurrentCycle(interchangeEndpoints(child), gain, parent -> output.accept(interchangeEndpoints(parent)));
    }

    public static CyclicTargetPair interchangeEndpoints(final CyclicTargetPair cyclicTargetPair) {
        return CyclicTargetPair.of(cyclicTargetPair.getAlgebraicPermutation().getInverse(), cyclicTargetPair.getTargetCycle());
    }

    private static void reconstructOnCurrentCycle(final CyclicTargetPair child, final int gain, final Consumer<CyclicTargetPair> output) {
        final int m = child.getCurrentCycle().size(), n = m + gain;
        val omega = new int[n];
        for (int x = 0; x < n; x++) {
            omega[x] = x < m ? child.getAlgebraicPermutation().image(x) : x;
        }

        restoreFixedSymbols(child, omega, new int[gain], 0, 1, output);
    }

    private static void restoreFixedSymbols(final CyclicTargetPair child,
            final int[] omega,
            final int[] slots,
            final int depth,
            final int minimum,
            final Consumer<CyclicTargetPair> output) {
        if (depth < slots.length) {
            for (int slot = minimum; slot < omega.length - (slots.length - depth - 1); slot++) {
                slots[depth] = slot;
                restoreFixedSymbols(child, omega, slots, depth + 1, slot + 1, output);
            }

            return;
        }

        final int m = child.getCurrentCycle().size(), gain = slots.length;
        val beta = new int[omega.length];
        int old = 0, restored = 0;
        for (int i = 0; i < beta.length; i++) {
            beta[i] = restored < gain && slots[restored] == i ? m + restored++ : child.getCurrentCycle().get(old++);
        }
        if (gain == 3) {
            reverseTransposition(omega, beta, m, m + 1, m + 2, gain, output);
        } else if (gain == 2) {
            for (int x = 0; x < m; x++) reverseTransposition(omega, beta, m, m + 1, x, gain, output);
        } else if (gain == 1) {
            for (int x = 0; x < m - 1; x++) for (int y = x + 1; y < m; y++) reverseTransposition(omega, beta, m, x, y, gain, output);
        } else {
            for (int x = 0; x < m - 2; x++) for (int y = x + 1; y < m - 1; y++) for (int z = y + 1; z < m; z++) reverseTransposition(omega, beta, x, y, z, gain, output);
        }
    }

    private static void reverseTransposition(final int[] childOmega,
            final int[] childBeta,
            final int a,
            final int b,
            final int c,
            final int gain,
            final Consumer<CyclicTargetPair> output) {
        final Transposition inverse = applicableTransposition(childBeta, a, b, c);
        final int[] omega = CyclicTargetTranspositions.applyToAlgebraicPermutation(childOmega, inverse);
        for (int x = 0; x < omega.length; x++) {
            if (omega[x] == x) {
                return;
            }
        }

        final int[] beta = CyclicTargetTranspositions.applyToCurrentCycle(childBeta, inverse);
        final Transposition forward = applicableTransposition(beta, a, b, c);
        if (CyclicTargetTranspositions.gain(omega, forward) != gain) {
            return;
        }
        if (!Arrays.equals(childOmega, CyclicTargetTranspositions.applyToAlgebraicPermutation(omega, forward))
                || !Arrays.equals(childBeta, CyclicTargetTranspositions.applyToCurrentCycle(beta, forward))) {
            throw new IllegalStateException("Eriksson inverse failed actual forward replay");
        }

        output.accept(cyclicTargetPair(omega, beta));
    }

    private static Transposition applicableTransposition(final int[] beta, final int a, final int b, final int c) {
        val values = new int[3];
        int size = 0;
        for (final int x : beta) {
            if (x == a || x == b || x == c) {
                values[size++] = x;
            }
        }
        if (size != 3) {
            throw new IllegalArgumentException("Support outside current cycle");
        }

        return new Transposition(values[0], values[1], values[2]);
    }

    private static CyclicTargetPair cyclicTargetPair(final int[] omega, final int[] beta) {
        val permutation = new MulticyclePermutation();
        val seen = new boolean[omega.length];
        for (int x = 0; x < omega.length; x++) {
            if (!seen[x]) {
                val cycle = new int[omega.length];
                int size = 0, y = x;
                do {
                    cycle[size++] = y;
                    seen[y] = true;
                    y = omega[y];
                } while (y != x);

                permutation.add(Cycle.of(Arrays.copyOf(cycle, size)));
            }
        }

        return CyclicTargetPair.ofOwned(permutation, Cycle.of(beta));
    }
}
