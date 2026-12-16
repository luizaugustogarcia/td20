package br.unb.cic.td20.verification;

import br.unb.cic.td20.bracelet.DirectTwistedBraceletGenerator;
import br.unb.cic.td20.certificate.CertificateStore;
import br.unb.cic.td20.reduction.ReductionInventory;
import br.unb.cic.td20.reduction.RetainedRootGenerator;
import br.unb.cic.td20.reduction.ThreeTranspositionReductionRule;
import br.unb.cic.td20.reduction.FinalInverseCoverage;
import br.unb.cic.td20.reduction.PrimitiveInverseReconstruction;
import br.unb.cic.td20.reduction.SupportClearing;
import br.unb.cic.td20.model.PrimitiveCyclicTargetPair;
import br.unb.cic.td20.runtime.CheckerParallelism;
import br.unb.cic.td20.runtime.ProjectPaths;
import lombok.val;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * CPU-only regeneration of all requested obligations, followed by witness replay.
 */
public final class FiniteVerification {

    private FiniteVerification() {
    }

    public static void main(final String[] arguments) throws IOException {
        val options = Options.parse(arguments, ProjectPaths.root(Path.of("")));
        if (options.help) {
            usage();
            return;
        }

        val inventory = ReductionInventory.read();
        val reducedPairs = ReductionInventory.reducedPairs();
        System.out.printf("joint-selection inventory checked: rootPartitions=%d endpointAnnotations=%d elementaryEndpoints=%d%n",
                inventory.size(),
                reducedPairs.size(),
                reducedPairs.stream().filter(ReductionInventory.ReducedPairType::isSettledByElementaryBound).count());
        System.out.printf("checker parallelism: workers=%d braceletWorkers=%d readWorkers=%d lookupBatch=%d producerBatch=%d bufferedMiB=%d readCacheMiB=%d reconstructionBufferKeys=%d%n",
                CheckerParallelism.workers(),
                DirectTwistedBraceletGenerator.configuredWorkerCount(),
                CheckerParallelism.readWorkers(),
                CheckerParallelism.lookupBatchSize(),
                CheckerParallelism.producerBatchSize(),
                CheckerParallelism.bufferedBytes() / (1L << 20),
                CheckerParallelism.readCacheBytes() / (1L << 20),
                CheckerParallelism.reconstructionBufferKeys());
        if (options.structuralOnly) {
            System.out.println("Structural inventory checks only; sorting certificates and final inverse reconstruction remain unchecked.");
            return;
        }

        try (val progress = new VerificationProgress();
            val certificates = new CertificateStore(options.database);
            val residuals = new CheckerStateSet(options.work.resolve("endpoint-residuals"))) {
            certificates.readPhase("root");
            if (options.roots()) {
                for (val row : inventory) if (options.includesPartition(row.number())) {
                    verifyRetainedRootObligations(row, certificates, progress);
                }
            }

            certificates.readPhase("endpoint");
            if (options.reducedPairs() || options.inverseReconstruction()) {
                for (val reducedPair : reducedPairs) if (options.includesReducedType(reducedPair.number())) {
                    verifyReducedPairObligations(reducedPair, certificates, residuals, progress);
                }
            }

            final long residualCount = residuals.seal().count();
            if (options.inverseReconstruction()) {
                certificates.readPhase("reconstruction");
                verifyInverseCoverage(certificates, residuals, options.work, progress);
            } else if (residualCount > 0) {
                System.out.printf("Endpoint failures requiring final inverse reconstruction: %d%n", residualCount);
            }
            if (options.completeScope()) {
                System.out.println("All regenerated obligations in the complete joint-selection scope are verified.");
            } else {
                System.out.println("Requested partial verification scope completed; this is not a complete TD(20) certificate check.");
            }
        } finally {
            DirectTwistedBraceletGenerator.shutdownExecutor();
        }
    }

