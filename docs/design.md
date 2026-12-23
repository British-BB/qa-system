# Design Document — Campus Q&A

## 1. Purpose and scope

Campus Q&A is a retrieval system for course materials. Instructors upload PDF / DOCX / TXT / MD
files, the backend extracts and chunks the text, stores a MySQL `ngram` full-text index, and
answers student questions with grounded passages and source citations. FAQs maintained by
instructors are answered first and verbatim. Every question is logged for statistics.

It is deliberately **not** a chatbot and does not depend on external AI services: the extractive
answer generator works with zero API keys. An optional OpenAI-compatible LLM can be enabled by
configuration and always falls back to the extractive answer.

## 2. Architecture

```
+-----------------------------+        HTTP/JSON        +-----------------------------------+
|  Vue 3 + Vite 5 SPA         |  (Vite proxy in dev)    |  Spring Boot 3.2 (Java 17)        |
|  Element Plus, Pinia,       | ----------------------> |  Controller -> Service -> Mapper  |
|  vue-router (hash), axios   | <---------------------- |  JWT interceptor / @RequireRole   |
+-----------------------------+                         +-----------------+-----------------+
                                                                          |
                                              +---------------------------+---------------------------+
                                              |                           |                           |
                                    +---------+---------+       +---------+---------+       +---------+---------+
                                    | Document parse    |       | Retrieval         |       | Statistics        |
                                    | PDFBox / POI /    |       | full-text -> LIKE |       | SQL aggregation   |
                                    | TXT decoder;      |       | -> Java rerank    |       | (qa_log/citation) |
                                    | TextChunker       |       | -> AnswerGenerator|       |                   |
                                    +---------+---------+       +---------+---------+       +---------+---------+
                                                                          |
                                                                +---------+---------+
                                                                |  MySQL 8 (campus_qa)|
                                                                |  ngram FULLTEXT     |
                                                                +---------------------+
```

- **Infrastructure**: MySQL 8 is the only external service. Uploaded files live on local disk under
  `app.upload-dir` (`./uploads/yyyyMM/<uuid>.<ext>`); the database stores only the relative path
  `yyyyMM/<uuid>.<ext>`.
- **Indexing runs asynchronously** on a bounded `ThreadPoolTaskExecutor` (`indexExecutor`):
  `core=2`, `max=2`, `queue=50`, abort policy. Upload returns immediately. If the queue is full the
  document is marked `FAILED` with `parse_error = "Indexer busy, retry later"`.
- **All timestamps** are `DATETIME DEFAULT CURRENT_TIMESTAMP`; `created_at` / `updated_at` are also
  filled in Java for entities that use MyBatis-Plus `MetaObjectHandler`.

## 3. Roles and permissions

| Capability | STUDENT | INSTRUCTOR | ADMIN |
| --- | :---: | :---: | :---: |
| Ask questions, read passages, view own history, give feedback | Yes | Yes | Yes |
| View active courses | Yes | Yes | Yes |
| Upload material | No | Own courses only | Any active course |
| Manage (re-index, delete, visibility, chunks) a document | No | Own uploads only | All documents |
| Manage FAQs | No | Own courses only | Any course |
| View documents list / repository | No | Own uploads only | All + filters |
| Course statistics | No | Own courses only | Global / any course |
| Review low-satisfaction questions and convert them to FAQs | No | Own courses only | Any course |
| Manage courses and accounts | No | No | Yes |
| Demo sample indexing endpoint | No | No | Yes (demo profile only) |

**Enforcement**: role checks are declared with `@RequireRole` on the controller method/class and
handled by `AuthInterceptor`. Ownership and visibility checks for documents exist in exactly two
methods, `DocumentService.assertCanManage(document)` and
`DocumentService.assertCanRead(document)`. FAQ ownership is checked in `FaqService` against the
course owner. User ids and roles are never taken from a request body; they come from the JWT and the
current `sys_user` row.

## 4. Data model

Eight tables are created (the brief's `sys_stat_daily` is explicitly not needed and is computed at
query time instead).

### 4.1 ER diagram (text)

```
sys_user 1 ---< course (owner_id)                 course 1 ---< course_document (course_id)
sys_user 1 ---< course_document (uploader_id)     course_document 1 ---< doc_chunk (document_id)
course 1 ---< faq (course_id)                      sys_user 1 ---< faq (created_by)
sys_user 1 ---< qa_log (user_id)                   course 0..1 ---< qa_log (course_id, nullable)
faq 0..1 ---< qa_log (faq_id, nullable)            qa_log 1 ---< qa_citation (qa_log_id)
doc_chunk 1 ---< qa_citation (chunk_id)            sys_user 0..1 ---< sys_audit_log (user_id)
```

