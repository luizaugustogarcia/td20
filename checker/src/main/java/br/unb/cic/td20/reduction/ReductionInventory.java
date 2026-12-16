package br.unb.cic.td20.reduction;

import br.unb.cic.td20.reduction.AnnotatedCycleTypes;
import br.unb.cic.td20.reduction.IntegerPartitions;
import lombok.val;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Strict active-route inventory. Every required row must be present and valid.
 */
public final class ReductionInventory {

    private ReductionInventory() {
    }

    public record Root(int number, int[] partition, long unoriented, long oriented, long supportCleared) {

        public Root {
            partition = partition.clone();

            final boolean pending = unoriented == -1 && oriented == -1 && supportCleared == -1;
            if (number < 1 || !pending && (unoriented < 0 || oriented < 0 || supportCleared < 0 || supportCleared > oriented)) {
                throw new IllegalArgumentException("Invalid Eriksson root counts");
            }
        }

        @Override
        public int[] partition() {
            return partition.clone();
        }

        public boolean countsComplete() {
            return unoriented >= 0;
        }

        public void requireCompleteCounts() {
            if (!countsComplete()) {
                throw new IllegalStateException("Pending Eriksson count at partition " + number);
            }
        }

        public long directClasses() {
            requireCompleteCounts();
            return Math.subtractExact(Math.addExact(unoriented, oriented), supportCleared);
        }
    }

    public record ReducedPairType(int number, int[] partition, boolean[] orientedByPart) {

        public ReducedPairType {
            partition = partition.clone();
            orientedByPart = orientedByPart.clone();
        }

        @Override
        public int[] partition() {
            return partition.clone();
        }

        @Override
        public boolean[] orientedByPart() {
            return orientedByPart.clone();
        }

        public boolean isSettledByElementaryBound() {
            if (KnownDiameters.knownDiameter(ThreeTranspositionReductionRule.REDUCED_SYMBOLS) <= ThreeTranspositionReductionRule.REDUCED_ALLOWANCE) {
                return true;
            }
            for (int i = 0; i < partition.length; i++) {
                if (partition[i] == 3 && orientedByPart[i]) {
                    return 1 + KnownDiameters.knownDiameter(ThreeTranspositionReductionRule.REDUCED_SYMBOLS - 3) <= ThreeTranspositionReductionRule.REDUCED_ALLOWANCE;
                }
            }

            return false;
        }
    }

    public static List<Root> read() throws IOException {
        try (val input = ReductionInventory.class.getResourceAsStream("/inventory/roots.tsv")) {
            if (input == null) {
                throw new IOException("Missing bundled root inventory: /inventory/roots.tsv");
            }

            try (val reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
                return read(reader);
            }
        }
    }

    static List<Root> read(final BufferedReader inventory) throws IOException {
        if (!("# route=" + ThreeTranspositionReductionRule.ID).equals(inventory.readLine())
                || !"number\tpartition\tunoriented\toriented\tsupportCleared".equals(inventory.readLine())) {
            throw new IllegalArgumentException("Incompatible bundled root inventory");
        }

        val expected = IntegerPartitions.generateAdmissibleCycleTypes(ThreeTranspositionReductionRule.ROOT_SYMBOLS);
        final List<Root> rows = new ArrayList<>();
        for (String line; (line = inventory.readLine()) != null;) {
            final String[] fields = line.split("\t", -1);
            if (fields.length != 5) {
                throw new IllegalArgumentException("Malformed bundled root row: " + line);
            }

            final int number = Integer.parseInt(fields[0]);
            final int[] part = Arrays.stream(fields[1].split(",", -1)).mapToInt(Integer::parseInt).toArray();
            if (number != rows.size() + 1 || number > expected.size() || !Arrays.equals(part, expected.get(number - 1))) {
                throw new IllegalArgumentException("Missing, duplicate or out-of-order active root row");
            }

            val row = new Root(number,
                    part,
                    Long.parseLong(fields[2]),
                    Long.parseLong(fields[3]),
                    Long.parseLong(fields[4]));
            row.requireCompleteCounts();
            rows.add(row);
        }
        if (rows.size() != ThreeTranspositionReductionRule.ROOT_PARTITIONS || rows.size() != expected.size()) {
            throw new IllegalArgumentException("Incomplete Eriksson root inventory");
        }

        return List.copyOf(rows);
    }

    public static List<ReducedPairType> reducedPairs() {
        final List<ReducedPairType> rows = new ArrayList<>();
        for (final int[] part : IntegerPartitions.generateAdmissibleCycleTypes(ThreeTranspositionReductionRule.REDUCED_SYMBOLS)) {
            for (val annotation : AnnotatedCycleTypes.of(part)) {
                rows.add(new ReducedPairType(rows.size() + 1, part, annotation.oriented()));
            }
        }
        if (rows.size() != ThreeTranspositionReductionRule.REDUCED_TYPES) {
            throw new IllegalStateException("Wrong active endpoint inventory");
        }

        return List.copyOf(rows);
    }
}
