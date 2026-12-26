package dev.submergedparkour.importer;

import dev.submergedparkour.model.CheckpointDefinition;
import dev.submergedparkour.model.CourseData;
import dev.submergedparkour.model.DifficultyTier;
import dev.submergedparkour.model.JumpDefinition;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/**
 * Zero-dependency .xlsx import for the ConsistencyChecker workbook layout.
 *
 * <p>Only the first worksheet and columns A, B, G and H are read.  XLSX is a
 * ZIP of SpreadsheetML files, so the JDK's ZIP + DOM APIs are enough; no
 * Apache POI dependency or shading is needed on Minecraft 1.8.9.</p>
 */
public final class MapImporter {
    private static final int COL_CP = 0;
    private static final int COL_JUMP = 1;
    private static final int COL_STRAT = 6;
    private static final int COL_TURN = 7;
    private static final int MAX_IMPORT_COLUMN = 7;
    private static final Set<String> STRAT_MEDIUM_WORDS =
            new java.util.HashSet<String>(java.util.Arrays.asList("wad", "wdwa", "wawd"));

    private MapImporter() {
    }

    /**
     * Reads one .xlsx workbook and returns its validated map definition.
     * The map name is the sheet title without the leading server-name word.
     */
    public static CourseData importFile(File file) throws IOException, MapImportException {
        if (file == null) {
            throw new MapImportException("No file selected.");
        }
        if (!file.isFile()) {
            throw new MapImportException("The selected workbook does not exist.");
        }
        if (!file.getName().toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new MapImportException("Please choose an .xlsx workbook.");
        }
        ParsedSheet sheet;
        try {
            sheet = readSheet(file);
        } catch (ZipException e) {
            throw new MapImportException("This is not a valid .xlsx workbook.");
        } catch (SAXException e) {
            throw new MapImportException("The workbook XML could not be parsed.");
        } catch (ParserConfigurationException e) {
            throw new IOException("XML parser is unavailable", e);
        } catch (IllegalArgumentException e) {
            throw new MapImportException("The workbook structure is invalid: " + e.getMessage());
        }
        return buildCourse(sheet, file.getName());
    }

    /**
     * "HPK Submerged" -> "Submerged"; "LC Realm of Champions" -> "Realm of Champions".
     * The first whitespace-delimited word is treated as the server name.  If
     * there is no space the whole title is kept as the map name.
     */
    public static String mapNameFromSheet(String sheetTitle) throws MapImportException {
        String title = sheetTitle == null ? "" : sheetTitle.trim().replaceAll("\\s+", " ");
        if (title.isEmpty()) {
            throw new MapImportException("The worksheet has no title.");
        }
        int split = title.indexOf(' ');
        if (split < 0) {
            return title;
        }
        String mapName = title.substring(split + 1).trim();
        return mapName.isEmpty() ? title : mapName;
    }

    private static ParsedSheet readSheet(File file)
            throws IOException, ParserConfigurationException, SAXException, MapImportException {
        ZipFile zip = new ZipFile(file);
        try {
            ZipEntry workbookEntry = entryIgnoreCase(zip, "xl/workbook.xml");
            if (workbookEntry == null) {
                throw new MapImportException("The workbook has no xl/workbook.xml.");
            }
            Document workbook = parseXml(zip.getInputStream(workbookEntry));
            NodeList sheets = workbook.getElementsByTagName("sheet");
            if (sheets.getLength() == 0) {
                throw new MapImportException("The workbook contains no worksheet.");
            }
            Element sheetElement = (Element) sheets.item(0);
            String sheetName = sheetElement.getAttribute("name").trim();
            if (sheetName.isEmpty()) {
                throw new MapImportException("The worksheet has no title.");
            }
            String relationshipId = relationshipId(sheetElement);
            String sheetPath = resolveSheetPath(zip, relationshipId);
            if (sheetPath == null) {
                throw new MapImportException("The first worksheet XML was not found.");
            }

            List<String> sharedStrings = readSharedStrings(zip);
            ZipEntry sheetEntry = zip.getEntry(sheetPath);
            Document sheetXml = parseXml(zip.getInputStream(sheetEntry));
            TreeMap<Integer, String[]> rows = readRows(sheetXml, sharedStrings);
            return new ParsedSheet(sheetName, rows);
        } finally {
            zip.close();
        }
    }

