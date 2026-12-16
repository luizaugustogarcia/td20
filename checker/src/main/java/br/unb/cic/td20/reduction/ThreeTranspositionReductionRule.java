package br.unb.cic.td20.reduction;

/**
 * The active two-sided three-move route; checkpoint identity includes its budgets.
 */
public final class ThreeTranspositionReductionRule {

    public static final String ID = "td20-eriksson-three-v1";
    public static final int ROOT_SYMBOLS = KnownDiameters.ROOT_SYMBOLS;
    public static final int ROOT_ALLOWANCE = KnownDiameters.ROOT_ALLOWANCE;
    public static final int ROOT_PARTITIONS = 83;
    public static final int REDUCED_SYMBOLS = ROOT_SYMBOLS - 5;
    public static final int REDUCED_ALLOWANCE = ROOT_ALLOWANCE - 3;
    public static final int REDUCED_TYPES = 143;

    private ThreeTranspositionReductionRule() {
    }
}
