package br.unb.cic.td20.search;

import br.unb.cic.td20.base.GPUSortingSearch;
import br.unb.cic.td20.certificate.WriterFixture;
import br.unb.cic.td20.model.CyclicTargetPair;
import br.unb.cic.td20.permutation.Cycle;
import br.unb.cic.td20.permutation.MulticyclePermutation;
import lombok.val;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "td20.gpuSmoke", matches = "true")
class GpuReconstructionSearchTest {

    @Test
    void realCudaSearchPersistsAReplayedClosureWithoutCpuSorting(@TempDir final Path directory) {
        GPUSortingSearch.init(new int[] { 0 }, 2, 32L * 1024 * 1024);

        val pair = CyclicTargetPair.of(new MulticyclePermutation("(0 1 2)(3 4 5)"), Cycle.of(0, 1, 2, 3, 4, 5)).canonicalRepresentative();
        final String previous = System.getProperty("td20.cpuPrefixDepth");
        System.setProperty("td20.cpuPrefixDepth", "-1");

        try (val writer = new WriterFixture(directory, 60)) {
            WitnessSearch.installWriter(writer.delegate());

            try {
                val result = br.unb.cic.td20.search.WitnessFixtures.searchGpu(pair, 2);
                assertEquals(WitnessSearch.Disposition.DIAMETER_CLOSURE, result.disposition());
                writer.flush();
                assertEquals(result.moves(), writer.find(pair, 2).orElseThrow());
            } finally {
                WitnessSearch.uninstallWriter(writer.delegate());
                WitnessSearch.shutdownGpuStats();
            }
        } finally {
            if (previous == null) {
                System.clearProperty("td20.cpuPrefixDepth");
            } else {
                System.setProperty("td20.cpuPrefixDepth", previous);
            }
        }
    }
}