```mermaid
erDiagram
    SYS_USER ||--o{ COURSE : owns
    SYS_USER ||--o{ COURSE_DOCUMENT : uploads
    COURSE ||--o{ COURSE_DOCUMENT : contains
    COURSE_DOCUMENT ||--o{ DOC_CHUNK : indexed_as
    COURSE ||--o{ FAQ : has
    SYS_USER ||--o{ FAQ : creates
    SYS_USER ||--o{ QA_LOG : asks
    COURSE ||--o{ QA_LOG : scopes
    FAQ |o--o{ QA_LOG : answers
    QA_LOG ||--o{ QA_CITATION : cites
    DOC_CHUNK ||--o{ QA_CITATION : cited_by
    SYS_USER |o--o{ SYS_AUDIT_LOG : acts
```

### 4.2 Table notes

| Table | Key points |
| --- | --- |
| `sys_user` | `username` unique; `role ∈ STUDENT/INSTRUCTOR/ADMIN`; `status ∈ ACTIVE/DISABLED`; BCrypt hash |
| `course` | `code` unique; `owner_id → sys_user`; `status ∈ ACTIVE/INACTIVE` |
| `course_document` | unique `(course_id, checksum)`; `status ∈ UPLOADED/PARSING/INDEXED/FAILED`; `visibility ∈ PUBLIC/PRIVATE` (default PUBLIC); `file_type ∈ pdf/docx/txt/md` |
| `doc_chunk` | unique `(document_id, chunk_index)`; `FULLTEXT (content, heading) WITH PARSER ngram`; `content` is clean text only (never HTML) |
| `faq` | `status ∈ ACTIVE/DISABLED`; `keywords` comma separated; `hit_count` incremented on a FAQ answer |
| `qa_log` | `answer_source ∈ FAQ/EXTRACTIVE/LLM/LLM_FALLBACK/NONE`; `feedback ∈ NULL/UP/DOWN`; `course_id` and `faq_id` nullable so history survives course/FAQ deletion |
| `qa_citation` | one row per shown passage with `rank_no` and `score` actually shown; deleted together with the chunk (FK `ON DELETE CASCADE`, service deletes explicitly as well) |
| `sys_audit_log` | `before_json` / `after_json` snapshots; module/action/target/actor |

All foreign keys are indexed. `course_document.checksum` is the SHA-256 of the uploaded bytes; a
duplicate checksum in the same course returns the existing document (`duplicated: true`).

## 5. Document lifecycle

```
UPLOADED --(async parse starts)--> PARSING --(success)--> INDEXED
                                      |
                                      +--(parse error / queue full / too many chunks)--> FAILED
INDEXED / FAILED --(re-index or retry)--> PARSING --> INDEXED | FAILED
Any state --(delete)--> row removed, chunks/citations/files removed
```

- Upload validates the extension allowlist and magic bytes before storing anything.
- The file is stored, the row is inserted with `status=PARSING`, the audit row is written, and the
  indexing job is submitted **after the database transaction commits**
  (`TransactionSynchronization.afterCommit`) so the worker always sees the row.
- Indexing runs in one transaction: delete old chunks/citations → read stored file → parse → chunk
  → insert chunks → update status/counts and audit. On any exception the partial chunks are removed,
  status is set to `FAILED`, `parse_error` is limited to a short readable message, and the full
  stack trace goes to the server log only.
- Re-index is refused while the document is `PARSING`; it also clears old chunks and citations up
  front so a failing re-index never leaves stale searchable chunks.
- Delete removes citations, chunks, the document row and (after commit) the stored file. The
  `qa_log` history row is kept.

## 6. Parsing details

| Format | Implementation | Page / heading information |
| --- | --- | --- |
| PDF | PDFBox 3 `Loader.loadPDF`, `PDFTextStripper` with `sortByPosition`, one page at a time | One block per non-empty page with 1-based `page_no`; a page without a text layer is skipped; < 200 extractable characters overall → `No extractable text (the PDF is probably scanned)` |
| DOCX | POI `XWPFDocument.getBodyElements()` in document order | `Heading 1/2/3` styles (English or `标题`) maintain a heading path, e.g. `Operating System Scheduling / 5. Round Robin (RR)`; tables are flattened row by row to `cell | cell` lines |
| TXT | Read bytes, strict UTF-8 decode, GBK fallback | One text block, no page/heading |
| MD | Same decoding, line-by-line | `#` headings become the heading path; `*`, backticks and `#` markers are stripped from text; headings are not stored as body text |

