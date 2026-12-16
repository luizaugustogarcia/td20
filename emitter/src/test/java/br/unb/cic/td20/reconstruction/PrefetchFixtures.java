package br.unb.cic.td20.reconstruction;
import br.unb.cic.td20.compat.LegacyPairs;
import br.unb.cic.td20.reduction.ThreeTranspositionReductionRule;
import br.unb.cic.td20.model.CyclicTargetPair;
import br.unb.cic.td20.model.PrimitiveCyclicTargetPair;
import lombok.val;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.LongAdder;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BiPredicate;
import java.util.function.Function;


/** Test-only prefetch capacities and callback adapters. */
public final class PrefetchFixtures {

    private static RootPrefetch create(int gpu,int cpu,java.util.function.BiPredicate<br.unb.cic.td20.model.PrimitiveCyclicTargetPair,Integer> cp,java.util.function.BiPredicate<br.unb.cic.td20.model.PrimitiveCyclicTargetPair,Integer> gp,int queue,int seen,java.util.function.Function<java.util.List<DiskStateSet.State>,boolean[]> lookup,boolean primitive) {
        try {
            var c=RootPrefetch.class.getDeclaredConstructor(int.class,int.class,java.util.function.BiPredicate.class,java.util.function.BiPredicate.class,int.class,int.class,java.util.function.Function.class,boolean.class);
            c.setAccessible(true);return c.newInstance(gpu,cpu,cp,gp,queue,seen,lookup,primitive);
        } catch(java.lang.reflect.InvocationTargetException e){if(e.getCause() instanceof RuntimeException err)throw err;throw new AssertionError(e.getCause());}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
public static RootPrefetch create(final int gpuWorkers, final BiPredicate<CyclicTargetPair, Integer> gpu) {
        return create(gpuWorkers,
                1,
                (pair, budget) -> false,
                gpu,
                property("td20.rootPrefetchQueueBatches", 256),
                property("td20.rootPrefetchSeenKeys", 1048576),
                null);
    }
public static RootPrefetch create(final int gpuSlots,
            final BiPredicate<CyclicTargetPair, Integer> gpu,
            final Function<List<DiskStateSet.State>, boolean[]> lookup) {
        return create(gpuSlots, (pair, budget) -> false, gpu, lookup);
    }
public static RootPrefetch create(final int gpuSlots,
            final BiPredicate<CyclicTargetPair, Integer> cpu,
            final BiPredicate<CyclicTargetPair, Integer> gpu,
            final Function<List<DiskStateSet.State>, boolean[]> lookup) {
        return create(configuredCallers(gpuSlots),
                property("td20.rootPrefetchCpuWorkers", Runtime.getRuntime().availableProcessors()),
                cpu,
                gpu,
                property("td20.rootPrefetchQueueBatches", 256),
                property("td20.rootPrefetchSeenKeys", 1048576),
                lookup);
    }
public static RootPrefetch create(final int gpuWorkers, final BiPredicate<CyclicTargetPair, Integer> gpu, final int queueBatches, final int seenKeys) {
        return create(gpuWorkers, 1, (pair, budget) -> false, gpu, queueBatches, seenKeys, null);
    }
public static RootPrefetch create(final int gpuWorkers,
            final BiPredicate<CyclicTargetPair, Integer> gpu,
            final int queueBatches,
            final int seenKeys,
            final Function<List<DiskStateSet.State>, boolean[]> lookup) {
        return create(gpuWorkers, 1, (pair, budget) -> false, gpu, queueBatches, seenKeys, lookup);
    }
public static RootPrefetch create(final int gpuWorkers,
            final int cpuWorkers,
            final BiPredicate<CyclicTargetPair, Integer> cpu,
            final BiPredicate<CyclicTargetPair, Integer> gpu,
            final int queueBatches,
            final int seenKeys,
            final Function<List<DiskStateSet.State>, boolean[]> lookup) {
        return create(gpuWorkers,
                cpuWorkers,
                (pair, budget) -> cpu.test(LegacyPairs.toLegacy(pair), budget),
                (pair, budget) -> gpu.test(LegacyPairs.toLegacy(pair), budget),
                queueBatches,
                seenKeys,
                lookup,
                true);
    }
    private static int property(final String name, final int fallback) {
        final int value = Integer.getInteger(name, fallback);
        if (value < 1) {
            throw new IllegalArgumentException(name + " must be positive");
        }

        return value;
    }
    private static int configuredCallers(final int gpuSlots) {
        if (gpuSlots < 1) {
            throw new IllegalArgumentException("Positive GPU slot count required");
        }

        return property("td20.rootPrefetchWorkers", Math.max(gpuSlots, ReconstructionPipeline.configuredGpuWorkers()));
    }
}