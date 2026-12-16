package br.unb.cic.td20.certificate;

import br.unb.cic.td20.model.CyclicTargetCandidate;
import br.unb.cic.td20.model.CyclicTargetPair;
import br.unb.cic.td20.permutation.Cycle;
import br.unb.cic.td20.permutation.MulticyclePermutation;
import br.unb.cic.td20.verification.DirectStateKey;
import lombok.val;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class CanonicalCertificateKeyTest {

    @Test
    void normalizedPairComparisonChecksActualImagesAndCurrentCycle() {
        val pair = CyclicTargetPair.ofOwned(new MulticyclePermutation(Cycle.of(0, 1, 2)), Cycle.of(0, 1, 2));
        final byte[] key = br.unb.cic.td20.certificate.ReferenceCertificateCodec.canonicalKeyFor(pair);
        val decoded = br.unb.cic.td20.certificate.ReferenceCertificateCodec.pairForKey(key, 3);
        assertFalse(decoded.isKnownCanonicalRepresentative());
        assertTrue(br.unb.cic.td20.certificate.ReferenceCertificateCodec.matchesNormalizedPair(key, decoded));

        val rotated = CyclicTargetPair.ofOwned(new MulticyclePermutation(Cycle.of(0, 1, 2)), Cycle.of(1, 2, 0));
        assertFalse(br.unb.cic.td20.certificate.ReferenceCertificateCodec.matchesNormalizedPair(key, rotated));
        assertArrayEquals(key, br.unb.cic.td20.certificate.ReferenceCertificateCodec.canonicalKeyFor(rotated));

        val identity = CyclicTargetPair.ofOwned(new MulticyclePermutation(), Cycle.of(0, 1, 2));
        assertFalse(br.unb.cic.td20.certificate.ReferenceCertificateCodec.matchesNormalizedPair(key, identity));
        key[key.length - 1] |= 1;
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.certificate.ReferenceCertificateCodec.matchesNormalizedPair(key, decoded));
    }

    @Test
    void concurrentKeysOwnTheirBytesAndThreadLocalScratchCannotLeak() {
        val pair = CyclicTargetPair.ofOwned(new MulticyclePermutation(Cycle.of(0, 1, 2)), Cycle.of(0, 1, 2));
        final byte[] expected = br.unb.cic.td20.certificate.ReferenceCertificateCodec.canonicalKeyFor(pair), retained = expected.clone();
        IntStream.range(0, 512).parallel().forEach(i -> {
            val current = (i & 1) == 0 ? pair : CyclicTargetPair.ofOwned(new MulticyclePermutation(), Cycle.of(0, 1, 2));
            final byte[] result = br.unb.cic.td20.certificate.ReferenceCertificateCodec.canonicalKeyFor(current);
            assertArrayEquals(br.unb.cic.td20.certificate.ReferenceCertificateCodec.keyFor(current.canonicalRepresentative()), result);
            result[0] ^= 1;
        });
        assertArrayEquals(retained, expected);
        assertArrayEquals(expected, br.unb.cic.td20.certificate.ReferenceCertificateCodec.canonicalKeyFor(pair));
    }

    private static MulticyclePermutation permutation(final int[] images, final boolean explicitFixed) {
        val result = new MulticyclePermutation();
        val seen = new boolean[images.length];
        for (int x = 0; x < images.length; x++) {
            if (!seen[x]) {
                val symbols = new int[images.length];
                int at = 0, y = x;
                do {
                    symbols[at++] = y;
                    seen[y] = true;
                    y = images[y];
                } while (y != x);
                if (at > 1 || explicitFixed) {
                    result.add(Cycle.of(Arrays.copyOf(symbols, at)));
                }
            }
        }

        return result;
    }

    private static int[] shuffled(final int n, final Random random) {
        final int[] result = IntStream.range(0, n).toArray();
        for (int i = n - 1; i > 0; i--) {
            swap(result, i, random.nextInt(i + 1));
        }

        return result;
    }

    private static void permutations(final int[] values, final int at, final Consumer<int[]> output) {
        if (at == values.length) {
            output.accept(values);
            return;
        }
        for (int i = at; i < values.length; i++) {
            swap(values, at, i);
            permutations(values, at + 1, output);
            swap(values, at, i);
        }
    }

    private static void swap(final int[] values, final int i, final int j) {
        final int value = values[i];
        values[i] = values[j];
        values[j] = value;
    }
}
