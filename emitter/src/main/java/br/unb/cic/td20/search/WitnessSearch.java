package br.unb.cic.td20.search;

import br.unb.cic.td20.base.GPUSortingSearch;
import br.unb.cic.td20.base.GpuDeviceLayout;
import br.unb.cic.td20.certificate.AsyncCertificateWriter;
import br.unb.cic.td20.certificate.CertificateValidator;
import br.unb.cic.td20.certificate.PrimitiveCertificate;
import br.unb.cic.td20.reduction.KnownDiameters;
import br.unb.cic.td20.model.PrimitiveCyclicTargetPair;
import lombok.val;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;

/**
 * The only route from a sorting search result to a persisted certificate.
 */
public final class WitnessSearch {

    private static final Logger log = LoggerFactory.getLogger(WitnessSearch.class);
    private static volatile AsyncCertificateWriter certificateWriter;
    private static volatile boolean gpuInitialized;

    private WitnessSearch() {
    }

    public static synchronized void installWriter(final AsyncCertificateWriter writer) {
        if (certificateWriter != null) {
            throw new IllegalStateException("A proof-scoped certificate writer is already installed");
        }

        certificateWriter = Objects.requireNonNull(writer);
    }

    public static synchronized void uninstallWriter(final AsyncCertificateWriter writer) {
        if (certificateWriter != writer) {
            throw new IllegalStateException("Writer scope mismatch");
        }

        certificateWriter = null;
    }

    public static void shutdownGpuStats() {
        CpuPrefixSearchStats.shutdown();
        if (gpuInitialized) {
            GPUSortingSearch.shutdownStatsReporter();
        }
    }

    private static GPUSortingSearch gpu() {
        val devices = GpuDeviceLayout.parseDevices(System.getProperty("td20.gpuDevices", "0"));
        final int slots = Integer.parseInt(System.getProperty("td20.gpuSlots", "8"));
        final long budget = Long.parseLong(System.getProperty("td20.gpuBudgetMB", "768"));
        GPUSortingSearch.init(devices, slots, Math.multiplyExact(budget, 1024L * 1024L));
        gpuInitialized = true;

        return GPUSortingSearch.getInstance();
    }

    /**
     * Direct generation already emits unique classes, so no redundant database lookup is needed.
     */
    public static PrimitiveSearchResult searchFresh(final PrimitiveCyclicTargetPair input, final int maximumMoves) {
        return search(input,
                maximumMoves,
                CpuPrefixSearch.DEFAULT_DEPTH,
                Long.MAX_VALUE,
                WitnessSearch::dispatchPrimitiveGpu,
                false);
    }

    /**
     * GPU stage for a bulk-lookup and CPU-prefix miss, preserving the full obligation budget.
     */
    public static PrimitiveSearchResult searchGpuMiss(final PrimitiveCyclicTargetPair input, final int maximumMoves) {
        return searchReconstructedGpu(input, maximumMoves, WitnessSearch::dispatchPrimitiveGpu, false);
    }

    public static PrimitiveSearchResult searchGpuPrefetchMiss(final PrimitiveCyclicTargetPair input, final int maximumMoves) {
        return searchGpuPrefetch(input, maximumMoves, WitnessSearch::dispatchPrimitiveGpu, false);
    }

    public static PrimitiveSearchResult searchCpuMiss(final PrimitiveCyclicTargetPair input, final int maximumMoves, final long maximumMillis) {
        if (maximumMillis < 0) {
            throw new IllegalArgumentException("CPU prefix timeout cannot be negative");
        }

        return search(input, maximumMoves, 5, Math.multiplyExact(maximumMillis, 1_000_000L), null, false);
    }

    @FunctionalInterface
    interface PrimitiveGpuSearch {

        GPUSortingSearch.PrimitiveSearchOutcome search(final PrimitiveCyclicTargetPair pair, final int maximumMoves);
    }

    @FunctionalInterface
    interface PrimitiveTimedGpuSearch {

