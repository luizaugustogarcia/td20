package br.unb.cic.td20.reduction;

/**
 * Established transposition-diameter upper bounds, indexed by cyclic-target domain size.
 */
public final class KnownDiameters {

    public static final int ROOT_SYMBOLS = 21;
    public static final int ROOT_ALLOWANCE = 11;
    /**
     * TD(16)=9 and TD(18)=10 are established using this computational methodology.
     */
    private static final int[] TD = { 0, 0, 1, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 8, 8, 9, 9, 10, 10, 11 };

    private KnownDiameters() {
    }

    /**
     * Returns an established upper bound for TD(N-1), or Integer.MAX_VALUE when none is assumed.
     */
    public static int knownDiameter(final int cyclicDomain) {
        if (cyclicDomain < 0) {
            throw new IllegalArgumentException("The cyclic domain cannot be negative");
        }
        if (cyclicDomain <= 1) {
            return 0;
        }

        return cyclicDomain < ROOT_SYMBOLS ? TD[cyclicDomain - 1] : Integer.MAX_VALUE;
    }

}