    private static CourseData buildCourse(ParsedSheet sheet, String fileName)
            throws MapImportException {
        String mapName = mapNameFromSheet(sheet.name);
        List<CheckpointBuilder> builders = new ArrayList<CheckpointBuilder>();
        int expectedCheckpoint = 1;
        for (Map.Entry<Integer, String[]> rowEntry : sheet.rows.entrySet()) {
            int rowNumber = rowEntry.getKey();
            if (rowNumber <= 1) {
                continue;
            }
            String[] row = rowEntry.getValue();
            String cpText = cell(row, COL_CP);
            String jumpName = cell(row, COL_JUMP);
            if (cpText.length() > 0) {
                int cpNumber = parseCheckpointNumber(cpText, rowNumber);
                if (cpNumber != expectedCheckpoint) {
                    throw new MapImportException(
                            "Checkpoint numbers in column A must be consecutive from 1 "
                                    + "(found " + cpText + " on row " + rowNumber + ")."
                    );
                }
                builders.add(new CheckpointBuilder(cpNumber));
                expectedCheckpoint++;
            }
            if (jumpName.length() > 0) {
                if (builders.isEmpty()) {
                    throw new MapImportException(
                            "Jump on row " + rowNumber + " appears before any checkpoint in column A."
                    );
                }
                CheckpointBuilder cp = builders.get(builders.size() - 1);
                String stratRaw = cell(row, COL_STRAT);
                String turnRaw = cell(row, COL_TURN);
                cp.jumps.add(new JumpDefinition(
                        cp.jumps.size() + 1,
                        jumpName,
                        classifyStrat(stratRaw),
                        classifyTurn(turnRaw),
                        stratRaw,
                        turnRaw,
                        rowNumber
                ));
            }
        }
        if (builders.isEmpty()) {
            throw new MapImportException("No checkpoint numbers were found in column A.");
        }
        List<CheckpointDefinition> checkpoints = new ArrayList<CheckpointDefinition>(builders.size());
        for (CheckpointBuilder builder : builders) {
            if (builder.jumps.isEmpty()) {
                throw new MapImportException("Checkpoint " + builder.number + " has no jumps in column B.");
            }
            checkpoints.add(new CheckpointDefinition(builder.number, builder.jumps));
        }
        try {
            return CourseData.of(mapName, fileName, sheet.name, checkpoints);
        } catch (IllegalArgumentException e) {
            throw new MapImportException("The imported map is invalid: " + e.getMessage());
        }
    }

    private static int parseCheckpointNumber(String text, int rowNumber)
            throws MapImportException {
        String value = text.trim();
        try {
            double parsed = Double.parseDouble(value);
            int number = (int) parsed;
            if (parsed != number || number < 1 || number > 10000) {
                throw new NumberFormatException();
            }
            return number;
        } catch (NumberFormatException e) {
            throw new MapImportException(
                    "Column A on row " + rowNumber + " is not a positive checkpoint number: " + value
            );
        }
    }

    /** Reference difficulty rule copied from the Submerged importer, renamed to the new tiers. */
    static DifficultyTier classifyStrat(String raw) {
        List<String> tokens = words(raw);
        for (String token : tokens) {
            if (STRAT_MEDIUM_WORDS.contains(token)) {
                return DifficultyTier.MEDIUM;
            }
        }
        if (tokens.contains("no")) {
            return DifficultyTier.NO;
        }
        return DifficultyTier.EASY;
    }

    static DifficultyTier classifyTurn(String raw) {
        List<String> tokens = words(raw);
        if (tokens.contains("no")) {
            return DifficultyTier.NO;
        }
        if (tokens.contains("easy") || tokens.contains("free")) {
            return DifficultyTier.EASY;
        }
        return DifficultyTier.MEDIUM;
    }

