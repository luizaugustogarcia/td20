package br.unb.cic.td20.certificate;

import br.unb.cic.td20.model.PrimitiveCyclicTargetPair;
import lombok.val;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Compact on-disk encoding for normalized certificate pairs and witnesses.
 */
public final class CertificateCodec {

    private static final int SYMBOL_BITS = 5;
    private static final int SYMBOL_LIMIT = 1 << SYMBOL_BITS;
    private static final int TRIPLE_BITS = 3 * SYMBOL_BITS;
    private static final int RANK_STRIDE = SYMBOL_LIMIT + 1;
    private static final ThreadLocal<CanonicalKeyScratch> CANONICAL_KEY_SCRATCH = ThreadLocal.withInitial(CanonicalKeyScratch::new);

    private static final class CanonicalKeyScratch {

        final int[] sizes = new int[RANK_STRIDE];
        final int[] first = new int[RANK_STRIDE];
        final int[] last = new int[RANK_STRIDE];
        final int[] rankPositions = new int[RANK_STRIDE * RANK_STRIDE];
        final int[] images = new int[SYMBOL_LIMIT];
    }

    private static final PrimitiveCertificate.Kind[] PRIMITIVE_KINDS = PrimitiveCertificate.Kind.values();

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
        return PrimitiveCyclicTargetPair.fromNormalizedImages(decodeKeyOmega(encoded, domainSize), false);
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

    public static boolean matchesNormalizedPair(final byte[] key, final PrimitiveCyclicTargetPair pair) {
        final int n = pair.size();
        requirePayload(key, (long) SYMBOL_BITS * n, "key");
        for (int x = 0; x < n; x++) {
            if (pair.currentCycleSymbolAt(x) != x || readSymbol(key, x * SYMBOL_BITS) != pair.algebraicImage(x)) {
                return false;
            }
        }

        return true;
    }

    private CertificateCodec() {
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
        for (var bit = 0; bit < SYMBOL_BITS; bit++) {
            final int valueBit = (symbol >>> (SYMBOL_BITS - 1 - bit)) & 1;
            final int outputBit = bitOffset + bit;
            encoded[outputBit / Byte.SIZE] |= (byte) (valueBit << (Byte.SIZE - 1 - outputBit % Byte.SIZE));
        }

        return bitOffset + SYMBOL_BITS;
    }

    private static int readSymbol(final byte[] encoded, final int bitOffset) {
        var symbol = 0;
        for (var bit = 0; bit < SYMBOL_BITS; bit++) {
            final int inputBit = bitOffset + bit;
            symbol = (symbol << 1) | ((Byte.toUnsignedInt(encoded[inputBit / Byte.SIZE]) >>> (Byte.SIZE - 1 - inputBit % Byte.SIZE)) & 1);
        }

        return symbol;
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
