package br.unb.cic.td20.search;

import br.unb.cic.td20.bracelet.DirectTwistedBraceletGenerator;
import br.unb.cic.td20.certificate.CertificateValidator;
import br.unb.cic.td20.certificate.SortingCertificate;
import br.unb.cic.td20.reduction.KnownDiameters;
import br.unb.cic.td20.model.CyclicTargetPair;
import br.unb.cic.td20.model.PrimitiveCyclicTargetPair;
import br.unb.cic.td20.permutation.Cycle;
import br.unb.cic.td20.permutation.MulticyclePermutation;
import lombok.val;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class CpuPrefixSearchTest {

    @Test
    void allValidPairsThroughSixSymbolsMatchIndependentRestrictedSearch() {
        for (int n = 1; n <= 6; n++) {
            val beta = new int[n];
            Arrays.setAll(beta, i -> i);
            permute(beta.clone(),
                    0,
                    omega -> {
                        if (!hasCyclicTarget(omega)) {
                            return;
                        }

                        val input = pair(omega, beta);
                        for (int budget = 1; budget <= 3; budget++) {
                            val result = br.unb.cic.td20.search.CpuPrefixFixtures.search(input, budget, budget, Integer.MAX_VALUE);
                            assertEquals(oracle(omega, beta, 0, budget),
                                    result.isPresent(),
                                    "omega=" + Arrays.toString(omega) + " budget=" + budget);

                            val primitive = br.unb.cic.td20.search.CpuPrefixFixtures.search(br.unb.cic.td20.model.PairFixtures.of(omega, beta), budget, budget, Integer.MAX_VALUE);
                            assertEquals(oracle(omega, beta, 0, budget),
                                    primitive.isPresent(),
                                    "primitive omega=" + Arrays.toString(omega) + " budget=" + budget);
                            if (primitive.isPresent()) {
                                val packed = primitive.orElseThrow();
                                val legacy = result.orElseThrow();
                                assertEquals(legacy.kind().name(), packed.kind().name());
                                assertEquals(legacy.moves().size(), packed.moveCount());
                                for (int step = 0; step < packed.moveCount(); step++) {
                                    val move = legacy.moves().get(step);
                                    assertEquals(move.get(0) | (move.get(1) << 5) | (move.get(2) << 10), packed.moveAt(step));
                                }

                                br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(br.unb.cic.td20.model.PairFixtures.of(omega, beta), packed, budget);
                            }

                            result.ifPresent(record -> check(input, record));
                            if (result.isPresent()) {
                                br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(input, result.orElseThrow(), budget);
                            }
                        }
                    });
        }
    }

    @Test
    void fixedPointsAreCountedAtDepthZeroAndAfterMoves() {
        final int[] omega = { 0, 2, 3, 1, 5, 6, 4 }, beta = { 0, 1, 2, 3, 4, 5, 6 };
        val input = pair(omega, beta);
        val result = br.unb.cic.td20.search.CpuPrefixFixtures.search(input, 2, 3, 8192).orElseThrow();
        assertEquals(SortingCertificate.Kind.DIAMETER_CLOSURE, result.kind());
        assertEquals(1, result.moves().size());
        br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(input, result, 2);
        assertTrue(br.unb.cic.td20.search.CpuPrefixFixtures.search(input, 1, 3, 8192).isEmpty());

        val initial = br.unb.cic.td20.search.CpuPrefixFixtures.search(input, 4, 0, 0).orElseThrow();
        assertTrue(initial.moves().isEmpty());
        br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(input, initial, 4);

        val identity = br.unb.cic.td20.search.CpuPrefixFixtures.search(pair(beta, beta), 1, 0, 0).orElseThrow();
        assertEquals(SortingCertificate.Kind.COMPLETE, identity.kind());
        assertTrue(identity.moves().isEmpty());
    }

    @Test
    void primitiveWorkspaceKeepsAnchorsAndInputsAcrossLargeThenSmallDomains() {
        val input = CyclicTargetPair.of(new MulticyclePermutation("(0)(1 5 9 13)(2 7 10 8)(14 11 3)(12 6 4)"),
                Cycle.of(java.util.stream.IntStream.range(0, 15).toArray()).startingBy(2));
        val omega = new int[15];
        Arrays.setAll(omega, input.getAlgebraicPermutation()::image);

        val pair = br.unb.cic.td20.model.PairFixtures.of(omega, input.getCurrentCycle().getSymbols());
        val beforeOmega = pair.algebraicPermutationBytes();
        val beforeBeta = pair.currentCycleBytes();
        val result = br.unb.cic.td20.search.CpuPrefixFixtures.search(pair, 7, 1, 1).orElseThrow();
        assertEquals(1, result.moveCount());
        assertEquals(5 | (9 << 5) | (1 << 10), java.util.stream.IntStream.range(0,result.moveCount()).map(result::moveAt).toArray()[0]);
        br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(pair, result, 7);
        assertArrayEquals(beforeOmega, pair.algebraicPermutationBytes());
        assertArrayEquals(beforeBeta, pair.currentCycleBytes());
        assertTrue(br.unb.cic.td20.search.CpuPrefixFixtures.search(pair, 7, 0, 8192).isEmpty());
        assertTrue(br.unb.cic.td20.search.CpuPrefixFixtures.searchWithinNanos(pair, 7, 3, 0).isEmpty());

        val identity = br.unb.cic.td20.model.PairFixtures.of(new int[] { 0 }, new int[] { 0 });
        assertEquals(br.unb.cic.td20.certificate.PrimitiveCertificate.Kind.COMPLETE,
                br.unb.cic.td20.search.CpuPrefixFixtures.search(identity, 1, 0, 0).orElseThrow().kind());
        Thread.currentThread().interrupt();

        try {
            assertThrows(java.util.concurrent.CancellationException.class, () -> br.unb.cic.td20.search.CpuPrefixFixtures.search(pair, 7, 3, 8192));
        } finally {
            Thread.interrupted();
        }
        assertArrayEquals(beforeOmega, pair.algebraicPermutationBytes());
        assertArrayEquals(beforeBeta, pair.currentCycleBytes());
        assertEquals(result, br.unb.cic.td20.search.CpuPrefixFixtures.search(pair, 7, 1, 1).orElseThrow());
    }

    @Test
    void boundsProduceMissesAndLeaveTheOriginalObligationUntouched() {
        val input = pair(new int[] { 1, 2, 0, 4, 5, 3 }, new int[] { 0, 1, 2, 3, 4, 5 });
        val before = input.toString();
        assertTrue(br.unb.cic.td20.search.CpuPrefixFixtures.search(input, 2, 0, 8192).isEmpty());
        assertTrue(br.unb.cic.td20.search.CpuPrefixFixtures.search(input, 2, 3, 0).isEmpty());

        val first = br.unb.cic.td20.search.CpuPrefixFixtures.search(input, 2, 3, 8192).orElseThrow();
        val second = br.unb.cic.td20.search.CpuPrefixFixtures.search(input, 2, 3, 8192).orElseThrow();
        assertEquals(first, second);
        assertEquals(before, input.toString());
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.search.CpuPrefixFixtures.search(input, 0, 3, 8192));
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.search.CpuPrefixFixtures.search(input, 2, -1, 8192));
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.search.CpuPrefixFixtures.search(input, 2, 3, -1));
    }

    @Test
    void totallyUnorientedStatesUseActualSortingPrefixes() {
        val closed = new AtomicInteger();
        br.unb.cic.td20.bracelet.BraceletFixtures.generateRepresentatives(new int[] { 3, 2, 2 },
                new boolean[3],
                input -> {
                    val result = br.unb.cic.td20.search.CpuPrefixFixtures.search(input, 3, 3, Integer.MAX_VALUE);
                    if (result.isPresent()) {
                        assertFalse(result.orElseThrow().moves().isEmpty());
                        check(input, result.orElseThrow());
                        br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(input, result.orElseThrow(), 3);
                        closed.incrementAndGet();
                    }
                });
        assertTrue(closed.get() > 0);
    }

    @Test
    void closureIsCheckedAtTheThirdDepthOfATotallyUnorientedPrefix() {
        val input = CyclicTargetPair.of(new MulticyclePermutation("(0 5 2)(1 7 3)(4 8 6)"),
                Cycle.of(0, 1, 2, 3, 4, 5, 6, 7, 8));
        assertTrue(br.unb.cic.td20.search.CpuPrefixFixtures.search(input, 4, 2, 8192).isEmpty());

        val result = br.unb.cic.td20.search.CpuPrefixFixtures.search(input, 4, 3, 8192).orElseThrow();
        assertEquals(3, result.moves().size());
        assertEquals(SortingCertificate.Kind.DIAMETER_CLOSURE, result.kind());
        check(input, result);
        br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(input, result, 4);
    }

    @Test
    void consecutiveEvenLengthSupportClosesAfterVirtualContractionAcrossTheOrigin() {
        final int[] order = java.util.stream.IntStream.range(0, 15).toArray();
        val input = CyclicTargetPair.of(new MulticyclePermutation("(0)(1 5 9 13)(2 7 10 8)(14 11 3)(12 6 4)"),
                Cycle.of(order).startingBy(2));
        // Fourteen nonfixed symbols need eight moves initially. The first
        // consecutive support creates two fixed points, leaving TD(11)=6.
        val result = br.unb.cic.td20.search.CpuPrefixFixtures.search(input, 7, 1, 1).orElseThrow();
        assertEquals(List.of(Cycle.of(5, 9, 1)), result.moves());
        assertEquals(SortingCertificate.Kind.DIAMETER_CLOSURE, result.kind());
        check(input, result);
        br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(input, result, 7);
    }

    @Test
    void positiveGainPrefixesReachClosureBeforeTheCubicScanConsumesTheBudget() {
        val input = CyclicTargetPair.of(new MulticyclePermutation("(0 4 2)(1 5 3)(6 10 8)(7 14 9)(11 17 13)(12 15)(16 18)"),
                Cycle.of(java.util.stream.IntStream.range(0, 19).toArray()));
        assertTrue(br.unb.cic.td20.reduction.ReferenceTranspositions.isTotallyUnoriented(java.util.stream.IntStream.range(0, 19).map(input.getAlgebraicPermutation()::image).toArray(),
                input.getCurrentCycle().getSymbols()));

        val result = br.unb.cic.td20.search.CpuPrefixFixtures.search(input, 9, 3, 8192).orElseThrow();
        assertEquals(3, result.moves().size());
        assertEquals(SortingCertificate.Kind.DIAMETER_CLOSURE, result.kind());
        check(input, result);
        br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(input, result, 9);
    }

    private static void check(final CyclicTargetPair input, final SortingCertificate result) {
        val omega = new int[input.getCurrentCycle().size()];
        Arrays.setAll(omega, input.getAlgebraicPermutation()::image);

        Cycle beta = input.getCurrentCycle();
        for (val move : result.moves()) {
            final int a = move.get(0), b = move.get(1), c = move.get(2);
            assertTrue(beta.indexOf(a) < beta.indexOf(b) && beta.indexOf(b) < beta.indexOf(c));
            assertNotEquals(a, omega[a]);
            assertNotEquals(b, omega[b]);
            assertNotEquals(c, omega[c]);

            final int oldOdd = oddCycles(omega);
            final int oa = omega[a], ob = omega[b], oc = omega[c];
            omega[a] = oc;
            omega[b] = oa;
            omega[c] = ob;

            final int delta = oddCycles(omega) - oldOdd;
            assertTrue(delta == 0 || delta == 2);
            beta = CyclicOrderOperations.applyTransposition(beta, move);
        }
    }

    private static boolean oracle(final int[] omega, final int[] beta, final int used, final int budget) {
        int nonfixed = 0;
        for (int symbol = 0; symbol < omega.length; symbol++) {
            if (omega[symbol] != symbol) {
                nonfixed++;
            }
        }
        if (KnownDiameters.knownDiameter(nonfixed) <= budget - used) {
            return true;
        }
        if (used == budget) {
            return false;
        }

        final int odd = oddCycles(omega);
        for (int i = 0; i < beta.length - 2; i++) {
            for (int j = i + 1; j < beta.length - 1; j++) {
                for (int k = j + 1; k < beta.length; k++) {
                    final int a = beta[i], b = beta[j], c = beta[k];
                    if (omega[a] == a || omega[b] == b || omega[c] == c) {
                        continue;
                    }

                    final int[] next = omega.clone();
                    next[a] = omega[c];
                    next[b] = omega[a];
                    next[c] = omega[b];

                    final int delta = oddCycles(next) - odd;
                    if (delta != 0 && delta != 2) {
                        continue;
                    }

                    final int[] order = beta.clone();
                    System.arraycopy(beta, j, order, i, k - j);
                    System.arraycopy(beta, i, order, i + k - j, j - i);
                    if (oracle(next, order, used + 1, budget)) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private static int oddCycles(final int[] omega) {
        val seen = new boolean[omega.length];
        int odd = 0;
        for (int symbol = 0; symbol < omega.length; symbol++) {
            if (!seen[symbol]) {
                int current = symbol, length = 0;
                do {
                    seen[current] = true;
                    length++;
                    current = omega[current];
                } while (current != symbol);

                odd += length & 1;
            }
        }

        return odd;
    }

    private static CyclicTargetPair pair(final int[] omega, final int[] beta) {
        val cycles = new MulticyclePermutation();
        val seen = new boolean[omega.length];
        for (int symbol = 0; symbol < omega.length; symbol++) {
            if (!seen[symbol]) {
                val symbols = new ArrayList<Integer>();
                int current = symbol;
                do {
                    seen[current] = true;
                    symbols.add(current);
                    current = omega[current];
                } while (current != symbol);

                cycles.add(Cycle.of(symbols.stream().mapToInt(Integer::intValue).toArray()));
            }
        }

        return CyclicTargetPair.of(cycles, Cycle.of(beta));
    }

    private static boolean hasCyclicTarget(final int[] omega) {
        int current = 0, count = 0;
        do {
            current = omega[(current + 1) % omega.length];
            count++;
        } while (current != 0 && count <= omega.length);

        return count == omega.length;
    }

    private static void permute(final int[] values, final int index, final Consumer<int[]> sink) {
        if (index == values.length) {
            sink.accept(values.clone());
            return;
        }
        for (int next = index; next < values.length; next++) {
            int value = values[next];
            values[next] = values[index];
            values[index] = value;
            permute(values, index + 1, sink);
            value = values[next];
            values[next] = values[index];
            values[index] = value;
        }
    }
}
