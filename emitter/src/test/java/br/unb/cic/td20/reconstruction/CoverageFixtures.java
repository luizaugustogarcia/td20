package br.unb.cic.td20.reconstruction;
import br.unb.cic.td20.base.GpuDeviceLayout;
import br.unb.cic.td20.bracelet.DirectTwistedBraceletGenerator;
import br.unb.cic.td20.compat.LegacyPairs;
import br.unb.cic.td20.reduction.ThreeTranspositionReductionRule;
import br.unb.cic.td20.model.CyclicTargetPair;
import br.unb.cic.td20.model.PrimitiveCyclicTargetPair;
import lombok.val;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;


import br.unb.cic.td20.reconstruction.InverseCoverage.*;

/** Test-only convenience views of the production primitive path. */
public final class CoverageFixtures {
public static Result resolve(final DiskStateSet reducedPairs,
            final Path work,
            final BiPredicate<CyclicTargetPair, Integer> discharge,
            final Function<List<DiskStateSet.State>, boolean[]> lookup) {
        return resolve(reducedPairs, work, discharge, (pair, budget) -> false, lookup);
    }
public static Result resolve(final DiskStateSet reducedPairs,
            final Path work,
            final BiPredicate<CyclicTargetPair, Integer> cpu,
            final BiPredicate<CyclicTargetPair, Integer> gpu,
            final Function<List<DiskStateSet.State>, boolean[]> lookup) {
        return resolve(reducedPairs, work, cpu, gpu, lookup, gpu);
    }
public static Result resolve(final DiskStateSet reducedPairs,
            final Path work,
            final BiPredicate<CyclicTargetPair, Integer> cpu,
            final BiPredicate<CyclicTargetPair, Integer> gpu,
            final Function<List<DiskStateSet.State>, boolean[]> lookup,
            final BiPredicate<CyclicTargetPair, Integer> prefetchGpu) {
        return resolvePrimitive(reducedPairs, work, adapt(cpu), adapt(gpu), lookup, adapt(prefetchGpu));
    }
public static Result resolvePrimitive(final DiskStateSet reducedPairs,
            final Path work,
            final BiPredicate<PrimitiveCyclicTargetPair, Integer> cpu,
            final BiPredicate<PrimitiveCyclicTargetPair, Integer> gpu,
            final Function<List<DiskStateSet.State>, boolean[]> lookup,
            final BiPredicate<PrimitiveCyclicTargetPair, Integer> prefetchGpu) {
        return resolvePrimitive(reducedPairs, work, cpu, gpu, lookup, prefetchGpu, () -> {
        });
    }
public static Result resolvePrimitive(final DiskStateSet reducedPairs,
            final Path work,
            final BiPredicate<PrimitiveCyclicTargetPair, Integer> cpu,
            final BiPredicate<PrimitiveCyclicTargetPair, Integer> gpu,
            final Function<List<DiskStateSet.State>, boolean[]> lookup,
            final BiPredicate<PrimitiveCyclicTargetPair, Integer> prefetchGpu,
            final Runnable persistenceBarrier) { return InverseCoverage.resolvePrimitive(reducedPairs,work,cpu,gpu,lookup,prefetchGpu,persistenceBarrier); }
public static Result resume(final Path source,
            final Path work,
            final BiPredicate<CyclicTargetPair, Integer> discharge,
            final Function<List<DiskStateSet.State>, boolean[]> lookup) {
        return resume(source, work, discharge, (pair, budget) -> false, lookup);
    }
public static Result resume(final Path source,
            final Path work,
            final BiPredicate<CyclicTargetPair, Integer> cpu,
            final BiPredicate<CyclicTargetPair, Integer> gpu,
            final Function<List<DiskStateSet.State>, boolean[]> lookup) {
        return resume(source, work, cpu, gpu, lookup, gpu);
    }
public static Result resume(final Path source,
            final Path work,
            final BiPredicate<CyclicTargetPair, Integer> cpu,
            final BiPredicate<CyclicTargetPair, Integer> gpu,
            final Function<List<DiskStateSet.State>, boolean[]> lookup,
            final BiPredicate<CyclicTargetPair, Integer> prefetchGpu) {
        return resumePrimitive(source, work, adapt(cpu), adapt(gpu), lookup, adapt(prefetchGpu));
    }
public static Result resumePrimitive(final Path source,
            final Path work,
            final BiPredicate<PrimitiveCyclicTargetPair, Integer> cpu,
            final BiPredicate<PrimitiveCyclicTargetPair, Integer> gpu,
            final Function<List<DiskStateSet.State>, boolean[]> lookup,
            final BiPredicate<PrimitiveCyclicTargetPair, Integer> prefetchGpu) {
        return resumePrimitive(source, work, cpu, gpu, lookup, prefetchGpu, () -> {
        });
    }
public static Result resumePrimitive(final Path source,
            final Path work,
            final BiPredicate<PrimitiveCyclicTargetPair, Integer> cpu,
            final BiPredicate<PrimitiveCyclicTargetPair, Integer> gpu,
            final Function<List<DiskStateSet.State>, boolean[]> lookup,
            final BiPredicate<PrimitiveCyclicTargetPair, Integer> prefetchGpu,
            final Runnable persistenceBarrier) { return InverseCoverage.resumePrimitive(source,work,cpu,gpu,lookup,prefetchGpu,persistenceBarrier); }
public static InverseCoverageCheckpoint countCompletedAfterOne(final Path source) {
        val checkpoint = InverseCoverageCheckpoint.read(source);
        if (checkpoint.stage() != InverseCoverageCheckpoint.Stage.AFTER_ONE) {
            throw new IllegalArgumentException("Counting requires a completed AFTER_ONE checkpoint");
        }

        try (val states = checkpoint.afterOneCountPending() ? DiskStateSet.openCompletedForScan(source.resolve("after-one")) : DiskStateSet.openSealedForScan(source.resolve("after-one"), checkpoint.afterOne())) {
            final long count = states.countKeys();
            val counted = new InverseCoverageCheckpoint(InverseCoverageCheckpoint.Stage.AFTER_ONE,
                    checkpoint.reducedPairs(),
                    checkpoint.afterTwo(),
                    count,
                    -1,
                    checkpoint.mode());
            counted.write(source);

            return counted;
        }
    }
private static BiPredicate<PrimitiveCyclicTargetPair, Integer> adapt(final BiPredicate<CyclicTargetPair, Integer> legacy) {
        return (pair, budget) -> legacy.test(LegacyPairs.toLegacy(pair), budget);
    }
}
