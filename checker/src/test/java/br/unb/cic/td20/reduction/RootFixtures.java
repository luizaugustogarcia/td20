package br.unb.cic.td20.reduction;
import br.unb.cic.td20.model.*;
import br.unb.cic.td20.compat.LegacyPairs;
import java.util.function.Consumer;
import java.util.concurrent.atomic.LongAdder;

/** Test-only object views of roots emitted by the production implementation. */
public final class RootFixtures {
    private RootFixtures() {}
    public static RetainedRootGenerator.Counts generatePrimitive(int[] p,int workers,Runnable cancel,Consumer<PrimitiveCyclicTargetPair> out) throws Exception { return RetainedRootGenerator.generatePrimitive(p,workers,cancel,out,new RetainedRootGenerator.Progress()); }
    public static RetainedRootGenerator.Counts generate(int[] p,int workers,Runnable cancel,Consumer<CyclicTargetPair> out) throws Exception {
        return generatePrimitive(p,workers,cancel,pair -> out.accept(LegacyPairs.toLegacy(pair).canonicalRepresentative()));
    }
    public static RetainedRootGenerator.Counts count(int[] p,int workers,LongAdder progress) throws Exception { return generatePrimitive(p,workers,()->{},pair ->{}); }
    public static long direct(RetainedRootGenerator.Counts counts) { return counts.unoriented()+counts.oriented()-counts.supportCleared(); }
}