    static void verifyRetainedRootObligations(final ReductionInventory.Root row, final CertificateStore certificates, final VerificationProgress progress) {
        row.requireCompleteCounts();

        final String type = "root type " + row.number() + "/83 partition=" + Arrays.toString(row.partition());
        val generation = new RetainedRootGenerator.Progress();

        try (val verifier = required(certificates, ThreeTranspositionReductionRule.ROOT_ALLOWANCE)) {
            progress.phase(() -> type + " prefixes=" + generation.completedPrefixes() + "/" + generation.discoveredPrefixes() + (Boolean.getBoolean("td20.checkerVerboseProgress") ? " " + verifier.progress() + " " + certificates.readProgress() : ""),
                    generation::prefixNodes,
                    "nodes");

            val counts = RetainedRootGenerator.generatePrimitive(row.partition(),
                    CheckerParallelism.workers(),
                    verifier::check,
                    pair -> {
                        if (!SupportClearing.isSettledByBound(pair)) {
                            verifier.accept(pair);
                        }
                    },
                    generation);
            if (counts.unoriented() != row.unoriented()
                    || counts.oriented() != row.oriented()
                    || counts.supportCleared() != row.supportCleared()) {
                throw new IllegalStateException("Independent active root counts disagree at partition " + row.number());
            }
        } catch (final RuntimeException | Error error) {
            throw error;
        } catch (final Exception error) {
            throw new IllegalStateException("Independent root regeneration failed", error);
        }

        progress.phase(type + " complete; certificateClasses=" + row.directClasses());
    }

    static void verifyReducedPairObligations(final ReductionInventory.ReducedPairType reducedPair,
            final CertificateStore certificates,
            final CheckerStateSet residuals,
            final VerificationProgress progress) {
        final String type = "endpoint type " + reducedPair.number() + "/143 partition=" + Arrays.toString(reducedPair.partition());
        if (reducedPair.isSettledByElementaryBound()) {
            progress.phase(type + " complete; elementary closure");
            return;
        }

        progress.phase(type + " counting total classes");

        final long expected = DirectTwistedBraceletGenerator.countRepresentativesByBurnside(reducedPair.partition(), reducedPair.orientedByPart());
        val generated = new LongAdder();
        val residual = new LongAdder();

        try (val verifier = new CertificateBatchVerifier(certificates,
                ThreeTranspositionReductionRule.REDUCED_ALLOWANCE,
                pair -> {
                    residuals.add(new SortingObligation(ThreeTranspositionReductionRule.REDUCED_ALLOWANCE, pair));
                    residual.increment();
                })) {
            progress.phase(() -> type + " checked=" + fraction(verifier.checkedCount(), expected) + (Boolean.getBoolean("td20.checkerVerboseProgress") ? " regenerated=" + generated.sum() + " " + verifier.progress() + " " + certificates.readProgress() : ""),
                    verifier::checkedCount,
                    "classes");
            DirectTwistedBraceletGenerator.generatePrimitiveRepresentativesConcurrently(reducedPair.partition(),
                    reducedPair.orientedByPart(),
                    verifier::check,
                    pair -> {
                        generated.increment();
                        verifier.accept(pair);
                    });
        }
        if (generated.sum() != expected) {
            throw new IllegalStateException("Endpoint generation count disagrees with Burnside: endpoint=" + reducedPair.number() + " generated=" + generated.sum() + " expected=" + expected);
        }

        progress.phase(type + " complete; checked=" + generated.sum() + " residuals=" + residual.sum());
    }

    private static String fraction(final long count, final long total) {
        if (total < 0) {
            return count + "/unknown";
        }

        return count + "/" + total + (total == 0 ? "" : String.format(Locale.ROOT, " (%.1f%%)", 100.0 * count / total));
    }

    record AfterTwoInventory(long closed, long residual) {
    }

    record InverseCoverage(long reducedPairs, long afterTwo, long afterTwoClosed, long afterTwoResiduals, long afterOne, long roots, FinalInverseCoverage.Counts finalCover) {

