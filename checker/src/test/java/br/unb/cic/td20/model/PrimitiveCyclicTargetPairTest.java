package br.unb.cic.td20.model;

import br.unb.cic.td20.certificate.CertificateCodec;
import br.unb.cic.td20.compat.LegacyPairs;
import lombok.val;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class PrimitiveCyclicTargetPairTest {

    @Test
    void equalityIgnoresCyclicAnchorWhileAccessorsPreserveIt() {
        final int[] omega = { 1, 2, 3, 4, 0 };
        val first = br.unb.cic.td20.model.PairFixtures.of(omega, new int[] { 0, 1, 2, 3, 4 });
        val rotated = br.unb.cic.td20.model.PairFixtures.of(omega, new int[] { 3, 4, 0, 1, 2 });
        assertEquals(first, rotated);
        assertEquals(first.hashCode(), rotated.hashCode());
        assertEquals(3, rotated.currentCycleSymbolAt(0));
        assertThrows(IllegalArgumentException.class, rotated::normalizedKey);
    }

    @Test
    void rejectsInvalidPairsAndMalformedPersistedKeys() {
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.model.PairFixtures.of(new int[] { 2, 0, 1 }, new int[] { 0, 1, 2 }));
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.model.PairFixtures.of(new int[] { 0, 0 }, new int[] { 0, 1 }));
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.model.PairFixtures.of(new int[] { 0, 1 }, new int[] { 0, 0 }));
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.model.PairFixtures.of(new int[22], new int[22]));
        assertThrows(IllegalArgumentException.class, () -> PrimitiveCyclicTargetPair.fromCanonicalKey(new byte[] { 1 }, 1));
        assertThrows(IllegalArgumentException.class,
                () -> br.unb.cic.td20.model.PairFixtures.ofCanonicalNormalized(new int[] { 1, 2, 0 }, new int[] { 0, 1, 2 }));
    }

    @Test
    void legacyConversionRejectsAnUncheckedIncompatibleTarget() {
        val beta = br.unb.cic.td20.permutation.Cycle.of(0, 1, 2);
        val omega = new br.unb.cic.td20.permutation.MulticyclePermutation(br.unb.cic.td20.permutation.Cycle.of(0, 1, 2));
        val unchecked = CyclicTargetPair.ofKnownTargetOwned(omega, beta, br.unb.cic.td20.permutation.Cycle.of(0, 1, 2));
        assertThrows(IllegalArgumentException.class, () -> LegacyPairs.fromLegacy(unchecked));
    }

    private static int[] shuffled(final int n, final Random random) {
        final int[] result = IntStream.range(0, n).toArray();
        for (int i = n - 1; i > 0; i--) {
            final int j = random.nextInt(i + 1), temporary = result[i];
            result[i] = result[j];
            result[j] = temporary;
        }

        return result;
    }
}
