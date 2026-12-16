package br.unb.cic.td20.certificate;

import br.unb.cic.td20.compat.LegacyCertificates;
import br.unb.cic.td20.compat.LegacyPairs;
import br.unb.cic.td20.model.PrimitiveCyclicTargetPair;
import br.unb.cic.td20.permutation.Cycle;
import lombok.val;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class PrimitiveCertificateTest {

    @Test
    void keysMatchLegacyBytesAcrossAllActiveDomains() {
        val random = new Random(429701);
        for (int n = 1; n <= 21; n++) {
            for (int sample = 0; sample < 3; sample++) {
                final int[] target = IntStream.range(0, n).toArray();
                for (int i = n - 1; i > 0; i--) {
                    final int j = random.nextInt(i + 1), old = target[i];
                    target[i] = target[j];
                    target[j] = old;
                }

                val omega = new int[n];
                for (int i = 0; i < n; i++) {
                    omega[(target[i] + 1) % n] = target[(i + 1) % n];
                }

                val pair = br.unb.cic.td20.model.PairFixtures.of(omega, IntStream.range(0, n).toArray());
                val legacy = LegacyPairs.toLegacy(pair);
                final byte[] key = br.unb.cic.td20.certificate.ReferenceCertificateCodec.keyFor(pair);
                assertArrayEquals(br.unb.cic.td20.certificate.ReferenceCertificateCodec.keyFor(legacy), key);
                assertArrayEquals(omega, br.unb.cic.td20.certificate.ReferenceCertificateCodec.primitivePairForKey(key, n).algebraicImages());
                assertEquals(pair, br.unb.cic.td20.certificate.ReferenceCertificateCodec.primitivePairForKey(key));
                assertEquals(legacy.extendedToricClassKey(), br.unb.cic.td20.certificate.ReferenceCertificateCodec.pairForKey(key, n).extendedToricClassKey());
            }
        }
    }

    @Test
    void replaysProductionLengthStatesAndRejectsMalformedOrUnorderedMoves() {
        for (final int n : new int[] { 16, 18, 20, 21, 3 }) {
            final int[] omega = IntStream.range(0, n).toArray();
            omega[0] = 1;
            omega[1] = 2;
            omega[2] = 0;

            val pair = br.unb.cic.td20.model.PairFixtures.of(omega, IntStream.range(0, n).toArray());
            val complete = PrimitiveCertificate.complete(new int[] { pack(0, 1, 2) });
            assertEquals(1, br.unb.cic.td20.certificate.ReferenceCertificateValidator.requiredBudget(pair, complete));
            assertEquals(1, br.unb.cic.td20.certificate.ReferenceCertificateValidator.requiredBudget(pair, PrimitiveCertificate.closure(new int[0])));
            assertArrayEquals(omega, pair.algebraicImages());
            assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.certificate.ReferenceCertificateValidator.validatedRequiredBudget(pair, complete, 0));
            assertThrows(IllegalArgumentException.class,
                    () -> br.unb.cic.td20.certificate.ReferenceCertificateValidator.requiredBudget(pair,
                            PrimitiveCertificate.complete(new int[0])));
            assertThrows(IllegalArgumentException.class,
                    () -> br.unb.cic.td20.certificate.ReferenceCertificateValidator.requiredBudget(pair,
                            PrimitiveCertificate.closure(new int[] { pack(0, 2, 1) })));
            assertThrows(IllegalArgumentException.class,
                    () -> br.unb.cic.td20.certificate.ReferenceCertificateValidator.requiredBudget(pair,
                            PrimitiveCertificate.closure(new int[] { pack(0, 1, 2), pack(0, 1, 2) })));
            assertThrows(IllegalArgumentException.class,
                    () -> br.unb.cic.td20.certificate.ReferenceCertificateValidator.requiredBudget(pair,
                            PrimitiveCertificate.closure(new int[] { pack(0, 1, 31) })));
        }

        assertThrows(IllegalArgumentException.class, () -> PrimitiveCertificate.complete(new int[] { pack(0, 1, 1) }));
        assertThrows(IllegalArgumentException.class, () -> PrimitiveCertificate.complete(new int[] { 1 << 15 }));
        assertThrows(IllegalArgumentException.class, () -> PrimitiveCertificate.complete(new int[12]));
    }

    @Test
    void rejectsMalformedResultsAndKeysWithoutDroppingData() {
        for (final byte[] encoded : List.of(new byte[0],
                new byte[] { 2, 0 },
                new byte[] { 1, 12 },
                new byte[] { 0, 1 },
                new byte[] { 1, 0, 0 },
                new byte[] { 0, 1, 0, 0x45 },
                new byte[] { 0, 1, 0, 0 })) {
            assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.certificate.ReferenceCertificateCodec.decodePrimitiveResult(encoded));
        }

        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.certificate.ReferenceCertificateCodec.decodePrimitiveValue(new byte[23]));

        val pair = br.unb.cic.td20.model.PairFixtures.of(new int[] { 1, 2, 0 }, new int[] { 0, 1, 2 });
        final byte[] key = br.unb.cic.td20.certificate.ReferenceCertificateCodec.keyFor(pair);
        key[key.length - 1] |= 1;
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.certificate.ReferenceCertificateCodec.primitivePairForKey(key, 3));
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.certificate.ReferenceCertificateCodec.primitivePairForKey(new byte[14]));

        val rotated = br.unb.cic.td20.model.PairFixtures.of(new int[] { 1, 2, 0 }, new int[] { 1, 2, 0 });
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.certificate.ReferenceCertificateCodec.keyFor(rotated));
    }

    @Test
    void arbitraryMultiMoveWitnessesAndPrefixesMatchTheLegacyCheckerReplay() {
        IntStream.rangeClosed(3, 21).parallel().forEach(n -> {
            val random = new Random(9327 + n);
            for (int sample = 0; sample < 8; sample++) {
                final int[] initial = IntStream.range(0, n).toArray();
                for (int i = n - 1; i > 0; i--) {
                    final int j = random.nextInt(i + 1), t = initial[i];
                    initial[i] = initial[j];
                    initial[j] = t;
                }

                Cycle current = Cycle.of(initial.clone());
                val moves = new ArrayList<Cycle>();
                for (int step = 0; step < 11; step++) {
                    final int[] positions = random.ints(0, n).distinct().limit(3).sorted().toArray();
                    final Cycle move = Cycle.of(current.get(positions[0]), current.get(positions[1]), current.get(positions[2]));
                    moves.add(move);
                    current = br.unb.cic.td20.search.CyclicOrderOperations.applyTransposition(current, move);
                }

                val images = new int[n];
                for (int i = 0; i < n; i++) {
                    images[initial[(i + 1) % n]] = current.image(initial[i]);
                }

                final PrimitiveCyclicTargetPair source = br.unb.cic.td20.model.PairFixtures.of(images, initial);
                val legacy = LegacyPairs.toLegacy(source);
                for (int count = 0; count <= 11; count++) {
                    val prefix = SortingCertificate.closure(moves.subList(0, count));
                    assertEquals(br.unb.cic.td20.certificate.ReferenceCertificateValidator.requiredBudget(legacy, prefix),
                            br.unb.cic.td20.certificate.ReferenceCertificateValidator.requiredBudget(source, LegacyCertificates.fromLegacy(prefix)));
                }

                val complete = SortingCertificate.complete(moves);
                assertEquals(11, br.unb.cic.td20.certificate.ReferenceCertificateValidator.requiredBudget(source, LegacyCertificates.fromLegacy(complete)));
                assertEquals(br.unb.cic.td20.certificate.ReferenceCertificateValidator.requiredBudget(legacy, complete),
                        br.unb.cic.td20.certificate.ReferenceCertificateValidator.requiredBudget(source, LegacyCertificates.fromLegacy(complete)));
                assertArrayEquals(images, source.algebraicImages());
                assertArrayEquals(initial, source.currentCycleSymbols());
            }
        });
    }

    private static int pack(final int a, final int b, final int c) {
        return a | b << 5 | c << 10;
    }

    private static void writeBits(final byte[] bytes, final int offset, final int symbol) {
        for (int i = 0; i < 5; i++) {
            if (((symbol >>> (4 - i)) & 1) != 0) {
                final int bit = offset + i;
                bytes[bit >>> 3] |= (byte) (1 << (7 - (bit & 7)));
            }
        }
    }
}
