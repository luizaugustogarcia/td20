package br.unb.cic.td20.reconstruction;
import br.unb.cic.td20.base.GpuDeviceLayout;
import br.unb.cic.td20.compat.LegacyPairs;
import br.unb.cic.td20.model.CyclicTargetPair;
import br.unb.cic.td20.model.PrimitiveCyclicTargetPair;
import br.unb.cic.td20.runtime.BoundedTasks;
import lombok.val;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;


import br.unb.cic.td20.reconstruction.ReconstructionPipeline.*;

/** Test-only convenience views of the production primitive path. */
public final class PipelineFixtures {
public static int configuredGpuWorkers() { return ReconstructionPipeline.configuredGpuWorkers(); }
public static void process(final DiskStateSet states,
            final Path spool,
            final int cpuWorkers,
            final int gpuWorkers,
            final Function<List<DiskStateSet.State>, boolean[]> lookup,
            final BiPredicate<CyclicTargetPair, Integer> cpu,
            final BiPredicate<CyclicTargetPair, Integer> gpu,
            final Consumer<DiskStateSet.State> residual) {
        process(states, spool, cpuWorkers, gpuWorkers, lookup, cpu, gpu, residual, () -> {
        });
    }
public static void process(final DiskStateSet states,
            final Path spool,
            final int cpuWorkers,
            final int gpuWorkers,
            final Function<List<DiskStateSet.State>, boolean[]> lookup,
            final BiPredicate<CyclicTargetPair, Integer> cpu,
            final BiPredicate<CyclicTargetPair, Integer> gpu,
            final Consumer<DiskStateSet.State> residual,
            final Runnable gpuDrained) {
        processPrimitive(states,
                spool,
                cpuWorkers,
                gpuWorkers,
                lookup,
                (pair, budget) -> cpu.test(LegacyPairs.toLegacy(pair), budget),
                (pair, budget) -> gpu.test(LegacyPairs.toLegacy(pair), budget),
                residual,
                gpuDrained);
    }
public static void processPrimitive(final DiskStateSet states,
            final Path spool,
            final int cpuWorkers,
            final int gpuWorkers,
            final Function<List<DiskStateSet.State>, boolean[]> lookup,
            final BiPredicate<PrimitiveCyclicTargetPair, Integer> cpu,
            final BiPredicate<PrimitiveCyclicTargetPair, Integer> gpu,
            final Consumer<DiskStateSet.State> residual) { ReconstructionPipeline.processPrimitive(states,spool,cpuWorkers,gpuWorkers,lookup,cpu,gpu,residual); }
public static void processPrimitive(final DiskStateSet states,
            final Path spool,
            final int cpuWorkers,
            final int gpuWorkers,
            final Function<List<DiskStateSet.State>, boolean[]> lookup,
            final BiPredicate<PrimitiveCyclicTargetPair, Integer> cpu,
            final BiPredicate<PrimitiveCyclicTargetPair, Integer> gpu,
            final Consumer<DiskStateSet.State> residual,
            final Runnable gpuDrained) { ReconstructionPipeline.processPrimitive(states,spool,cpuWorkers,gpuWorkers,lookup,cpu,gpu,residual,gpuDrained); }
public static void processPrimitive(final DiskStateSet states,
            final Path spool,
            final int cpuWorkers,
            final int gpuWorkers,
            final Function<List<DiskStateSet.State>, boolean[]> lookup,
            final BiPredicate<PrimitiveCyclicTargetPair, Integer> cpu,
            final BiPredicate<PrimitiveCyclicTargetPair, Integer> gpu,
            final Consumer<DiskStateSet.State> residual,
            final Runnable gpuDrained,
            final Supplier<String> details) { ReconstructionPipeline.processPrimitive(states,spool,cpuWorkers,gpuWorkers,lookup,cpu,gpu,residual,gpuDrained,details); }
}
