package br.unb.cic.td20.certificate;

import br.unb.cic.td20.model.PrimitiveCyclicTargetPair;
import lombok.val;

import java.util.ArrayList;
import java.util.List;

/**
 * Compact on-disk encoding for normalized certificate pairs and witnesses.
 */
public final class CertificateCodec {

    private static final int SYMBOL_BITS = 5;
    private static final int SYMBOL_LIMIT = 1 << SYMBOL_BITS;
    private static final int TRIPLE_BITS = 3 * SYMBOL_BITS;
    private static final PrimitiveCertificate.Kind[] PRIMITIVE_KINDS = PrimitiveCertificate.Kind.values();

    private CertificateCodec() {
    }

    /**
     * Packs a normalized primitive pair; no permutation or encoding objects are created.
     */
    public static byte[] keyFor(final PrimitiveCyclicTargetPair pair) {
        final int n = pair.size();
        val encoded = new byte[byteLength((long) SYMBOL_BITS * n)];
        for (int symbol = 0; symbol < n; symbol++) {
            if (pair.currentCycleSymbolAt(symbol) != symbol) {
                throw new IllegalArgumentException("Certificate keys require beta=(0,...,N-1)");
            }

            writeSymbol(encoded, symbol * SYMBOL_BITS, pair.algebraicImage(symbol));
        }

        return encoded;
    }

    /**
     * Decodes and validates a persisted normalized pair into compact primitive tables.
     */
    public static PrimitiveCyclicTargetPair primitivePairForKey(final byte[] encoded, final int domainSize) {
        return PrimitiveCyclicTargetPair.fromCanonicalKey(encoded, domainSize);
    }

    /**
     * Reads a raw complete-witness payload without materializing algebraic 3-cycles.
     */
    public static PrimitiveCertificate decodePrimitiveValue(final byte[] encoded) {
        if (encoded == null || encoded.length == 0) {
            throw new IllegalArgumentException("Truncated certificate value");
        }

        final int count = Math.toIntExact((long) encoded.length * Byte.SIZE / TRIPLE_BITS);
        if (count == 0 || count > 11) {
            throw new IllegalArgumentException("Invalid raw certificate move count");
        }

        requirePayload(encoded, (long) count * TRIPLE_BITS, "value");

        return PrimitiveCertificate.ofOwned(PrimitiveCertificate.Kind.COMPLETE, readMoves(encoded, 0, count));
    }

    /**
     * Version-2 kind/count bytes and fifteen-bit triples are byte-for-byte unchanged.
     */
    public static byte[] resultFor(final PrimitiveCertificate result) {
        val encoded = new byte[2 + byteLength((long) TRIPLE_BITS * result.moveCount())];
        encoded[0] = (byte) result.kind().ordinal();
        encoded[1] = (byte) result.moveCount();
        writeMoves(encoded, 2 * Byte.SIZE, result);

        return encoded;
    }

    public static PrimitiveCertificate decodePrimitiveResult(final byte[] encoded) {
        if (encoded == null || encoded.length < 2) {
            throw new IllegalArgumentException("Truncated sorting result");
        }

        final int kind = Byte.toUnsignedInt(encoded[0]), count = Byte.toUnsignedInt(encoded[1]);
        if (kind >= PRIMITIVE_KINDS.length || count > 11) {
            throw new IllegalArgumentException("Unsupported sorting result kind or move count");
        }

        requirePayload(encoded, 2L * Byte.SIZE + (long) TRIPLE_BITS * count, "result");

        return PrimitiveCertificate.ofOwned(PRIMITIVE_KINDS[kind], readMoves(encoded, 2 * Byte.SIZE, count));
    }

    private static void writeMoves(final byte[] encoded, int bitOffset, final PrimitiveCertificate result) {
        for (int i = 0; i < result.moveCount(); i++) {
            final int move = result.moveAt(i);
            bitOffset = writeSymbol(encoded, bitOffset, move & 31);
            bitOffset = writeSymbol(encoded, bitOffset, (move >>> 5) & 31);
            bitOffset = writeSymbol(encoded, bitOffset, (move >>> 10) & 31);
        }
    }

    private static int[] readMoves(final byte[] encoded, int bitOffset, final int count) {
        val moves = new int[count];
        for (int i = 0; i < count; i++) {
            moves[i] = readSymbol(encoded, bitOffset) | (readSymbol(encoded, bitOffset + 5) << 5) | (readSymbol(encoded, bitOffset + 10) << 10);
            bitOffset += TRIPLE_BITS;
        }

        return moves;
    }

    /**
     * Decodes the one-line algebraic permutation stored in a key.
     */
    public static byte[] decodeKeyOmega(final byte[] encoded, final int domainSize) {
        requireDomainSize(domainSize);
        requirePayload(encoded, (long) SYMBOL_BITS * domainSize, "key");

        val oneLine = new byte[domainSize];
        var bitOffset = 0;
        for (var symbol = 0; symbol < domainSize; symbol++) {
            oneLine[symbol] = (byte) readSymbol(encoded, bitOffset);
            bitOffset += SYMBOL_BITS;
        }

        return oneLine;
    }

    private static int writeSymbol(final byte[] encoded, final int bitOffset, final int symbol) {
        requireSymbol(symbol);

        final int index = bitOffset >>> 3, remainder = bitOffset & 7;
        if (remainder <= 3) {
            encoded[index] |= (byte) (symbol << (3 - remainder));
        } else {
            encoded[index] |= (byte) (symbol >>> (remainder - 3));
            encoded[index + 1] |= (byte) (symbol << (11 - remainder));
        }

        return bitOffset + SYMBOL_BITS;
    }

    private static int readSymbol(final byte[] encoded, final int bitOffset) {
        final int index = bitOffset >>> 3, remainder = bitOffset & 7;
        if (remainder <= 3) {
            return (Byte.toUnsignedInt(encoded[index]) >>> (3 - remainder)) & 31;
        }

        return ((Byte.toUnsignedInt(encoded[index]) << (remainder - 3)) | (Byte.toUnsignedInt(encoded[index + 1]) >>> (11 - remainder))) & 31;
    }

    private static void requirePayload(final byte[] encoded, final long payloadBits, final String kind) {
        if (encoded == null || encoded.length != byteLength(payloadBits)) {
            throw new IllegalArgumentException("Malformed certificate " + kind + " length");
        }

        final int paddingBits = (int) ((long) Byte.SIZE * encoded.length - payloadBits);
        if (paddingBits != 0 && (Byte.toUnsignedInt(encoded[encoded.length - 1]) & ((1 << paddingBits) - 1)) != 0) {
            throw new IllegalArgumentException("Nonzero certificate " + kind + " padding");
        }
    }

    private static void requireDomainSize(final int size) {
        if (size <= 0 || size > SYMBOL_LIMIT) {
            throw new IllegalArgumentException("The compact certificate format supports domains of size 1.." + SYMBOL_LIMIT);
        }
    }

    private static void requireSymbol(final int symbol) {
        if (symbol < 0 || symbol >= SYMBOL_LIMIT) {
            throw new IllegalArgumentException("Certificate symbols must lie in 0.." + (SYMBOL_LIMIT - 1) + ": " + symbol);
        }
    }

    private static int byteLength(final long bitLength) {
        return Math.toIntExact((bitLength + Byte.SIZE - 1) / Byte.SIZE);
    }
}
