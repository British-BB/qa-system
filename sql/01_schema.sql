-- =====================================================================
-- Campus Q&A — Intelligent Course Material Q&A and Knowledge Retrieval
-- Schema script 01_schema.sql
-- Safe to run repeatedly: drops and recreates the whole database.
-- MySQL 8.0+, utf8mb4, InnoDB, built-in ngram full-text parser.
-- =====================================================================

DROP DATABASE IF EXISTS campus_qa;
CREATE DATABASE campus_qa
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE campus_qa;

-- ---------------------------------------------------------------------
-- 1. sys_user : accounts for the three roles
-- ---------------------------------------------------------------------
CREATE TABLE sys_user (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Primary key',
  username    VARCHAR(50)  NOT NULL COMMENT 'Login name, unique',
  password    VARCHAR(100) NOT NULL COMMENT 'BCrypt hash of the password',
  real_name   VARCHAR(50)  NOT NULL COMMENT 'Display name',
  role        VARCHAR(20)  NOT NULL COMMENT 'STUDENT | INSTRUCTOR | ADMIN',
  email       VARCHAR(100) NULL COMMENT 'Optional contact e-mail',
  status      VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE | DISABLED',
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Creation time',
  updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'Last update time',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_username (username),
  KEY idx_user_role (role),
  KEY idx_user_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci
  COMMENT = 'System accounts (students, instructors, administrators)';

-- ---------------------------------------------------------------------
-- 2. course : a course is the category that scopes documents and FAQs
-- ---------------------------------------------------------------------
CREATE TABLE course (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Primary key',
  code        VARCHAR(30)  NOT NULL COMMENT 'Course code, unique, e.g. CS204',
  name        VARCHAR(120) NOT NULL COMMENT 'Course name, e.g. CS204 Operating Systems',
  description VARCHAR(500) NULL COMMENT 'Short description shown to students',
  owner_id    BIGINT       NOT NULL COMMENT 'Instructor who owns this course',
  status      VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE | INACTIVE',
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Creation time',
  PRIMARY KEY (id),
  UNIQUE KEY uk_course_code (code),
  KEY idx_course_owner (owner_id),
  KEY idx_course_status (status),
  CONSTRAINT fk_course_owner FOREIGN KEY (owner_id) REFERENCES sys_user (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci
  COMMENT = 'Course categories; each course belongs to one instructor';

-- ---------------------------------------------------------------------
-- 3. course_document : uploaded material and its indexing state
-- ---------------------------------------------------------------------
CREATE TABLE course_document (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Primary key',
  course_id     BIGINT       NOT NULL COMMENT 'Course the material belongs to',
  uploader_id   BIGINT       NOT NULL COMMENT 'User who uploaded the material',
  title         VARCHAR(200) NOT NULL COMMENT 'Display title (defaults to the file name)',
  original_name VARCHAR(255) NOT NULL COMMENT 'Sanitised original file name',
  stored_path   VARCHAR(255) NOT NULL COMMENT 'Relative path under the upload dir, yyyyMM/uuid.ext',
  file_type     VARCHAR(10)  NOT NULL COMMENT 'pdf | docx | txt | md',
  size_bytes    BIGINT       NOT NULL COMMENT 'File size in bytes',
  page_count    INT          NOT NULL DEFAULT 0 COMMENT 'Page count for PDF, 0 when not applicable',
  status        VARCHAR(20)  NOT NULL DEFAULT 'UPLOADED' COMMENT 'UPLOADED | PARSING | INDEXED | FAILED',
  parse_error   VARCHAR(500) NULL COMMENT 'Short readable failure reason, never a stack trace',
  chunk_count   INT          NOT NULL DEFAULT 0 COMMENT 'Number of indexed chunks',
  checksum      CHAR(64)     NOT NULL COMMENT 'SHA-256 of the stored bytes for duplicate detection',
  visibility    VARCHAR(10)  NOT NULL DEFAULT 'PUBLIC' COMMENT 'PUBLIC | PRIVATE',
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Upload time',
  updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'Last state change time',
  PRIMARY KEY (id),
  UNIQUE KEY uk_document_course_checksum (course_id, checksum),
  KEY idx_document_course (course_id),
  KEY idx_document_uploader (uploader_id),
  KEY idx_document_status (status),
  CONSTRAINT fk_document_course FOREIGN KEY (course_id) REFERENCES course (id),
  CONSTRAINT fk_document_uploader FOREIGN KEY (uploader_id) REFERENCES sys_user (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci
  COMMENT = 'Uploaded course materials and their parse/index state';

-- ---------------------------------------------------------------------
-- 4. doc_chunk : searchable knowledge chunks (clean text only)
-- ---------------------------------------------------------------------
CREATE TABLE doc_chunk (
  id           BIGINT      NOT NULL AUTO_INCREMENT COMMENT 'Primary key',
  document_id  BIGINT      NOT NULL COMMENT 'Parent document',
  chunk_index  INT         NOT NULL COMMENT '0-based sequential index inside the document',
  page_no      INT         NULL COMMENT 'PDF page number (1-based), NULL for other formats',
  heading      VARCHAR(255) NULL COMMENT 'DOCX heading path or Markdown section path',
  content      MEDIUMTEXT  NOT NULL COMMENT 'Clean chunk text; highlight markup is never stored',
  char_count   INT         NOT NULL COMMENT 'Character count of content',
  PRIMARY KEY (id),
  UNIQUE KEY uk_chunk_document_index (document_id, chunk_index),
  KEY idx_chunk_document (document_id),
  FULLTEXT KEY ft_chunk (content, heading) WITH PARSER ngram,
  CONSTRAINT fk_chunk_document FOREIGN KEY (document_id) REFERENCES course_document (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci
  COMMENT = 'Searchable knowledge chunks with a MySQL ngram full-text index';

-- ---------------------------------------------------------------------
-- 5. faq : instructor maintained frequently asked questions
-- ---------------------------------------------------------------------
CREATE TABLE faq (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Primary key',
  course_id   BIGINT       NOT NULL COMMENT 'Course this FAQ belongs to',
  question    VARCHAR(255) NOT NULL COMMENT 'FAQ question text',
  answer      MEDIUMTEXT   NOT NULL COMMENT 'Standard answer returned verbatim',
  keywords    VARCHAR(500) NULL COMMENT 'Comma separated keywords for fuzzy FAQ matching',
  hit_count   INT          NOT NULL DEFAULT 0 COMMENT 'How many times this FAQ answered a query',
  status      VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE | DISABLED',
  created_by  BIGINT       NOT NULL COMMENT 'Instructor/admin who created the FAQ',
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Creation time',
  updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'Last update time',
  PRIMARY KEY (id),
  KEY idx_faq_course (course_id),
  KEY idx_faq_creator (created_by),
  CONSTRAINT fk_faq_course FOREIGN KEY (course_id) REFERENCES course (id) ON DELETE CASCADE,
  CONSTRAINT fk_faq_creator FOREIGN KEY (created_by) REFERENCES sys_user (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci
  COMMENT = 'Frequently asked questions, answered first and verbatim';

-- ---------------------------------------------------------------------
-- 6. qa_log : every asked question and what the student was shown
-- ---------------------------------------------------------------------
CREATE TABLE qa_log (
  id                  BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Primary key',
  user_id             BIGINT       NOT NULL COMMENT 'Student/instructor/admin who asked',
  course_id           BIGINT       NULL COMMENT 'Course filter used for the question, NULL when not filtered',
  question            VARCHAR(255) NOT NULL COMMENT 'Original question text',
  normalized_question VARCHAR(255) NOT NULL COMMENT 'Trimmed, lowercased normal form used for matching',
  mode                VARCHAR(20)  NOT NULL COMMENT 'Answer mode requested: extractive | llm',
  answer_source       VARCHAR(20)  NOT NULL COMMENT 'FAQ | EXTRACTIVE | LLM | LLM_FALLBACK | NONE',
  answer_text         MEDIUMTEXT   NOT NULL COMMENT 'Answer shown to the student (plain text)',
  retrieval_score     DECIMAL(6,4) NULL COMMENT 'Score of the top passage, NULL for FAQ/NONE',
  passage_count       INT          NOT NULL DEFAULT 0 COMMENT 'Number of passages cited',
  latency_ms          INT          NOT NULL DEFAULT 0 COMMENT 'Server-side processing time in milliseconds',
  faq_id              BIGINT       NULL COMMENT 'FAQ used when answer_source is FAQ',
  feedback            VARCHAR(10)  NULL COMMENT 'NULL | UP | DOWN',
  created_at          DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Question time',
  PRIMARY KEY (id),
  KEY idx_qa_user (user_id),
  KEY idx_qa_course (course_id),
  KEY idx_qa_faq (faq_id),
  KEY idx_qa_source (answer_source),
  KEY idx_qa_created (created_at),
  CONSTRAINT fk_qa_user FOREIGN KEY (user_id) REFERENCES sys_user (id),
  CONSTRAINT fk_qa_course FOREIGN KEY (course_id) REFERENCES course (id) ON DELETE SET NULL,
  CONSTRAINT fk_qa_faq FOREIGN KEY (faq_id) REFERENCES faq (id) ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci
  COMMENT = 'Query history and aggregates source for statistics';

-- ---------------------------------------------------------------------
-- 7. qa_citation : passages actually shown for a query
-- ---------------------------------------------------------------------
CREATE TABLE qa_citation (
  id        BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Primary key',
  qa_log_id BIGINT       NOT NULL COMMENT 'Parent query log',
  chunk_id  BIGINT       NOT NULL COMMENT 'Chunk shown to the student',
  rank_no   INT          NOT NULL COMMENT '1-based rank of the passage in the response',
  score     DECIMAL(6,4) NOT NULL COMMENT 'Rerank score actually shown',
  PRIMARY KEY (id),
  KEY idx_citation_log (qa_log_id),
  KEY idx_citation_chunk (chunk_id),
  CONSTRAINT fk_citation_log FOREIGN KEY (qa_log_id) REFERENCES qa_log (id) ON DELETE CASCADE,
  CONSTRAINT fk_citation_chunk FOREIGN KEY (chunk_id) REFERENCES doc_chunk (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci
  COMMENT = 'Cited passages per answered query; rows disappear with their chunk';

-- ---------------------------------------------------------------------
-- 8. sys_audit_log : before/after snapshots for every state change
-- ---------------------------------------------------------------------
CREATE TABLE sys_audit_log (
  id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT 'Primary key',
  user_id     BIGINT      NULL COMMENT 'Actor, NULL for system actions',
  module      VARCHAR(30) NOT NULL COMMENT 'USER | COURSE | DOCUMENT | FAQ | QA | SYSTEM',
  action      VARCHAR(40) NOT NULL COMMENT 'CREATE | UPDATE | DELETE | STATUS | VISIBILITY | FEEDBACK ...',
  target_id   BIGINT      NULL COMMENT 'Affected row id',
  before_json MEDIUMTEXT  NULL COMMENT 'JSON snapshot before the change',
  after_json  MEDIUMTEXT  NULL COMMENT 'JSON snapshot after the change',
  created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Time of the change',
  PRIMARY KEY (id),
  KEY idx_audit_user (user_id),
  KEY idx_audit_created (created_at),
  KEY idx_audit_module (module, action),
  CONSTRAINT fk_audit_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci
  COMMENT = 'Audit trail of all state changes';

-- Note: sys_stat_daily is intentionally NOT created. All statistics are
-- computed from qa_log / qa_citation / course_document with SQL aggregation.
