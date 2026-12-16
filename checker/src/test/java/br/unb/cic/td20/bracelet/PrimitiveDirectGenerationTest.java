package br.unb.cic.td20.bracelet;

import br.unb.cic.td20.certificate.CertificateCodec;
import br.unb.cic.td20.compat.LegacyPairs;
import br.unb.cic.td20.model.PrimitiveCyclicTargetPair;
import lombok.val;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HexFormat;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;

class PrimitiveDirectGenerationTest {

    @Test
    void primitiveLeavesPreserveLegacyRepresentativesKeysAndTargets() {
        final int[][] partitions = { { 3, 3 }, { 5, 3 }, { 5, 3, 3 }, { 8, 7, 2 } };
        final boolean[][] orientations = { { true, false }, { true, false }, { true, false, false }, { false, false, false } };
        for (int row = 0; row < partitions.length; row++) {
            val expected = new ArrayList<String>();
            br.unb.cic.td20.bracelet.BraceletFixtures.generateRepresentatives(partitions[row],
                    orientations[row],
                    pair -> expected.add(HexFormat.of().formatHex(br.unb.cic.td20.certificate.ReferenceCertificateCodec.keyFor(pair))));

            val actual = new ArrayList<String>();
            br.unb.cic.td20.bracelet.BraceletFixtures.generatePrimitiveRepresentatives(partitions[row],
                    orientations[row],
                    pair -> {
                        assertTrue(br.unb.cic.td20.model.PairFixtures.isCanonical(pair));
                        assertSame(pair, pair.canonicalRepresentative());
                        assertTrue(pair.isFixedPointFree());
                        assertArrayEquals(br.unb.cic.td20.certificate.ReferenceCertificateCodec.keyFor(LegacyPairs.toLegacy(pair)), pair.canonicalKey());
                        for (int i = 0; i < pair.size(); i++) {
                            assertEquals(pair.algebraicImage((pair.targetCycleSymbolAt(i) + 1) % pair.size()), pair.targetCycleSymbolAt((i + 1) % pair.size()));
                        }

                        actual.add(key(pair));
                    });
            expected.sort(String::compareTo);
            actual.sort(String::compareTo);
            assertEquals(expected, actual);
        }
    }

    @Test
    void primitiveConcurrentGenerationCoversExactlyTheSequentialClasses() {
        final int[] partition = { 5, 3, 3 };
        final boolean[] orientation = { true, false, false };
        final Set<String> expected = ConcurrentHashMap.newKeySet();
        br.unb.cic.td20.bracelet.BraceletFixtures.generatePrimitiveRepresentatives(partition, orientation, pair -> assertTrue(expected.add(key(pair))));

        final Set<String> concurrent = ConcurrentHashMap.newKeySet();
        br.unb.cic.td20.bracelet.BraceletFixtures.generatePrimitiveRepresentativesConcurrently(partition, orientation, () -> {
        }, pair -> assertTrue(concurrent.add(key(pair))));
        assertEquals(expected, concurrent);
    }

    private static String key(final PrimitiveCyclicTargetPair pair) {
        return HexFormat.of().formatHex(pair.canonicalKey());
    }
}
