package br.unb.cic.td20.emission;

import br.unb.cic.td20.reconstruction.DiskStateSet;
import br.unb.cic.td20.reconstruction.InverseCoverage;
import br.unb.cic.td20.reconstruction.ReconstructionProgress;
import br.unb.cic.td20.bracelet.DirectTwistedBraceletGenerator;
import br.unb.cic.td20.certificate.AsyncCertificateWriter;
import br.unb.cic.td20.certificate.ReadOnlyWitnessSource;
import br.unb.cic.td20.reduction.ReductionInventory;
import br.unb.cic.td20.reduction.RetainedRootGenerator;
import br.unb.cic.td20.reduction.ThreeTranspositionReductionRule;
import br.unb.cic.td20.reduction.SupportClearing;
import br.unb.cic.td20.model.PrimitiveCyclicTargetPair;
import br.unb.cic.td20.runtime.BoundedTasks;
import br.unb.cic.td20.runtime.ProjectPaths;
import br.unb.cic.td20.search.CpuPrefixSearch;
import br.unb.cic.td20.search.WitnessSearch;
import lombok.val;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.StringJoiner;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Generates active Eriksson-route obligations and persists replayed sorting witnesses.
 */
public final class SortingWitnessEmitter {

    private static final Logger log = LoggerFactory.getLogger(SortingWitnessEmitter.class);
    private static final long RECONSTRUCTION_CPU_PREFIX_MILLIS = reconstructionCpuPrefixMillis();

    private SortingWitnessEmitter() {
    }

    public static void main(final String[] arguments) throws IOException {
        val options = Options.parse(arguments, ProjectPaths.root(Path.of("")));
        if (options.help) {
            usage();
            return;
        }

        val inventory = ReductionInventory.read();
        val reducedPairWork = options.resumeWork == null
                && (options.reducedPairs()
                || options.inverseReconstruction()) ? readReducedPairWork() : List.<ReducedPairWork>of();
        Files.createDirectories(options.database.getParent());
        Files.createDirectories(options.work.getParent());

        final Path work = options.work.getParent().toRealPath().resolve(options.work.getFileName());
        final Path database = Files.exists(options.database) ? options.database.toRealPath() : options.database.getParent().toRealPath().resolve(options.database.getFileName());
        if (work.startsWith(database) || database.startsWith(work)) {
            throw new IllegalArgumentException("Work directory must be outside the certificate database");
        }

        Files.createDirectory(work);

        try (val writer = new AsyncCertificateWriter(database, Long.getLong("td20.certificateFlushSeconds", 5L));
            val source = options.td16 == null ? null : new ReadOnlyWitnessSource(options.td16);
            val reducedPairs = new DiskStateSet(work.resolve("endpoint-residuals"));
            val progress = new Progress()) {
            WitnessSearch.installWriter(writer);

            try {
                if (options.roots()) {
                    for (val row : inventory) if (options.includesPartition(row.number())) {
                        val result = emitRetainedRootPrimitive(row, (pair, budget) -> settle(pair, budget, writer, null, true), progress);
                        writer.flush();
                        log.info("Root partition {}: retainedUnoriented={}, retainedOriented={}, supportCleared={}, directClasses={}, unresolved={}",
                                row.number(),
                                result.unoriented,
                                result.oriented,
                                result.supportCleared,
                                result.unoriented + result.oriented - result.supportCleared,
                                result.unresolved);
                        if (result.unresolved != 0) {
                            throw new IllegalStateException("Unresolved direct root witnesses: " + result.unresolved);
                        }
                    }
                }
                if (options.resumeWork == null && (options.reducedPairs() || options.inverseReconstruction())) {
                    for (val reducedPair : reducedPairWork) if (options.includesReducedType(reducedPair.reducedPair().number())) {
                        // Inverse reconstruction regenerates misses from the witness database. It
                        // never starts from a persisted obstruction list alone.
                        final boolean search = !options.phase.equals("inverse-reconstruction");
                        emitReducedPairPrimitive(reducedPair,
                                (pair, budget) -> settle(pair, budget, writer, source, search),
                                reducedPairs,
                                progress);
                        writer.flush();
                    }
                }
                if (options.inverseReconstruction()) {
                    // Each reconstruction subphase reports its own inventory
                    // and progress, including persistence and counting.
                    progress.phase(() -> null);
                    log.info("Reconstruction CPU prefix deadline: {} ms before GPU fallback",
                            RECONSTRUCTION_CPU_PREFIX_MILLIS);

                    val result = options.resumeWork == null ? InverseCoverage.resolvePrimitive(reducedPairs,
                            work,
                            SortingWitnessEmitter::settleReconstructedCpu,
                            (pair, budget) -> settleReconstructedGpu(pair, budget, writer),
                            SortingWitnessEmitter::lookupReconstructionBatch,
                            SortingWitnessEmitter::settlePrefetchedGpu,
                            writer::flush) : InverseCoverage.resumePrimitive(options.resumeWork,
                            work,
                            SortingWitnessEmitter::settleReconstructedCpu,
                            (pair, budget) -> settleReconstructedGpu(pair, budget, writer),
                            SortingWitnessEmitter::lookupReconstructionBatch,
                            SortingWitnessEmitter::settlePrefetchedGpu,
                            writer::flush);
                    writer.flush();
                    log.info("Final reconstruction: {}", result);
                    if (result.unresolved() != 0) {
                        throw new IllegalStateException("Unresolved reconstructed roots: " + result.unresolved());
                    }
                } else if (reducedPairs.seal() > 0) {
                    log.info("Endpoint classes requiring final reconstruction: {}", reducedPairs.seal());
                }

                log.info("Requested emission scope completed: phase={}, partitions={}-{}, endpoints={}-{}, database={}. Independent verification is required.",
                        options.phase,
                        options.firstPartition,
                        options.lastPartition,
                        options.firstReducedType,
                        options.lastReducedType,
                        database);
            } finally {
                WitnessSearch.uninstallWriter(writer);
            }
        } finally {
            WitnessSearch.shutdownGpuStats();
            DirectTwistedBraceletGenerator.shutdownExecutor();
        }
    }

