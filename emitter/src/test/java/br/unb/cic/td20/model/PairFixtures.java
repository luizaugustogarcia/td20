package br.unb.cic.td20.model;

import java.lang.reflect.InvocationTargetException;
import java.util.Objects;

/** Constructs arbitrary coordinate frames for the independent proof oracles. */
public final class PairFixtures {
    private PairFixtures() {}
    public static PrimitiveCyclicTargetPair of(int[] omega, int[] beta) {
        Objects.requireNonNull(omega);
        Objects.requireNonNull(beta);
        if (omega.length != beta.length) throw new IllegalArgumentException("Pair domains disagree");
        try {
            var create = PrimitiveCyclicTargetPair.class.getDeclaredMethod("create", byte[].class, byte[].class, boolean.class);
            create.setAccessible(true);
            return (PrimitiveCyclicTargetPair) create.invoke(null, bytes(omega), bytes(beta), false);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException error) throw error;
            throw new AssertionError(e.getCause());
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private static byte[] bytes(int[] input) {
        var result = new byte[input.length];
        for (int i=0;i<input.length;i++) {
            if (input[i]<0 || input[i]>255) throw new IllegalArgumentException("Symbol outside byte domain");
            result[i]=(byte)input[i];
        }
        return result;
    }

    public static boolean isCanonical(PrimitiveCyclicTargetPair pair) {
        return java.util.Arrays.equals(pair.normalizedKey(), pair.canonicalKey());
    }
    public static PrimitiveCyclicTargetPair ofCanonicalNormalized(int[] omega, int[] rho) {
        var pair=PrimitiveCyclicTargetPair.fromNormalizedImages(bytes(omega),true);
        if(rho.length!=pair.size()) throw new IllegalArgumentException("Target domain disagrees");
        int seen=0;
        for(int i=0;i<rho.length;i++) {
            int symbol=rho[i],next=rho[(i+1)%rho.length];
            if(symbol<0 || symbol>=rho.length || next<0 || next>=rho.length || (seen & (1<<symbol))!=0 || pair.algebraicImage((symbol+1)%rho.length)!=next) throw new IllegalArgumentException("Known target disagrees");
            seen |= 1<<symbol;
        }
        return pair;
    }

    public static int[] targetCycleSymbols(PrimitiveCyclicTargetPair p) { return java.util.stream.IntStream.range(0,p.size()).map(p::targetCycleSymbolAt).toArray(); }
    public static PrimitiveCyclicTargetPair withEndpointsInterchanged(PrimitiveCyclicTargetPair p) {
        var inverse=new int[p.size()];for(int i=0;i<p.size();i++)inverse[p.algebraicImage(i)]=i;
        return of(inverse,targetCycleSymbols(p));
    }
    public static int threeNorm(PrimitiveCyclicTargetPair p) { return br.unb.cic.td20.compat.LegacyPairs.toLegacy(p).getThreeNorm(); }
}
