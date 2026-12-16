package br.unb.cic.td20.bracelet;

import br.unb.cic.td20.model.*;
import br.unb.cic.td20.compat.LegacyPairs;
import java.util.function.Consumer;
import java.util.concurrent.atomic.LongAdder;

/** Test-only decoding and counting around the production primitive generator. */
public final class BraceletFixtures {
    private BraceletFixtures() {}
    public static int defaultWorkerCount(int cpus, int slots, int devices) { return DirectTwistedBraceletGenerator.defaultWorkerCount(cpus, slots, devices); }
    public static int configuredWorkerCount() { return DirectTwistedBraceletGenerator.configuredWorkerCount(); }
    public static void generatePrimitiveRepresentatives(int[] p, boolean[] o, Consumer<PrimitiveCyclicTargetPair> out) {
        DirectTwistedBraceletGenerator.generatePrimitiveRepresentativesConcurrently(p,o,()->{},pair -> { synchronized(out) { out.accept(pair); } });
    }
    public static void generatePrimitiveRepresentatives(int[] p, boolean[] o, Runnable cancel, Consumer<PrimitiveCyclicTargetPair> out) {
        DirectTwistedBraceletGenerator.generatePrimitiveRepresentativesConcurrently(p,o,cancel,pair -> { synchronized(out) { out.accept(pair); } });
    }
    public static void generatePrimitiveRepresentativesConcurrently(int[] p, boolean[] o, Runnable cancel, Consumer<PrimitiveCyclicTargetPair> out) {
        DirectTwistedBraceletGenerator.generatePrimitiveRepresentativesConcurrently(p,o,cancel,pair -> { synchronized(out) { out.accept(pair); } });
    }
    public static void generateRepresentatives(int[] p, boolean[] o, Consumer<CyclicTargetPair> out) { generateRepresentatives(p,o,()->{},out); }
    public static void generateRepresentatives(int[] p, boolean[] o, Runnable cancel, Consumer<CyclicTargetPair> out) {
        DirectTwistedBraceletGenerator.generatePrimitiveRepresentativesConcurrently(p,o,cancel, pair -> {
            synchronized(out) { out.accept(LegacyPairs.toLegacy(pair).canonicalRepresentative()); }
        });
    }
    public static void generateRepresentativesConcurrently(int[] p, boolean[] o, Runnable cancel, Consumer<CyclicTargetPair> out) { generateRepresentatives(p,o,cancel,out); }
    public static long countRepresentatives(int[] p, boolean[] o) {
        var count=new LongAdder();
        DirectTwistedBraceletGenerator.generatePrimitiveRepresentativesConcurrently(p,o,()->{},pair -> count.increment());
        return count.sum();
    }
    public static long countRepresentativesConcurrently(int[] p, boolean[] o) { return countRepresentatives(p,o); }
    public static long countRepresentativesByBurnside(int[] p, boolean[] o) { return DirectTwistedBraceletGenerator.countRepresentativesByBurnside(p,o); }
    public static void generateWords(int[] p, boolean[] o, Consumer<int[]> out) { RawWordReferenceGenerator.generateWords(p,o,out); }

    public static java.util.List<RawWordReferenceGenerator.GenerationWork> planWork(int[] p,boolean[] o,int target) { return RawWordReferenceGenerator.planWork(p,o,target); }
    public static void generatePrimitiveWork(int[] p,boolean[] o,RawWordReferenceGenerator.GenerationWork work,Runnable cancel,Consumer<PrimitiveCyclicTargetPair> out) { RawWordReferenceGenerator.generatePrimitiveWork(p,o,work,cancel,out); }
    public static void generateWork(int[] p,boolean[] o,RawWordReferenceGenerator.GenerationWork work,Runnable cancel,Consumer<CyclicTargetPair> out) { RawWordReferenceGenerator.generateWork(p,o,work,cancel,out); }
}
