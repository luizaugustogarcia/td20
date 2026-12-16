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
    void everyMovePackingBoundaryMatchesLegacyAndIndependentBitOracle() {
        for (int count = 0; count <= 11; count++) {
            val moves = new ArrayList<Cycle>();
            for (int i = 0; i < count; i++) {
                moves.add(Cycle.of((3 * i) % 32, (3 * i + 1) % 32, (3 * i + 2) % 32));
            }
            for (val kind : SortingCertificate.Kind.values()) {
                val legacy = new SortingCertificate(kind, moves);
                val primitive = LegacyCertificates.fromLegacy(legacy);
                final byte[] encoded = br.unb.cic.td20.certificate.ReferenceCertificateCodec.resultFor(primitive);
                assertArrayEquals(br.unb.cic.td20.certificate.ReferenceCertificateCodec.resultFor(legacy), encoded);

                val expected = new byte[2 + (15 * count + 7) / 8];
                expected[0] = (byte) kind.ordinal();
                expected[1] = (byte) count;
                for (int i = 0; i < count; i++) {
                    for (int j = 0; j < 3; j++) {
                        writeBits(expected, 16 + 15 * i + 5 * j, moves.get(i).get(j));
                    }
                }

                assertArrayEquals(expected, encoded);
                assertEquals(primitive, br.unb.cic.td20.certificate.ReferenceCertificateCodec.decodePrimitiveResult(encoded));
                assertEquals(legacy, LegacyCertificates.toLegacy(primitive));
                if (count > 0) {
                    assertArrayEquals(br.unb.cic.td20.certificate.ReferenceCertificateCodec.valueFor(moves), br.unb.cic.td20.certificate.ReferenceCertificateCodec.valueFor(primitive));
                    assertEquals(PrimitiveCertificate.complete(java.util.stream.IntStream.range(0,primitive.moveCount()).map(primitive::moveAt).toArray()),
                            br.unb.cic.td20.certificate.ReferenceCertificateCodec.decodePrimitiveValue(br.unb.cic.td20.certificate.ReferenceCertificateCodec.valueFor(primitive)));
                }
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
            assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(pair, complete, 0));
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
    void packedCertificateOwnsItsMoves() {
        final int[] source = { pack(0, 1, 2) };
        val certificate = PrimitiveCertificate.complete(source);
        source[0] = pack(0, 2, 1);

        final int[] exposed = java.util.stream.IntStream.range(0,certificate.moveCount()).map(certificate::moveAt).toArray();
        exposed[0] = pack(0, 2, 1);
        assertEquals(pack(0, 1, 2), certificate.moveAt(0));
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
