# Campus Q&A — Intelligent Course Material Q&A and Knowledge Retrieval System

Topic 5 project for the Software Project Training course. Instructors upload course materials
(PDF / DOCX / TXT / MD); the system extracts the text, splits it into searchable chunks and lets
students ask natural-language questions and receive **the most relevant passages with citations to
the source document, page and heading**. Frequently asked questions maintained by instructors are
answered first and verbatim. Every query is logged so instructors and administrators can see what
students actually struggle with.

This is a **retrieval system, not a chatbot**. Correct citations matter more than fluent prose.
The default answer generator is extractive and needs **no API key**; an optional OpenAI-compatible
LLM can be switched on in configuration and falls back to the extractive answer on any failure.

> 检索式课程材料问答系统：上传课程资料 → 自动解析、分块、建索引 → 学生提问 → 返回带文档、页码和标题路径的引用片段；FAQ 优先；所有问答留痕，供教师与管理员统计分析。

## What is in the box

| Area | Highlights |
| --- | --- |
| Accounts & roles | Three roles with strict isolation: `STUDENT`, `INSTRUCTOR`, `ADMIN`; BCrypt passwords; JWT (12 h) |
| Courses | Course = category; admin CRUD; an instructor owns a course; deleting a course with documents is refused |
| Materials | Upload by extension **and** magic bytes; 20 MB cap; SHA-256 dedupe per course; async parsing on a bounded 2-thread pool (queue 50) |
| Parsing | PDFBox 3 page-by-page PDF, POI XWPF DOCX (heading path + tables), TXT/MD with UTF-8 → GBK fallback; scanned PDFs fail with a readable message |
| Chunking | Deterministic, target 600 / max 900 / overlap 120, sentence-boundary cuts, min 40 merge, cap 3000 chunks |
| Retrieval | MySQL 8 `ngram` full-text candidates → LIKE fallback only on zero hits → Java rerank with the fixed `0.55 / 0.30 / 0.15` formula → top 5 |
| Answering | FAQ first (exact normalised match, then keyword coverage ≥ 0.6 with ≥ 3 terms) → extractive answer with `[1] [2]` markers → optional LLM with `LLM_FALLBACK` |
| Citation UI | Document title, course, page, heading, score, escaped/highlighted snippet, "View in document" (`#page=N`), full-chunk drawer, thumbs up/down |
| Instructor console | My materials (upload/progress, polling every 2 s, re-index, chunk inspector, download, delete, visibility), FAQ CRUD, **Low-satisfaction queue with prefilled Convert-to-FAQ**, course statistics |
| Admin console | Courses, users & roles, repository-wide documents, visibility moderation, global statistics, Excel export of the query log |
| Audit | Every state change writes `sys_audit_log` with before/after JSON |
| No extra infrastructure | MySQL 8 is the only external service. No Redis, Elasticsearch, vector database, Docker or message queue. |

## Repository layout

```
qa-system/
  README.md
  AI_USAGE_LOG.md
  .gitignore
  sql/
    01_schema.sql              # idempotent DROP + CREATE of the 8 tables (see design note)
    02_seed.sql                # 6 accounts, 2 courses, 8 FAQs, 1 audit row
  docs/
    api.md                     # every endpoint with request / response examples
    design.md                  # ER diagram, chunking strategy, ranking formula, flows
    change-request.md          # mid-term CR-5A / CR-5B traceability and verification
    test-evidence.md           # real verification commands and outputs
  report/
    Project_Report.docx        # final project report (requirements, design, tests, AI log)
    Defense_Slides.pptx        # 18-slide defense deck
    screenshots/               # UI screenshots used in the report and slides
  samples/
    data-structures-stack.md
    operating-system-scheduling.md
    database-normalization.txt
    operating-system-scheduling-guide.pdf     # generated (3 pages, mixed Chinese/English)
    database-normalization-notes.docx         # generated (headings + table)
  backend/
    pom.xml
    src/main/java/com/campus/qa/...
    src/main/resources/application.yml
  frontend/
    package.json
    vite.config.js
    src/...
```

Backend package layout mirrors the brief:

```
com.campus.qa
  common/      R, PageResult, BizException, GlobalExceptionHandler, Role, DocStatus, LoginUser, UserContext, ...
  config/      WebMvcConfig, MybatisPlusConfig, JacksonConfig, PasswordConfig, AsyncConfig, QaProperties
  security/    JwtUtil, AuthInterceptor, @RequireRole
  entity/ mapper/ dto/ vo/
  parse/       DocumentParser, PdfParser, DocxParser, TextParser, ParserFactory, TextChunker
  retrieval/   Tokenizer, RetrievalService(+Impl), RetrievalScorer, PassageHighlighter,
               AnswerGenerator, ExtractiveAnswerGenerator, LlmAnswerGenerator
  service/     AuthService, CourseService, UserService, DocumentService, IndexService, QaService,
               FaqService, StatsService, AuditService
  controller/  Auth, Course, User, Document, Qa, Faq, Stats, Dev
```

