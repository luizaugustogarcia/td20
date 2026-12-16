package br.unb.cic.td20.search;

import br.unb.cic.td20.base.GPUSortingSearch;
import br.unb.cic.td20.certificate.WriterFixture;
import br.unb.cic.td20.certificate.CertificateValidator;
import br.unb.cic.td20.certificate.PrimitiveCertificate;
import br.unb.cic.td20.compat.LegacyPairs;
import br.unb.cic.td20.model.PrimitiveCyclicTargetPair;
import lombok.val;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class PrimitiveWitnessSearchTest {

    private static PrimitiveCyclicTargetPair pair() {
        return br.unb.cic.td20.model.PairFixtures.of(new int[] { 1, 2, 0, 4, 5, 3 }, new int[] { 0, 1, 2, 3, 4, 5 }).canonicalRepresentative();
    }

    private static GPUSortingSearch.PrimitiveSearchOutcome closure() {
        return new GPUSortingSearch.PrimitiveSearchOutcome(GPUSortingSearch.Disposition.DIAMETER_CLOSURE,
                new int[] { 0 | (1 << 5) | (2 << 10) });
    }

    @Test
    void persistenceIsRequiredBeforeSearching() {
        assertThrows(IllegalStateException.class, () -> br.unb.cic.td20.search.WitnessFixtures.search(pair(), 2));
        assertThrows(IllegalStateException.class, () -> br.unb.cic.td20.search.WitnessFixtures.searchGpu(pair(), 2));
    }

    @Test
    void cpuSettlesBeforeGpuAndStoredResultsReplayInBulk(@TempDir final Path path) {
        try (val writer = new WriterFixture(path, 60)) {
            WitnessSearch.installWriter(writer.delegate());

            try {
                val result = br.unb.cic.td20.search.WitnessFixtures.searchWithCpuPrefixTimeout(pair(),
                        2,
                        1000,
                        (input, budget) -> {
                            fail("CPU must settle this pair before GPU dispatch");
                            return null;
                        });
                assertEquals(WitnessSearch.Disposition.DIAMETER_CLOSURE, result.disposition());
                assertEquals(1, result.certificate().moveCount());
                br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(pair(), result.certificate(), 2);
                writer.flush();
                assertEquals(result.certificate(), writer.findPrimitiveResult(pair(), 2).orElseThrow());

                val legacy = writer.findResult(LegacyPairs.toLegacy(pair()), 2).orElseThrow();
                assertEquals(result.certificate().moveCount(), legacy.moves().size());
                assertTrue(writer.findPrimitiveResult(pair(), 1).isEmpty());

                val inputs = Collections.nCopies(4096, pair());
                val covered = WitnessSearch.lookupPrimitiveBatch(inputs, 2);
                assertEquals(inputs.size(), covered.length);
                for (final boolean hit : covered) {
                    assertTrue(hit);
                }
                for (final boolean hit : WitnessSearch.lookupPrimitiveBatch(inputs, 1)) {
                    assertFalse(hit);
                }

                assertEquals(result,
                        br.unb.cic.td20.search.WitnessFixtures.search(pair(), 2, (input, budget) -> {
                            fail("A stored result must avoid GPU work");
                            return null;
                        }));
                // Prepared bulk misses must not issue a second lookup.
                assertEquals(WitnessSearch.Disposition.RESIDUAL, br.unb.cic.td20.search.WitnessFixtures.searchCpuMiss(pair(), 2, 0).disposition());
            } finally {
                WitnessSearch.uninstallWriter(writer.delegate());
            }
        }
    }

    @Test
    void timedCpuMissFallsThroughWithUntouchedFullObligationAndPersistsReplay(@TempDir final Path path) {
        try (val writer = new WriterFixture(path, 60)) {
            WitnessSearch.installWriter(writer.delegate());

            try {
                val input = pair();
                val omega = input.algebraicPermutationBytes();
                val beta = input.currentCycleBytes();
                val dispatched = new AtomicInteger();
                val result = br.unb.cic.td20.search.WitnessFixtures.searchWithCpuPrefixTimeout(input,
                        2,
                        0,
                        (unchanged, budget) -> {
                            assertEquals(2, budget);
                            assertEquals(input, unchanged);
                            assertArrayEquals(omega, unchanged.algebraicPermutationBytes());
                            assertArrayEquals(beta, unchanged.currentCycleBytes());
                            dispatched.incrementAndGet();

                            return closure();
                        });
                assertEquals(1, dispatched.get());
                assertEquals(WitnessSearch.Disposition.DIAMETER_CLOSURE, result.disposition());
                assertArrayEquals(omega, input.algebraicPermutationBytes());
                assertArrayEquals(beta, input.currentCycleBytes());
                br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(input, result.certificate(), 2);
                writer.flush();
                assertEquals(result,
                        br.unb.cic.td20.search.WitnessFixtures.searchGpu(input, 2, (unused, budget) -> {
                            fail("Persisted GPU result must be reusable");
                            return null;
                        }));
            } finally {
                WitnessSearch.uninstallWriter(writer.delegate());
            }
        }
    }

    @Test
    void gpuTimeoutsAndInvalidWitnessesRemainUnsettled(@TempDir final Path path) {
        final String previous = System.getProperty("td20.reconstructionGpuMillis");
        System.setProperty("td20.reconstructionGpuMillis", "37");

        try (val writer = new WriterFixture(path, 60)) {
            WitnessSearch.installWriter(writer.delegate());

            try {
                for (final int maximumMoves : new int[] { 9, 10, 11 }) {
                    val result = br.unb.cic.td20.search.WitnessFixtures.searchReconstructedGpu(pair(),
                            maximumMoves,
                            (input, budget, millis, depth) -> {
                                assertEquals(maximumMoves, budget);
                                assertEquals(maximumMoves, depth);
                                assertEquals(maximumMoves == 11 ? 0 : 37, millis);

                                return new GPUSortingSearch.PrimitiveSearchOutcome(maximumMoves == 11 ? GPUSortingSearch.Disposition.RESIDUAL : maximumMoves == 9 ? GPUSortingSearch.Disposition.TIMED_OUT : GPUSortingSearch.Disposition.DEPTH_LIMIT,
                                        new int[0]);
                            });
                    assertEquals(WitnessSearch.PrimitiveSearchResult.residual(), result);
                }

                assertThrows(IllegalArgumentException.class,
                        () -> br.unb.cic.td20.search.WitnessFixtures.searchGpu(pair(),
                                2,
                                (input, budget) -> new GPUSortingSearch.PrimitiveSearchOutcome(GPUSortingSearch.Disposition.COMPLETE, new int[0])));
                assertThrows(IllegalArgumentException.class,
                        () -> br.unb.cic.td20.search.WitnessFixtures.searchGpu(pair(),
                                2,
                                (input, budget) -> new GPUSortingSearch.PrimitiveSearchOutcome(GPUSortingSearch.Disposition.DIAMETER_CLOSURE,
                                        new int[] { 0 | (2 << 5) | (1 << 10) })));
                writer.flush();
                assertTrue(writer.findPrimitiveResult(pair(), 11).isEmpty());
                writer.forEachObstruction(key -> fail("Search misses must not persist obstruction markers"));
            } finally {
                WitnessSearch.uninstallWriter(writer.delegate());
            }
        } finally {
            if (previous == null) {
                System.clearProperty("td20.reconstructionGpuMillis");
            } else {
                System.setProperty("td20.reconstructionGpuMillis", previous);
            }
        }
    }

    @Test
    void searchResultsRejectConflictingDispositionAndCertificateKinds() {
        assertThrows(IllegalArgumentException.class,
                () -> new WitnessSearch.PrimitiveSearchResult(WitnessSearch.Disposition.RESIDUAL, PrimitiveCertificate.complete(new int[0])));
        assertThrows(IllegalArgumentException.class,
                () -> new WitnessSearch.PrimitiveSearchResult(WitnessSearch.Disposition.CERTIFICATE, PrimitiveCertificate.closure(new int[0])));
    }
}