The DOCX heading detection matches style ids/names such as `Heading1`, `heading 1`, `标题 2`, and
follows the `basedOn` style link when the style name itself is not a heading name.

## 7. Chunking strategy (`TextChunker`)

Parameters (configurable under `qa.chunking`): **target 600**, **hard max 900**, **overlap 120**,
**minimum 40**, **max chunks 3000**.

1. **Segmentation.** Consecutive parsed blocks with the same `(page_no, heading)` are joined with
   newlines into one segment. A chunk therefore never mixes text from two PDF pages or two headings.
   Whitespace is normalised (CRLF → LF, tabs → space, repeated spaces collapsed, 3+ newlines → 2).
2. **Window.** Starting at `pos`, if at most 600 characters remain, the rest is one chunk. Otherwise
   the chunker searches for a sentence boundary inside the *last 30%* of the target window
   (`pos+420 … pos+600`). Boundaries are `。！？；`, `.!?;` (a full stop between two digits is not a
   boundary, so decimals are not split) and blank lines (`\n\n`). If none exists, it extends to the
   hard maximum (900) and searches the last 30% of that window (`pos+630 … pos+900`). If there is
   still no boundary, it hard-cuts at 900.
3. **Word / number safety.** A hard cut is moved backwards to the start of the current Latin
   word/number (bounded to 50 characters to avoid unbounded scans). Sentence punctuation cuts are
   naturally word-safe. Surrogate pairs are never split (this also protects 4-byte CJK extensions and
   emoji).
4. **Overlap.** The next window starts at `end - 120`, then moves backwards to the start of the
   current Latin word so the overlap never begins in the middle of a word. If the overlap would
   make no progress, the next start is `end`.
5. **Minimum length.** After all segments are split, any chunk shorter than 40 characters is merged
   into its previous chunk (newline separated) and the metadata of the previous chunk (page/heading)
   is kept; a short first chunk is prepended to the next chunk. A document whose only chunk is under
   40 characters fails with "The document contains too little text to index (minimum 40 characters)."
   Merging a short tail into a previous chunk can exceed 900 by less than 40 characters; this is the
   only case where the hard maximum is not strictly enforced, and it exists to satisfy the "never
   emit under 40" rule.
6. **Cap.** More than 3000 chunks fails the document with a readable message naming the limit.
7. **Stored fields.** `chunk_index` is reassigned sequentially from 0 per document; `page_no` is set
   for PDF, `heading` for DOCX/MD (truncated to 255 chars); `char_count` uses Unicode code points.
   Chunk text is always clean text; `<em>` markup is generated at query time and never stored.

This is deterministic: the same file and the same configuration always produce the same chunks.

## 8. Question processing

### 8.1 Normalisation and validation

- Trim, collapse whitespace, lowercase Latin letters, strip trailing punctuation
  (`\p{Punct}`, `。！？；，、：…`).
- The raw trimmed question must be **2–200 characters**; otherwise HTTP 400 with a readable message.
  The normalised question must still contain at least 2 characters.
- If `courseId` is supplied it must exist and be `ACTIVE`. It is passed to **both** the FAQ lookup
  and the passage retrieval query, so the answer is strictly limited to that course's active FAQs and
  documents (CR-5B). Without it, all active courses are searched.

### 8.2 Tokenizer

- Lowercase; Latin runs are split on non-letters; single letters and English stopwords are dropped.
- CJK (Han/Kana/Hangul) runs produce **overlapping bigrams**, e.g. `进程调度` → `进程, 程调, 调度`.
  A single CJK character is kept only when the whole question is that one character.
- Terms are deduplicated in order and capped at **12**.

### 8.3 FAQ first

1. Fetch active FAQs (optionally restricted to the course), ordered by id.
2. Exact match: normalised question equals the normalised FAQ question → `matchType=EXACT`.
3. Keyword match: only when the query has ≥ 3 tokenizer terms; each FAQ keyword (split on comma /
   Chinese comma / ideographic comma / semicolon) counts as covered when its normalised form is a
   substring of the normalised question or all its tokenizer terms appear in the query terms.
   The FAQ with the highest coverage ≥ **0.6** wins (ties keep the lowest id) → `matchType=KEYWORD`.
