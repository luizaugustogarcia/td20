package br.unb.cic.td20.base;
import br.unb.cic.td20.permutation.OneLinePermutation;
import java.util.*;

/** Test-only views of the production packed GPU bridge. */
public final class GpuFixture {
    private GpuFixture() {}
    public static GpuFixture instance() { return new GpuFixture(); }
    public GPUSortingSearch.PrimitiveSearchOutcome search(byte[] beta,byte[] omega,int budget,boolean bound) {
        return GPUSortingSearch.getInstance().search(beta,omega,budget,bound,0,budget);
    }
    public Outcome search(byte[] beta,OneLinePermutation omega,int budget,boolean bound) { return search(beta,omega,budget,bound,0,budget); }
    public Outcome search(byte[] beta,OneLinePermutation omega,int budget,boolean bound,long millis,int depth) {
        var result=GPUSortingSearch.getInstance().search(beta,omega.getOneLine(),budget,bound,millis,depth);
        var moves=new ArrayList<int[]>();
        for(int p:result.packedMoves())moves.add(new int[]{p&31,(p>>>5)&31,(p>>>10)&31});
        return new Outcome(result.disposition(),moves);
    }
    public record Outcome(GPUSortingSearch.Disposition disposition,List<int[]> moves) {}
}
