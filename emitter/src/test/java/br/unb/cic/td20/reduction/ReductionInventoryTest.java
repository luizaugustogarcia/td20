package br.unb.cic.td20.reduction;

import br.unb.cic.td20.reduction.IntegerPartitions;
import lombok.val;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ReductionInventoryTest {

    @Test
    void bundledRootCountsMatchTheCompleteCensus() throws Exception {
        val roots = ReductionInventory.read();
        val partitions = IntegerPartitions.generateAdmissibleCycleTypes(ThreeTranspositionReductionRule.ROOT_SYMBOLS);
        assertEquals(83, roots.size());
        for (int i = 0; i < roots.size(); i++) {
            val row = roots.get(i);
            assertEquals(i + 1, row.number());
            assertArrayEquals(partitions.get(i), row.partition());
            assertEquals(0, row.unoriented());
            assertEquals(switch (row.number()) {
                case 10, 19, 32 -> 1;
                case 48 -> 5;
                default -> 0;
            }, row.oriented());
            assertEquals(row.number() == 10 || row.number() == 32 ? 1 : 0, row.supportCleared());
        }
        assertEquals(6, roots.stream().mapToLong(ReductionInventory.Root::directClasses).sum());
    }

    @Test
    void incompleteOrAlteredRootInventoryIsRejected() throws Exception {
        final String inventory;
        try (val input = getClass().getResourceAsStream("/inventory/roots.tsv")) {
            assertNotNull(input);
            inventory = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        final String first = "1\t21\t0\t0\t0\n";
        final String last = "83\t3,3,3,2,2,2,2,2,2\t0\t0\t0\n";
        for (val invalid : List.of(
                inventory.replace("# route=td20-eriksson-three-v1", "# route=another-route"),
                inventory.replace("unoriented\toriented", "oriented\tunoriented"),
                inventory.replace(first, first + first),
                inventory.replace(first, "1\t20\t0\t0\t0\n"),
                inventory.replace(first, "1\t21\t-1\t0\t0\n"),
                inventory.replace(last, ""),
                inventory + last)) {
            assertThrows(IllegalArgumentException.class,
                    () -> ReductionInventory.read(new BufferedReader(new StringReader(invalid))));
        }
    }

    @Test
    void rootCycleTypesHaveTheirCompleteConfiguredScope() {
        val roots = IntegerPartitions.generateAdmissibleCycleTypes(ThreeTranspositionReductionRule.ROOT_SYMBOLS);
        assertEquals(83, roots.size());
        assertEquals(ThreeTranspositionReductionRule.ROOT_PARTITIONS, roots.size());
        for (val partition : roots) {
            assertEquals(ThreeTranspositionReductionRule.ROOT_SYMBOLS, Arrays.stream(partition).sum());
        }
    }

    @Test
    void pendingCountsCannotDischargeAnObligation() {
        val row = new ReductionInventory.Root(1, new int[] { 21 }, -1, -1, -1);
        assertFalse(row.countsComplete());
        assertThrows(IllegalStateException.class, row::requireCompleteCounts);
        assertThrows(IllegalStateException.class, row::directClasses);
    }

    @Test
    void reducedPairTypesHaveTheirCompleteConfiguredScope() {
        val reducedPairs = ReductionInventory.reducedPairs();
        assertEquals(ThreeTranspositionReductionRule.REDUCED_TYPES, reducedPairs.size());
        for (val endpoint : reducedPairs) {
            assertEquals(ThreeTranspositionReductionRule.REDUCED_SYMBOLS, Arrays.stream(endpoint.partition()).sum());
            assertTrue(Arrays.stream(endpoint.partition()).allMatch(k -> k >= 2));
            for (int i = 0; i < endpoint.partition().length; i++) {
                if (endpoint.partition()[i] == 2) {
                    assertFalse(endpoint.orientedByPart()[i]);
                }
            }
        }
    }
}
