package br.unb.cic.td20.emission;

import br.unb.cic.td20.reconstruction.DiskStateSet;
import br.unb.cic.td20.bracelet.DirectTwistedBraceletGenerator;
import br.unb.cic.td20.certificate.WriterFixture;
import br.unb.cic.td20.reduction.ReductionInventory;
import br.unb.cic.td20.reduction.ThreeTranspositionReductionRule;
import br.unb.cic.td20.model.CyclicTargetPair;
import br.unb.cic.td20.permutation.Cycle;
import br.unb.cic.td20.permutation.MulticyclePermutation;
import br.unb.cic.td20.search.WitnessSearch;
import lombok.val;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.LongAdder;

import static org.junit.jupiter.api.Assertions.*;

class SortingWitnessEmitterTest {

    @Test
    void missingEndpointWitnessesPopulateFinalWorkWithoutMarkers(@TempDir final Path directory) {
        final int[] partition = { 3, 2, 2 };
        final long expected = br.unb.cic.td20.bracelet.BraceletFixtures.countRepresentatives(partition, new boolean[3]);
        val reducedPair = new ReductionInventory.ReducedPairType(1, partition, new boolean[3]);

        try (val states = new DiskStateSet(directory.resolve("states"));
            val progress = new SortingWitnessEmitter.Progress()) {
            val work = new SortingWitnessEmitter.ReducedPairWork(reducedPair, expected, reducedPair.isSettledByElementaryBound() ? 0 : expected);
            SortingWitnessEmitter.emitReducedPairPrimitive(work,
                    (pair, budget) -> {
                        assertEquals(ThreeTranspositionReductionRule.REDUCED_ALLOWANCE, budget);
                        return false;
                    },
                    states,
                    progress);
            assertTrue(expected > 0);
            assertEquals(reducedPair.isSettledByElementaryBound() ? 0 : expected, states.seal());
        }
    }

    @Test
    void publishedZeroEndpointSkipsGenerationAndDischarge() {
        // This small type has classes; a deliberately false published zero
        // affects emission scheduling only, leaving checking independent.
        val reducedPair = new ReductionInventory.ReducedPairType(1, new int[] { 3, 2, 2 }, new boolean[3]);
        assertTrue(br.unb.cic.td20.bracelet.BraceletFixtures.countRepresentatives(reducedPair.partition(), reducedPair.orientedByPart()) > 0);

        val work = new SortingWitnessEmitter.ReducedPairWork(reducedPair, 0, 0);

        try (val progress = new SortingWitnessEmitter.Progress()) {
            SortingWitnessEmitter.emitReducedPairPrimitive(work,
                    (pair, budget) -> {
                        fail("Empty endpoint must not dispatch sorting");
                        return false;
                    },
                    null,
                    progress);
        }
    }