    private static boolean[] lookupReconstructionBatch(final List<DiskStateSet.State> states) {
        if (states.isEmpty()) {
            return new boolean[0];
        }

        final int budget = states.getFirst().maximumMoves();
        for (val state : states) {
            if (state.maximumMoves() != budget) {
                throw new IllegalStateException("A reconstruction lookup batch must have one obligation budget");
            }
        }

        return WitnessSearch.lookupPrimitiveBatch(states.stream().map(DiskStateSet.State::primitivePair).toList(), budget);
    }

    /**
     * Returns true only for a replayed complete witness or a persisted known-diameter closure.
     */
    private static boolean settle(final PrimitiveCyclicTargetPair input,
            final int budget,
            final AsyncCertificateWriter writer,
            final ReadOnlyWitnessSource source,
            final boolean search) {
        val pair = input.canonicalRepresentative();
        // Direct generation is unique within each root/annotated endpoint type.
        // Read stored witnesses only for imports or inverse reconstruction miss regeneration.
        if ((source != null || !search) && writer.findPrimitiveResult(pair, budget).isPresent()) {
            return true;
        }
        if (source != null) {
            val imported = source.findPrimitive(pair, budget);
            if (imported.isPresent()) {
                writer.enqueue(pair, imported.orElseThrow());
                return true;
            }
        }
        if (!search) {
            return false;
        }

        val result = WitnessSearch.searchFresh(pair, budget);
        if (result.disposition() != WitnessSearch.Disposition.RESIDUAL) {
            return true;
        }

        writer.enqueueObstruction(pair, budget);

        return false;
    }

    static boolean settleReconstructedCpu(final PrimitiveCyclicTargetPair pair, final int budget) {
        // The pipeline has already replayed this state's batch with multiGet.
        val result = WitnessSearch.searchCpuMiss(pair, budget, RECONSTRUCTION_CPU_PREFIX_MILLIS);
        return result.disposition() != WitnessSearch.Disposition.RESIDUAL;
    }

    static boolean settleReconstructedGpu(final PrimitiveCyclicTargetPair pair, final int budget, final AsyncCertificateWriter writer) {
        val result = WitnessSearch.searchGpuMiss(pair, budget);
        if (result.disposition() != WitnessSearch.Disposition.RESIDUAL) {
            return true;
        }

        writer.enqueueObstruction(pair, budget);

        return false;
    }

