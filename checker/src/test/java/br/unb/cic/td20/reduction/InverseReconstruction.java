package br.unb.cic.td20.reduction;

import br.unb.cic.td20.model.CyclicTargetPair;
import br.unb.cic.td20.permutation.Cycle;
import br.unb.cic.td20.permutation.MulticyclePermutation;
import br.unb.cic.td20.permutation.PermutationGroups;
import br.unb.cic.td20.search.CyclicOrderOperations;
import lombok.val;

import java.util.Arrays;
import java.util.function.Consumer;

/**
 * Checker-owned restoration by sequential insertion and arbitrary inverse supports.
 */
public final class InverseReconstruction {

    private InverseReconstruction() {
    }

    public static void generatePredecessors(final CyclicTargetPair child, final int gain, final Consumer<CyclicTargetPair> output) {
        if (gain < 0
                || gain > 3
                || child.getCurrentCycle().size() + gain > ThreeTranspositionReductionRule.ROOT_SYMBOLS
                || br.unb.cic.td20.reduction.ReferenceTranspositions.fixed(br.unb.cic.td20.reduction.ReferenceTranspositions.images(child)) != 0) {
            throw new IllegalArgumentException("Expected a contracted child and inverse gain 0..3");
        }

        restoreFixedSymbols(child, child.getCurrentCycle().size(), gain, new int[gain], 0, output);
        restoreFixedSymbols(interchangeEndpoints(child), child.getCurrentCycle().size(), gain, new int[gain], 0, parent -> output.accept(interchangeEndpoints(parent)));
    }

    private static CyclicTargetPair interchangeEndpoints(final CyclicTargetPair pair) {
        val inverse = new MulticyclePermutation();
        for (val cycle : pair.getAlgebraicPermutation()) {
            inverse.add(Cycle.of(cycle.getInverse().getSymbols().clone()));
        }

        // omega^-1 * rho = beta; all owned arrays are fresh.
        return CyclicTargetPair.ofKnownTargetOwned(inverse,
                Cycle.of(pair.getTargetCycle().getSymbols().clone()),
                Cycle.of(pair.getCurrentCycle().getSymbols().clone()));
    }

    private static void restoreFixedSymbols(final CyclicTargetPair state,
            final int original,
            final int gain,
            final int[] added,
            final int depth,
            final Consumer<CyclicTargetPair> output) {
        if (depth == gain) {
            for (int i = 1; i < added.length; i++) {
                if (state.getCurrentCycle().indexOf(added[i - 1]) > state.getCurrentCycle().indexOf(added[i])) {
                    return;
                }
            }

            final int n = state.getCurrentCycle().size();
            for (int a = 0; a < n - 2; a++) {
                for (int b = a + 1; b < n - 1; b++) {
                    for (int c = b + 1; c < n; c++) {
                        final int restored = (a >= original ? 1 : 0) + (b >= original ? 1 : 0) + (c >= original ? 1 : 0);
                        if (restored != gain) {
                            continue;
                        }

                        reverseTransposition(state, a, b, c, gain, output);
                    }
                }
            }

            return;
        }

        final int n = state.getCurrentCycle().size();
        added[depth] = n;

        val omega = new MulticyclePermutation(state.getAlgebraicPermutation());
        omega.add(Cycle.of(n));
        for (int gap = 0; gap < n; gap++) {
            val beta = new int[n + 1];
            int cursor = 0;
            for (int i = 0; i < n; i++) {
                beta[cursor++] = state.getCurrentCycle().get(i);
                if (i == gap) {
                    beta[cursor++] = n;
                }
            }

            restoreFixedSymbols(CyclicTargetPair.of(omega, Cycle.of(beta)), original, gain, added, depth + 1, output);
        }
    }

    private static void reverseTransposition(final CyclicTargetPair child,
            final int a,
            final int b,
            final int c,
            final int gain,
            final Consumer<CyclicTargetPair> output) {
        final Cycle inverse = applicableTransposition(child.getCurrentCycle(), a, b, c);
        val omega = PermutationGroups.computeProduct(child.getAlgebraicPermutation(), inverse.getInverse());
        // computeProduct includes every fixed point; reject before materializing beta.
        for (val cycle : omega) {
            if (cycle.size() == 1) {
                return;
            }
        }

        final Cycle beta = CyclicOrderOperations.applyTransposition(child.getCurrentCycle(), inverse);
        // An inverse transposition preserves omega * beta = rho.
        // Retain the exact forward gain and pair replay below.
        final CyclicTargetPair parent = CyclicTargetPair.ofKnownTargetOwned(omega,
                beta,
                Cycle.of(child.getTargetCycle().getSymbols().clone()));
        final int[] images = br.unb.cic.td20.reduction.ReferenceTranspositions.images(parent);
        if (br.unb.cic.td20.reduction.ReferenceTranspositions.fixed(images) != 0) {
            return;
        }

        final Cycle forward = applicableTransposition(beta, a, b, c);
        if (CyclicTargetTranspositions.gain(images, forward.get(0), forward.get(1), forward.get(2)) != gain) {
            return;
        }
        if (!Arrays.equals(CyclicTargetTranspositions.apply(images, forward.get(0), forward.get(1), forward.get(2)),
                br.unb.cic.td20.reduction.ReferenceTranspositions.images(child)) || !CyclicOrderOperations.applyTransposition(beta, forward).equals(child.getCurrentCycle())) {
            throw new IllegalStateException("Independent two-sided inverse failed forward replay");
        }

        output.accept(parent);
    }

    private static Cycle applicableTransposition(final Cycle beta, final int a, final int b, final int c) {
        return CyclicOrderOperations.areSymbolsInCyclicOrder(beta, a, b, c) ? Cycle.of(a, b, c) : Cycle.of(a, c, b);
    }
}
