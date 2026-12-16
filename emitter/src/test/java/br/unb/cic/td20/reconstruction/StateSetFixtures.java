package br.unb.cic.td20.reconstruction;

import br.unb.cic.td20.model.*;
import br.unb.cic.td20.compat.LegacyPairs;
import java.nio.file.Path;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.*;
import java.util.function.Consumer;

/** Test-only arbitrary producers and object views of the production state store. */
public final class StateSetFixtures {
    private StateSetFixtures() {}
    static Object field(DiskStateSet set,String name) {
        try { var f=DiskStateSet.class.getDeclaredField(name);f.setAccessible(true);return f.get(set); }
        catch(ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    static Object invoke(DiskStateSet set,String name,Object... args) {
        try {
            for(var method:DiskStateSet.class.getDeclaredMethods()) if(method.getName().equals(name) && method.getParameterCount()==args.length) {
                method.setAccessible(true);return method.invoke(set,args);
            }
            throw new NoSuchMethodException(name);
        } catch(InvocationTargetException e) {
            if(e.getCause() instanceof RuntimeException err) throw err;
            if(e.getCause() instanceof Error err) throw err;
            throw new AssertionError(e.getCause());
        } catch(ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    public static DiskStateSet.State state(CyclicTargetPair p,int b) { return new DiskStateSet.State(LegacyPairs.fromLegacy(p),b); }
    public static DiskStateSet.State state(PrimitiveCyclicTargetPair p,int b) { return new DiskStateSet.State(p,b); }
    public static CyclicTargetPair pair(DiskStateSet.State state) { return LegacyPairs.toLegacy(state.primitivePair()); }
    public static void add(DiskStateSet set,CyclicTargetPair p,int b) { set.add(LegacyPairs.fromLegacy(p),b); }
    public static void add(DiskStateSet set,PrimitiveCyclicTargetPair p,int b) { set.add(p,b); }
    public static DiskStateSet openSealed(Path path,long count) { var set=DiskStateSet.openSealedForScan(path,count);set.seal();return set; }
    public static DiskStateSet openForInventory(Path path) { return DiskStateSet.openCompletedForScan(path); }
    public static void forEach(DiskStateSet set,Consumer<DiskStateSet.State> out) { set.forEachConcurrently(1,out); }
    public static void forEachBatch(DiskStateSet set,int size,Consumer<List<DiskStateSet.State>> out) {
        if(size<1)throw new IllegalArgumentException("Positive batch size required");
        var batch=new ArrayList<DiskStateSet.State>(size);
        set.forEachConcurrently(1,state -> { batch.add(state);if(batch.size()==size){out.accept(List.copyOf(batch));batch.clear();} });
        if(!batch.isEmpty())out.accept(List.copyOf(batch));
    }
    @SuppressWarnings("unchecked")
    public static void addGenerated(DiskStateSet set,int budget,Consumer<Consumer<CyclicTargetPair>> generator) {
        if(budget<1 || budget>11)throw new IllegalArgumentException("Budget must be 1..11");
        Objects.requireNonNull(generator);invoke(set,"beginGeneration");
        Object batch=null;
        try {
            var batches=(ConcurrentHashMap<Long,Object>)field(set,"producerBatches");
            batch=batches.computeIfAbsent(Thread.currentThread().threadId(),id -> {
                try { var type=Class.forName(DiskStateSet.class.getName()+"$ProducerBatch");var ctor=type.getDeclaredConstructor(int.class);ctor.setAccessible(true);return ctor.newInstance((Integer)field(set,"generatedBatchKeys")); }
                catch(ReflectiveOperationException e) { throw new AssertionError(e); }
            });
            var target=batch;
            generator.accept(p -> invoke(set,"appendGenerated",target,DiskStateSet.encode(state(p.canonicalRepresentative(),budget))));
        } catch(RuntimeException|Error failure) {
            ((AtomicReference<Throwable>)field(set,"generationFailure")).compareAndSet(null,failure);throw failure;
        } finally {
            if(batch!=null)invoke(set,"publishGeneratedCount",batch);
            ((AtomicInteger)field(set,"admissions")).decrementAndGet();
        }
    }
}