## Demo accounts

All passwords are stored as BCrypt hashes in `sql/02_seed.sql`.

| Username | Password | Role | Notes |
| --- | --- | --- | --- |
| `admin` | `admin123` | `ADMIN` | Courses, users, repository, global stats |
| `instructor1` | `instructor123` | `INSTRUCTOR` | Dr. Zhang Wei — owns CS204 Data Structures & Operating Systems |
| `instructor2` | `instructor123` | `INSTRUCTOR` | Prof. Li Na — owns CS301 Database Systems |
| `student1` | `student123` | `STUDENT` | Wang Fang |
| `student2` | `student123` | `STUDENT` | Chen Jie |
| `student3` | `student123` | `STUDENT` | Liu Yang |

New accounts created by the admin and reset passwords use the default password `123456`.

## Prerequisites

- JDK 17 (tested with Microsoft Build of OpenJDK 17.0.21)
- Maven 3.9+ (tested with 3.9.9)
- MySQL 8.0+ (tested with 8.0.40; the `ngram` parser and window functions are required)
- Node.js 18+ and npm (tested with Node 24 and npm 11; Vite 5 is pinned in `package.json`)

## Quick start (about 5 minutes)

### 1. Create the database

```bash
mysql -u root -p --default-character-set=utf8mb4 < sql/01_schema.sql
mysql -u root -p --default-character-set=utf8mb4 < sql/02_seed.sql
```

Both scripts are idempotent: `01_schema.sql` drops and recreates `campus_qa`, and `02_seed.sql`
truncates and re-inserts the demo rows. They can be run back to back repeatedly.

The backend connects with `DB_USERNAME` (default `root`) and `DB_PASSWORD` (default `123456`) to
`jdbc:mysql://localhost:3306/campus_qa`. Override them with environment variables or edit
`backend/src/main/resources/application.yml`. The JDBC URL uses `serverTimezone=Asia/Dhaka`; change
it if your MySQL session timezone differs.

### 2. Start the backend

```bash
cd backend
mvn spring-boot:run
```

The API listens on <http://localhost:8080>. Uploads are stored under `backend/uploads/yyyyMM/`
(relative to the working directory) and the database stores only the relative path.

To enable the demo convenience endpoint that indexes `samples/` automatically, start with the
`demo` profile (the samples folder resolves to `../samples` when run from `backend/`):

```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=demo
```

Then, after logging in as the administrator:

```bash
curl -X POST http://localhost:8080/api/dev/index-samples \
  -H "Authorization: Bearer <ADMIN_TOKEN>"
```

The endpoint is only registered with the `demo` profile and requires an `ADMIN` token. It imports
the five sample files on behalf of the owning instructors, skips duplicates and starts indexing
asynchronously. Poll `GET /api/documents` until every status is `INDEXED`.

### 3. Start the frontend

```bash
cd frontend
npm install
npm run dev
```

Open <http://localhost:5173> (Vite proxies `/api` to `http://localhost:8080`).

### 4. Try it

1. Sign in as `student1` / `student123`.
2. Open **Ask a question**, choose a course or leave **All courses**, and ask for example
   `Explain round robin scheduling` or `什么是 3NF？`. The scope line under the selector confirms
   whether the whole repository, or only the selected course, is searched.
3. Check the **Sources** list: document title, course, page, heading, score, highlighted snippet.
   **View in document** opens the PDF/TXT inline at `#page=N`; **Show full chunk** opens the stored
   chunk text.
4. Sign in as `instructor1` / `instructor123` to upload materials, watch indexing, inspect chunks,
   maintain FAQs, open **Low-satisfaction** to review "Not helpful" questions and convert one into
   an FAQ with the prefilled form, and see statistics.

## Configuration

`backend/src/main/resources/application.yml`:

