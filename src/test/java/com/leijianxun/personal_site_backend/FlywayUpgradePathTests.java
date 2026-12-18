package com.leijianxun.personal_site_backend;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证迁移脚本在几种已有数据库状态下都能正确升级，不依赖开发者本地的数据库。
 * 每个用例使用同一个 MySQL 容器中独立的 schema。
 */
@Testcontainers
class FlywayUpgradePathTests {

    @Container
    static final MySQLContainer mysql = new MySQLContainer(DockerImageName.parse("mysql:8.4"));

    private static final AtomicInteger schemaSeq = new AtomicInteger();

    @Test
    void emptyDatabaseMigratesToLatestSchema() {
        DataSource ds = newSchema();

        flyway(ds, null).migrate();

        JdbcClient jdbc = JdbcClient.create(ds);
        assertThat(columnInfo(jdbc, "star_project"))
                .containsEntry("IS_NULLABLE", "NO")
                .containsEntry("COLUMN_DEFAULT", "0")
                .containsEntry("COLUMN_TYPE", "tinyint(1)");
        assertThat(columnInfo(jdbc, "slug")).containsEntry("IS_NULLABLE", "NO");
        assertThat(uniqueIndexColumns(jdbc, "uk_projects_slug")).containsExactly("slug");

        assertThat(jdbc.sql("""
        SELECT COLUMN_TYPE, COLUMN_KEY, EXTRA
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'users'
          AND COLUMN_NAME = 'id'
        """).query().singleRow())
                .containsEntry("COLUMN_TYPE", "int unsigned")
                .containsEntry("COLUMN_KEY", "PRI")
                .containsEntry("EXTRA", "auto_increment");
    }

    @Test
    void databaseOnOriginalV2KeepsRowsAndDefaultsStarToFalse() {
        DataSource ds = newSchema();
        flyway(ds, "2").migrate();
        JdbcClient jdbc = JdbcClient.create(ds);
        jdbc.sql("INSERT INTO projects (slug, title, body_markdown) VALUES ('personal-site', '个人作品站', '# 正文')")
                .update();

        flyway(ds, null).migrate();

        Map<String, Object> row = jdbc.sql("SELECT slug, title, body_markdown, star_project FROM projects")
                .query().singleRow();
        assertThat(row)
                .containsEntry("slug", "personal-site")
                .containsEntry("title", "个人作品站")
                .containsEntry("body_markdown", "# 正文")
                .containsEntry("star_project", false);
    }

    /** 复现本地库的真实状态：执行过原版 V2，之后手工加了可空的 star_project，并把 slug 改成了 NOT NULL。 */
    @Test
    void databaseWithManuallyAddedColumnKeepsStarFlags() {
        DataSource ds = newSchema();
        flyway(ds, "2").migrate();
        JdbcClient jdbc = JdbcClient.create(ds);
        jdbc.sql("ALTER TABLE projects ADD COLUMN star_project TINYINT(1) DEFAULT '0'").update();
        jdbc.sql("ALTER TABLE projects MODIFY COLUMN slug VARCHAR(255) NOT NULL").update();
        jdbc.sql("""
                INSERT INTO projects (slug, title, star_project) VALUES
                  ('personal-site', 'A', 1),
                  ('a-share-cruise-agent', 'B', 0),
                  ('legacy-null-flag', 'C', NULL)
                """).update();

        flyway(ds, null).migrate();

        List<Map<String, Object>> rows = jdbc.sql("SELECT slug, star_project FROM projects ORDER BY id")
                .query().listOfRows();
        assertThat(rows).extracting(r -> r.get("slug"), r -> r.get("star_project"))
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("personal-site", true),
                        org.assertj.core.groups.Tuple.tuple("a-share-cruise-agent", false),
                        org.assertj.core.groups.Tuple.tuple("legacy-null-flag", false));
        assertThat(columnInfo(jdbc, "star_project")).containsEntry("IS_NULLABLE", "NO");
        assertThat(uniqueIndexColumns(jdbc, "uk_projects_slug")).containsExactly("slug");
    }

    @Test
    void duplicateSlugsStopMigrationWithoutPartialSchemaChange() {
        DataSource ds = newSchema();
        flyway(ds, "3").migrate();
        JdbcClient jdbc = JdbcClient.create(ds);
        jdbc.sql("INSERT INTO projects (slug, title) VALUES ('dup', 'A'), ('dup', 'B')").update();

        assertThatThrownBy(() -> flyway(ds, null).migrate()).isInstanceOf(FlywayException.class);

        // V4 的单条 ALTER 整体失败：slug 仍允许 NULL，也没有建出唯一索引，两行数据都在。
        assertThat(columnInfo(jdbc, "slug")).containsEntry("IS_NULLABLE", "YES");
        assertThat(uniqueIndexColumns(jdbc, "uk_projects_slug")).isEmpty();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM projects").query(Integer.class).single()).isEqualTo(2);
    }

    private static Flyway flyway(DataSource ds, String target) {
        var config = Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration")
                .cleanDisabled(true);
        if (target != null) {
            config.target(target);
        }
        return config.load();
    }

    /** 在同一个容器里新建独立 schema，用例之间互不影响。 */
    private static DataSource newSchema() {
        String schema = "upgrade_" + schemaSeq.incrementAndGet();
        DataSource root = dataSource(mysql.getJdbcUrl(), "root");
        JdbcClient.create(root).sql("CREATE DATABASE " + schema).update();
        String url = mysql.getJdbcUrl().replaceFirst("/" + mysql.getDatabaseName(), "/" + schema);
        return dataSource(url, "root");
    }

    private static DataSource dataSource(String url, String user) {
        // Testcontainers 的 MySQL 镜像中 root 与默认用户使用同一个密码。
        return new DriverManagerDataSource(url, user, mysql.getPassword());
    }

    private static Map<String, Object> columnInfo(JdbcClient jdbc, String column) {
        return jdbc.sql("""
                SELECT IS_NULLABLE, COLUMN_DEFAULT, COLUMN_TYPE
                FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'projects' AND COLUMN_NAME = :column
                """)
                .param("column", column)
                .query().singleRow();
    }

    private static List<String> uniqueIndexColumns(JdbcClient jdbc, String indexName) {
        return jdbc.sql("""
                SELECT COLUMN_NAME
                FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'projects'
                  AND INDEX_NAME = :indexName AND NON_UNIQUE = 0
                ORDER BY SEQ_IN_INDEX
                """)
                .param("indexName", indexName)
                .query(String.class).list();
    }
}
