package cn.iocoder.flymo.module.flymoo.dal;

import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 工单 038：H2 测试 schema（create_tables.sql）与 MySQL 迁移 DDL（sql/mysql/flymoo）全量一致性校验。
 */
public class SchemaConsistencyTest extends BaseDbUnitTest {

    private static final String CREATE_TABLE_PREFIX = "CREATE TABLE";
    private static final Pattern CREATE_TABLE_NAME = Pattern.compile(
            "(?i)^CREATE\\s+TABLE\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?`?(\\w+)`?");
    private static final Pattern COLUMN_LINE = Pattern.compile("^\\s*`(\\w+)`\\s+.*$");
    private static final Pattern ALTER_TABLE = Pattern.compile(
            "(?i)ALTER\\s+TABLE\\s+`?(\\w+)`?");
    private static final Pattern ADD_COLUMN = Pattern.compile(
            "(?i)ADD\\s+COLUMN\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?`?(\\w+)`?");

    @Resource
    private DataSource dataSource;

    @Test
    public void testH2SchemaMatchesMysqlMigrations() throws Exception {
        Map<String, Set<String>> mysqlSchema = parseMysqlMigrations();
        Map<String, Set<String>> h2Schema = loadH2Schema();

        assertEquals(19, mysqlSchema.size(), "MySQL 迁移应包含 19 张 flymoo 表");
        assertEquals(new TreeSet<>(mysqlSchema.keySet()), new TreeSet<>(h2Schema.keySet()),
                "H2 表集合与 MySQL 迁移不一致，缺失=" + missing(h2Schema.keySet(), mysqlSchema.keySet())
                        + "，多出=" + missing(mysqlSchema.keySet(), h2Schema.keySet()));

        List<String> diffs = new ArrayList<>();
        for (Map.Entry<String, Set<String>> entry : mysqlSchema.entrySet()) {
            String table = entry.getKey();
            Set<String> expected = entry.getValue();
            Set<String> actual = h2Schema.getOrDefault(table, Set.of());
            if (!expected.equals(actual)) {
                diffs.add(table + " 缺少列=" + missing(actual, expected) + "，多出列=" + missing(expected, actual));
            }
        }
        assertTrue(diffs.isEmpty(), "H2 列与 MySQL 迁移不一致：\n" + String.join("\n", diffs));
    }

    @Test
    public void testKeyMatrixAndPlanColumnsPresentInBoth() throws Exception {
        Map<String, Set<String>> mysqlSchema = parseMysqlMigrations();
        Map<String, Set<String>> h2Schema = loadH2Schema();
        assertKeyColumns(mysqlSchema, "flymoo_ai_generation_plan",
                "secondary_approved_by", "secondary_approved_at", "item_count",
                "approval_threshold", "requires_secondary_approval", "matrix_config");
        assertKeyColumns(mysqlSchema, "flymoo_ai_generation_plan_item", "matrix_values");
        assertKeyColumns(h2Schema, "flymoo_ai_generation_plan",
                "secondary_approved_by", "secondary_approved_at", "item_count",
                "approval_threshold", "requires_secondary_approval", "matrix_config");
        assertKeyColumns(h2Schema, "flymoo_ai_generation_plan_item", "matrix_values");
    }

    @Test
    public void testMigration023IsIdempotent() throws Exception {
        String sql = Files.readString(locateSqlDir().resolve("023-prompt-template-ddl.sql"), StandardCharsets.UTF_8);
        assertFalse(Pattern.compile("(?mi)^\\s*ALTER\\s+TABLE").matcher(sql).find(),
                "023 不允许出现未守卫的顶层 ALTER TABLE");
        assertTrue(sql.contains("TABLE_NAME = 'flymoo_prompt' AND COLUMN_NAME = 'template_code'"));
        assertTrue(sql.contains("TABLE_NAME = 'flymoo_ai_generation_task' AND COLUMN_NAME = 'prompt_template_code'"));
        assertTrue(sql.contains("TABLE_NAME = 'flymoo_ai_generation_plan_item' AND COLUMN_NAME = 'prompt_template_code'"));
        assertTrue(sql.contains("INDEX_NAME = 'idx_template_version'"));
    }

    @Test
    public void testTenantScopedUniqueIndexesInFreshSchema() throws Exception {
        assertSqlContains("002-ddl.sql", "UNIQUE KEY `uk_tenant_business_key` (`tenant_id`, `business_key`)");
        assertSqlContains("008-ddl.sql", "UNIQUE KEY `uk_tenant_request_id` (`tenant_id`, `request_id`)");
        assertSqlContains("020-p0-ddl.sql", "UNIQUE KEY `uk_tenant_call_idempotency` (`tenant_id`, `idempotency_key`)");
        assertSqlContains("020-p0-ddl.sql", "UNIQUE KEY `uk_tenant_plan_request_id` (`tenant_id`, `request_id`)");
        assertSqlContains("028-ddl.sql", "UNIQUE KEY `uk_tenant_sample_code` (`tenant_id`, `sample_code`)");
        assertSqlContains("028-ddl.sql", "UNIQUE KEY `uk_tenant_inventory_no` (`tenant_id`, `inventory_no`)");
        assertSqlContains("030-tenant-unique-ddl.sql", "INDEX_NAME = 'uk_business_key'");
        assertSqlContains("030-tenant-unique-ddl.sql", "ADD UNIQUE KEY `uk_tenant_business_key` (`tenant_id`, `business_key`)");
    }