4. On a hit, the FAQ answer is returned verbatim, `answer_source=FAQ`, `hit_count` is incremented,
   one `qa_log` row is written with `faq_id`, no passages are returned and the `faq` object carries
   the matched question, answer and `matchType`. No LLM call happens.

### 8.4 Passage retrieval (`RetrievalService`)

1. **Candidates (MySQL)**: `MATCH(content, heading) AGAINST (<terms joined by spaces> IN BOOLEAN
   MODE)`, scoped to `status='INDEXED'`, `visibility='PUBLIC'` or the viewer's own uploads (an
   administrator also sees private documents), optional `course_id`, optional `LIMIT 50`.
2. **LIKE fallback**: only when the full-text query returns zero rows, search the three longest
   terms with `LOWER(content) LIKE '%term%' OR LOWER(heading) LIKE '%term%'` under the same scope,
   `LIMIT 20`. This is a deliberate correctness-over-speed tradeoff: it catches single-character
   CJK queries and terms the ngram parser drops. It never runs when full-text already found
   candidates.
3. **Java rerank** with the exact formula below; drop `score < 0.15`; keep the top 5.

### 8.5 Ranking formula (`RetrievalScorer`)

For each candidate with MySQL relevance `rel` and the maximum relevance among candidates `relMax`:

```
matchNorm = relMax > 0 ? min(1, rel / relMax) : 0

weight(term) = 2 if term occurs in heading else 1
matchedWeight = sum(weight(term) for matched terms)
totalWeight   = sum(weight(term) over all query terms)
coverage      = totalWeight == 0 ? 0 : matchedWeight / totalWeight

proximity = 1.0 if every matched term fits inside one 200-character window
            (0.0 otherwise; a single matched term is always 1.0; no matched terms → 0.0)

score = 0.55 * matchNorm + 0.30 * coverage + 0.15 * proximity
```

A term is matched when its lowercased form is a substring of the lowercased content or heading.
Heading terms count double in **both** numerator and denominator, so coverage stays in `[0, 1]`.
The scores are rounded to 4 decimals for storage and display; sorting and thresholding use the
formula value. Ties break by `document_id`, then `chunk_id` for deterministic results.

### 8.6 Answer generation (`AnswerGenerator`)

- **Extractive (default, always available)**: takes the top three passages and builds a plain-text
  answer with a header, `[1] [2] [3]` markers, document title, page (when present), heading (when
  present) and up to 240 characters of clean excerpt per passage, ending with a note pointing to the
  sources list. No HTML is ever stored in the answer.
- **LLM (optional)**: active only when `qa.answer.mode=llm` **and** `qa.llm.enabled=true`. It sends
  an OpenAI-compatible `POST {base-url}/chat/completions` with `model`, `temperature=0.2`, a 20 s
  timeout, at most 5 passages and 3000 characters of context. The system prompt instructs the model
  to answer only from the passages, cite as `[1]`, and reply exactly
  `Not found in the course materials.` when the answer is absent. Any non-200, timeout, malformed
  body or empty content logs a warning and falls back to the extractive generator with
  `answer_source=LLM_FALLBACK`; the HTTP response is still 200 with a useful answer.
- If `qa.answer.mode=llm` but `qa.llm.enabled=false`, the service uses the extractive generator and
  records `answer_source=EXTRACTIVE`; the effective mode stored in `qa_log.mode` is `extractive`.
- No surviving passage → `answer_source=NONE`, `answer` is
  "No matching passage was found in the course materials. Try different keywords.", passages are an
  empty array and the HTTP status is 200.

### 8.7 Highlighting (`PassageHighlighter`)

1. Find the first occurrence of any term (case-insensitive).
2. Choose a window of at most 240 characters around it with a 40-character lead-in; if the content
   is shorter, use all of it; adjust boundaries so surrogate pairs are not split.
3. Escape HTML **first** (`& < > " '`), then wrap matches in `<em>`. All occurrences of all terms
   are found, overlapping/adjacent matches are merged (e.g. `进程` at 0..2 and `程调` at 1..3 become
   one `[0,3)` match), and only escaped text is placed in the output.
4. Add `…` markers when the window is not the whole content.
5. The snippet is produced while answering or while rebuilding a history detail; it is never stored
   in `doc_chunk` or `qa_log`.

## 9. Logging, history and feedback

- Every question writes exactly one `qa_log` row and, when passages are shown, N `qa_citation` rows
  (rank 1..N, the score actually shown). The FAQ hit-count increment, log insert and citation
  inserts happen in one transaction via `TransactionTemplate`.
