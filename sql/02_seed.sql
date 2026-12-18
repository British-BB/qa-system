-- =====================================================================
-- Campus Q&A — demo seed data (02_seed.sql)
-- Run AFTER 01_schema.sql. Idempotent: starts by clearing the data rows.
-- Accounts (plain passwords, all BCrypt hashed in the table):
--   admin       / admin123
--   instructor1 / instructor123   (Dr. Zhang Wei — owns CS204)
--   instructor2 / instructor123   (Prof. Li Na   — owns CS301)
--   student1    / student123
--   student2    / student123
--   student3    / student123
-- =====================================================================

USE campus_qa;

SET FOREIGN_KEY_CHECKS = 0;
TRUNCATE TABLE sys_audit_log;
TRUNCATE TABLE qa_citation;
TRUNCATE TABLE qa_log;
TRUNCATE TABLE faq;
TRUNCATE TABLE doc_chunk;
TRUNCATE TABLE course_document;
TRUNCATE TABLE course;
TRUNCATE TABLE sys_user;
SET FOREIGN_KEY_CHECKS = 1;

-- ---------------------------------------------------------------------
-- Accounts
-- ---------------------------------------------------------------------
INSERT INTO sys_user (id, username, password, real_name, role, email, status) VALUES
  (1, 'admin',       '$2b$10$GSa3H1Ft9ti2HL9zNdagEeDo.LFD33ZNTWMa0PT3LenV4fNAlxiO6', 'System Administrator', 'ADMIN',      'admin@campus.edu',      'ACTIVE'),
  (2, 'instructor1', '$2b$10$wMkSNtPXs2mxQXBzrSbbsu0.lwgHmO5cxNDZfXdJEyIKtlkYYOfHm', 'Dr. Zhang Wei',        'INSTRUCTOR', 'zhang.wei@campus.edu',  'ACTIVE'),
  (3, 'instructor2', '$2b$10$wMkSNtPXs2mxQXBzrSbbsu0.lwgHmO5cxNDZfXdJEyIKtlkYYOfHm', 'Prof. Li Na',          'INSTRUCTOR', 'li.na@campus.edu',      'ACTIVE'),
  (4, 'student1',    '$2b$10$mUyRcAcNZGc2xBixHSbA6.tUuvCF8qm33tOSCrlj9imn2zVzLbuz.', 'Wang Fang',            'STUDENT',    'wang.fang@campus.edu',  'ACTIVE'),
  (5, 'student2',    '$2b$10$mUyRcAcNZGc2xBixHSbA6.tUuvCF8qm33tOSCrlj9imn2zVzLbuz.', 'Chen Jie',             'STUDENT',    'chen.jie@campus.edu',   'ACTIVE'),
  (6, 'student3',    '$2b$10$mUyRcAcNZGc2xBixHSbA6.tUuvCF8qm33tOSCrlj9imn2zVzLbuz.', 'Liu Yang',             'STUDENT',    'liu.yang@campus.edu',   'ACTIVE');

-- ---------------------------------------------------------------------
-- Courses (one instructor owns each course)
-- ---------------------------------------------------------------------
INSERT INTO course (id, code, name, description, owner_id, status) VALUES
  (1, 'CS204', 'CS204 Data Structures & Operating Systems', 'Stacks, queues, processes, threads, CPU scheduling and virtual memory. 数据结构与操作系统课程资料。', 2, 'ACTIVE'),
  (2, 'CS301', 'CS301 Database Systems',  'Relational design, normalization, indexes, transactions and ACID. 数据库系统课程资料。',   3, 'ACTIVE');

-- ---------------------------------------------------------------------
-- FAQs (8 rows: four per course)
-- ---------------------------------------------------------------------
INSERT INTO faq (id, course_id, question, answer, keywords, hit_count, status, created_by) VALUES
  (1, 1, 'What is the difference between a process and a thread?',
      'A process is an executing program with its own address space and resources. A thread is a unit of execution inside a process; threads of the same process share the address space and open files, but each thread has its own program counter, stack and registers. Creating a thread is therefore cheaper than creating a process, while processes are isolated from each other and threads are not.',
      'process,thread,address space,进程,线程', 0, 'ACTIVE', 2),
  (2, 1, 'What are the main CPU scheduling algorithms?',
      'The classic CPU scheduling algorithms are First-Come First-Served (FCFS), Shortest Job First (SJF), Round Robin (RR), Priority Scheduling and Multilevel Feedback Queue (MLFQ). FCFS is simple but suffers from the convoy effect; RR gives every ready process a time slice and favours response time; priority scheduling can starve low-priority processes unless aging is used.',
      'scheduling,algorithm,round robin,fcfs,调度,算法', 0, 'ACTIVE', 2),
  (3, 1, 'What is deadlock?',
      'A deadlock is a situation in which two or more processes wait forever for resources held by each other. It requires four Coffman conditions to hold at the same time: mutual exclusion, hold and wait, no preemption, and circular wait. Deadlocks can be prevented by removing one of these conditions, avoided with the Banker''s algorithm, or detected and recovered from.',
      'deadlock,coffman,banker,死锁', 0, 'ACTIVE', 2),
  (4, 1, 'What is virtual memory?',
      'Virtual memory lets each process use a large, contiguous logical address space even when physical memory is smaller. Pages are moved between disk and RAM on demand, the MMU translates virtual addresses with page tables, and a page fault loads a missing page. It provides isolation and allows more processes to run than fit in physical memory.',
      'virtual memory,paging,page fault,mmu,虚拟内存,分页', 0, 'ACTIVE', 2),
  (5, 2, 'What is database normalization?',
      'Database normalization is the process of organizing relations to reduce redundancy and update anomalies. First normal form (1NF) requires atomic values, second normal form (2NF) removes partial dependencies on a composite key, and third normal form (3NF) removes transitive dependencies so that every non-key attribute depends only on the key.',
      'normalization,1nf,2nf,3nf,anomaly,范式,规范化', 0, 'ACTIVE', 3),
  (6, 2, 'What is the difference between 2NF and 3NF?',
      '2NF removes partial dependencies: every non-key attribute must depend on the whole primary key. 3NF additionally removes transitive dependencies: a non-key attribute must not depend on another non-key attribute. A relation in 3NF is therefore always in 2NF, but the converse is not true.',
      '2nf,3nf,partial dependency,transitive dependency,范式', 0, 'ACTIVE', 3),
  (7, 2, 'What is an index and why is it used?',
      'An index is an auxiliary data structure, usually a B+ tree, that lets the database find rows without scanning the whole table. It speeds up equality lookups, range queries and joins, at the cost of extra storage and slower writes. A covering index can answer a query entirely from the index.',
      'index,b+ tree,query performance,索引', 0, 'ACTIVE', 3),
  (8, 2, 'What is ACID?',
      'ACID describes the four properties of a reliable transaction: Atomicity (all or nothing), Consistency (the database moves from one valid state to another), Isolation (concurrent transactions do not interfere) and Durability (committed changes survive failures).',
      'acid,transaction,atomicity,consistency,isolation,durability,事务', 0, 'ACTIVE', 3);

-- ---------------------------------------------------------------------
-- One audit row recording that the demo data was seeded
-- ---------------------------------------------------------------------
INSERT INTO sys_audit_log (id, user_id, module, action, target_id, before_json, after_json) VALUES
  (1, 1, 'SYSTEM', 'SEED', NULL, NULL, '{"users":6,"courses":2,"faqs":8,"documents":0}');