    private static void assertSqlContains(String fileName, String token) throws Exception {
        String sql = Files.readString(locateSqlDir().resolve(fileName), StandardCharsets.UTF_8);
        assertTrue(sql.contains(token), fileName + " 缺少声明：" + token);
    }

    private static void assertKeyColumns(Map<String, Set<String>> schema, String table, String... columns) {
        Set<String> actual = schema.getOrDefault(table, Set.of());
        for (String column : columns) {
            assertTrue(actual.contains(column), table + " 缺少关键列 " + column);
        }
    }

    private static List<String> missing(Set<String> actual, Set<String> expected) {
        List<String> result = new ArrayList<>();
        for (String name : expected) {
            if (!actual.contains(name)) {
                result.add(name);
            }
        }
        return result;
    }

    private Map<String, Set<String>> loadH2Schema() throws SQLException {
        Map<String, Set<String>> schema = new TreeMap<>();
        String sql = "SELECT TABLE_NAME, COLUMN_NAME FROM INFORMATION_SCHEMA.COLUMNS "
                + "WHERE LOWER(TABLE_SCHEMA) = 'public' AND LOWER(TABLE_NAME) LIKE 'flymoo_%'";
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                String table = rs.getString(1).toLowerCase();
                String column = rs.getString(2).toLowerCase();
                schema.computeIfAbsent(table, key -> new TreeSet<>()).add(column);
            }
        }
        return schema;
    }

    private Map<String, Set<String>> parseMysqlMigrations() throws IOException {
        Path dir = locateSqlDir();
        Map<String, Set<String>> schema = new TreeMap<>();
        List<Path> files;
        try (Stream<Path> stream = Files.list(dir)) {
            files = stream.filter(path -> path.getFileName().toString().endsWith(".sql")).sorted().toList();
        }
        for (Path file : files) {
            String content = Files.readString(file, StandardCharsets.UTF_8);
            parseCreateTables(content, schema);
            parseAlterTables(content, schema);
        }
        return schema;
    }

    private static void parseAlterTables(String content, Map<String, Set<String>> schema) {
        Matcher matcher = ALTER_TABLE.matcher(content);
        List<int[]> spans = new ArrayList<>();
        List<String> tables = new ArrayList<>();
        while (matcher.find()) {
            spans.add(new int[]{matcher.end(), matcher.start()});
            tables.add(matcher.group(1).toLowerCase());
        }
        for (int i = 0; i < spans.size(); i++) {
            String table = tables.get(i);
            if (!table.startsWith("flymoo_")) {
                continue;
            }
            int segmentStart = spans.get(i)[0];
            int segmentEnd = i + 1 < spans.size() ? spans.get(i + 1)[1] : content.length();
            Matcher addMatcher = ADD_COLUMN.matcher(content.substring(segmentStart, segmentEnd));
            while (addMatcher.find()) {
                schema.computeIfAbsent(table, key -> new TreeSet<>()).add(addMatcher.group(1).toLowerCase());
            }
        }
    }

    private static void parseCreateTables(String content, Map<String, Set<String>> schema) {
        String[] lines = content.split("\\R");
        String currentTable = null;
        for (String line : lines) {
            String trimmed = line.trim();
            if (currentTable == null) {
                if (trimmed.toUpperCase().startsWith(CREATE_TABLE_PREFIX)) {
                    Matcher matcher = CREATE_TABLE_NAME.matcher(trimmed);
                    if (matcher.find()) {
                        String table = matcher.group(1).toLowerCase();
                        if (table.startsWith("flymoo_")) {
                            currentTable = table;
                            schema.computeIfAbsent(table, key -> new TreeSet<>());
                        }
                    }
                }
                continue;
            }
            if (trimmed.startsWith(")")) {
                currentTable = null;
                continue;
            }
            Matcher columnMatcher = COLUMN_LINE.matcher(line);
            if (columnMatcher.matches()) {
                schema.get(currentTable).add(columnMatcher.group(1).toLowerCase());
            }
        }
    }

    private static Path locateSqlDir() {
        Path moduleDir = Path.of(System.getProperty("user.dir"));
        Path candidate = moduleDir.resolve("../sql/mysql/flymoo").normalize();
        if (Files.isDirectory(candidate)) {
            return candidate;
        }
        Path rootCandidate = moduleDir.resolve("sql/mysql/flymoo").normalize();
        if (Files.isDirectory(rootCandidate)) {
            return rootCandidate;
        }
        throw new IllegalStateException("找不到 MySQL 迁移目录，user.dir=" + moduleDir);
    }
}