    @Test
    void bundledReducedPairCountsMatchTheIndependentFixture() throws Exception {
        // Fixed census data from the companion proof, indexed by reduced type.
        // Columns are realizable classes and obligations after elementary bounds.
        final long[][] counts = {
                { 0L, 0L }, // 1: 14_U,2_U
                { 2_724_377_344L, 2_724_377_344L }, // 2: 14_O,2_U
                { 0L, 0L }, // 3: 13_U,3_U
                { 0L, 0L }, // 4: 13_U,3_O
                { 778_423_808L, 778_423_808L }, // 5: 13_O,3_U
                { 1_197_556_864L, 0L }, // 6: 13_O,3_O
                { 0L, 0L }, // 7: 12_U,4_U
                { 0L, 0L }, // 8: 12_U,4_O
                { 137_230_514L, 137_230_514L }, // 9: 12_O,4_U
                { 1_464_481_898L, 1_464_481_898L }, // 10: 12_O,4_O
                { 0L, 0L }, // 11: 11_U,5_U
                { 0L, 0L }, // 12: 11_U,5_O
                { 14_976_176L, 14_976_176L }, // 13: 11_O,5_U
                { 1_384_025_296L, 1_384_025_296L }, // 14: 11_O,5_O
                { 0L, 0L }, // 15: 10_U,6_U
                { 0L, 0L }, // 16: 10_U,6_O
                { 954_400L, 954_400L }, // 17: 10_O,6_U
                { 1_280_970_096L, 1_280_970_096L }, // 18: 10_O,6_O
                { 0L, 0L }, // 19: 10_U,2_U,2_U,2_U
                { 156_505_314L, 156_505_314L }, // 20: 10_O,2_U,2_U,2_U
                { 0L, 0L }, // 21: 9_U,7_U
                { 0L, 0L }, // 22: 9_U,7_O
                { 30_624L, 30_624L }, // 23: 9_O,7_U
                { 1_221_159_648L, 1_221_159_648L }, // 24: 9_O,7_O
                { 0L, 0L }, // 25: 9_U,3_U,2_U,2_U
                { 0L, 0L }, // 26: 9_U,3_O,2_U,2_U
                { 139_921_988L, 139_921_988L }, // 27: 9_O,3_U,2_U,2_U
                { 210_987_490L, 0L }, // 28: 9_O,3_O,2_U,2_U
                { 1L, 1L }, // 29: 8_U,8_U
                { 379L, 379L }, // 30: 8_U,8_O
                { 600_981_103L, 600_981_103L }, // 31: 8_O,8_O
                { 0L, 0L }, // 32: 8_U,4_U,2_U,2_U
                { 0L, 0L }, // 33: 8_U,4_O,2_U,2_U
                { 26_123_868L, 26_123_868L }, // 34: 8_O,4_U,2_U,2_U
                { 269_409_124L, 269_409_124L }, // 35: 8_O,4_O,2_U,2_U
                { 0L, 0L }, // 36: 8_U,3_U,3_U,2_U
                { 0L, 0L }, // 37: 8_U,3_U,3_O,2_U
                { 0L, 0L }, // 38: 8_U,3_O,3_O,2_U
                { 43_296_998L, 43_296_998L }, // 39: 8_O,3_U,3_U,2_U
                { 123_782_400L, 0L }, // 40: 8_O,3_U,3_O,2_U
                { 98_638_194L, 0L }, // 41: 8_O,3_O,3_O,2_U
                { 240L, 240L }, // 42: 7_U,5_U,2_U,2_U
                { 5_280L, 5_280L }, // 43: 7_U,5_O,2_U,2_U
                { 3_052_152L, 3_052_152L }, // 44: 7_O,5_U,2_U,2_U
                { 267_299_646L, 267_299_646L }, // 45: 7_O,5_O,2_U,2_U
                { 900L, 900L }, // 46: 7_U,4_U,3_U,2_U
                { 900L, 0L }, // 47: 7_U,4_U,3_O,2_U
                { 4_500L, 4_500L }, // 48: 7_U,4_O,3_U,2_U
                { 4_500L, 0L }, // 49: 7_U,4_O,3_O,2_U
                { 16_910_100L, 16_910_100L }, // 50: 7_O,4_U,3_U,2_U
                { 22_504_500L, 0L }, // 51: 7_O,4_U,3_O,2_U
                { 163_455_300L, 163_455_300L }, // 52: 7_O,4_O,3_U,2_U
                { 251_691_300L, 0L }, // 53: 7_O,4_O,3_O,2_U
                { 243L, 243L }, // 54: 7_U,3_U,3_U,3_U
                { 693L, 0L }, // 55: 7_U,3_U,3_U,3_O
                { 693L, 0L }, // 56: 7_U,3_U,3_O,3_O
                { 243L, 0L }, // 57: 7_U,3_O,3_O,3_O
                { 4_657_685L, 4_657_685L }, // 58: 7_O,3_U,3_U,3_U
                { 19_035_905L, 0L }, // 59: 7_O,3_U,3_U,3_O
                { 28_166_747L, 0L }, // 60: 7_O,3_U,3_O,3_O
                { 16_381_551L, 0L }, // 61: 7_O,3_O,3_O,3_O
                { 277L, 277L }, // 62: 6_U,6_U,2_U,2_U
                { 202_571L, 202_571L }, // 63: 6_U,6_O,2_U,2_U
                { 131_203_940L, 131_203_940L }, // 64: 6_O,6_O,2_U,2_U
                { 3_700L, 3_700L }, // 65: 6_U,5_U,3_U,2_U
                { 3_625L, 0L }, // 66: 6_U,5_U,3_O,2_U
                { 151_700L, 151_700L }, // 67: 6_U,5_O,3_U,2_U
                { 164_375L, 0L }, // 68: 6_U,5_O,3_O,2_U
                { 2_094_620L, 2_094_620L }, // 69: 6_O,5_U,3_U,2_U
                { 2_535_695L, 0L }, // 70: 6_O,5_U,3_O,2_U
                { 166_055_740L, 166_055_740L }, // 71: 6_O,5_O,3_U,2_U
                { 253_479_505L, 0L }, // 72: 6_O,5_O,3_O,2_U
                { 2_844L, 2_844L }, // 73: 6_U,4_U,4_U,2_U
                { 34_132L, 34_132L }, // 74: 6_U,4_U,4_O,2_U
                { 111_256L, 111_256L }, // 75: 6_U,4_O,4_O,2_U
                { 1_740_007L, 1_740_007L }, // 76: 6_O,4_U,4_U,2_U
                { 31_112_536L, 31_112_536L }, // 77: 6_O,4_U,4_O,2_U
                { 165_474_915L, 165_474_915L }, // 78: 6_O,4_O,4_O,2_U
                { 4_260L, 4_260L }, // 79: 6_U,4_U,3_U,3_U
                { 8_700L, 0L }, // 80: 6_U,4_U,3_U,3_O
                { 4_710L, 0L }, // 81: 6_U,4_U,3_O,3_O
                { 26_626L, 26_626L }, // 82: 6_U,4_O,3_U,3_U
                { 57_900L, 0L }, // 83: 6_U,4_O,3_U,3_O
                { 32_476L, 0L }, // 84: 6_U,4_O,3_O,3_O
                { 2_868_805L, 2_868_805L }, // 85: 6_O,4_U,3_U,3_U
                { 7_305_180L, 0L }, // 86: 6_O,4_U,3_U,3_O
                { 4_956_119L, 0L }, // 87: 6_O,4_U,3_O,3_O
                { 25_982_773L, 25_982_773L }, // 88: 6_O,4_O,3_U,3_U
                { 75_460_620L, 0L }, // 89: 6_O,4_O,3_U,3_O
                { 61_867_251L, 0L }, // 90: 6_O,4_O,3_O,3_O
                { 2_800L, 2_800L }, // 91: 6_U,2_U,2_U,2_U,2_U,2_U
                { 3_213_616L, 3_213_616L }, // 92: 6_O,2_U,2_U,2_U,2_U,2_U
                { 4_890L, 4_890L }, // 93: 5_U,5_U,4_U,2_U
                { 30_811L, 30_811L }, // 94: 5_U,5_U,4_O,2_U
                { 459_990L, 459_990L }, // 95: 5_U,5_O,4_U,2_U
                { 3_663_006L, 3_663_006L }, // 96: 5_U,5_O,4_O,2_U
                { 16_123_356L, 16_123_356L }, // 97: 5_O,5_O,4_U,2_U
                { 170_398_479L, 170_398_479L }, // 98: 5_O,5_O,4_O,2_U
                { 3_959L, 3_959L }, // 99: 5_U,5_U,3_U,3_U
                { 8_031L, 0L }, // 100: 5_U,5_U,3_U,3_O
                { 4_332L, 0L }, // 101: 5_U,5_U,3_O,3_O
                { 372_456L, 372_456L }, // 102: 5_U,5_O,3_U,3_U
                { 877_591L, 0L }, // 103: 5_U,5_O,3_U,3_O
                { 543_237L, 0L }, // 104: 5_U,5_O,3_O,3_O
                { 13_496_745L, 13_496_745L }, // 105: 5_O,5_O,3_U,3_U
                { 38_757_604L, 0L }, // 106: 5_O,5_O,3_U,3_O
                { 31_801_005L, 0L }, // 107: 5_O,5_O,3_O,3_O
                { 11_908L, 11_908L }, // 108: 5_U,4_U,4_U,3_U
                { 12_801L, 0L }, // 109: 5_U,4_U,4_U,3_O
                { 159_996L, 159_996L }, // 110: 5_U,4_U,4_O,3_U
                { 179_710L, 0L }, // 111: 5_U,4_U,4_O,3_O
                { 604_712L, 604_712L }, // 112: 5_U,4_O,4_O,3_U
                { 739_145L, 0L }, // 113: 5_U,4_O,4_O,3_O
                { 619_800L, 619_800L }, // 114: 5_O,4_U,4_U,3_U
                { 744_199L, 0L }, // 115: 5_O,4_U,4_U,3_O
                { 10_352_352L, 10_352_352L }, // 116: 5_O,4_U,4_O,3_U
                { 13_907_426L, 0L }, // 117: 5_O,4_U,4_O,3_O
                { 51_541_792L, 51_541_792L }, // 118: 5_O,4_O,4_O,3_U
                { 81_523_953L, 0L }, // 119: 5_O,4_O,4_O,3_O
                { 68_352L, 68_352L }, // 120: 5_U,3_U,2_U,2_U,2_U,2_U
                { 84_760L, 0L }, // 121: 5_U,3_O,2_U,2_U,2_U,2_U
                { 5_150_104L, 5_150_104L }, // 122: 5_O,3_U,2_U,2_U,2_U,2_U
                { 7_664_618L, 0L }, // 123: 5_O,3_O,2_U,2_U,2_U,2_U
                { 1_692L, 1_692L }, // 124: 4_U,4_U,4_U,4_U
                { 43_836L, 43_836L }, // 125: 4_U,4_U,4_U,4_O
                { 509_850L, 509_850L }, // 126: 4_U,4_U,4_O,4_O
                { 3_151_589L, 3_151_589L }, // 127: 4_U,4_O,4_O,4_O
                { 8_798_122L, 8_798_122L }, // 128: 4_O,4_O,4_O,4_O
                { 56_027L, 56_027L }, // 129: 4_U,4_U,2_U,2_U,2_U,2_U
                { 989_847L, 989_847L }, // 130: 4_U,4_O,2_U,2_U,2_U,2_U
                { 5_024_966L, 5_024_966L }, // 131: 4_O,4_O,2_U,2_U,2_U,2_U
                { 362_768L, 362_768L }, // 132: 4_U,3_U,3_U,2_U,2_U,2_U
                { 933_660L, 0L }, // 133: 4_U,3_U,3_O,2_U,2_U,2_U
                { 642_761L, 0L }, // 134: 4_U,3_O,3_O,2_U,2_U,2_U
                { 3_241_841L, 3_241_841L }, // 135: 4_O,3_U,3_U,2_U,2_U,2_U
                { 9_303_840L, 0L }, // 136: 4_O,3_U,3_O,2_U,2_U,2_U
                { 7_303_106L, 0L }, // 137: 4_O,3_O,3_O,2_U,2_U,2_U
                { 147_022L, 147_022L }, // 138: 3_U,3_U,3_U,3_U,2_U,2_U
                { 771_205L, 0L }, // 139: 3_U,3_U,3_U,3_O,2_U,2_U
                { 1_616_766L, 0L }, // 140: 3_U,3_U,3_O,3_O,2_U,2_U
                { 1_645_027L, 0L }, // 141: 3_U,3_O,3_O,3_O,2_U,2_U
                { 721_146L, 0L }, // 142: 3_O,3_O,3_O,3_O,2_U,2_U
                { 7_258L, 7_258L }, // 143: 2_U,2_U,2_U,2_U,2_U,2_U,2_U,2_U
        };
        val reducedPairs = ReductionInventory.reducedPairs();
        val bundled = SortingWitnessEmitter.readReducedPairWork();
        assertEquals(143, reducedPairs.size());
        assertEquals(reducedPairs.size(), counts.length);
        assertEquals(reducedPairs.size(), bundled.size());
        long classes = 0, obligations = 0;
        for (int i = 0; i < counts.length; i++) {
            val reducedPair = reducedPairs.get(i);
            assertEquals(i + 1, reducedPair.number());
            val work = bundled.get(i);
            assertEquals(reducedPair.number(), work.reducedPair().number());
            assertArrayEquals(reducedPair.partition(), work.reducedPair().partition());
            assertArrayEquals(reducedPair.orientedByPart(), work.reducedPair().orientedByPart());
            assertEquals(counts[i][0], work.classes());
            assertEquals(counts[i][1], work.requiringDischarge());
            assertEquals(reducedPair.isSettledByElementaryBound() ? 0 : work.classes(), work.requiringDischarge());
            classes += work.classes();
            obligations += work.requiringDischarge();
        }
        assertEquals(14_098_353_328L, classes);
        assertEquals(11_523_939_269L, obligations);
    }

