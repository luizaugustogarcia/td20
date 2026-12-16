package br.unb.cic.td20.emission;

import br.unb.cic.td20.reduction.*;
import lombok.val;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.LongAdder;

import static org.junit.jupiter.api.Assertions.*;

class SortingObligationEmissionTest {

    @Test
    void publishedZeroDirectCountSkipsGenerationIncludingSupportClearedRows() throws Exception {
        // A deliberately mismatched positive small-domain count makes any
        // regeneration fail: emitter scheduling must use the published zero.
        for (final long cleared : new long[] { 0, 2 }) {
            val row = new ReductionInventory.Root(1, new int[] { 7 }, 0, cleared, cleared);

            try (val progress = new SortingWitnessEmitter.Progress()) {
                val result = SortingWitnessEmitter.emitRetainedRootPrimitive(row,
                        (pair, budget) -> {
                            fail("A zero-direct partition must not dispatch sorting");
                            return false;
                        },
                        progress);
                assertEquals(0, result.unoriented());
                assertEquals(cleared, result.oriented());
                assertEquals(cleared, result.supportCleared());
                assertEquals(0, result.unresolved());
            }
        }
    }

    @Test
    void queuedRootFailuresAreObservedAfterTheQueueIsDrained() throws Exception {
        final int[] partition = { 7 };
        val counts = br.unb.cic.td20.reduction.RootFixtures.count(partition, 2, new LongAdder());
        assertTrue(br.unb.cic.td20.reduction.RootFixtures.direct(counts) > 0);

        val row = new ReductionInventory.Root(1, partition, counts.unoriented(), counts.oriented(), counts.supportCleared());
        val called = new LongAdder();

        try (val progress = new SortingWitnessEmitter.Progress()) {
            val result = SortingWitnessEmitter.emitRetainedRootPrimitive(row,
                    (pair, budget) -> {
                        assertEquals(ThreeTranspositionReductionRule.ROOT_ALLOWANCE, budget);

                        try {
                            Thread.sleep(20);
                        } catch (final InterruptedException error) {
                            Thread.currentThread().interrupt();
                        }

                        called.increment();

                        return false;
                    },
                    progress);
            assertEquals(br.unb.cic.td20.reduction.RootFixtures.direct(counts), called.sum());
            assertEquals(br.unb.cic.td20.reduction.RootFixtures.direct(counts), result.unresolved());

            val pending = new ReductionInventory.Root(1, partition, -1, -1, -1);
            assertThrows(IllegalStateException.class, () -> SortingWitnessEmitter.emitRetainedRootPrimitive(pending, (p, b) -> true, progress));
        }
    }
}
