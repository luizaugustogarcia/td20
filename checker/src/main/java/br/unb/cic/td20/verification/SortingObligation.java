package br.unb.cic.td20.verification;

import br.unb.cic.td20.reduction.KnownDiameters;
import br.unb.cic.td20.model.PrimitiveCyclicTargetPair;

import java.util.Objects;

/**
 * A contracted obligation with its explicit sorting budget.
 */
record SortingObligation(int maximumMoves, PrimitiveCyclicTargetPair pair) {

    SortingObligation {
        Objects.requireNonNull(pair);
        if (maximumMoves < 1 || maximumMoves > KnownDiameters.ROOT_ALLOWANCE) {
            throw new IllegalArgumentException("Invalid reconstruction budget");
        }
        if (!pair.isFixedPointFree()) {
            throw new IllegalArgumentException("Reconstruction states must be contracted");
        }
    }
}