    static boolean settlePrefetchedGpu(final PrimitiveCyclicTargetPair pair, final int budget) {
        return WitnessSearch.searchGpuPrefetchMiss(pair, budget).disposition() != WitnessSearch.Disposition.RESIDUAL;
    }

    private static long reconstructionCpuPrefixMillis() {
        final long value = Long.getLong("td20.reconstructionCpuPrefixMillis", CpuPrefixSearch.timeoutMillis());
        if (value < 0) {
            throw new IllegalArgumentException("td20.reconstructionCpuPrefixMillis must not be negative");
        }

        return value;
    }

    static RootResult emitRetainedRootPrimitive(final ReductionInventory.Root row, final PrimitiveDischarge discharge, final Progress progress) {
        row.requireCompleteCounts();

        final long total = row.directClasses();
        progress.phase(() -> null);
        if (total == 0) {
            // Published counts schedule emission only. The independent checker
            // still regenerates this partition and rejects any missing witness.
            log.info("Root emission partition {}: skipped generation; published directClasses=0; independent regeneration required",
                    row.number());
            return new RootResult(row.unoriented(), row.oriented(), row.supportCleared(), 0);
        }

        val unresolved = new LongAdder();
        val settled = new LongAdder();
        val prefixes = new LongAdder();
        val generating = new java.util.concurrent.atomic.AtomicBoolean(true);
        RetainedRootGenerator.Counts counts;

        try (val reporting = new ReconstructionProgress("Root emission partition " + row.number(),
                total,
                settled::sum,
                () -> "unresolved=" + unresolved.sum() + ", generationPrefixNodes=" + prefixes.sum() + ", generationStillRunning=" + generating.get());
            val tasks = new BoundedTasks(Runtime.getRuntime().availableProcessors(), "eriksson-root")) {
            counts = RetainedRootGenerator.generatePrimitive(row.partition(),
                    Runtime.getRuntime().availableProcessors(),
                    prefixes,
                    tasks::check,
                    pair -> {
                        if (!SupportClearing.isSettledByBound(pair)) {
                            tasks.submit(() -> {
                                if (!discharge.apply(pair.canonicalRepresentative(), ThreeTranspositionReductionRule.ROOT_ALLOWANCE)) {
                                    unresolved.increment();
                                }

                                settled.increment();
                            });
                        }
                    });
            generating.set(false);
            if (counts.unoriented() != row.unoriented()
                    || counts.oriented() != row.oriented()
                    || counts.supportCleared() != row.supportCleared()) {
                throw new IllegalStateException("Active root counts disagree with the bundled inventory at partition " + row.number());
            }
        } catch (final RuntimeException | Error error) {
            throw error;
        } catch (final Exception error) {
            throw new IllegalStateException("Eriksson root generation failed", error);
        }

        return new RootResult(counts.unoriented(), counts.oriented(), counts.supportCleared(), unresolved.sum());
    }

    static void emitReducedPairPrimitive(final ReducedPairWork work,
            final PrimitiveDischarge discharge,
            final DiskStateSet residuals,
            final Progress progress) {
        val reducedPair = work.reducedPair();
        if (work.classes() == 0) {
            log.info("Endpoint emission type {}: skipped generation; published classes=0; independent regeneration required",
                    reducedPair.number());
            return;
        }
        if (reducedPair.isSettledByElementaryBound()) {
            log.info("Endpoint emission type {}: known-diameter endpoint closure", reducedPair.number());
            return;
        }

        val generated = new LongAdder();
        val misses = new LongAdder();
        final long expected = work.classes();
        progress.phase(() -> null);

        try (val reporting = new ReconstructionProgress("Endpoint emission type " + reducedPair.number(),
                expected,
                generated::sum,
                () -> "missingEndpointDischarges=" + misses.sum())) {
            DirectTwistedBraceletGenerator.generatePrimitiveRepresentativesConcurrently(reducedPair.partition(),
                    reducedPair.orientedByPart(),
                    () -> {
                    },
                    pair -> {
                        if (!discharge.apply(pair.canonicalRepresentative(), ThreeTranspositionReductionRule.REDUCED_ALLOWANCE)) {
                            residuals.add(pair, ThreeTranspositionReductionRule.REDUCED_ALLOWANCE);
                            misses.increment();
                        }

                        generated.increment();
                    });
        }
        if (generated.sum() != expected) {
            throw new IllegalStateException("Endpoint generation count mismatch: " + reducedPair.number());
        }

        log.info("Endpoint emission type {}: generated={}, missingEndpointDischarges={}",
                reducedPair.number(),
                generated.sum(),
                misses.sum());
    }

