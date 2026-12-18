# AI Usage Log

This project was built with heavy AI assistance, and I am responsible for every line I submit. The
notes below record where AI was used, what it got wrong and how each problem was found and fixed.

## Tools used

- **DeepSeek Harness (DeepSeek coding agent)** — generated the backend and frontend code, the SQL
  scripts, documentation and the throwaway sample-generation scripts (Python `python-docx` and a
  DOCX→PDF conversion), and ran the build/verification commands.
- **Manual review** — every module was read through and the acceptance criteria were re-run by hand
  against the running backend and MySQL database.

## Modules that used AI assistance

- Backend: Spring Boot skeleton, MyBatis-Plus mappers, JWT interceptor, document parsing/chunking,
  retrieval/reranking, FAQ-first Q&A, statistics, Excel export, audit log.
- Frontend: Vue 3 + Vite scaffold, Pinia store, router, layout, student Ask/History pages and the
  instructor/admin consoles.
- Database: `sql/01_schema.sql` and `sql/02_seed.sql` (BCrypt hashes were generated with a small
  local script, not written by hand).
- Documentation: README, API reference, design document, this log.

## Specific AI mistakes and how they were fixed

1. **Wrong Apache POI method name in the DOCX parser.** The first draft called
   `XWPFStyle.getBasedOn()`, which does not exist in POI 5.2.5. `mvn compile` failed with
   "cannot find symbol". I inspected the class with `javap` and replaced the call with
   `getBasisStyleID()`. Verified by recompiling.
2. **Reranker heading-weight bug.** A draft of `RetrievalScorer` contained a stub helper that made
   the heading check always false, so terms in a heading were never weighted double. Found during a
   read-through before the first test; removed the stub and computed `inHeading = heading.contains(term)`
   directly. The weighting is applied to both the matched weight and the total weight so coverage
   stays in `[0, 1]`.
3. **Compile error in the FAQ mapper usage.** `FaqService` declared the result of a custom
   paginated mapper as `Page<FaqVO>` while the mapper returns `IPage<FaqVO>`. Compiler error;
   changed the local variable to `IPage` and passed it to `PageResult.of`.
4. **Broken try/catch structure in the text decoder.** The first draft of `TextParser.decode` had a
   nested catch that could not compile; rewritten to one strict UTF-8 decode with a GBK fallback.
   Verified by parsing the GBK fallback path and the UTF-8 path with the sample files.
5. **Junk left in `QaService`.** The first draft imported a non-existent class and left an unused
   helper method. Found during review/compile; both removed. This is exactly the kind of thing the
   course's "zero tolerance for black-box dumping" rule is about, so I re-read the class after
   every later edit.
6. **Indexer deadlock under concurrent writes.** When the demo endpoint submitted five documents at
   once, two indexer threads deadlocked while inserting chunks into the ngram-indexed `doc_chunk`
   table; both documents ended as `FAILED` with "Deadlock found when trying to get lock". Found by
   listing documents after the first sample run and reading the server log. Fixed by taking parsing
   out of the database transaction and wrapping only the short write phase in a
   `TransactionTemplate` with a limited retry on `ConcurrencyFailureException`; a full re-run then
   indexed all five samples with no failures. Before the fix, the fact that this only appeared with
   parallel indexers (not with a single upload) was a good reminder to test the async path under
   load.
7. **Generated SQL missing a space.** The paginated document and FAQ mappers concatenated a shared
   column-list constant with a text block, and the resulting SQL contained `d.updated_atFROM`.
   `GET /api/documents` returned a 500/`BadSqlGrammarException`. Found by the first curl list check;
   fixed by putting a trailing space in the two column-list constants and verified by re-running the
   list endpoints and the statistics queries.
8. **Table layout hid key columns.** The first UI build made the instructor and admin tables wider
   than the content area; with a fixed-right Actions column, the visibility switch and status were
   covered by the overlay. Found by opening the pages in a headless browser and inspecting the
   screenshots. Fixed by compressing the columns (combining type/size and pages/chunks, moving the
   timestamps under the title, and widening the actions column); re-verified in the browser. A
   favicon 404 found in the same run was fixed by adding `frontend/public/favicon.svg`.

Additional findings and full command output are recorded in `docs/test-evidence.md`.

## Verification performed

- `mvn -q -DskipTests compile` and `npm run build` from clean working trees.
- Both SQL scripts executed twice in a row against MySQL 8.0.40.
- Manual curl checks for 401/403/400 paths, FAQ exact/keyword answers, passage citations, page
  numbers, duplicate uploads, unsupported files, scanned PDFs, deleted documents and injection-style
  questions.
- Every citation in at least three different questions was opened in the browser (file preview at
  the cited page and the full-chunk drawer).