| Property | Default | Meaning |
| --- | --- | --- |
| `server.port` | `8080` | HTTP port |
| `spring.servlet.multipart.max-file-size` | `20MB` | Hard upload cap enforced by Spring |
| `app.upload-dir` | `./uploads` | Local storage root; DB stores `yyyyMM/uuid.ext` |
| `app.samples-dir` | `../samples` | Folder read by the demo endpoint |
| `jwt.secret` | demo value | Override with `JWT_SECRET` (≥ 32 bytes) |
| `jwt.expiry-hours` | `12` | Token lifetime |
| `qa.answer.mode` | `extractive` | `extractive` or `llm` |
| `qa.llm.enabled` | `false` | Master switch; no API key is needed when false |
| `qa.llm.base-url` / `api-key` / `model` | OpenAI defaults | OpenAI-compatible endpoint (`POST {base-url}/chat/completions`) |
| `qa.llm.timeout-seconds` | `20` | LLM request timeout |
| `qa.retrieval.candidate-limit` / `like-limit` / `top-k` / `min-score` / `proximity-window` | `50` / `20` / `5` / `0.15` / `200` | Retrieval tunables |
| `qa.chunking.target` / `max` / `overlap` / `min` / `max-chunks` | `600` / `900` / `120` / `40` / `3000` | Chunking tunables |

To enable the optional LLM path:

```yaml
qa:
  answer:
    mode: llm
  llm:
    enabled: true
    base-url: https://api.openai.com/v1
    api-key: ${QA_LLM_API_KEY:}
    model: gpt-4o-mini
```

or run with `--qa.llm.enabled=true --qa.answer.mode=llm`. With a bad key or an unreachable
provider, the request still returns HTTP 200 with an extractive answer and
`answerSource: "LLM_FALLBACK"`; the failure is logged, never returned as a 500.

## How it works (short version)

```
upload -> bounded executor -> parse -> chunk (page/heading aware) -> doc_chunk + ngram FULLTEXT
question -> normalise -> FAQ exact / keyword -> else
          MySQL ngram candidates (<=50) -> LIKE fallback only if none -> Java rerank (0.55/0.30/0.15)
          -> drop score < 0.15 -> top 5 -> extractive or LLM answer -> qa_log + qa_citation
```

- **FAQ first**: exact normalised match against active FAQs for the course; otherwise FAQ keyword
  coverage ≥ 0.6 when the query has at least 3 tokenizer terms. The answer is returned verbatim and
  `faq.hit_count` is incremented.