- The latency stored is the server-side processing time up to the log insert/answer preparation and
  excludes the log insert itself; it never includes time spent waiting for the client.
- `GET /api/qa/history` returns only the caller's rows, paginated, newest first.
- `GET /api/qa/history/{logId}` allows the owner or an administrator; others get 403. Citations are
  joined with their current chunks/documents; if a document was deleted, its citations were
  deleted too and no longer appear as sources.
- Feedback is accepted only from the owner of the log row, is stored as `UP`/`DOWN`, and is audited.
- `GET /api/stats/queries/{logId}` lets an instructor reopen a top question's passages only when the
  log belongs to one of their courses; administrators can open any.
- **CR-5A low-satisfaction queue**: `GET /api/qa/low-satisfaction` returns `feedback='DOWN'` logs,
  newest first, with the same item shape as history plus course name and answer source. Instructors
  only receive logs for courses they own (the optional `courseId` filter is ownership-checked); an
  admin receives all courses. Students receive HTTP 403. The Low-satisfaction page shows the
  question, previous answer, source and course; **Convert to FAQ** opens the existing FAQ editor with
  course, question and previous answer prefilled (a `NONE` answer is left empty), and saving submits
  the ordinary `POST /api/faqs` request. No parallel FAQ table or second FAQ path is created.
- **CR-5B course scope**: the optional `courseId` on `/api/qa/ask` is enforced in both
  `QaService.matchFaq` and the retrieval SQL (full-text and LIKE fallback). The Ask page shows the
  active scope ("Searching only in ..."); FAQ answers also display their course. Scoped requests
  never return a FAQ or passage from another course.

## 10. Statistics (all in SQL)

`StatsService.overview(courseId, from, to)`:

- documents by status and total / pending (UPLOADED+PARSING) / failed / indexed counts;
- sum of `chunk_count`;
- total questions, questions per day (`DATE_FORMAT` + `GROUP BY`);
- answer-source distribution and the rates `noResultRate = NONE / total` and
  `faqHitRate = FAQ / total` (0 when there are no questions);
- low-satisfaction count (`feedback='DOWN'` in the same scope/date filter) and
  `lowSatisfactionRate = lowSatisfactionCount / totalQuestions` (CR-5A);
- median latency with MySQL window functions:
  `AVG(latency_ms)` over the two middle rows of `ROW_NUMBER() OVER (ORDER BY latency_ms)` with
  `COUNT(*) OVER ()`;
- top 10 questions grouped by `normalized_question`, with a representative `MIN(id)` log id so the
  passages originally shown can be reopened;
- top 10 cited documents grouped over `qa_citation` (citations disappear with deleted chunks);
- date filters are inclusive of both `from` and `to` days (`created_at >= from 00:00` and
  `< to+1 day 00:00`), validated as `yyyy-MM-dd`; `from > to` is a 400.

Scope: administrators see everything; instructors are restricted to courses they own. The
instructor course filter is checked against `course.owner_id` and returns 403 for a course they do
not own. Excel export uses EasyExcel over the same filtered, scoped query and streams an `.xlsx`
with the query log columns.

## 11. Security

- **Passwords**: BCrypt (`spring-security-crypto`); never returned in any response (`@JsonIgnore`
  plus VO mapping).
- **JWT**: JJWT 0.11.5, HS256, subject = user id, 12 h expiry. The interceptor reloads the user row
  on every request so role changes and disabling take effect immediately; missing/invalid/expired
  tokens return HTTP 401 JSON.
- **Role checks** only via `@RequireRole`; `AuthInterceptor` writes the 403 envelope.
- **File endpoint**: inline for PDF/TXT/MD, attachment for DOCX, plus `?download=true` to force an
  attachment. Because a browser tab cannot send an Authorization header, this one endpoint also
  accepts `?token=` (matched by a locked-down URI pattern). `assertCanRead` is still enforced.
- **Upload validation**: extension allowlist and content signatures — `%PDF-`, DOCX zip containing
  `word/document.xml`, and text that is not binary and decodes as UTF-8 or GBK. Stored paths use
  UUID names; path traversal is blocked when resolving stored paths against the upload root.
- **XSS**: the SPA renders FAQ/answer/question text with Vue text interpolation; only the server
  snippet is bound with `v-html`, and that snippet is escaped before `<em>` insertion. Questions
  like `<script>alert(1)</script>` are stored/displayed as text and never executed.