        InverseCoverage {
            if (reducedPairs < 0
                    || afterTwo < 0
                    || afterTwoClosed < 0
                    || afterTwoResiduals < 0
                    || Math.addExact(afterTwoClosed, afterTwoResiduals) != afterTwo
                    || finalCover.sources() != afterOne
                    || roots < 0
                    || roots > finalCover.residualParents()) {
                throw new IllegalArgumentException("Incomplete residual-root coverage inventory");
            }
        }
    }

    static InverseCoverage verifyInverseCoverage(final CertificateStore certificates,
            final CheckerStateSet reducedPairs,
            final Path work,
            final VerificationProgress progress) {
        final int workers = CheckerParallelism.workers(), budget = ThreeTranspositionReductionRule.ROOT_ALLOWANCE;

        try (val afterTwo = new CheckerStateSet(work.resolve("after-two"));
            val secondLevel = new CheckerStateSet(work.resolve("after-two-residuals"));
            val afterOne = new CheckerStateSet(work.resolve("after-one"));
            val roots = new CheckerStateSet(work.resolve("roots"))) {
            final long residualReducedPairCount = reducedPairs.seal().count();
            progress.phase("regenerating third-move inverse supports");

            val inverse = ThreadLocal.withInitial(PrimitiveInverseReconstruction::new);
            reducedPairs.forEachConcurrently(workers,
                    state -> {
                        requireStage(state, 0);
                        afterTwo.addGeneratedPrimitive(budget - 2, output -> inverse.get().generatePredecessors(state.pair(), 2, output));
                    });

            final long twoCount = afterTwo.seal().count();
            reducedPairs.retireAfter(afterTwo);
            progress.phase("replaying budget-nine results and independently deriving second-level residuals");

            val retained = retainAfterTwoResiduals(certificates, afterTwo, secondLevel);
            if (Math.addExact(retained.closed(), retained.residual()) != twoCount) {
                throw new IllegalStateException("After-two result accounting differs from the regenerated inventory");
            }

            afterTwo.retireAfter(secondLevel);
            progress.phase(() -> "expanding second-level residuals through both second-move inverse branches " + afterOne.persistenceProgress());
            expandSecondMovePreimages(secondLevel, afterOne);

            final long oneCount = afterOne.seal().count();
            secondLevel.retireAfter(afterOne);
            progress.phase(() -> "covering every gain-zero/one first inverse by elementary closure or residual generation, without budget-ten lookup " + roots.persistenceProgress());

            val finalCover = expandFirstMovePreimages(afterOne, roots);
            final long rootCount = roots.seal().count();
            afterOne.retireAfter(roots);
            progress.phase("verifying reconstructed roots outside elementary closures");
            verifyFinalRoots(certificates, roots);

            val coverage = new InverseCoverage(residualReducedPairCount, twoCount, retained.closed(), retained.residual(), oneCount, rootCount, finalCover);
            publishInverseCoverage(work, coverage);
            roots.retire();
            System.out.printf("Eriksson inverse reconstruction verified: endpoints=%d afterTwo=%d afterTwoClosed=%d afterTwoResiduals=%d afterOne=%d residualRoots=%d rootInventory=ELEMENTARY_RESIDUALS budgetTenLookup=false%n",
                    residualReducedPairCount,
                    twoCount,
                    retained.closed(),
                    retained.residual(),
                    oneCount,
                    rootCount);

            return coverage;
        }
    }

