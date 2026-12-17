-- 为作品增加“精选”标记，并统一为 NOT NULL DEFAULT FALSE。
--
-- 需要兼容三种已有数据库：
--   1. 空库，或执行过 V2 但没有这一列：新增列。
--   2. 执行过 V2 后手工加过列（例如 TINYINT(1) DEFAULT 0，允许 NULL）：保留已有精选标记，再统一列定义。
--   3. 从未执行过 V2 的新库：按顺序执行 V2、V3，结果同情况 1。
-- MySQL 8.4 不支持 ADD COLUMN IF NOT EXISTS，因此先查 information_schema，再用预处理语句决定是否执行 DDL。

SET @star_column_exists := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'projects'
      AND COLUMN_NAME = 'star_project'
);

SET @add_star_column := IF(
    @star_column_exists = 0,
    'ALTER TABLE projects ADD COLUMN star_project BOOLEAN NOT NULL DEFAULT FALSE',
    'DO 0'
);

PREPARE add_star_column_stmt FROM @add_star_column;
EXECUTE add_star_column_stmt;
DEALLOCATE PREPARE add_star_column_stmt;

-- 手工加列可能允许 NULL，先把 NULL 当作“非精选”，再收紧约束。
UPDATE projects SET star_project = FALSE WHERE star_project IS NULL;

-- BOOLEAN 在 MySQL 中就是 TINYINT(1)，Connector/J 会把它映射成 Java boolean。
ALTER TABLE projects MODIFY COLUMN star_project BOOLEAN NOT NULL DEFAULT FALSE;