    /**
     * Published counts schedule emission; checker generation is independent.
     */
    record ReducedPairWork(ReductionInventory.ReducedPairType reducedPair, long classes, long requiringDischarge) {

        ReducedPairWork {
            if (classes < 0 || requiringDischarge != (reducedPair.isSettledByElementaryBound() ? 0 : classes)) {
                throw new IllegalArgumentException("Invalid published endpoint count: " + reducedPair.number());
            }
        }
    }

    static List<ReducedPairWork> readReducedPairWork() throws IOException {
        try (val input = SortingWitnessEmitter.class.getResourceAsStream("/inventory/endpoints.tsv")) {
            if (input == null) {
                throw new IOException("Missing bundled endpoint inventory: /inventory/endpoints.tsv");
            }

            try (val reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
                return readReducedPairWork(reader);
            }
        }
    }

    static List<ReducedPairWork> readReducedPairWork(final BufferedReader inventory) throws IOException {
        if (!("# route=" + ThreeTranspositionReductionRule.ID).equals(inventory.readLine())
                || !"number\tannotation\tsymbols\tcontractedSymbols\ttranspositions\tallowance\tnorm\tclasses\trequiringDischarge".equals(inventory.readLine())) {
            throw new IllegalArgumentException("Incompatible bundled endpoint inventory");
        }

        val reducedPairs = ReductionInventory.reducedPairs();
        val work = new ArrayList<ReducedPairWork>();
        for (String line; (line = inventory.readLine()) != null;) {
            final String[] fields = line.split("\t", -1);
            if (fields.length != 9 || work.size() >= reducedPairs.size()) {
                throw new IllegalArgumentException("Malformed bundled endpoint row: " + line);
            }

            val reducedPair = reducedPairs.get(work.size());
            val type = new StringJoiner(",");
            final int[] parts = reducedPair.partition();
            final boolean[] oriented = reducedPair.orientedByPart();
            for (int i = 0; i < parts.length; i++) {
                type.add(parts[i] + "_" + (oriented[i] ? "O" : "U"));
            }

            final int norm = Arrays.stream(parts).map(k -> k / 2).sum();
            if (!fields[0].equals(Integer.toString(reducedPair.number()))
                    || !fields[1].equals(type.toString())
                    || !fields[2].equals(Integer.toString(ThreeTranspositionReductionRule.REDUCED_SYMBOLS))
                    || !fields[3].equals("5")
                    || !fields[4].equals("3")
                    || !fields[5].equals(Integer.toString(ThreeTranspositionReductionRule.REDUCED_ALLOWANCE))
                    || !fields[6].equals(Integer.toString(norm))) {
                throw new IllegalArgumentException("Missing, out-of-order or incompatible bundled endpoint row: " + reducedPair.number());
            }

            final long classes = Long.parseLong(fields[7]);
            final long required = Long.parseLong(fields[8]);
            work.add(new ReducedPairWork(reducedPair, classes, required));
        }
        if (work.size() != reducedPairs.size()) {
            throw new IllegalArgumentException("Incomplete bundled endpoint inventory");
        }

        return List.copyOf(work);
    }

    @FunctionalInterface
    interface PrimitiveDischarge {

        boolean apply(final PrimitiveCyclicTargetPair pair, final int budget);
    }

    record RootResult(long unoriented, long oriented, long supportCleared, long unresolved) {
    }

    static final class Progress implements AutoCloseable {

        private volatile Supplier<String> current = () -> "initializing";
        private final java.util.concurrent.ScheduledExecutorService reporter = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon(true).name("emission-progress").factory());

        Progress() {
            reporter.scheduleWithFixedDelay(() -> {
                        final String phase = current.get();
                        if (phase != null) {
                            log.info("Emission progress: {}", phase);
                        }
                    },
                    10,
                    10,
                    TimeUnit.SECONDS);
        }

        void phase(final Supplier<String> value) {
            current = value;
        }

