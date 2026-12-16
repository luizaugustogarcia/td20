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
    void immutableStatesPreserveTargetsFixedPointsAndKeysAcrossAllDomains() {
        val random = new Random(0x20ba17L);
        for (int n = 1; n <= 21; n++) {
            for (int sample = 0; sample < 5; sample++) {
                final int[] beta = shuffled(n, random), rho = shuffled(n, random), omega = new int[n], target = new int[n];
                for (int i = 0; i < n; i++) {
                    target[rho[i]] = rho[(i + 1) % n];
                }
                for (int i = 0; i < n; i++) {
                    omega[beta[(i + 1) % n]] = target[beta[i]];
                }

                val pair = br.unb.cic.td20.model.PairFixtures.of(omega, beta);
                val legacy = LegacyPairs.toLegacy(pair);
                assertArrayEquals(br.unb.cic.td20.certificate.ReferenceCertificateCodec.keyFor(legacy.canonicalRepresentative()), pair.canonicalKey());
                assertArrayEquals(pair.canonicalKey(), pair.canonicalRepresentative().normalizedKey());
                assertSame(pair.canonicalRepresentative(), pair.canonicalRepresentative().canonicalRepresentative());
                assertEquals(legacy.getAlgebraicPermutation().getThreeNorm(), br.unb.cic.td20.model.PairFixtures.threeNorm(pair));
                for (int x = 0; x < n; x++) {
                    assertEquals(omega[x] == x, (pair.fixedMask() & (1 << x)) != 0);
                }
                for (int i = 0; i < n; i++) {
                    assertEquals(target[pair.targetCycleSymbolAt(i)], pair.targetCycleSymbolAt((i + 1) % n));
                }

                assertEquals(pair, PairFixtures.withEndpointsInterchanged(PairFixtures.withEndpointsInterchanged(pair)));

                final byte[] key = pair.canonicalKey();
                Arrays.fill(key, (byte) 31);
                Arrays.fill(omega, 0);
                Arrays.fill(beta, 0);
                Arrays.fill(pair.algebraicPermutationBytes(), (byte) 0);
                Arrays.fill(pair.currentCycleBytes(), (byte) 0);
                assertArrayEquals(br.unb.cic.td20.certificate.ReferenceCertificateCodec.keyFor(legacy.canonicalRepresentative()), pair.canonicalKey());
            }
        }
    }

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