        GPUSortingSearch.PrimitiveSearchOutcome search(final PrimitiveCyclicTargetPair pair,
                final int maximumMoves,
                final long maximumMillis,
                final int maximumSearchDepth);
    }

    private static PrimitiveSearchResult searchReconstructedGpu(final PrimitiveCyclicTargetPair input,
            final int maximumMoves,
            final PrimitiveTimedGpuSearch dispatcher,
            final boolean lookup) {
        final long maximumMillis = reconstructionGpuMillis(maximumMoves);
        final int maximumSearchDepth = reconstructionGpuDepth(maximumMoves);

        return search(input,
                maximumMoves,
                CpuPrefixSearch.DEFAULT_DEPTH,
                -1,
                (pair, budget) -> dispatcher.search(pair, budget, maximumMillis, maximumSearchDepth),
                lookup);
    }

    static PrimitiveSearchResult searchGpuPrefetch(final PrimitiveCyclicTargetPair input,
            final int maximumMoves,
            final PrimitiveTimedGpuSearch dispatcher,
            final boolean lookup) {
        final long configuredMillis = Long.parseLong(System.getProperty("td20.rootPrefetchGpuMillis", "100").trim());
        if (configuredMillis <= 0) {
            throw new IllegalArgumentException("Root-prefetch GPU time slice must be positive");
        }

        final long maximumMillis = new GPUSortingSearch.SearchLimits(configuredMillis).maximumMillis();

        return search(input,
                maximumMoves,
                CpuPrefixSearch.DEFAULT_DEPTH,
                -1,
                (pair, budget) -> dispatcher.search(pair, budget, maximumMillis, budget),
                lookup);
    }

    private static PrimitiveSearchResult search(final PrimitiveCyclicTargetPair input,
            final int maximumMoves,
            final int defaultCpuPrefixDepth,
            final long cpuPrefixNanos,
            final PrimitiveGpuSearch dispatcher,
            final boolean lookup) {
        Objects.requireNonNull(input);
        if (maximumMoves < 1 || maximumMoves > KnownDiameters.ROOT_ALLOWANCE) {
            throw new IllegalArgumentException("Sorting budget must lie between 1 and 11");
        }

        val pair = input.canonicalRepresentative();
        val writer = certificateWriter;
        if (writer == null) {
            throw new IllegalStateException("Sorting requires a proof-scoped certificate writer");
        }
        if (lookup) {
            val existing = writer.findPrimitiveResult(pair, maximumMoves);
            if (existing.isPresent()) {
                return checked(existing.orElseThrow());
            }
        }
        if (cpuPrefixNanos >= 0) {
            val cpu = cpuPrefixNanos == Long.MAX_VALUE ? CpuPrefixSearch.search(pair, maximumMoves) : CpuPrefixSearch.searchWithinNanos(pair, maximumMoves, defaultCpuPrefixDepth, cpuPrefixNanos);
            if (cpu.isPresent()) {
                return persist(pair, cpu.orElseThrow(), maximumMoves, writer);
            }
        }
        if (dispatcher == null) {
            return PrimitiveSearchResult.residual();
        }

        val outcome = dispatcher.search(pair, maximumMoves);
        if (outcome.disposition() == GPUSortingSearch.Disposition.RESIDUAL
                || outcome.disposition() == GPUSortingSearch.Disposition.TIMED_OUT
                || outcome.disposition() == GPUSortingSearch.Disposition.DEPTH_LIMIT) {
            return PrimitiveSearchResult.residual();
        }

        val result = outcome.disposition() == GPUSortingSearch.Disposition.COMPLETE ? PrimitiveCertificate.complete(outcome.packedMoves()) : PrimitiveCertificate.closure(outcome.packedMoves());

        return persist(pair, result, maximumMoves, writer);
    }

    private static GPUSortingSearch.PrimitiveSearchOutcome dispatchPrimitiveGpu(final PrimitiveCyclicTargetPair pair, final int maximumMoves) {
        return dispatchPrimitiveGpu(pair, maximumMoves, 0, maximumMoves);
    }