        @Override
        public void close() {
            reporter.shutdownNow();
        }
    }

    private static void usage() {
        System.out.println("WitnessEmitter [--phase=roots|reduced-pairs|inverse-reconstruction|all] [--partitions=FIRST-LAST]" + " [--reduced-pairs=FIRST-LAST] [--database=PATH] [--work=PATH] [--source-db=PATH]" + " [--resume-work=PATH (requires --phase=inverse-reconstruction)]");
    }

    record Options(Path database, Path work, Path td16, Path resumeWork, String phase, int firstPartition, int lastPartition, int firstReducedType, int lastReducedType, boolean help) {

        static Options parse(final String[] args, final Path root) {
            Path database = Path.of(System.getProperty("td20.certificateDb", root.resolve("certificates").toString()));
            Path work = root.resolve("emitter/target/eriksson-emission-" + ProcessHandle.current().pid() + "-" + System.nanoTime());
            Path td16 = null, resumeWork = null;
            String phase = "all";
            boolean help = false;
            int first = 1, last = ThreeTranspositionReductionRule.ROOT_PARTITIONS, reducedTypeFirst = 1, reducedTypeLast = ThreeTranspositionReductionRule.REDUCED_TYPES;
            for (final String arg : args) {
                if (arg.equals("--help")) {
                    help = true;
                } else if (arg.startsWith("--phase=")) {
                    phase = arg.substring(8);
                } else if (arg.startsWith("--database=")) {
                    database = Path.of(arg.substring(11));
                } else if (arg.startsWith("--work=")) {
                    work = Path.of(arg.substring(7));
                } else if (arg.startsWith("--resume-work=")) {
                    resumeWork = Path.of(arg.substring(14));
                } else if (arg.startsWith("--source-db=")
                        || arg.startsWith("--td16-db=")
                        || arg.startsWith("--td18-db=")
                        || arg.startsWith("--td14-db=")) {
                    td16 = Path.of(arg.substring(arg.indexOf('=') + 1));
                } else if (arg.startsWith("--partitions=")) {
                    final int[] r = range(arg.substring(13), ThreeTranspositionReductionRule.ROOT_PARTITIONS);
                    first = r[0];
                    last = r[1];
                } else if (arg.startsWith("--reduced-pairs=")) {
                    final int[] r = range(arg.substring(16), ThreeTranspositionReductionRule.REDUCED_TYPES);
                    reducedTypeFirst = r[0];
                    reducedTypeLast = r[1];
                } else {
                    throw new IllegalArgumentException("Unknown argument: " + arg);
                }
            }
            if (!List.of("roots", "reduced-pairs", "inverse-reconstruction", "all").contains(phase)) {
                throw new IllegalArgumentException("Invalid emission phase");
            }
            if (resumeWork != null
                    && (!phase.equals("inverse-reconstruction")
                    || first != 1
                    || last != ThreeTranspositionReductionRule.ROOT_PARTITIONS
                    || reducedTypeFirst != 1
                    || reducedTypeLast != ThreeTranspositionReductionRule.REDUCED_TYPES
                    || td16 != null)) {
                throw new IllegalArgumentException("Resume requires --phase=inverse-reconstruction without ranges or a witness import");
            }

            return new Options(database.toAbsolutePath().normalize(),
                    work.toAbsolutePath().normalize(),
                    td16 == null ? null : td16.toAbsolutePath().normalize(),
                    resumeWork == null ? null : resumeWork.toAbsolutePath().normalize(),
                    phase,
                    first,
                    last,
                    reducedTypeFirst,
                    reducedTypeLast,
                    help);
        }

        private static int[] range(final String value, final int maximum) {
            final String[] fields = value.split("-", -1);
            if (fields.length != 2) {
                throw new IllegalArgumentException("Expected FIRST-LAST range");
            }

            final int first = Integer.parseInt(fields[0]), last = Integer.parseInt(fields[1]);
            if (first < 1 || first > last || last > maximum) {
                throw new IllegalArgumentException("Invalid range");
            }

            return new int[] { first, last };
        }

        boolean roots() {
            return phase.equals("roots") || phase.equals("all");
        }

        boolean reducedPairs() {
            return phase.equals("reduced-pairs") || phase.equals("all");
        }

        boolean inverseReconstruction() {
            return phase.equals("inverse-reconstruction") || phase.equals("all");
        }

        boolean includesPartition(final int n) {
            return firstPartition <= n && n <= lastPartition;
        }

        boolean includesReducedType(final int n) {
            return firstReducedType <= n && n <= lastReducedType;
        }
    }
}
