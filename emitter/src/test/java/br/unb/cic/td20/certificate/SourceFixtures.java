package br.unb.cic.td20.certificate;
import java.util.*;
import br.unb.cic.td20.model.*;
import br.unb.cic.td20.compat.*;
public final class SourceFixtures {
    private SourceFixtures() {}
    public static Optional<List<br.unb.cic.td20.permutation.Cycle>> find(ReadOnlyWitnessSource source,CyclicTargetPair pair,int budget) { return source.findPrimitive(LegacyPairs.fromLegacy(pair),budget).map(r->LegacyCertificates.toLegacy(r).moves()); }
    public static List<Optional<PrimitiveCertificate>> findPrimitives(ReadOnlyWitnessSource source,List<PrimitiveCyclicTargetPair> pairs,int budget) { return pairs.stream().map(p->source.findPrimitive(p,budget)).toList(); }
}