- **SQL injection**: MyBatis `#{}` parameters everywhere; the only dynamic SQL is static `<if>` /
  `<foreach>` structure, and LIKE terms come from the tokenizer.
- **Audit**: every state change calls `AuditService.log`, which joins the caller's transaction and
  stores before/after JSON snapshots without passwords or hashes.

## 12. Transactions and concurrency

- Upload/re-index/delete use `@Transactional`; the async index job is scheduled after commit.
- The indexer marks state changes and chunk writes in one transaction; failures clean up chunks and
  write a `FAILED` state. Deleting a document while parsing is safe: the indexer re-checks the row
  and FK constraints/cascades prevent orphan chunks.
- The executor uses an abort policy; a full queue marks the document `FAILED` with the mandated
  message instead of blocking the HTTP thread.
- Statistics and history are read-only queries.
- Two uploads of identical bytes to the same course can race; the unique key `(course_id, checksum)`
  makes one fail, and the service then returns the existing row with `duplicated: true` and removes
  the extra stored file.

## 13. Tradeoffs and extension points

- **LIKE fallback** is intentionally slower but only triggers on zero full-text candidates; ngram
  cannot index single-character CJK queries. This favours correctness for a course demo.
- **Heading double weight** is implemented in both numerator and denominator so the coverage score
  remains a ratio. If a different interpretation is required, change only `RetrievalScorer`.
- **No embeddings/vector store** per the brief. `RetrievalService` and `AnswerGenerator` are
  interfaces; a synonym-aware tokenizer, FAQ-answer search, or a confidence score can be added in
  one class without touching controllers or the UI response shape.
- **FAQ keywords** use substring/term-containment matching rather than a fuzzy library, keeping the
  behaviour transparent for the defense.
- **No OCR** for scanned PDFs. **No full HTML storage**: the highlight is always computed on read.
- **File preview token in query** is a documented demo tradeoff; production would use short-lived
  signed URLs.

## 14. Test strategy

- Backend compilation (`mvn -q -DskipTests compile`) and frontend production build
  (`npm run build`).
- SQL scripts run twice in a row; the app starts against an empty MySQL with no migrations.
- Curl checks of authentication, authorization, validation, upload de-duplication, magic-byte
  rejection, scanned-PDF failure, FAQ-first answers, passage citations/page numbers, history access
  control, feedback and statistics.
- Browser checks of every source action (file at `#page=N`, full-chunk drawer) for at least three
  different questions.
- CR-5B isolation checks: ACID with a CS301 scope returns the CS301 FAQ, while ACID with a CS204
  scope returns no result; a CS301-scoped "stack" question never cites CS204 documents.
- CR-5A browser flow: a student marks an answer **Not helpful**, instructor1 sees only their own
  course's row, the prefilled Convert-to-FAQ dialog creates an official FAQ, and the FAQ appears in
  the FAQ table; student and cross-instructor access is rejected.
- The exact commands and observed outputs are recorded in [`test-evidence.md`](test-evidence.md).

## 15. Mid-term change request traceability (Topic 5)

| Change | Acceptance point | Implementation | Verification |
| --- | --- | --- | --- |
| **CR-5A** Helpful / Not helpful feedback + instructor low-satisfaction list + one-click FAQ conversion | `qa_log` feedback field | `qa_log.feedback` (`UP`/`DOWN`/NULL) already existed in `01_schema.sql`; student feedback endpoint sets and audits it | API test: student can mark answers not helpful; row appears in instructor queue |
| | Backend statistic/filter | `GET /api/qa/low-satisfaction` (role-checked, course-scoped, paginated); overview fields `lowSatisfactionCount` / `lowSatisfactionRate` | API test: instructor1/instructor2 isolation, admin scope, student 403; overview count/rate match |
| | One-click conversion to FAQ with prefilled form | New **Low-satisfaction** instructor/admin page; **Convert to FAQ** opens the FAQ editor prefilled with course/question/answer; save calls `POST /api/faqs` | Browser test: prefill verified, FAQ created in CS204 and visible in FAQ table; no console errors |
| **CR-5B** Course-scoped filtering | Select a course and retrieve only that course's chunks and FAQs | `QaService.ask` validates the active course; `matchFaq` adds `faq.course_id` condition; retrieval full-text/LIKE SQL adds `course_id`; Ask page scope hint | API and browser tests: CS301 ACID FAQ only with CS301 scope; CS204 ACID returns NONE; CS301 stack query cites no CS204 documents |
