package dev.submergedparkour.importer;

import dev.submergedparkour.model.CheckpointDefinition;
import dev.submergedparkour.model.CourseData;
import dev.submergedparkour.model.DifficultyClass;
import dev.submergedparkour.model.DifficultyTier;
import dev.submergedparkour.model.JumpDefinition;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.Map;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class MapImporterTest {
    @Rule
    public final TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void sampleWorkbookIsMicrocosmsWithEightCheckpointsAnd54Jumps() throws Exception {
        CourseData map = MapImporter.importFile(fixture("test_sheet.xlsx"));

        assertEquals("Microcosms", map.map());
        assertEquals("HPK Microcosms", map.sourceSheet());
        assertEquals("test_sheet.xlsx", map.sourceWorkbook());
        assertEquals(8, map.checkpointCount());
        assertEquals(54, map.jumpCount());
        assertArrayEquals(new int[]{5, 6, 8, 7, 7, 8, 10, 3},
                map.checkpoints().stream()
                        .mapToInt(CheckpointDefinition::jumpCount)
                        .toArray());
        Map<DifficultyClass, Integer> counts = new EnumMap<DifficultyClass, Integer>(DifficultyClass.class);
        for (int c = 0; c < map.checkpointCount(); c++) {
            CheckpointDefinition cp = map.checkpoints().get(c);
            assertEquals(c + 1, cp.number());
            for (int i = 0; i < cp.jumps().size(); i++) {
                JumpDefinition jump = cp.jumps().get(i);
                assertEquals(i + 1, jump.index());
                assertTrue(!jump.name().isEmpty());
                assertTrue(!jump.name().endsWith(" "));
                assertNotNull(jump.strafeRaw());
                assertNotNull(jump.turnRaw());
                counts.merge(jump.difficultyClass(), 1, Integer::sum);
            }
        }
        assertEquals(1, counts.get(DifficultyClass.EASY_EASY).intValue());
        assertEquals(25, counts.get(DifficultyClass.EASY_MEDIUM).intValue());
        assertEquals(9, counts.get(DifficultyClass.EASY_NO).intValue());
        assertEquals(10, counts.get(DifficultyClass.MEDIUM_MEDIUM).intValue());
        assertEquals(1, counts.get(DifficultyClass.MEDIUM_NO).intValue());
        assertEquals(1, counts.get(DifficultyClass.NO_EASY).intValue());
        assertEquals(1, counts.get(DifficultyClass.NO_MEDIUM).intValue());
        assertEquals(6, counts.get(DifficultyClass.NO_NO).intValue());
        assertEquals(54, counts.values().stream().mapToInt(Integer::intValue).sum());
        for (JumpDefinition jump : map.checkpoint(1).jumps()) {
            assertTrue(jump.strafeTier() != DifficultyTier.HARD);
            assertTrue(jump.turnTier() != DifficultyTier.HARD);
        }
    }

    @Test
    public void sampleRawColumnsAreTrimmedAndClassifiedWithTheReferenceRules() throws Exception {
        CourseData map = MapImporter.importFile(fixture("test_sheet.xlsx"));

        JumpDefinition first = map.checkpoint(1).jumps().get(0);
        assertEquals("first jump", first.name());
        assertEquals("2t after you jump off island", first.strafeRaw());
        assertEquals("on td, let go of d and turn", first.turnRaw());
        assertEquals(DifficultyTier.EASY, first.strafeTier());
        assertEquals(DifficultyTier.MEDIUM, first.turnTier());
        assertEquals(2, first.sourceRow());

        JumpDefinition b2f = map.checkpoint(1).jumps().get(1);
        assertEquals("b2f", b2f.name());
        assertEquals("release strafe on jump, 2t lenient strafe", b2f.strafeRaw());
        assertEquals("no", b2f.turnRaw());
        assertEquals(DifficultyClass.EASY_NO, b2f.difficultyClass());
        assertEquals(6, b2f.sourceRow());

        JumpDefinition td2slime = map.checkpoint(1).jumps().get(3);
        assertEquals("td2slime", td2slime.name());
        assertEquals("wad", td2slime.strafeRaw());
        assertEquals("after slime", td2slime.turnRaw());
        assertEquals(DifficultyClass.MEDIUM_MEDIUM, td2slime.difficultyClass());
        assertEquals(9, td2slime.sourceRow());

        JumpDefinition last = map.checkpoint(1).jumps().get(4);
        assertEquals("last jump", last.name());
        assertEquals("easy turn", last.turnRaw());
        assertEquals(DifficultyTier.NO, last.strafeTier());
        assertEquals(DifficultyClass.NO_EASY, last.difficultyClass());
        assertEquals(10, last.sourceRow());
        assertEquals("third jump", map.checkpoint(8).jumps().get(2).name());
        assertEquals(109, map.checkpoint(8).jumps().get(2).sourceRow());
    }

    @Test
    public void sheetTitleKeepsOnlyTheMapNameAfterTheServerWord() throws Exception {
        assertEquals("Submerged", MapImporter.mapNameFromSheet("HPK Submerged"));
        assertEquals("Realm of Champions", MapImporter.mapNameFromSheet("LC Realm of Champions"));
        assertEquals("Microcosms", MapImporter.mapNameFromSheet("  HPK   Microcosms  "));
        assertEquals("SoloMap", MapImporter.mapNameFromSheet("SoloMap"));
        assertThrows(MapImportException.class, () -> MapImporter.mapNameFromSheet("   "));
        assertThrows(MapImportException.class, () -> MapImporter.mapNameFromSheet(null));
    }

    @Test
    public void referenceDifficultyRulesMatchSubmergedImporterTokens() {
        assertEquals(DifficultyTier.MEDIUM, MapImporter.classifyStrat("wad"));
        assertEquals(DifficultyTier.MEDIUM, MapImporter.classifyStrat("wdwa, switch to wd"));
        assertEquals(DifficultyTier.MEDIUM, MapImporter.classifyStrat("WAD"));
        assertEquals(DifficultyTier.NO, MapImporter.classifyStrat("no"));
        assertEquals(DifficultyTier.NO, MapImporter.classifyStrat("noturn no"));
        assertEquals(DifficultyTier.EASY, MapImporter.classifyStrat("noturn"));
        assertEquals(DifficultyTier.EASY, MapImporter.classifyStrat(""));
        assertEquals(DifficultyTier.EASY, MapImporter.classifyStrat("2t after you jump"));

        assertEquals(DifficultyTier.NO, MapImporter.classifyTurn("no"));
        assertEquals(DifficultyTier.NO, MapImporter.classifyTurn("allow no turn"));
        assertEquals(DifficultyTier.EASY, MapImporter.classifyTurn("easy turn"));
        assertEquals(DifficultyTier.EASY, MapImporter.classifyTurn("free"));
        assertEquals(DifficultyTier.MEDIUM, MapImporter.classifyTurn("noturn"));
        assertEquals(DifficultyTier.MEDIUM, MapImporter.classifyTurn("45"));
        assertEquals(DifficultyTier.MEDIUM, MapImporter.classifyTurn(""));
    }

    @Test
    public void tallTestWorkbookHasTwentyJumpsInOneCheckpointForScrollTesting() throws Exception {
        CourseData map = MapImporter.importFile(fixture("HPK Tall Test.xlsx"));
        assertEquals("Tall Test", map.map());
        assertEquals("HPK Tall Test", map.sourceSheet());
        assertEquals(2, map.checkpointCount());
        assertEquals(23, map.jumpCount());
        assertArrayEquals(new int[]{20, 3},
                map.checkpoints().stream()
                        .mapToInt(CheckpointDefinition::jumpCount)
                        .toArray());
        assertEquals("Jump 01", map.checkpoint(1).jumps().get(0).name());
        assertEquals("Jump 20", map.checkpoint(1).jumps().get(19).name());
        assertEquals(21, map.checkpoint(1).jumps().get(19).sourceRow());
        assertEquals("Final 1", map.checkpoint(2).jumps().get(0).name());
        assertEquals(22, map.checkpoint(2).jumps().get(0).sourceRow());
        assertEquals(DifficultyClass.NO_NO, map.checkpoint(1).jumps().get(0).difficultyClass());
        assertEquals(DifficultyClass.EASY_EASY, map.checkpoint(1).jumps().get(2).difficultyClass());
        assertEquals(DifficultyClass.MEDIUM_NO, map.checkpoint(1).jumps().get(1).difficultyClass());
        for (CheckpointDefinition cp : map.checkpoints()) {
            for (JumpDefinition jump : cp.jumps()) {
                assertTrue(jump.strafeTier() != DifficultyTier.HARD);
                assertTrue(jump.turnTier() != DifficultyTier.HARD);
            }
        }
    }

    @Test
    public void invalidWorkbooksGiveUserReadableImportErrors() throws IOException {
        Path notWorkbook = temporary.newFile("not_an_xlsx.xlsx").toPath();
        Files.write(notWorkbook, "this is not a zip workbook".getBytes(StandardCharsets.UTF_8));
        MapImportException notZip = assertThrows(MapImportException.class,
                () -> MapImporter.importFile(notWorkbook.toFile()));
        assertTrue(notZip.getMessage().contains("not a valid .xlsx"));

        Path bad = fixture("HPK Broken Map.xlsx").toPath();
        MapImportException broken = assertThrows(MapImportException.class,
                () -> MapImporter.importFile(bad.toFile()));
        assertTrue(broken.getMessage(), broken.getMessage().contains("consecutive from 1"));
        assertTrue(broken.getMessage().contains("found 2"));

        Path wrongExtension = temporary.newFile("map.xls").toPath();
        MapImportException extension = assertThrows(MapImportException.class,
                () -> MapImporter.importFile(wrongExtension.toFile()));
        assertTrue(extension.getMessage().contains(".xlsx"));
        MapImportException missing = assertThrows(MapImportException.class,
                () -> MapImporter.importFile(new File(temporary.getRoot(), "missing.xlsx")));
        assertTrue(missing.getMessage().contains("does not exist"));
        assertThrows(MapImportException.class, () -> MapImporter.importFile(null));
    }

    private File fixture(String resourceName) throws IOException {
        Path target = temporary.getRoot().toPath().resolve(resourceName);
        try (InputStream in = MapImporterTest.class.getResourceAsStream(
                "/workbooks/" + resourceName)) {
            assertNotNull("Missing test fixture " + resourceName, in);
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return target.toFile();
    }
}
