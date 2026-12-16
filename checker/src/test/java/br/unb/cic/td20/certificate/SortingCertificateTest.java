package br.unb.cic.td20.certificate;

import br.unb.cic.td20.model.CyclicTargetPair;
import br.unb.cic.td20.permutation.Cycle;
import br.unb.cic.td20.permutation.MulticyclePermutation;
import lombok.val;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SortingCertificateTest {

    private static CyclicTargetPair pair() {
        return CyclicTargetPair.of(new MulticyclePermutation("(0 2 4 6 1 3 5)"), Cycle.of(0, 1, 2, 3, 4, 5, 6));
    }

    @Test
    void closureReplaysFourMovesWithZeroFixedPointGain() {
        val moves = List.of(Cycle.of(0, 1, 2), Cycle.of(1, 0, 2), Cycle.of(0, 1, 2), Cycle.of(1, 0, 2));
        val record = SortingCertificate.closure(moves);
        assertEquals(8, br.unb.cic.td20.certificate.ReferenceCertificateValidator.requiredBudget(pair(), record));
        br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(pair(), record, 8);
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(pair(), record, 7));
        assertThrows(IllegalArgumentException.class,
                () -> br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(pair(), SortingCertificate.complete(moves), 8));
        assertEquals(record, br.unb.cic.td20.certificate.ReferenceCertificateCodec.decodeResult(br.unb.cic.td20.certificate.ReferenceCertificateCodec.resultFor(record)));
    }

    @Test
    void existingFixedPointsPermitAZeroMoveClosure() {
        val pair = CyclicTargetPair.of(new MulticyclePermutation("(0)(1 2 3)"), Cycle.of(0, 1, 2, 3));
        val record = SortingCertificate.closure(List.of());
        assertEquals(1, br.unb.cic.td20.certificate.ReferenceCertificateValidator.requiredBudget(pair, record));
        assertEquals(record, br.unb.cic.td20.certificate.ReferenceCertificateCodec.decodeResult(new byte[] { 1, 0 }));
        br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(pair, record, 1);
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(pair, record, 0));
    }

    @Test
    void unknownDiameterCannotCertifyTheTwentyOneSymbolDomain() {
        final int[] symbols = java.util.stream.IntStream.range(0, 21).toArray();
        val pair = CyclicTargetPair.of(new MulticyclePermutation(Cycle.of(symbols)), Cycle.of(symbols));
        assertThrows(IllegalArgumentException.class,
                () -> br.unb.cic.td20.certificate.ReferenceCertificateValidator.validate(pair, SortingCertificate.closure(List.of()), 11));
    }

    @Test
    void codecRejectsUnknownKindsCountsTruncationAndPadding() {
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.certificate.ReferenceCertificateCodec.decodeResult(new byte[0]));
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.certificate.ReferenceCertificateCodec.decodeResult(new byte[] { 2, 0 }));
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.certificate.ReferenceCertificateCodec.decodeResult(new byte[] { 1, 11 }));
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.certificate.ReferenceCertificateCodec.decodeResult(new byte[] { 1, 1 }));
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.certificate.ReferenceCertificateCodec.decodeResult(new byte[] { 1, 0, 0 }));

        val encoded = br.unb.cic.td20.certificate.ReferenceCertificateCodec.resultFor(SortingCertificate.closure(List.of(Cycle.of(0, 1, 2))));
        encoded[encoded.length - 1] |= 1;
        assertThrows(IllegalArgumentException.class, () -> br.unb.cic.td20.certificate.ReferenceCertificateCodec.decodeResult(encoded));
    }
}
