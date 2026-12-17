-- slug 是公开详情页 URL（/projects/{slug}）的一部分，必须非空且唯一。
-- 唯一索引同时也是 GET /api/projects/by-slug/{slug} 的查询索引。
--
-- 两项变更写在同一条 ALTER 里：MySQL 8 的单条 DDL 是原子的。
-- 已有数据中只要有 NULL slug 或重复 slug，整条语句就会失败，表结构保持原样，
-- 需要先人工处理这些数据，再重新执行迁移。
ALTER TABLE projects
    MODIFY COLUMN slug VARCHAR(255) NOT NULL,
    ADD UNIQUE KEY uk_projects_slug (slug);