    @Test
    void incompleteOrAlteredEndpointInventoryIsRejected() throws Exception {
        final String inventory;
        try (val input = getClass().getResourceAsStream("/inventory/endpoints.tsv")) {
            assertNotNull(input);
            inventory = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        final String first = "1\t14_U,2_U\t16\t5\t3\t8\t8\t0\t0\n";
        final String last = "143\t2_U,2_U,2_U,2_U,2_U,2_U,2_U,2_U\t16\t5\t3\t8\t8\t7258\t7258\n";
        for (val invalid : List.of(
                inventory.replace("# route=td20-eriksson-three-v1", "# route=another-route"),
                inventory.replace("classes\trequiringDischarge", "requiringDischarge\tclasses"),
                inventory.replace(first, first + first),
                inventory.replace(first, first.replace("14_U", "14_O")),
                inventory.replace(first, first.replace("\t16\t", "\t15\t")),
                inventory.replace(first, first.replace("\t8\t8\t", "\t9\t8\t")),
                inventory.replace(first, first.replace("\t0\t0\n", "\t-1\t0\n")),
                inventory.replace(last, ""),
                inventory + last)) {
            assertThrows(IllegalArgumentException.class,
                    () -> SortingWitnessEmitter.readReducedPairWork(new BufferedReader(new StringReader(invalid))));
        }
    }

    @Test
    void malformedScopeIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> SortingWitnessEmitter.Options.parse(new String[] { "--paper=manuscript.tex" }, Path.of(".")));
        assertThrows(IllegalArgumentException.class,
                () -> SortingWitnessEmitter.Options.parse(new String[] { "--partitions=0-1" }, Path.of(".")));
        assertThrows(IllegalArgumentException.class,
                () -> SortingWitnessEmitter.Options.parse(new String[] { "--phase=unknown" }, Path.of(".")));
        assertThrows(IllegalArgumentException.class,
                () -> SortingWitnessEmitter.Options.parse(new String[] { "--resume-work=old" }, Path.of(".")));
        assertThrows(IllegalArgumentException.class,
                () -> SortingWitnessEmitter.Options.parse(new String[] { "--phase=inverse-reconstruction", "--resume-work=old", "--reduced-pairs=8-12" }, Path.of(".")));
        assertEquals(Path.of("old").toAbsolutePath().normalize(),
                SortingWitnessEmitter.Options.parse(new String[] { "--phase=inverse-reconstruction", "--resume-work=old" }, Path.of(".")).resumeWork());
    }

    @Test
    void reconstructedRootUsesCpuPrefixAndPersistsItsClosure(@TempDir final Path directory) {
        val pair = CyclicTargetPair.of(new MulticyclePermutation("(0 1 2)(3 4 5)"),
                Cycle.of(0, 1, 2, 3, 4, 5)).canonicalRepresentative();

        try (val writer = new WriterFixture(directory.resolve("certificates"), 60)) {
            WitnessSearch.installWriter(writer.delegate());

            try {
                assertTrue(SortingWitnessEmitter.settleReconstructedCpu(br.unb.cic.td20.compat.LegacyPairs.fromLegacy(pair), 2));
                writer.flush();
                assertEquals(1, writer.findResult(pair, 2).orElseThrow().moves().size());
            } finally {
                WitnessSearch.uninstallWriter(writer.delegate());
            }
        }
    }
}
