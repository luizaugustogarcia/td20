package br.unb.cic.td20.search;
import br.unb.cic.td20.model.*;
import br.unb.cic.td20.certificate.*;
import br.unb.cic.td20.compat.*;
import java.util.*;
import java.lang.reflect.*;

/** Test-only limits and object views around the production CPU workspace. */
public final class CpuPrefixFixtures {
    private CpuPrefixFixtures() {}
    public static long timeoutMillis() { return CpuPrefixSearch.timeoutMillis(); }
    public static Optional<SortingCertificate> search(CyclicTargetPair pair,int budget) { return CpuPrefixSearch.search(LegacyPairs.fromLegacy(pair),budget).map(LegacyCertificates::toLegacy); }
    public static Optional<PrimitiveCertificate> search(PrimitiveCyclicTargetPair pair,int budget) { return CpuPrefixSearch.search(pair,budget); }
    public static Optional<SortingCertificate> searchWithinNanos(CyclicTargetPair p,int b,int depth,long nanos) { return CpuPrefixSearch.searchWithinNanos(LegacyPairs.fromLegacy(p),b,depth,nanos).map(LegacyCertificates::toLegacy); }
    public static Optional<PrimitiveCertificate> searchWithinNanos(PrimitiveCyclicTargetPair p,int b,int depth,long nanos) { return CpuPrefixSearch.searchWithinNanos(p,b,depth,nanos); }
    public static Optional<SortingCertificate> search(CyclicTargetPair p,int b,int d,int triples) { return search(LegacyPairs.fromLegacy(p),b,d,triples).map(LegacyCertificates::toLegacy); }
    @SuppressWarnings("unchecked")
    public static Optional<PrimitiveCertificate> search(PrimitiveCyclicTargetPair p,int b,int d,int triples) {
        try { var m=CpuPrefixSearch.class.getDeclaredMethod("search",PrimitiveCyclicTargetPair.class,int.class,int.class,int.class,long.class);m.setAccessible(true);return (Optional<PrimitiveCertificate>)m.invoke(null,p,b,d,triples,Long.MAX_VALUE); }
        catch(InvocationTargetException e) { if(e.getCause() instanceof RuntimeException err)throw err;throw new AssertionError(e.getCause()); }
        catch(ReflectiveOperationException e) { throw new AssertionError(e); }
    }
}
