package br.unb.cic.td20.reconstruction;

import br.unb.cic.td20.reduction.CyclicTargetTranspositions;
import br.unb.cic.td20.model.PrimitiveCanonicalizer;
import br.unb.cic.td20.model.PrimitiveCyclicTargetPair;
import lombok.val;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class FinalInverseReconstructionTest {

    @Test
    void exactResidualMultisetsMatchArbitrarySupportOracleThroughSevenSymbols() {
        val complete = new PrimitiveInverseReconstruction();
        val filtered = new FinalInverseReconstruction();
        val closure = new ImmediateGainBound();
        val canonical = new PrimitiveCanonicalizer();
        final long[] checked = { 0 };
        for (int n = 3; n <= 7; n++) {
            val beta = new int[n];
            Arrays.setAll(beta, i -> i);
            permutations(beta.clone(),
                    0,
                    omega -> {
                        for (int x = 0; x < omega.length; x++) {
                            if (omega[x] == x) {
                                return;
                            }
                        }
                        if (!CyclicTargetTranspositions.isRealizable(omega, beta)) {
                            return;
                        }

                        val source = br.unb.cic.td20.model.PairFixtures.of(omega, beta);
                        for (int gain = 0; gain <= 1; gain++) {
                            val expected = new HashMap<ByteBuffer, Long>();
                            val actual = new HashMap<ByteBuffer, Long>();
                            complete.generatePredecessors(source,
                                    gain,
                                    (w, b, length) -> {
                                        final boolean easy = arbitraryClosure(w, b, length);
                                        assertEquals(easy, closure.isSettledByBound(w, b, length));
                                        if (!easy) {
                                            expected.merge(ByteBuffer.wrap(canonical.keyForKnownPair(w, b, length)), 1L, Long::sum);
                                        }
                                    });

                            final long parents = filtered.generatePredecessors(source,
                                    gain,
                                    (w, b, length) -> {
                                        if (!closure.isSettledByBound(w, b, length)) {
                                            actual.merge(ByteBuffer.wrap(canonical.keyForKnownPair(w, b, length)), 1L, Long::sum);
                                        }
                                    });
                            assertEquals(expected, actual, Arrays.toString(omega) + " gain=" + gain);
                            assertTrue(parents <= filtered.candidateSlots() - filtered.familyClosedSlots());
                            checked[0]++;
                        }
                    });
        }

        assertTrue(checked[0] > 100);
    }

    @Test
    void actualRootDomainsPersistExactlyTheResidualClassesAndRejectIncompleteSets(@TempDir final Path directory) {
        val expected = new TreeSet<String>();
        val closure = new ImmediateGainBound();
        val canonical = new PrimitiveCanonicalizer();
        final List<PrimitiveCyclicTargetPair> sources = List.of(reverseSource(20), reverseSource(21));
        for (val source : sources) {
            new PrimitiveInverseReconstruction().generatePredecessors(source,
                    21 - source.size(),
                    (w, b, n) -> {
                        final boolean easy = arbitraryClosure(w, b, n);
                        assertEquals(easy, closure.isSettledByBound(w, b, n));
                        if (!easy) {
                            expected.add(HexFormat.of().formatHex(canonical.keyForKnownPair(w, b, n)));
                        }
                    });
        }

        assertFalse(expected.isEmpty(), "This fixture must exercise actual residual obligations");

        try (val states = new DiskStateSet(directory.resolve("roots"))) {
            for (val source : sources) {
                states.addFinalInverseGenerated(source);
            }

            assertEquals(expected.size(), states.seal());

            val actual = new TreeSet<String>();
            br.unb.cic.td20.reconstruction.StateSetFixtures.forEach(states,state -> {
                assertEquals(11, state.maximumMoves());
                assertFalse(closure.isSettledByBound(state.primitivePair().algebraicImages(), state.primitivePair().currentCycleSymbols(), state.primitivePair().size()));
                actual.add(HexFormat.of().formatHex(state.primitivePair().canonicalKey()));
            });
            assertEquals(expected, actual);

            val progress = states.finalInverseProgress();
            assertEquals(10260, progress.candidateSlots());
            assertEquals(states.writeProgress().generatedKeyOccurrences(),
                    progress.replayedParents() - progress.immediateClosedParents());
        }

        assertThrows(IllegalStateException.class,
                () -> br.unb.cic.td20.reconstruction.StateSetFixtures.openSealed(directory.resolve("roots"), expected.size() + 1));

        try (val states = new DiskStateSet(directory.resolve("failed"))) {
            val identity = new int[20];
            Arrays.setAll(identity, i -> i);
            assertThrows(IllegalArgumentException.class,
                    () -> states.addFinalInverseGenerated(br.unb.cic.td20.model.PairFixtures.of(identity, identity)));
            assertThrows(IllegalStateException.class, states::seal);
        }
    }

    @Test
    void filteredCheckpointCannotMasqueradeAsAnUnfilteredOrIntermediateInventory(@TempDir final Path directory) throws Exception {
        val checkpoint = new InverseCoverageCheckpoint(InverseCoverageCheckpoint.Stage.ROOTS,
                1,
                2,
                3,
                4,
                InverseCoverageCheckpoint.Mode.RESIDUAL_EXPANSION,
                InverseCoverageCheckpoint.RootInventory.ELEMENTARY_RESIDUALS);
        checkpoint.write(directory);
        assertEquals(checkpoint, InverseCoverageCheckpoint.read(directory));

        val fresh = new InverseCoverageCheckpoint(InverseCoverageCheckpoint.Stage.ROOTS,
                1,
                2,
                3,
                4,
                InverseCoverageCheckpoint.Mode.FULL_SEARCH,
                InverseCoverageCheckpoint.RootInventory.ELEMENTARY_RESIDUALS);
        fresh.write(directory);
        assertEquals(fresh, InverseCoverageCheckpoint.read(directory));

        final Path path = directory.resolve("eriksson-reconstruction-v1.txt");
        val lines = java.nio.file.Files.readAllLines(path);
        assertEquals("td-eriksson-reconstruction-v4", lines.getFirst());
        java.nio.file.Files.write(path, lines.subList(0, 10));
        assertThrows(IllegalStateException.class, () -> InverseCoverageCheckpoint.read(directory));
        lines.set(0, "td-eriksson-reconstruction-v2");
        java.nio.file.Files.write(path, lines);
        assertThrows(IllegalStateException.class, () -> InverseCoverageCheckpoint.read(directory));
        assertThrows(IllegalArgumentException.class,
                () -> new InverseCoverageCheckpoint(InverseCoverageCheckpoint.Stage.AFTER_ONE,
                        1,
                        2,
                        3,
                        -1,
                        InverseCoverageCheckpoint.Mode.RESIDUAL_EXPANSION,
                        InverseCoverageCheckpoint.RootInventory.ELEMENTARY_RESIDUALS));
    }

    static PrimitiveCyclicTargetPair reverseSource(final int n) {
        final int[] omega = new int[n], beta = new int[n];
        for (int i = 0; i < n; i++) {
            omega[i] = (i + n - 2) % n;
            beta[i] = i;
        }

        return br.unb.cic.td20.model.PairFixtures.of(omega, beta);
    }

    static boolean arbitraryClosure(final int[] omega, final int[] beta, final int n) {
        if (oneSide(omega, beta, n)) {
            return true;
        }

        val pair = br.unb.cic.td20.model.PairFixtures.of(Arrays.copyOf(omega, n), Arrays.copyOf(beta, n));

        return oneSide(br.unb.cic.td20.model.PairFixtures.withEndpointsInterchanged(pair).algebraicImages(), br.unb.cic.td20.model.PairFixtures.targetCycleSymbols(pair), n);
    }

    private static boolean oneSide(final int[] omega, final int[] beta, final int n) {
        for (int i = 0; i < n - 2; i++) {
            for (int j = i + 1; j < n - 1; j++) {
                for (int k = j + 1; k < n; k++) {
                    final int[] changed = Arrays.copyOf(omega, n);
                    final int a = beta[i], b = beta[j], c = beta[k];
                    changed[a] = omega[c];
                    changed[b] = omega[a];
                    changed[c] = omega[b];

                    int fixed = 0;
                    for (int x = 0; x < n; x++) {
                        if (changed[x] == x) {
                            fixed++;
                        }
                    }
                    if (fixed >= 2) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private static void permutations(final int[] p, final int index, final Consumer<int[]> output) {
        if (index == p.length) {
            output.accept(p);
            return;
        }
        for (int j = index; j < p.length; j++) {
            int t = p[index];
            p[index] = p[j];
            p[j] = t;
            permutations(p, index + 1, output);
            t = p[index];
            p[index] = p[j];
            p[j] = t;
        }
    }
}