    /**
     * Derive every residual from actual replay; stored obstruction markers are never consulted.
     */
    static AfterTwoInventory retainAfterTwoResiduals(final CertificateStore certificates,
            final CheckerStateSet afterTwo,
            final CheckerStateSet residuals) {
        val closed = new LongAdder();
        val missing = new LongAdder();
        afterTwo.forEachConcurrently(CheckerParallelism.workers(),
                batch -> {
                    batch.forEach(state -> requireStage(state, 1));
                    return certificates.findAllPrimitive(batch.stream().map(SortingObligation::pair).toList(), ThreeTranspositionReductionRule.ROOT_ALLOWANCE - 2);
                },
                state -> closed.increment(),
                state -> {
                    residuals.add(state);
                    missing.increment();
                });

        final long count = residuals.seal().count();
        if (count != missing.sum()) {
            throw new IllegalStateException("Duplicate or missing independently regenerated second-level residual");
        }

        return new AfterTwoInventory(closed.sum(), count);
    }

    static void expandSecondMovePreimages(final CheckerStateSet residuals, final CheckerStateSet afterOne) {
        val inverse = ThreadLocal.withInitial(PrimitiveInverseReconstruction::new);
        residuals.forEachConcurrently(CheckerParallelism.workers(),
                state -> {
                    requireStage(state, 1);
                    for (int gain = 2; gain <= 3; gain++) {
                        final int restored = gain;
                        afterOne.addGeneratedPrimitive(ThreeTranspositionReductionRule.ROOT_ALLOWANCE - 1,
                                output -> inverse.get().generatePredecessors(state.pair(), restored, output));
                    }
                });
    }

    /**
     * Budget-ten states are generation obligations; none is suppressed by a certificate lookup.
     */
    static FinalInverseCoverage.Counts expandFirstMovePreimages(final CheckerStateSet afterOne, final CheckerStateSet roots) {
        final long expectedSources = afterOne.seal().count();
        val instances = new java.util.concurrent.ConcurrentLinkedQueue<FinalInverseCoverage>();
        val local = ThreadLocal.withInitial(() -> {
            val cover = new FinalInverseCoverage();
            instances.add(cover);

            return cover;
        });
        afterOne.forEachConcurrently(CheckerParallelism.workers(),
                state -> {
                    requireStage(state, 2);

                    final int gain = state.pair().size() == ThreeTranspositionReductionRule.ROOT_SYMBOLS - 1 ? 1 : 0;
                    roots.addGeneratedPrimitive(ThreeTranspositionReductionRule.ROOT_ALLOWANCE,
                            output -> local.get().forEachResidual(state.pair(), gain, output));
                });

        var result = FinalInverseCoverage.Counts.empty();
        for (val cover : instances) {
            result = result.plus(cover.counts());
        }
        if (result.sources() != expectedSources) {
            throw new IllegalStateException("Final inverse cover omitted a source class");
        }

        System.out.printf("Independent final inverse cover: sources=%d sourceSides=%d familyClosedSides=%d oldSupports=%d familyClosedSupports=%d candidateSlots=%d familyClosedCandidateSlots=%d invalidCandidates=%d replayedParents=%d immediateClosedParents=%d residualOccurrences=%d distinctResidualRoots=unknown_until_scan%n",
                result.sources(),
                result.sourceSides(),
                result.closedSides(),
                result.supportChoices(),
                result.closedSupports(),
                result.candidateSlots(),
                result.closedCandidateSlots(),
                result.invalidCandidates(),
                result.replayedParents(),
                result.immediateClosed(),
                result.residualParents());

        return result;
    }

    static void verifyFinalRoots(final CertificateStore certificates, final CheckerStateSet roots) {
        roots.forEachConcurrently(CheckerParallelism.workers(),
                batch -> {
                    batch.forEach(state -> requireStage(state, 3));
                    return certificates.findAllPrimitive(batch.stream().map(SortingObligation::pair).toList(), ThreeTranspositionReductionRule.ROOT_ALLOWANCE);
                },
                state -> {
                },
                state -> {
                    throw missing(state.pair(), ThreeTranspositionReductionRule.ROOT_ALLOWANCE);
                });
    }