    private static GPUSortingSearch.PrimitiveSearchOutcome dispatchPrimitiveGpu(final PrimitiveCyclicTargetPair pair,
            final int maximumMoves,
            final long maximumMillis,
            final int maximumSearchDepth) {
        return gpu().search(pair.currentCycleBytes(), pair.algebraicPermutationBytes(), maximumMoves, true, maximumMillis, maximumSearchDepth);
    }

    /**
     * Batch lookup replays every hit before any cache miss enters the CPU sorting queue.
     */
    public static boolean[] lookupPrimitiveBatch(final List<PrimitiveCyclicTargetPair> inputs, final int maximumMoves) {
        val writer = certificateWriter;
        if (writer == null) {
            throw new IllegalStateException("Sorting requires a proof-scoped certificate writer");
        }

        val pairs = inputs.stream().map(PrimitiveCyclicTargetPair::canonicalRepresentative).toList();
        val results = writer.findPrimitiveResults(pairs, maximumMoves);
        val covered = new boolean[results.size()];
        long hits = 0;
        for (int i = 0; i < covered.length; i++) {
            if (results.get(i).isPresent()) {
                covered[i] = true;
                hits++;
            }
        }

        log.debug("Certificate multiGet: classes={}, reusable={}, budget={}", covered.length, hits, maximumMoves);

        return covered;
    }

    private static PrimitiveSearchResult persist(final PrimitiveCyclicTargetPair pair,
            final PrimitiveCertificate result,
            final int maximumMoves,
            final AsyncCertificateWriter writer) {
        CertificateValidator.validate(pair, result, maximumMoves);
        writer.enqueue(pair, result, maximumMoves);
        writer.throwIfFailed();

        return checked(result);
    }

    private static PrimitiveSearchResult checked(final PrimitiveCertificate result) {
        return new PrimitiveSearchResult(result.kind() == PrimitiveCertificate.Kind.COMPLETE ? Disposition.CERTIFICATE : Disposition.DIAMETER_CLOSURE,
                result);
    }

    public record PrimitiveSearchResult(Disposition disposition, PrimitiveCertificate certificate) {

        public PrimitiveSearchResult {
            Objects.requireNonNull(disposition);
            if (disposition == Disposition.RESIDUAL) {
                if (certificate != null) {
                    throw new IllegalArgumentException("A residual cannot contain a certificate");
                }
            } else {
                Objects.requireNonNull(certificate);
                if ((disposition == Disposition.CERTIFICATE) != (certificate.kind() == PrimitiveCertificate.Kind.COMPLETE)) {
                    throw new IllegalArgumentException("Search disposition disagrees with certificate kind");
                }
            }
        }

        public static PrimitiveSearchResult residual() {
            return new PrimitiveSearchResult(Disposition.RESIDUAL, null);
        }
    }

    static int reconstructionGpuDepth(final int maximumMoves) {
        if (maximumMoves < 1 || maximumMoves > KnownDiameters.ROOT_ALLOWANCE) {
            throw new IllegalArgumentException("Sorting budget must lie between 1 and 11");
        }

        return maximumMoves;
    }

    static long reconstructionGpuMillis(final int maximumMoves) {
        if (maximumMoves < 1 || maximumMoves > KnownDiameters.ROOT_ALLOWANCE) {
            throw new IllegalArgumentException("Sorting budget must lie between 1 and 11");
        }
        if (maximumMoves == KnownDiameters.ROOT_ALLOWANCE) {
            return 0;
        }

        final long maximumMillis = Long.parseLong(System.getProperty("td20.reconstructionGpuMillis", "0").trim());

        return new GPUSortingSearch.SearchLimits(maximumMillis).maximumMillis();
    }

    public enum Disposition {

        CERTIFICATE, DIAMETER_CLOSURE, RESIDUAL
    }

}