- **Retrieval**: candidates are `INDEXED` documents, `PUBLIC`, plus the viewer's own private
  documents (and an administrator's full view). The SQL is documented in
  `backend/src/main/java/com/campus/qa/mapper/DocChunkMapper.java`.
- **Ranking** (exactly as required): `score = 0.55 * matchNorm + 0.30 * coverage + 0.15 * proximity`.
  `matchNorm` normalises the MySQL relevance to the best candidate; `coverage` is the weighted
  matched-term ratio where a term found in the heading counts double in both numerator and
  denominator; `proximity` is 1.0 when every matched term fits in a 200-character window, else 0.
  Candidates below 0.15 are dropped; the top 5 remain.
- **Highlighting** happens at query time: text is HTML-escaped first, matched terms are wrapped in
  `<em>`, overlapping matches are merged, the snippet is at most 240 characters around the first
  hit with a 40-character lead-in, and surrogate pairs are never split.
- **Chunking** is deterministic and described in `docs/design.md`; chunks store clean text only.
- **Audit**: upload, indexing state changes, re-index, delete, visibility, FAQ CRUD, user and
  course changes, password changes/resets and feedback all write `sys_audit_log`.

## Mid-term change request (CR-5A / CR-5B)

The course mid-term change request added two linked features for Topic 5:

- **CR-5A — feedback loop.** Every student answer can be rated **Helpful** / **Not helpful**; the
  rating is stored in `qa_log.feedback` (audited). Instructors and administrators get a
  **Low-satisfaction** page with the questions marked not helpful, scoped to their courses. The
  **Convert to FAQ** action opens the FAQ editor with the course, question and previous answer
  prefilled; saving inserts a regular official FAQ, so the next identical/related student question
  gets it verbatim before passage retrieval. The **Statistics** page also shows the not-helpful
  count and rate.
- **CR-5B — course-scoped filtering.** Students can choose a course in **Ask a question**. The
  selected `courseId` is enforced in both FAQ matching and passage retrieval SQL, so no FAQ or
  passage from another course can be returned. The UI shows the active scope under the selector, and
  scoped FAQ results display the FAQ's course.

Notable existing schema: `qa_log.feedback` was already present in `sql/01_schema.sql`, so no
migration was needed for CR-5A. The full acceptance matrix, test commands and evidence are in
[`docs/change-request.md`](docs/change-request.md).

## API

The complete endpoint list with request/response examples is in [`docs/api.md`](docs/api.md).
All endpoints return the envelope `{ "code": 200, "msg": "success", "data": ... }`; errors use the
matching HTTP status and the same JSON shape. Authentication is `Authorization: Bearer <token>`.

One deliberate exception: `GET /api/documents/{id}/file` can also be opened in a browser tab that
cannot send headers, so it accepts `?token=<token>`. The interceptor only allows this query token
for that endpoint, and `DocumentService.assertCanRead` is still applied. The frontend uses it for
**View in document** and downloads.

## Verification

The full acceptance sweep (including real curl outputs) is recorded in
[`docs/test-evidence.md`](docs/test-evidence.md). Build commands:

```bash
cd backend && mvn -q -DskipTests compile
cd frontend && npm run build
```

Key checks to reproduce quickly:

```bash
# 401 without a token
curl -i http://localhost:8080/api/courses

# login
curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"student1","password":"student123"}'

# student hitting an admin endpoint -> 403
curl -i http://localhost:8080/api/users -H "Authorization: Bearer <STUDENT_TOKEN>"

# FAQ exact match
curl -s -X POST http://localhost:8080/api/qa/ask \
  -H "Content-Type: application/json" -H "Authorization: Bearer <STUDENT_TOKEN>" \
  -d '{"question":"What is ACID?"}'

# garbage question -> HTTP 200, answerSource NONE, passages []
curl -s -X POST http://localhost:8080/api/qa/ask \
  -H "Content-Type: application/json" -H "Authorization: Bearer <STUDENT_TOKEN>" \
  -d '{"question":"zzzz qqqq xxxx"}'
```

## Design decisions worth defending

1. **Retrieval stays behind `RetrievalService`; answer generation behind `AnswerGenerator`.** A
   change request (synonyms, FAQ-answer search, confidence score) should touch one class, not the
   controllers or the UI contract.
2. **Two-phase retrieval.** MySQL full-text gives recall quickly; the Java reranker applies the
   exact formula the course requires and can be unit-tested without a database. The LIKE fallback
   deliberately favours correctness over speed and only runs on zero-hit queries.
3. **FAQ before retrieval.** Standard answers are predictable and cheap; a keyword-coverage rule
   catches near-matches without an embedding model.
4. **Citations are verified, not generated.** Every answer shown to the student is accompanied by
   stored chunk references (`qa_citation`), and the UI can open the original file at the cited page
   and the complete chunk text.
5. **Async indexer with a bounded queue.** Upload returns immediately; a full queue turns the
   document `FAILED` with "Indexer busy, retry later" instead of blocking request threads or
   silently dropping work.
6. **One place for document scope checks.** `DocumentService.assertCanManage` and
   `assertCanRead` are the only ownership/visibility checks; controllers and other services call
   them.
7. **Statistics from SQL.** Rates, medians (window functions), top questions and top cited
   documents are aggregated by MySQL; Java only assembles the response.
8. **No silent library substitutions.** The stack is Spring Boot 3.2.12, MyBatis-Plus 3.5.7, JJWT
   0.11.5, PDFBox 3.0.3, POI 5.2.5, Vue 3 + Vite 5 + Element Plus + Pinia + axios.

## Notes and limitations

- Scanned PDFs without a text layer are rejected with "No extractable text (the PDF is probably
  scanned)"; OCR is explicitly out of scope.
- `sys_stat_daily` is not created: statistics are computed from `qa_log` / `qa_citation` /
  `course_document` at query time, as required. The schema therefore has **eight** tables (the
  brief says "9 tables" but lists this one as not needed).
- Deleting a document removes its chunks, the citations that pointed at them and the stored file;
  the `qa_log` rows remain for audit/statistics but no longer cite the deleted material.
- MySQL's `ngram` parser also tokenises Latin text into n-grams, so full-text candidates can
  include partial-word matches; the Java coverage/proximity reranker is what preserves precision.
- The Vite dev server proxies `/api` to port 8080. For a production deployment, serve `frontend/dist`
  behind a reverse proxy that forwards `/api` to the backend.
- The file preview endpoint puts the JWT in the query string because browser tabs cannot attach an
  `Authorization` header. That is a deliberate, documented tradeoff for a local demo; a production
  system would use a short-lived signed URL instead.

## Related documents

- [`docs/design.md`](docs/design.md) — ER diagram, flows, chunking and ranking details
- [`docs/api.md`](docs/api.md) — endpoint reference with examples
- [`docs/change-request.md`](docs/change-request.md) — CR-5A / CR-5B acceptance matrix and evidence
- [`docs/test-evidence.md`](docs/test-evidence.md) — commands and observed outputs
- [`report/Project_Report.docx`](report/Project_Report.docx) — final project report
- [`report/Defense_Slides.pptx`](report/Defense_Slides.pptx) — defense presentation
- [`AI_USAGE_LOG.md`](AI_USAGE_LOG.md) — what AI generated, what went wrong and how it was fixed

## License

Course project — free to use for learning and demonstration.
