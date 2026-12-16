package br.unb.cic.td20.certificate;

import br.unb.cic.td20.reduction.KnownDiameters;
import br.unb.cic.td20.model.CyclicTargetPair;
import br.unb.cic.td20.model.PrimitiveCyclicTargetPair;
import br.unb.cic.td20.permutation.Cycle;
import br.unb.cic.td20.permutation.MulticyclePermutation;
import br.unb.cic.td20.permutation.PermutationGroups;
import br.unb.cic.td20.search.CyclicOrderOperations;
import lombok.val;

import java.util.List;

/**
 * Replays a witness and verifies only intrinsic certificate obligations.
 */
public final class ReferenceCertificateValidator {

    private static final ThreadLocal<ReplayWorkspace> WORKSPACE = ThreadLocal.withInitial(ReplayWorkspace::new);

    /**
     * Replays packed moves using one worker-owned workspace; the source pair is immutable.
     */
    public static int requiredBudget(final PrimitiveCyclicTargetPair pair, final PrimitiveCertificate result) {
        final int n = pair.size();
        val work = WORKSPACE.get();
        final int[] omega = work.omega, beta = work.beta, positions = work.positions;
        final int[] scratch = work.scratch, target = work.target;
        for (int symbol = 0; symbol < n; symbol++) {
            omega[symbol] = pair.algebraicImage(symbol);
        }
        if (result.moveCount() != 0) {
            for (int i = 0; i < n; i++) {
                beta[i] = pair.currentCycleSymbolAt(i);
                positions[beta[i]] = i;
                target[pair.targetCycleSymbolAt(i)] = pair.targetCycleSymbolAt(i + 1 == n ? 0 : i + 1);
            }
        }
        for (int step = 0; step < result.moveCount(); step++) {
            final int move = result.moveAt(step);
            final int a = move & 31, b = (move >>> 5) & 31, c = (move >>> 10) & 31;
            if (a < 0 || b < 0 || c < 0 || a >= n || b >= n || c >= n) {
                throw new IllegalArgumentException("Move lies outside the current-cycle domain");
            }

            final int first = positions[a], second = positions[b], third = positions[c];
            if (!(first < second && second < third)) {
                throw new IllegalArgumentException("Move is not an ordered triple in the current cyclic order");
            }

            // omega' = omega * (a b c)^-1; swap beta's two adjacent blocks.
            final int oldA = omega[a], oldB = omega[b];
            omega[a] = omega[c];
            omega[b] = oldA;
            omega[c] = oldB;
            System.arraycopy(beta, first, scratch, 0, third - first);
            System.arraycopy(scratch, second - first, beta, first, third - second);
            System.arraycopy(scratch, 0, beta, first + third - second, second - first);
            for (int i = first; i < third; i++) {
                positions[beta[i]] = i;
            }

            for (int i = 0; i < n; i++) {
                if (omega[beta[i + 1 == n ? 0 : i + 1]] != target[beta[i]]) {
                    throw new IllegalArgumentException("Certificate move does not preserve the cyclic target");
                }
            }
        }

        int nonfixed = 0;
        for (int symbol = 0; symbol < n; symbol++) {
            if (omega[symbol] != symbol) {
                nonfixed++;
            }
        }
        if (result.kind() == PrimitiveCertificate.Kind.COMPLETE) {
            if (nonfixed != 0) {
                throw new IllegalArgumentException("Certificate does not sort the algebraic permutation");
            }

            return result.moveCount();
        }

        final int diameter = KnownDiameters.knownDiameter(nonfixed);
        if (diameter == Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Closure uses an unknown diameter");
        }

        return Math.addExact(result.moveCount(), diameter);
    }

    public static int validatedRequiredBudget(final PrimitiveCyclicTargetPair pair, final PrimitiveCertificate result, final int maximumMoves) {
        if (maximumMoves < 0) {
            throw new IllegalArgumentException("Negative move budget");
        }

        final int required = requiredBudget(pair, result);
        if (required > maximumMoves) {
            throw new IllegalArgumentException("Sorting result does not close the requested move budget");
        }

        return required;
    }

    private static final class ReplayWorkspace {

        final int[] omega = new int[KnownDiameters.ROOT_SYMBOLS];
        final int[] beta = new int[KnownDiameters.ROOT_SYMBOLS];
        final int[] positions = new int[KnownDiameters.ROOT_SYMBOLS];
        final int[] scratch = new int[KnownDiameters.ROOT_SYMBOLS];
        final int[] target = new int[KnownDiameters.ROOT_SYMBOLS];
    }

    private ReferenceCertificateValidator() {
    }

    public static void validate(final CyclicTargetPair pair, final List<Cycle> moves, final int maximumMoves) {
        validate(pair, SortingCertificate.complete(moves), maximumMoves);
    }

    /**
     * Replays every transposition, then derives the required budget from the actual remainder.
     */
    public static int requiredBudget(final CyclicTargetPair pair, final SortingCertificate result) {
        val moves = result.moves();
        val target = pair.getTargetCycle();
        Cycle beta = pair.getCurrentCycle();
        MulticyclePermutation omega = pair.getAlgebraicPermutation();
        for (val move : moves) {
            requireApplicable(beta, move);
            omega = PermutationGroups.computeProduct(omega, move.getInverse());
            beta = CyclicOrderOperations.applyTransposition(beta, move);

            val currentTarget = PermutationGroups.computeProduct(true, beta.size(), omega, beta);
            if (!currentTarget.equals(new MulticyclePermutation(target))) {
                throw new IllegalArgumentException("Certificate move does not preserve the cyclic target: " + move);
            }
        }
        if (result.kind() == SortingCertificate.Kind.COMPLETE) {
            if (!omega.isIdentity()) {
                throw new IllegalArgumentException("Certificate does not sort the algebraic permutation");
            }

            return moves.size();
        }

        int nonfixed = 0;
        for (int symbol = 0; symbol < beta.size(); symbol++) {
            if (omega.image(symbol) != symbol) {
                nonfixed++;
            }
        }

        final int diameter = KnownDiameters.knownDiameter(nonfixed);
        if (diameter == Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Closure uses an unknown diameter");
        }

        return Math.addExact(moves.size(), diameter);
    }

    public static void validate(final CyclicTargetPair pair, final SortingCertificate result, final int maximumMoves) {
        validatedRequiredBudget(pair, result, maximumMoves);
    }

    /**
     * Replays once, validates the upper bound, and returns it for requested-budget comparisons.
     */
    public static int validatedRequiredBudget(final CyclicTargetPair pair, final SortingCertificate result, final int maximumMoves) {
        if (maximumMoves < 0) {
            throw new IllegalArgumentException("Sorting result does not close the requested move budget");
        }

        final int required = requiredBudget(pair, result);
        if (required > maximumMoves) {
            throw new IllegalArgumentException("Sorting result does not close the requested move budget");
        }

        return required;
    }

    private static void requireApplicable(final Cycle beta, final Cycle move) {
        if (move.size() != 3 || move.get(0) == move.get(1) || move.get(1) == move.get(2) || move.get(0) == move.get(2)) {
            throw new IllegalArgumentException("A move must contain three distinct symbols");
        }

        final int first = beta.indexOf(move.get(0));
        final int second = beta.indexOf(move.get(1));
        final int third = beta.indexOf(move.get(2));
        if (first < 0 || second < 0 || third < 0 || !(first < second && second < third)) {
            throw new IllegalArgumentException("Move is not an ordered triple in the current cyclic order: " + move);
        }
    }
}
