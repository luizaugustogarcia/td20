package br.unb.cic.td20.reduction;
import br.unb.cic.td20.model.*;
import br.unb.cic.td20.compat.LegacyPairs;
import java.util.Arrays;
import java.util.function.Consumer;
public final class FinalCoverageFixtures {
    private FinalCoverageFixtures() {}
    public static void forEachResidual(FinalInverseCoverage cover,CyclicTargetPair child,int gain,Consumer<CyclicTargetPair> out) {
        cover.forEachResidual(LegacyPairs.fromLegacy(child),gain,(omega,beta,n)->out.accept(LegacyPairs.toLegacy(PairFixtures.of(Arrays.copyOf(omega,n),Arrays.copyOf(beta,n)))));
    }
    public static void forEachResidual(FinalInverseCoverage cover,PrimitiveCyclicTargetPair child,int gain,Consumer<CyclicTargetPair> out) {
        forEachResidual(cover,LegacyPairs.toLegacy(child),gain,out);
    }
}
