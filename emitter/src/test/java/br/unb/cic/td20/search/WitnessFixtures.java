package br.unb.cic.td20.search;
import br.unb.cic.td20.base.GPUSortingSearch;
import br.unb.cic.td20.base.GpuDeviceLayout;
import br.unb.cic.td20.certificate.AsyncCertificateWriter;
import br.unb.cic.td20.certificate.CertificateValidator;
import br.unb.cic.td20.certificate.PrimitiveCertificate;
import br.unb.cic.td20.certificate.SortingCertificate;
import br.unb.cic.td20.reduction.KnownDiameters;
import br.unb.cic.td20.model.CyclicTargetPair;
import br.unb.cic.td20.model.PrimitiveCyclicTargetPair;
import br.unb.cic.td20.permutation.Cycle;
import br.unb.cic.td20.permutation.OneLinePermutation;
import lombok.val;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;


import br.unb.cic.td20.search.WitnessSearch.*;
import br.unb.cic.td20.compat.LegacyPairs;

/** Test-only convenience views and injection of deterministic GPU results. */
public final class WitnessFixtures {
private static final Logger log=LoggerFactory.getLogger(WitnessFixtures.class);

    private static br.unb.cic.td20.certificate.WriterFixture writer() {
        try { var f=WitnessSearch.class.getDeclaredField("certificateWriter");f.setAccessible(true);var actual=(AsyncCertificateWriter)f.get(null);return actual==null?null:br.unb.cic.td20.certificate.WriterFixture.wrap(actual); }
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static Object invoke(String name,Object[] args) {
        try {
            for(var method:WitnessSearch.class.getDeclaredMethods()) if(method.getName().equals(name) && method.getParameterCount()==args.length) {
                method.setAccessible(true);return method.invoke(null,args);
            }
            throw new NoSuchMethodException(name);
        } catch(java.lang.reflect.InvocationTargetException e) {
            if(e.getCause() instanceof RuntimeException err)throw err;
            if(e.getCause() instanceof Error err)throw err;
            throw new AssertionError(e.getCause());
        } catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
@FunctionalInterface
    interface GpuSearch {

        GPUSortingSearch.SearchOutcome search(final CyclicTargetPair pair, final int maximumMoves);
    }

@FunctionalInterface
    interface TimedGpuSearch {

        GPUSortingSearch.SearchOutcome search(final CyclicTargetPair pair,
                final int maximumMoves,
                final long maximumMillis,
                final int maximumSearchDepth);
    }

public record SearchResult(Disposition disposition, List<Cycle> moves) {

        public SearchResult {
            Objects.requireNonNull(disposition);
            moves = List.copyOf(moves);
            if (disposition == Disposition.RESIDUAL && !moves.isEmpty()) {
                throw new IllegalArgumentException("A residual cannot contain moves");
            }
        }

        public static SearchResult residual() {
            return new SearchResult(Disposition.RESIDUAL, List.of());
        }
    }

public static synchronized void installWriter(final AsyncCertificateWriter writer) { invoke("installWriter", new Object[]{writer}); }

public static synchronized void uninstallWriter(final AsyncCertificateWriter writer) { invoke("uninstallWriter", new Object[]{writer}); }

public static void shutdownGpuStats() { invoke("shutdownGpuStats", new Object[]{}); }

private static GPUSortingSearch gpu() { return (GPUSortingSearch) invoke("gpu", new Object[]{}); }

public static PrimitiveSearchResult search(final PrimitiveCyclicTargetPair input, final int maximumMoves) {
        return search(input, maximumMoves, WitnessFixtures::dispatchPrimitiveGpu);
    }

static PrimitiveSearchResult search(final PrimitiveCyclicTargetPair input, final int maximumMoves, final PrimitiveGpuSearch dispatcher) {
        return search(input, maximumMoves, CpuPrefixSearch.DEFAULT_DEPTH, Long.MAX_VALUE, dispatcher);
    }

public static PrimitiveSearchResult searchFresh(final PrimitiveCyclicTargetPair input, final int maximumMoves) { return (PrimitiveSearchResult) invoke("searchFresh", new Object[]{input,maximumMoves}); }

public static PrimitiveSearchResult searchGpu(final PrimitiveCyclicTargetPair input, final int maximumMoves) {
        return searchReconstructedGpu(input, maximumMoves, WitnessFixtures::dispatchPrimitiveGpu);
    }

public static PrimitiveSearchResult searchGpuMiss(final PrimitiveCyclicTargetPair input, final int maximumMoves) { return (PrimitiveSearchResult) invoke("searchGpuMiss", new Object[]{input,maximumMoves}); }

public static PrimitiveSearchResult searchGpuPrefetch(final PrimitiveCyclicTargetPair input, final int maximumMoves) {
        return searchGpuPrefetch(input, maximumMoves, WitnessFixtures::dispatchPrimitiveGpu);
    }

public static PrimitiveSearchResult searchGpuPrefetchMiss(final PrimitiveCyclicTargetPair input, final int maximumMoves) { return (PrimitiveSearchResult) invoke("searchGpuPrefetchMiss", new Object[]{input,maximumMoves}); }

public static PrimitiveSearchResult searchWithCpuPrefixTimeout(final PrimitiveCyclicTargetPair input,
            final int maximumMoves,
            final long maximumMillis) {
        return searchWithCpuPrefixTimeout(input, maximumMoves, maximumMillis, WitnessFixtures::dispatchPrimitiveGpu);
    }

public static PrimitiveSearchResult searchCpu(final PrimitiveCyclicTargetPair input, final int maximumMoves, final long maximumMillis) {
        if (maximumMillis < 0) {
            throw new IllegalArgumentException("CPU prefix timeout cannot be negative");
        }

        return search(input, maximumMoves, 5, Math.multiplyExact(maximumMillis, 1_000_000L), null);
    }

public static PrimitiveSearchResult searchCpuMiss(final PrimitiveCyclicTargetPair input, final int maximumMoves, final long maximumMillis) { return (PrimitiveSearchResult) invoke("searchCpuMiss", new Object[]{input,maximumMoves,maximumMillis}); }

static PrimitiveSearchResult searchReconstructedGpu(final PrimitiveCyclicTargetPair input,
            final int maximumMoves,
            final PrimitiveTimedGpuSearch dispatcher) {
        return searchReconstructedGpu(input, maximumMoves, dispatcher, true);
    }

private static PrimitiveSearchResult searchReconstructedGpu(final PrimitiveCyclicTargetPair input,
            final int maximumMoves,
            final PrimitiveTimedGpuSearch dispatcher,
            final boolean lookup) { return (PrimitiveSearchResult) invoke("searchReconstructedGpu", new Object[]{input,maximumMoves,dispatcher,lookup}); }

static PrimitiveSearchResult searchGpuPrefetch(final PrimitiveCyclicTargetPair input,
            final int maximumMoves,
            final PrimitiveTimedGpuSearch dispatcher) {
        return searchGpuPrefetch(input, maximumMoves, dispatcher, true);
    }

static PrimitiveSearchResult searchGpuPrefetch(final PrimitiveCyclicTargetPair input,
            final int maximumMoves,
            final PrimitiveTimedGpuSearch dispatcher,
            final boolean lookup) { return (PrimitiveSearchResult) invoke("searchGpuPrefetch", new Object[]{input,maximumMoves,dispatcher,lookup}); }

static PrimitiveSearchResult searchGpu(final PrimitiveCyclicTargetPair input, final int maximumMoves, final PrimitiveGpuSearch dispatcher) {
        return search(input, maximumMoves, CpuPrefixSearch.DEFAULT_DEPTH, -1, dispatcher);
    }

static PrimitiveSearchResult searchWithCpuPrefixTimeout(final PrimitiveCyclicTargetPair input,
            final int maximumMoves,
            final long maximumMillis,
            final PrimitiveGpuSearch dispatcher) {
        if (maximumMillis < 0) {
            throw new IllegalArgumentException("CPU prefix timeout cannot be negative");
        }

        return search(input,
                maximumMoves,
                CpuPrefixSearch.DEFAULT_DEPTH,
                Math.multiplyExact(maximumMillis, 1_000_000L),
                dispatcher);
    }

private static PrimitiveSearchResult search(final PrimitiveCyclicTargetPair input,
            final int maximumMoves,
            final int defaultCpuPrefixDepth,
            final long cpuPrefixNanos,
            final PrimitiveGpuSearch dispatcher) {
        return search(input, maximumMoves, defaultCpuPrefixDepth, cpuPrefixNanos, dispatcher, true);
    }

private static PrimitiveSearchResult search(final PrimitiveCyclicTargetPair input,
            final int maximumMoves,
            final int defaultCpuPrefixDepth,
            final long cpuPrefixNanos,
            final PrimitiveGpuSearch dispatcher,
            final boolean lookup) { return (PrimitiveSearchResult) invoke("search", new Object[]{input,maximumMoves,defaultCpuPrefixDepth,cpuPrefixNanos,dispatcher,lookup}); }

private static GPUSortingSearch.PrimitiveSearchOutcome dispatchPrimitiveGpu(final PrimitiveCyclicTargetPair pair, final int maximumMoves) { return (GPUSortingSearch.PrimitiveSearchOutcome) invoke("dispatchPrimitiveGpu", new Object[]{pair,maximumMoves}); }

private static GPUSortingSearch.PrimitiveSearchOutcome dispatchPrimitiveGpu(final PrimitiveCyclicTargetPair pair,
            final int maximumMoves,
            final long maximumMillis,
            final int maximumSearchDepth) { return (GPUSortingSearch.PrimitiveSearchOutcome) invoke("dispatchPrimitiveGpu", new Object[]{pair,maximumMoves,maximumMillis,maximumSearchDepth}); }

public static boolean[] lookupPrimitiveBatch(final List<PrimitiveCyclicTargetPair> inputs, final int maximumMoves) { return (boolean[]) invoke("lookupPrimitiveBatch", new Object[]{inputs,maximumMoves}); }

private static PrimitiveSearchResult persist(final PrimitiveCyclicTargetPair pair,
            final PrimitiveCertificate result,
            final int maximumMoves,
            final AsyncCertificateWriter writer) { return (PrimitiveSearchResult) invoke("persist", new Object[]{pair,result,maximumMoves,writer}); }

private static PrimitiveSearchResult checked(final PrimitiveCertificate result) { return (PrimitiveSearchResult) invoke("checked", new Object[]{result}); }

public static SearchResult search(final CyclicTargetPair input, final int maximumMoves) {
        return search(input, maximumMoves, WitnessFixtures::dispatchGpu);
    }

static SearchResult search(final CyclicTargetPair input, final int maximumMoves, final GpuSearch dispatcher) {
        return search(input, maximumMoves, CpuPrefixSearch.DEFAULT_DEPTH, Long.MAX_VALUE, dispatcher);
    }

public static SearchResult searchFresh(final CyclicTargetPair input, final int maximumMoves) {
        return search(input,
                maximumMoves,
                CpuPrefixSearch.DEFAULT_DEPTH,
                Long.MAX_VALUE,
                WitnessFixtures::dispatchGpu,
                false);
    }

public static SearchResult searchGpu(final CyclicTargetPair input, final int maximumMoves) {
        return searchReconstructedGpu(input, maximumMoves, WitnessFixtures::dispatchGpu);
    }

public static SearchResult searchGpuMiss(final CyclicTargetPair input, final int maximumMoves) {
        return searchReconstructedGpu(input, maximumMoves, WitnessFixtures::dispatchGpu, false);
    }

public static SearchResult searchGpuPrefetch(final CyclicTargetPair input, final int maximumMoves) {
        return searchGpuPrefetch(input, maximumMoves, WitnessFixtures::dispatchGpu);
    }

public static SearchResult searchGpuPrefetchMiss(final CyclicTargetPair input, final int maximumMoves) {
        return searchGpuPrefetch(input, maximumMoves, WitnessFixtures::dispatchGpu, false);
    }

public static SearchResult searchWithCpuPrefixTimeout(final CyclicTargetPair input, final int maximumMoves, final long maximumMillis) {
        return searchWithCpuPrefixTimeout(input, maximumMoves, maximumMillis, WitnessFixtures::dispatchGpu);
    }

public static SearchResult searchCpu(final CyclicTargetPair input, final int maximumMoves, final long maximumMillis) {
        if (maximumMillis < 0) {
            throw new IllegalArgumentException("CPU prefix timeout cannot be negative");
        }

        return search(input, maximumMoves, 5, Math.multiplyExact(maximumMillis, 1_000_000L), null);
    }

public static SearchResult searchCpuMiss(final CyclicTargetPair input, final int maximumMoves, final long maximumMillis) {
        if (maximumMillis < 0) {
            throw new IllegalArgumentException("CPU prefix timeout cannot be negative");
        }

        return search(input, maximumMoves, 5, Math.multiplyExact(maximumMillis, 1_000_000L), null, false);
    }

static SearchResult searchReconstructedGpu(final CyclicTargetPair input, final int maximumMoves, final TimedGpuSearch dispatcher) {
        return searchReconstructedGpu(input, maximumMoves, dispatcher, true);
    }

private static SearchResult searchReconstructedGpu(final CyclicTargetPair input,
            final int maximumMoves,
            final TimedGpuSearch dispatcher,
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

static SearchResult searchGpuPrefetch(final CyclicTargetPair input, final int maximumMoves, final TimedGpuSearch dispatcher) {
        return searchGpuPrefetch(input, maximumMoves, dispatcher, true);
    }

static SearchResult searchGpuPrefetch(final CyclicTargetPair input,
            final int maximumMoves,
            final TimedGpuSearch dispatcher,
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

static int reconstructionGpuDepth(final int maximumMoves) { return (int) invoke("reconstructionGpuDepth", new Object[]{maximumMoves}); }

static long reconstructionGpuMillis(final int maximumMoves) { return (long) invoke("reconstructionGpuMillis", new Object[]{maximumMoves}); }

static SearchResult searchGpu(final CyclicTargetPair input, final int maximumMoves, final GpuSearch dispatcher) {
        return search(input, maximumMoves, CpuPrefixSearch.DEFAULT_DEPTH, -1, dispatcher);
    }

static SearchResult searchWithCpuPrefixTimeout(final CyclicTargetPair input,
            final int maximumMoves,
            final long maximumMillis,
            final GpuSearch dispatcher) {
        if (maximumMillis < 0) {
            throw new IllegalArgumentException("CPU prefix timeout cannot be negative");
        }

        return search(input,
                maximumMoves,
                CpuPrefixSearch.DEFAULT_DEPTH,
                Math.multiplyExact(maximumMillis, 1_000_000L),
                dispatcher);
    }

private static SearchResult search(final CyclicTargetPair input,
            final int maximumMoves,
            final int defaultCpuPrefixDepth,
            final long cpuPrefixNanos,
            final GpuSearch dispatcher) {
        return search(input, maximumMoves, defaultCpuPrefixDepth, cpuPrefixNanos, dispatcher, true);
    }

private static SearchResult search(final CyclicTargetPair input,
            final int maximumMoves,
            final int defaultCpuPrefixDepth,
            final long cpuPrefixNanos,
            final GpuSearch dispatcher,
            final boolean lookup) {
        Objects.requireNonNull(input);
        if (maximumMoves < 1 || maximumMoves > KnownDiameters.ROOT_ALLOWANCE) {
            throw new IllegalArgumentException("Sorting budget must lie between 1 and 11");
        }

        val pair = input.canonicalRepresentative();
        val writer = writer();
        if (writer == null) {
            throw new IllegalStateException("Sorting requires a proof-scoped certificate writer");
        }
        if (lookup) {
            val existing = writer.findResult(pair, maximumMoves);
            if (existing.isPresent()) {
                return checked(existing.orElseThrow());
            }
        }
        if (cpuPrefixNanos >= 0) {
            val cpu = cpuPrefixNanos == Long.MAX_VALUE ? CpuPrefixFixtures.search(pair, maximumMoves) : CpuPrefixFixtures.searchWithinNanos(pair, maximumMoves, defaultCpuPrefixDepth, cpuPrefixNanos);
            if (cpu.isPresent()) {
                return persist(pair, cpu.orElseThrow(), maximumMoves, writer);
            }
        }
        if (dispatcher == null) {
            return SearchResult.residual();
        }

        val outcome = dispatcher.search(pair, maximumMoves);
        if (outcome.disposition() == GPUSortingSearch.Disposition.RESIDUAL
                || outcome.disposition() == GPUSortingSearch.Disposition.TIMED_OUT
                || outcome.disposition() == GPUSortingSearch.Disposition.DEPTH_LIMIT) {
            return SearchResult.residual();
        }

        val moves = outcome.moves().stream().map(move -> Cycle.of(move[0], move[1], move[2])).toList();
        val result = outcome.disposition() == GPUSortingSearch.Disposition.COMPLETE ? SortingCertificate.complete(moves) : SortingCertificate.closure(moves);

        return persist(pair, result, maximumMoves, writer);
    }

private static GPUSortingSearch.SearchOutcome dispatchGpu(final CyclicTargetPair pair, final int maximumMoves) {
 var result=dispatchPrimitiveGpu(LegacyPairs.fromLegacy(pair),maximumMoves);
 var moves=new java.util.ArrayList<int[]>();
 for(int p:result.packedMoves())moves.add(new int[]{p&31,(p>>>5)&31,(p>>>10)&31});
 return new GPUSortingSearch.SearchOutcome(result.disposition(),moves);
}

private static GPUSortingSearch.SearchOutcome dispatchGpu(final CyclicTargetPair pair,
            final int maximumMoves,
            final long maximumMillis,
            final int maximumSearchDepth) {
        var result=dispatchPrimitiveGpu(LegacyPairs.fromLegacy(pair),maximumMoves,maximumMillis,maximumSearchDepth);
        var moves=new java.util.ArrayList<int[]>();
        for(int p:result.packedMoves())moves.add(new int[]{p&31,(p>>>5)&31,(p>>>10)&31});
        return new GPUSortingSearch.SearchOutcome(result.disposition(),moves);
    }

public static boolean[] lookupBatch(final List<CyclicTargetPair> inputs, final int maximumMoves) {
        val writer = writer();
        if (writer == null) {
            throw new IllegalStateException("Sorting requires a proof-scoped certificate writer");
        }

        val pairs = inputs.stream().map(CyclicTargetPair::canonicalRepresentative).toList();
        val results = writer.findResults(pairs, maximumMoves);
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

private static SearchResult persist(final CyclicTargetPair pair,
            final SortingCertificate result,
            final int maximumMoves,
            final br.unb.cic.td20.certificate.WriterFixture writer) {
        br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(pair, result, maximumMoves);
        if (result.kind() == SortingCertificate.Kind.COMPLETE) {
            writer.enqueue(pair, result.moves());
        } else {
            writer.enqueueClosure(pair, result.moves(), maximumMoves);
        }

        writer.throwIfFailed();

        return checked(result);
    }

private static SearchResult checked(final SortingCertificate result) {
        return new SearchResult(result.kind() == SortingCertificate.Kind.COMPLETE ? Disposition.CERTIFICATE : Disposition.DIAMETER_CLOSURE,
                result.moves());
    }
}