    static void publishInverseCoverage(final Path work, final InverseCoverage result) {
        Path temporary = null;

        try {
            temporary = Files.createTempFile(work, ".inverse-coverage-", ".tmp");

            val cover = result.finalCover();
            Files.write(temporary,
                    List.of("td20-independent-inverse-coverage-v3",
                            "route=" + ThreeTranspositionReductionRule.ID,
                            "rootSymbols=" + ThreeTranspositionReductionRule.ROOT_SYMBOLS,
                            "rootBudget=" + ThreeTranspositionReductionRule.ROOT_ALLOWANCE,
                            "status=complete",
                            "mode=residual-expansion",
                            "endpointBudget=8",
                            "afterTwoBudget=9",
                            "afterOneBudget=10",
                            "budgetTenLookup=false",
                            "rootInventory=ELEMENTARY_RESIDUALS",
                            "elementaryClosure=two-sided-immediate-gain-at-least-two-v1",
                            "endpoints=" + result.reducedPairs(),
                            "afterTwo=" + result.afterTwo(),
                            "afterTwoClosed=" + result.afterTwoClosed(),
                            "afterTwoResiduals=" + result.afterTwoResiduals(),
                            "afterOne=" + result.afterOne(),
                            "sourceSides=" + cover.sourceSides(),
                            "familyClosedSides=" + cover.closedSides(),
                            "oldSupports=" + cover.supportChoices(),
                            "familyClosedSupports=" + cover.closedSupports(),
                            "candidateSlots=" + cover.candidateSlots(),
                            "familyClosedCandidateSlots=" + cover.closedCandidateSlots(),
                            "invalidCandidates=" + cover.invalidCandidates(),
                            "replayedParents=" + cover.replayedParents(),
                            "immediateClosedParents=" + cover.immediateClosed(),
                            "residualOccurrences=" + cover.residualParents(),
                            "roots=" + result.roots(),
                            "unresolved=0"));
            Files.move(temporary, work.resolve("inverse-coverage-v3.txt"), StandardCopyOption.ATOMIC_MOVE);
        } catch (final Exception error) {
            throw new IllegalStateException("Cannot publish independent inverse reconstruction", error);
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (final Exception ignored) {
                }
            }
        }
    }

    private static void requireStage(final SortingObligation state, final int stage) {
        final int n = state.pair().size(), budget = ThreeTranspositionReductionRule.ROOT_ALLOWANCE;
        final boolean valid = switch(stage) {
            case 0 ->
                n == ThreeTranspositionReductionRule.REDUCED_SYMBOLS && state.maximumMoves() == budget - 3;
            case 1 ->
                n == ThreeTranspositionReductionRule.ROOT_SYMBOLS - 3 && state.maximumMoves() == budget - 2;
            case 2 ->
                (n == ThreeTranspositionReductionRule.ROOT_SYMBOLS - 1 || n == ThreeTranspositionReductionRule.ROOT_SYMBOLS) && state.maximumMoves() == budget - 1;
            case 3 ->
                n == ThreeTranspositionReductionRule.ROOT_SYMBOLS && state.maximumMoves() == budget;
            default ->
                false;
        };
        if (!valid) {
            throw new IllegalStateException("Wrong independent inverse domain or budget at stage " + stage);
        }
    }

    private static CertificateBatchVerifier required(final CertificateStore certificates, final int maximumMoves) {
        return new CertificateBatchVerifier(certificates, maximumMoves, pair -> {
            throw missing(pair, maximumMoves);
        });
    }

    private static IllegalStateException missing(final PrimitiveCyclicTargetPair pair, final int maximumMoves) {
        return new IllegalStateException("Missing sorting certificate: classKey=" + java.util.HexFormat.of().formatHex(pair.canonicalKey()) + ", maximumMoves=" + maximumMoves);
    }

    private static void usage() {
        System.out.println("CertificateChecker [--phase=roots|reduced-pairs|inverse-reconstruction|all] [--partitions=FIRST-LAST]" + " [--reduced-pairs=FIRST-LAST] [--database=PATH] [--work=PATH] [--structural-only]");
    }

    record Options(Path database, Path work, String phase, int firstPartition, int lastPartition, int firstReducedType, int lastReducedType, boolean structuralOnly, boolean help) {

        static Options parse(final String[] args, final Path root) throws IOException {
            Path database = Path.of(System.getProperty("td20.certificateDb", root.resolve("certificates").toString()));
            Path work = root.resolve("checker/target/eriksson-verification-" + ProcessHandle.current().pid() + "-" + System.nanoTime());
            String phase = "all";
            int firstPartition = 1, lastPartition = ThreeTranspositionReductionRule.ROOT_PARTITIONS, firstReducedType = 1, lastReducedType = ThreeTranspositionReductionRule.REDUCED_TYPES;
            boolean structural = false, help = false;
            for (val arg : args) {
                if (arg.equals("--help")) {
                    help = true;
                } else if (arg.equals("--structural-only")) {
                    structural = true;
                } else if (arg.startsWith("--phase=")) {
                    phase = arg.substring(8);
                } else if (arg.startsWith("--database=")) {
                    database = Path.of(arg.substring(11));
                } else if (arg.startsWith("--work=")) {
                    work = Path.of(arg.substring(7));
                } else if (arg.startsWith("--partitions=")) {
                    final int[] r = range(arg.substring(13), ThreeTranspositionReductionRule.ROOT_PARTITIONS);
                    firstPartition = r[0];
                    lastPartition = r[1];
                } else if (arg.startsWith("--reduced-pairs=")) {
                    final int[] r = range(arg.substring(16), ThreeTranspositionReductionRule.REDUCED_TYPES);
                    firstReducedType = r[0];
                    lastReducedType = r[1];
                } else {
                    throw new IllegalArgumentException("Unknown argument: " + arg);
                }
            }
            if (!List.of("roots", "reduced-pairs", "inverse-reconstruction", "all").contains(phase)) {
                throw new IllegalArgumentException("Invalid checker phase");
            }

            database = database.toAbsolutePath().normalize();
            work = work.toAbsolutePath().normalize();
            if (!help && !structural) {
                val db = database.toRealPath();
                Files.createDirectories(work.getParent());

                val actualWork = work.getParent().toRealPath().resolve(work.getFileName());
                if (actualWork.startsWith(db) || db.startsWith(actualWork) || Files.exists(work)) {
                    throw new IllegalArgumentException("Checker work must be fresh and outside the certificate database");
                }

                Files.createDirectory(work);
            }

            return new Options(database, work, phase, firstPartition, lastPartition, firstReducedType, lastReducedType, structural, help);
        }

        private static int[] range(final String value, final int maximum) {
            val parts = value.split("-", -1);
            if (parts.length != 2) {
                throw new IllegalArgumentException("Expected FIRST-LAST range");
            }

            final int first = Integer.parseInt(parts[0]), last = Integer.parseInt(parts[1]);
            if (first < 1 || last < first || last > maximum) {
                throw new IllegalArgumentException("Invalid range");
            }

            return new int[] { first, last };
        }

        boolean roots() {
            return phase.equals("all") || phase.equals("roots");
        }

        boolean reducedPairs() {
            return phase.equals("all") || phase.equals("reduced-pairs");
        }

        boolean inverseReconstruction() {
            return phase.equals("all") || phase.equals("inverse-reconstruction");
        }

        boolean includesPartition(final int n) {
            return firstPartition <= n && n <= lastPartition;
        }

        boolean includesReducedType(final int n) {
            return firstReducedType <= n && n <= lastReducedType;
        }

        boolean completeScope() {
            return phase.equals("all")
                    && firstPartition == 1
                    && lastPartition == ThreeTranspositionReductionRule.ROOT_PARTITIONS
                    && firstReducedType == 1
                    && lastReducedType == ThreeTranspositionReductionRule.REDUCED_TYPES;
        }
    }
}
