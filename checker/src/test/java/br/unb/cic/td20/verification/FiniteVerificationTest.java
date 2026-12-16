package br.unb.cic.td20.verification;

import br.unb.cic.td20.certificate.CertificateCodec;
import br.unb.cic.td20.certificate.CertificateStore;
import br.unb.cic.td20.certificate.CertificateValidator;
import br.unb.cic.td20.certificate.SortingCertificate;
import br.unb.cic.td20.reduction.CyclicTargetTranspositions;
import br.unb.cic.td20.reduction.InverseReconstruction;
import br.unb.cic.td20.reduction.FinalInverseCoverage;
import br.unb.cic.td20.model.CyclicTargetPair;
import br.unb.cic.td20.model.ExtendedToricClassKey;
import br.unb.cic.td20.permutation.Cycle;
import br.unb.cic.td20.permutation.MulticyclePermutation;
import lombok.val;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.rocksdb.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class FiniteVerificationTest {

    @Test
    void successfulInverseCoverageReclaimsEveryCompletedScratchWave(@TempDir final Path path) throws Exception {
        val database = path.resolve("certificates");
        emptyDatabase(database);

        val work = Files.createDirectory(path.resolve("work"));

        try (val certificates = new CertificateStore(database);
            val reducedPairs = new CheckerStateSet(work.resolve("endpoint-residuals"));
            val progress = new VerificationProgress()) {
            val coverage = FiniteVerification.verifyInverseCoverage(certificates, reducedPairs, work, progress);
            assertEquals(0, coverage.reducedPairs());
            assertEquals(0, coverage.roots());
            for (final String wave : List.of("endpoint-residuals", "after-two", "after-two-residuals", "after-one", "roots")) {
                assertFalse(Files.exists(work.resolve(wave)), "Completed scratch remains: " + wave);
            }

            assertTrue(Files.isRegularFile(work.resolve("inverse-coverage-v3.txt")));
            assertTrue(Files.isRegularFile(database.resolve("CURRENT")));
        }
    }

    @Test
    void missingEndpointWitnessRegeneratesInverseReconstructionWithoutAnyObstructionMarker(@TempDir final Path path) throws Exception {
        val directory = path.resolve("certificate");
        emptyDatabase(directory);

        val reducedPair = new br.unb.cic.td20.reduction.ReductionInventory.ReducedPairType(1, new int[] { 3, 2, 2 }, new boolean[3]);
        final long expected = br.unb.cic.td20.bracelet.BraceletFixtures.countRepresentativesByBurnside(reducedPair.partition(), reducedPair.orientedByPart());

        try (val store = new CertificateStore(directory);
            val residuals = new CheckerStateSet(path.resolve("regenerated"));
            val progress = new VerificationProgress()) {
            FiniteVerification.verifyReducedPairObligations(reducedPair, store, residuals, progress);
            assertTrue(expected > 0);
            assertEquals(reducedPair.isSettledByElementaryBound() ? 0 : expected, residuals.seal().count());
        }
    }

    @Test
    void partialRangesCannotBeReportedAsComplete() throws Exception {
        assertThrows(IllegalArgumentException.class,
                () -> FiniteVerification.Options.parse(new String[] { "--paper=manuscript.tex" }, Path.of(".")));
        val options = FiniteVerification.Options.parse(new String[] { "--structural-only", "--phase=all", "--partitions=2-" + br.unb.cic.td20.reduction.ThreeTranspositionReductionRule.ROOT_PARTITIONS },
                Path.of("."));
        assertFalse(options.completeScope());
        assertThrows(IllegalArgumentException.class,
                () -> FiniteVerification.Options.parse(new String[] { "--structural-only", "--reduced-pairs=0-1" }, Path.of(".")));
    }

    @Test
    void missingDirectRootIsRejectedWithoutAMarker(@TempDir final Path path) throws Exception {
        final Path directory = path.resolve("empty-root-database");
        emptyDatabase(directory);

        final int[] partition = { 7 };
        val counts = br.unb.cic.td20.reduction.RootFixtures.count(partition, 2, new java.util.concurrent.atomic.LongAdder());
        assertTrue(br.unb.cic.td20.reduction.RootFixtures.direct(counts) > 0);

        val row = new br.unb.cic.td20.reduction.ReductionInventory.Root(1, partition, counts.unoriented(), counts.oriented(), counts.supportCleared());

        try (val store = new CertificateStore(directory);
            val progress = new VerificationProgress()) {
            assertThrows(IllegalStateException.class, () -> FiniteVerification.verifyRetainedRootObligations(row, store, progress));
        }
    }

    @Test
    void emptyCoverReportHasExplicitResidualSemanticsAndCannotOmitSources(@TempDir final Path path) throws Exception {
        val empty = FinalInverseCoverage.Counts.empty();
        val report = new FiniteVerification.InverseCoverage(0, 0, 0, 0, 0, 0, empty);
        FiniteVerification.publishInverseCoverage(path, report);

        val lines = Files.readAllLines(path.resolve("inverse-coverage-v3.txt"));
        assertEquals("td20-independent-inverse-coverage-v3", lines.getFirst());
        assertTrue(lines.contains("rootInventory=ELEMENTARY_RESIDUALS"));
        assertTrue(lines.contains("budgetTenLookup=false"));
        assertTrue(lines.contains("candidateSlots=0"));
        assertTrue(lines.contains("residualOccurrences=0"));
        assertThrows(IllegalArgumentException.class,
                () -> new FiniteVerification.InverseCoverage(0, 0, 0, 0, 1, 0, empty));
        assertThrows(IllegalArgumentException.class,
                () -> new FiniteVerification.InverseCoverage(0, 0, 0, 0, 0, 1, empty));
    }

    private static boolean immediate(final CyclicTargetPair pair) {
        final int n = pair.getCurrentCycle().size();
        final int[] original = br.unb.cic.td20.reduction.ReferenceTranspositions.images(pair), inverse = new int[n];
        for (int i = 0; i < n; i++) {
            inverse[original[i]] = i;
        }
        for (int side = 0; side < 2; side++) {
            final int[] images = side == 0 ? original : inverse;
            val order = side == 0 ? pair.getCurrentCycle() : pair.getTargetCycle();
            for (int a = 0; a < n - 2; a++) {
                for (int b = a + 1; b < n - 1; b++) {
                    for (int c = b + 1; c < n; c++) {
                        if (br.unb.cic.td20.reduction.ReferenceTranspositions.fixed(CyclicTargetTranspositions.apply(images, order.get(a), order.get(b), order.get(c))) >= 2) {
                            return true;
                        }
                    }
                }
            }
        }

        return false;
    }

    private static CyclicTargetPair pairWithOrientedThreeCycles(final int symbols) {
        val omega = new MulticyclePermutation();
        int cursor = 0;
        final int shortCycles = symbols == 21 ? 2 : 1;
        for (int i = 0; i < shortCycles; i++) {
            omega.add(Cycle.of(cursor, cursor + 1, cursor + 2));
            cursor += 3;
        }

        omega.add(Cycle.of(IntStream.range(cursor, symbols).toArray()));

        return CyclicTargetPair.ofOwned(omega, Cycle.of(IntStream.range(0, symbols).toArray())).canonicalRepresentative();
    }

    private static SortingCertificate threeCycleClosure(final CyclicTargetPair pair, final int cycles) {
        val moves = pair.getAlgebraicPermutation().stream().filter(cycle -> cycle.size() == 3).limit(cycles).map(cycle -> Cycle.of(Arrays.stream(cycle.getSymbols()).sorted().toArray())).toList();
        assertEquals(cycles, moves.size());

        return SortingCertificate.closure(moves);
    }

    private static void put(final Path directory, final CyclicTargetPair pair, final byte[] result, final boolean marker) throws Exception {
        try (val options = new DBOptions();
            val first = new ColumnFamilyOptions();
            val second = new ColumnFamilyOptions()) {
            val handles = new ArrayList<ColumnFamilyHandle>();
            val database = RocksDB.open(options,
                    directory.toString(),
                    List.of(new ColumnFamilyDescriptor(RocksDB.DEFAULT_COLUMN_FAMILY, first),
                            new ColumnFamilyDescriptor("obstructions".getBytes(StandardCharsets.UTF_8), second)),
                    handles);

            try (val writes = new WriteOptions().setDisableWAL(true);
                val flush = new FlushOptions().setWaitForFlush(true)) {
                final byte[] key = br.unb.cic.td20.certificate.ReferenceCertificateCodec.canonicalKeyFor(pair);
                if (result != null) {
                    database.put(handles.get(0), writes, key, result);
                }
                if (marker) {
                    database.put(handles.get(1), writes, key, new byte[0]);
                }

                database.flush(flush, handles);
            } finally {
                handles.forEach(ColumnFamilyHandle::close);
                database.close();
            }
        }
    }

    private static void emptyDatabase(final Path directory) throws Exception {
        RocksDB.loadLibrary();

        try (val options = new DBOptions().setCreateIfMissing(true).setCreateMissingColumnFamilies(true);
            val first = new ColumnFamilyOptions();
            val second = new ColumnFamilyOptions()) {
            val handles = new ArrayList<ColumnFamilyHandle>();

            try (val database = RocksDB.open(options,
                    directory.toString(),
                    List.of(new ColumnFamilyDescriptor(RocksDB.DEFAULT_COLUMN_FAMILY, first),
                            new ColumnFamilyDescriptor("obstructions".getBytes(StandardCharsets.UTF_8), second)),
                    handles);
                val writes = new WriteOptions().setDisableWAL(true);
                val flush = new FlushOptions().setWaitForFlush(true)) {
                database.put(handles.get(0),
                        writes,
                        "td20-schema".getBytes(StandardCharsets.UTF_8),
                        "eriksson-three-v1".getBytes(StandardCharsets.UTF_8));
                database.flush(flush, handles);
                handles.forEach(ColumnFamilyHandle::close);
            }
        }
    }
}