    private static List<String> words(String raw) {
        List<String> tokens = new ArrayList<String>();
        if (raw == null) {
            return tokens;
        }
        String[] parts = raw.toLowerCase(Locale.ROOT).split("[^a-z0-9]+");
        for (String part : parts) {
            if (part.length() > 0) {
                tokens.add(part);
            }
        }
        return tokens;
    }

    // ---------------------------------------------------------------------
    // Minimal SpreadsheetML reader
    // ---------------------------------------------------------------------

    private static Document parseXml(InputStream input)
            throws ParserConfigurationException, SAXException, IOException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            factory.setExpandEntityReferences(false);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            return builder.parse(input);
        } finally {
            input.close();
        }
    }

    private static ZipEntry entryIgnoreCase(ZipFile zip, String name) {
        ZipEntry exact = zip.getEntry(name);
        if (exact != null) {
            return exact;
        }
        java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            if (entry.getName().equalsIgnoreCase(name)) {
                return entry;
            }
        }
        return null;
    }

    private static String relationshipId(Element sheetElement) {
        NamedNodeMap attributes = sheetElement.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
            Node attribute = attributes.item(i);
            String name = attribute.getNodeName();
            int colon = name.indexOf(':');
            String localName = colon >= 0 ? name.substring(colon + 1) : name;
            if ("id".equals(localName)) {
                return attribute.getNodeValue();
            }
        }
        return "";
    }

    private static String resolveSheetPath(ZipFile zip, String relationshipId)
            throws IOException, ParserConfigurationException, SAXException {
        ZipEntry relsEntry = entryIgnoreCase(zip, "xl/_rels/workbook.xml.rels");
        if (relsEntry != null && relationshipId != null && !relationshipId.isEmpty()) {
            Document rels = parseXml(zip.getInputStream(relsEntry));
            NodeList relationships = rels.getElementsByTagName("Relationship");
            for (int i = 0; i < relationships.getLength(); i++) {
                Element relationship = (Element) relationships.item(i);
                if (relationshipId.equals(relationship.getAttribute("Id"))) {
                    String target = relationship.getAttribute("Target").replace('\\', '/');
                    String resolved = target.startsWith("/")
                            ? normalizePath(target.substring(1))
                            : normalizePath("xl/" + target);
                    if (zip.getEntry(resolved) != null) {
                        return resolved;
                    }
                    break;
                }
            }
        }
        java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            String name = entry.getName().replace('\\', '/');
            if (name.startsWith("xl/worksheets/") && name.endsWith(".xml")
                    && name.indexOf("/_rels/") < 0) {
                return entry.getName();
            }
        }
        return null;
    }

    private static String normalizePath(String path) {
        Deque<String> parts = new ArrayDeque<String>();
        for (String part : path.replace('\\', '/').split("/")) {
            if (part.isEmpty() || ".".equals(part)) {
                continue;
            }
            if ("..".equals(part)) {
                if (!parts.isEmpty()) {
                    parts.removeLast();
                }
            } else {
                parts.addLast(part);
            }
        }
        StringBuilder result = new StringBuilder();
        for (String part : parts) {
            if (result.length() > 0) {
                result.append('/');
            }
            result.append(part);
        }
        return result.toString();
    }

    private static List<String> readSharedStrings(ZipFile zip)
            throws IOException, ParserConfigurationException, SAXException {
        List<String> result = new ArrayList<String>();
        ZipEntry entry = entryIgnoreCase(zip, "xl/sharedStrings.xml");
        if (entry == null) {
            return result;
        }
        Document document = parseXml(zip.getInputStream(entry));
        NodeList items = document.getElementsByTagName("si");
        for (int i = 0; i < items.getLength(); i++) {
            result.add(collectText((Element) items.item(i)));
        }
        return result;
    }

    private static TreeMap<Integer, String[]> readRows(Document sheet, List<String> sharedStrings) {
        TreeMap<Integer, String[]> rows = new TreeMap<Integer, String[]>();
        NodeList rowNodes = sheet.getElementsByTagName("row");
        int previousRow = 0;
        for (int r = 0; r < rowNodes.getLength(); r++) {
            Element rowElement = (Element) rowNodes.item(r);
            int rowNumber = parseInt(rowElement.getAttribute("r"), previousRow + 1);
            previousRow = rowNumber;
            String[] cells = new String[MAX_IMPORT_COLUMN + 1];
            for (int c = 0; c < cells.length; c++) {
                cells[c] = "";
            }
            NodeList cellNodes = rowElement.getElementsByTagName("c");
            int sequentialColumn = 0;
            for (int c = 0; c < cellNodes.getLength(); c++) {
                Element cellElement = (Element) cellNodes.item(c);
                int column = columnIndex(cellElement.getAttribute("r"));
                if (column < 0) {
                    column = sequentialColumn;
                }
                sequentialColumn = column + 1;
                if (column < 0 || column > MAX_IMPORT_COLUMN) {
                    continue;
                }
                cells[column] = readCell(cellElement, sharedStrings);
            }
            rows.put(rowNumber, cells);
        }
        return rows;
    }

    private static String readCell(Element cell, List<String> sharedStrings) {
        String type = cell.getAttribute("t");
        if ("inlineStr".equals(type)) {
            NodeList inline = cell.getElementsByTagName("is");
            if (inline.getLength() > 0) {
                return collectText((Element) inline.item(0));
            }
            return "";
        }
        String value = childText(cell, "v");
        if ("s".equals(type)) {
            try {
                int index = Integer.parseInt(value.trim());
                return index >= 0 && index < sharedStrings.size() ? sharedStrings.get(index) : "";
            } catch (NumberFormatException e) {
                return "";
            }
        }
        if ("b".equals(type)) {
            return "1".equals(value.trim()) ? "TRUE" : "FALSE";
        }
        if ("e".equals(type)) {
            return "";
        }
        return value;
    }

    private static String childText(Element parent, String tagName) {
        NodeList children = parent.getElementsByTagName(tagName);
        if (children.getLength() == 0) {
            return "";
        }
        return children.item(0).getTextContent();
    }

    /** Concatenate visible Excel text runs, ignoring phonetic <rPh> runs. */
    private static String collectText(Element parent) {
        StringBuilder builder = new StringBuilder();
        collectTextInto(parent, builder);
        return builder.toString();
    }

    private static void collectTextInto(Element parent, StringBuilder builder) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (node.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }
            String name = node.getNodeName();
            int colon = name.indexOf(':');
            if (colon >= 0) {
                name = name.substring(colon + 1);
            }
            if ("rPh".equals(name)) {
                continue;
            }
            if ("t".equals(name)) {
                builder.append(node.getTextContent());
            } else {
                collectTextInto((Element) node, builder);
            }
        }
    }

    /** "AB12" -> 27 (zero based); -1 when there is no cell reference. */
    private static int columnIndex(String reference) {
        if (reference == null || reference.isEmpty()) {
            return -1;
        }
        int value = 0;
        int letters = 0;
        for (int i = 0; i < reference.length(); i++) {
            char ch = reference.charAt(i);
            if (ch >= 'A' && ch <= 'Z') {
                value = value * 26 + (ch - 'A' + 1);
                letters++;
            } else if (ch >= 'a' && ch <= 'z') {
                value = value * 26 + (ch - 'a' + 1);
                letters++;
            } else {
                break;
            }
        }
        return letters == 0 ? -1 : value - 1;
    }

    private static int parseInt(String text, int fallback) {
        if (text == null || text.isEmpty()) {
            return fallback;
        }
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String cell(String[] row, int column) {
        return row[column] == null ? "" : row[column].trim();
    }

    private static final class ParsedSheet {
        final String name;
        final TreeMap<Integer, String[]> rows;

        ParsedSheet(String name, TreeMap<Integer, String[]> rows) {
            this.name = name;
            this.rows = rows;
        }
    }

    private static final class CheckpointBuilder {
        final int number;
        final List<JumpDefinition> jumps = new ArrayList<JumpDefinition>();

        CheckpointBuilder(int number) {
            this.number = number;
        }
    }
}
