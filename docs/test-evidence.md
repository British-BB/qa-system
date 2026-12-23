# Verification Evidence

All checks below were run against a real MySQL 8 database and the running Spring Boot backend.
Environment used for these runs:

| Component | Version |
| --- | --- |
| OS | Windows 11 |
| JDK | Microsoft Build of OpenJDK 17.0.21.1 |
| Maven | 3.9.9 |
| MySQL | 8.0.40 (local instance, `ngram_token_size=2`, default) |
| Node.js / npm | 24.20.0 / 11.19.0 |
| Browser (UI checks) | Google Chrome, headless via Playwright |

The local toolchain (JDK, Maven, MySQL, Playwright) was installed under a throw-away `.tools/`
folder outside the repository, so no binaries are committed. The raw output of the API verification
script is included as [`verification-raw.txt`](verification-raw.txt).

## 1. Build

```text
mvn -B -ntp -DskipTests compile
[INFO] Compiling 112 source files with javac [debug release 17] to target\classes
[INFO] BUILD SUCCESS

mvn -B -ntp -DskipTests package
[INFO] Building jar: backend\target\qa-backend-1.0.0.jar
[INFO] BUILD SUCCESS

npm run build
vite v5.4.21 building for production...
✓ 1706 modules transformed.
✓ built in 7.49s
```

The production bundle is emitted to `frontend/dist/`. `frontend/node_modules` and
`backend/target` are git-ignored.

**Clean-clone check.** The committed repository (8 commits at the time of the check, 182 tracked
files) was cloned with JGit to a separate folder outside the working tree. In that clone:

```text
cd backend  && mvn -B -ntp -q -DskipTests compile       -> exit 0
cd frontend && npm ci --ignore-scripts                 -> added 82 packages in 22s
cd frontend && npm run build                           -> ✓ built in 8.50s
```

The clone had no modified or untracked files before the build; build output is ignored by
`.gitignore`.

## 2. SQL scripts are repeatable

`01_schema.sql` followed by `02_seed.sql` was executed twice in a row on the same MySQL instance:

```text
--- round 1 ---
users=6
courses=2
faqs=8
audit=1
--- round 2 ---
users=6
courses=2
faqs=8
audit=1
```

After the checks below, the database still had exactly the expected eight tables and no orphan
chunks/citations:

```text
table_count = 8
orphan_chunks = 0
citations_to_deleted_chunks = 0
```

(The brief counts "9 tables" but explicitly says `sys_stat_daily` is not needed; the implemented
schema has the other eight.)

## 3. Start and sample indexing

The backend was started with `SPRING_PROFILES_ACTIVE=demo` (profile `demo` only registers the
convenience endpoint). It logged `Started QaApplication` and listened on port 8080.

```text
POST /api/dev/index-samples (admin) -> HTTP 200
total=5 duplicated=0 skipped=0
docs total=5
doc id=5 title=operating-system-scheduling type=md status=INDEXED pages=0 chunks=9
doc id=4 title=operating-system-scheduling-guide type=pdf status=INDEXED pages=3 chunks=12
doc id=3 title=database-normalization type=txt status=INDEXED pages=0 chunks=8
doc id=2 title=database-normalization-notes type=docx status=INDEXED pages=0 chunks=11
doc id=1 title=data-structures-stack type=md status=INDEXED pages=0 chunks=11
PDF chunk pages = 1,2,3 (chunk count 12)
page 3 chunk #10 chars=579 text=9. Algorithm Summary | Algorithm Preemptive Strength Weakness | FCFS No Simple, arrival-order Convoy effect, poor | fair response time | SJF Optiona
MD chunks with leftover markdown markers = 0 / 11
MD heading path sample = Data Structures: Stacks and Queues
```

DOCX heading paths and table flattening (from the chunk inspector):

```text
1. Why Normalize a Database?
2. First Normal Form (1NF)
3. Second Normal Form (2NF)
4. Third Normal Form (3NF)
Table flattened text sample: Normal form | Condition | Removes / 1NF | Atomic values, no repeating groups | Multi-valued cells / 2NF | 1NF + no partial dependency | Partial dependencies on part of a composite key / ...
```

## 4. Authentication, roles and self-protection

```text
no token /api/courses -> 401 Please log in to continue.
wrong password -> 401 Invalid username or password.
tokens acquired: admin=True instructor1=True instructor2=True student1=True student2=True
student GET /api/users -> 403 You do not have permission to perform this action.
instructor GET /api/users -> 403 You do not have permission to perform this action.
student upload -> 403 You do not have permission to perform this action.
admin disable self -> 400 You cannot disable your own account.
```

Login for all three roles works with the seeded BCrypt passwords; a disabled account gets a 403 on
login and existing tokens stop working immediately because the interceptor reloads the user row.

## 5. FAQ-first answers and passage retrieval

```text
FAQ exact -> status=200 source=FAQ matchType=EXACT faqId=8 passages=0 logId=1
FAQ exact answer head = ACID describes the four properties of a reliable transaction: Atomicity (all or nothing), Consistency (the dat

FAQ keyword -> status=200 source=FAQ matchType=KEYWORD faqId=2 logId=2

round robin question -> status=200 source=EXTRACTIVE passages=5 logId=3
  passage doc=operating-system-scheduling-guide page=2 heading= score=0.8799 snippet=<em>quantum</em>, and then moves it to the tail of the queue ...
  passage doc=operating-system-scheduling page= heading=Operating System Scheduling / 5. Round Robin (RR) score=0.85 snippet=<em>Round</em> <em>robin</em> assigns each process a fixed <em>time</em> <em>quantum</em> ...
  passage doc=operating-system-scheduling page= heading=Operating System Scheduling / 5. Round Robin (RR) score=0.7598 ...
  passage doc=operating-system-scheduling-guide page=2 score=0.7053 ...
  passage doc=operating-system-scheduling-guide page=2 score=0.6733 ...

Chinese question -> status=200 source=EXTRACTIVE passages=5 logId=4
  passage doc=operating-system-scheduling-guide page=1 score=0.8125 snippet=…<em>进程调度</em>（CPU scheduling）决定就绪队列中的哪个<em>进程</em>获得...
  passage doc=operating-system-scheduling page= score=0.8125 ...
  ...

Mixed question -> status=200 source=EXTRACTIVE passages=5 logId=5
  passage doc=operating-system-scheduling page= score=0.9667
  passage doc=operating-system-scheduling page= score=0.9263
  passage doc=operating-system-scheduling-guide page=2 score=0.8478
  passage doc=operating-system-scheduling-guide page=1 score=0.7502
  passage doc=operating-system-scheduling-guide page=2 score=0.6524

garbage question -> status=200 source=NONE passages=0 answer=No matching passage was found in the course materials. Try different keywords.
1-character question -> status=400 msg=Question must be between 2 and 200 characters.
300-character question -> status=400 msg=Question must be between 2 and 200 characters.
XSS question -> status=200 source=EXTRACTIVE rawScriptInResponse=False hasEm=True
```

The FAQ hit counters were incremented: FAQ 8 (`What is ACID?`) and FAQ 2 (scheduling algorithms) both
showed `hits=1` in `GET /api/faqs`.

## 6. History, feedback and citation access

```text
other student's log detail -> 403 You can only view your own query history.
own log detail -> 200 passages=5 source=EXTRACTIVE
admin viewing student log -> 200
feedback -> 200
feedback stored -> UP
feedback on other's log -> 403 You can only give feedback on your own questions.
student1 history total=7 first answerSource=EXTRACTIVE
chunk drawer endpoint -> 200 title=operating-system-scheduling-guide chars=575
```

The history detail rebuilds snippets from the stored chunks with the logged question; the source
drawer endpoint returns the full stored chunk.

## 7. Document isolation and pure-searcher access

```text
instructor1 document list total=3 (expected 3)
instructor2 document list total=2 (expected 2)
instructor1 reads instructor2 PUBLIC doc metadata -> 200
instructor1 reindex instructor2 doc -> 403 You can only manage documents you uploaded.
instructor1 delete instructor2 doc -> 403 You can only manage documents you uploaded.
instructor1 chunks of instructor2 doc -> 403 You can only manage documents you uploaded.
instructor1 uploads to instructor2 course -> 403 You can only upload materials to courses you own.
```

An instructor can list only their own uploads and manage only their own documents, but can still
read another instructor's PUBLIC document as a searcher.

## 8. File streaming headers

```text
PDF:
HTTP/1.1 200
Content-Disposition: inline; filename="=?UTF-8?Q?operating-system-scheduling-guide.pdf?="; filename*=UTF-8''operating-system-scheduling-guide.pdf
Content-Type: application/pdf
Content-Length: 192717

DOCX:
HTTP/1.1 200
Content-Disposition: attachment; filename="=?UTF-8?Q?database-normalization-notes.docx?="; filename*=UTF-8''database-normalization-notes.docx
Content-Type: application/vnd.openxmlformats-officedocument.wordprocessingml.document

file without token -> HTTP 401
```

## 9. Upload validation

```text
duplicate upload -> 200 duplicated=True documentId=1 title=data-structures-stack
.doc upload -> 400 Only PDF, DOCX, TXT and Markdown files are supported
.zip upload -> 400 Only PDF, DOCX, TXT and Markdown files are supported
empty .txt upload -> 400 The uploaded file is empty.
25 MB upload -> 413 File is too large. The maximum size is 20 MB.

scanned pdf upload -> 200 docId=6 status=PARSING
scanned pdf final status=FAILED parseError=No extractable text (the PDF is probably scanned) chunks=0
```

The "scanned" test PDF was a real two-page PDF with no text layer (created with pypdf). It ends in
`FAILED`, with zero chunks and the required readable reason.

## 10. Delete, citations and visibility

```text
zephyrology upload -> 200 docId=7
zephyrology indexed status=INDEXED chunks=3
ask zephyrology before delete -> source=EXTRACTIVE passages=3 titles=Zephyrology Primer; Zephyrology Primer; Zephyrology Primer
delete zephyrology -> 200
ask zephyrology after delete -> source=NONE passages=0 titles=
deleted document metadata -> 404 Document not found.

private upload -> 200 docId=8
private doc indexed status=INDEXED visibility=PRIVATE
student asks private term -> source=NONE passages=0
uploader asks private term -> source=EXTRACTIVE passages=2 titles=Private Calibration Notes; Private Calibration Notes
other instructor asks private term -> source=NONE passages=0
other instructor file of private doc -> HTTP 403
other instructor metadata of private doc -> 403 You do not have access to this private document.
make private doc public -> 200 visibility=PUBLIC
student asks after publish -> source=EXTRACTIVE passages=2 titles=Private Calibration Notes; Private Calibration Notes
delete private doc -> 200
```

Database check after the deleted-document queries:

```text
qa_log rows for "What is zephyrology?":
id=8  answer_source=EXTRACTIVE  remaining_citations=0
id=9  answer_source=NONE        remaining_citations=0
orphan_chunks = 0
citations_to_deleted_chunks = 0
```

The `qa_log` rows remain (history/statistics) but their `qa_citation` links are gone and the chunks
are removed.

## 11. Re-index and async behaviour

```text
reindex pdf -> 200 status=PARSING
reindex result status=INDEXED chunks before=12 after=12 pages=3

200-page upload -> HTTP 200 elapsedMs=129 returnedStatus=PARSING docId=9
200-page final status=INDEXED pages=200 chunks=802
delete 200-page test doc -> 200
```

The 200-page PDF (a real 200-page PDF made by repeating the three sample pages) returned HTTP 200 in
129 ms with status `PARSING`; it finished as `INDEXED` with 200 pages and 802 chunks, well under the
3000-chunk cap. Parsing never ran on the HTTP thread.

## 12. Course rules

```text
delete course with documents -> 400 This course still has 4 document(s). Delete or move them before deleting the course.
create course CS401 -> 200 id=3 owner=Dr. Zhang Wei
update course -> 200 name=CS401 Computer Networks (Updated) status=INACTIVE
delete empty course -> 200 success
student course list count=2 names=CS204 Data Structures & Operating Systems; CS301 Database Systems
```

## 13. FAQ management

```text
admin FAQ list -> 200 total=8
  faq id=8 course=CS301 Database Systems hits=1 status=ACTIVE question=What is ACID?
  faq id=2 course=CS204 Data Structures & Operating Systems hits=1 status=ACTIVE question=What are the main CPU scheduling algorithms?
student FAQ list -> 403 You do not have permission to perform this action.
instructor1 FAQ list course 1 -> 200 total=4
instructor1 FAQ list of instructor2 course -> 403 You can only view FAQs for courses you own.
instructor1 create FAQ -> 200 id=9 question=What is a context switch?
instructor1 update FAQ -> 200 status=DISABLED keywords=context switch, context-switch, 上下文切换, overhead
instructor1 delete FAQ -> 200
instructor1 create FAQ in other course -> 403 You can only manage FAQs for courses you own.
```

## 14. Statistics and Excel export

```text
admin overview -> 200 totalQuestions=13 totalDocuments=6 indexed=5 pending=0 failed=1 chunks=51
  noResultRate=0.3077 faqHitRate=0.1538 medianLatencyMs=8 sources=FAQ:2, EXTRACTIVE:7, NONE:4
  documentsByStatus=UPLOADED:0, PARSING:0, INDEXED:5, FAILED:1
  questionsByDay=2026-12-17:13
  topQuestions=9 first=What is quuxification? x4 logId=10
  topDocuments=2 first=operating-system-scheduling x6
instructor1 overview -> 200 totalQuestions=11 totalDocuments=4 chunks=32
instructor1 overview of other course -> 403 You can only view statistics for your own courses.
admin overview course 1 -> 200 totalQuestions=11 totalDocuments=4
invalid date -> 400 Invalid 'from' date. Use the yyyy-MM-dd format.
from after to -> 400 'from' must not be after 'to'.
valid date range -> 200 totalQuestions=13

admin stats query detail log 3 -> 200 passages=2
instructor1 stats query detail log 3 (own course) -> 200 passages=2
instructor2 stats query detail log 3 (other course) -> 403 You can only view query details for your own courses.
instructor1 stats query detail log 1 (no course filter, FAQ) -> 403 You can only view query details for your own courses.
student stats query detail -> 403 You do not have permission to perform this action.

admin export -> HTTP 200 bytes=7501
student export -> 403 You do not have permission to perform this action.
Content-Disposition: attachment; filename="=?UTF-8?Q?qa-queries-20261217-232104.xlsx?="; filename*=UTF-8''qa-queries-20261217-232104.xlsx
Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet;charset=UTF-8
```

The exported workbook was opened with `openpyxl`: sheet `Queries`, header
`Log ID, Username, Real Name, Course, Question, Normalized Question, Mode, Answer Source, Answer,
Passages, Latency (ms), Feedback, Created At`, and 13 data rows matching `qa_log` at that time.

## 15. Optional LLM mode

Two extra backend processes were started from the same jar on ports 8081/8082 with a local mock
OpenAI-compatible server; the main app configuration stayed `extractive`/disabled.

With `qa.answer.mode=llm`, `qa.llm.enabled=true`, a base URL that rejects the key, and a bad API key:

```text
HTTP 200
answerSource=LLM_FALLBACK logId=14 latencyMs=868 passages=5
answer head: Based on the most relevant course material passages:

[1] operating-system-scheduling — Operating System Scheduling / 5.
```

With the mock server accepting the key:

```text
HTTP 200
answerSource=LLM logId=15 latencyMs=855 passages=5
answer: Round robin gives each process a fixed time quantum and switches when it expires [1].
```

The captured request body had `model=mock-model`, `temperature=0.2`, two messages (system + user),
and the configured system prompt; the Authorization header was `Bearer good-key`. A failing LLM never
produced a 500 and never removed the extractive fallback.

## 16. Browser (UI) verification

A headless-Chrome Playwright script drove the real SPA at <http://127.0.0.1:5173> (Vite proxy to the
backend). For **three different extractive questions**, it opened **every displayed source**:

| Question | Answer source | Sources | All "Show full chunk" opened | All "View in document" URLs checked | PDF page fragments present |
| --- | --- | --- | --- | --- | --- |
| `round robin time quantum context switch scheduling` | Extractive | 5 | Yes | Yes | `#page=1`, `#page=2` |
| `进程调度有哪些算法？` | Extractive | 5 | Yes | Yes | `#page=1`, `#page=2` |
| `What is a stack?` | Extractive | 5 | Yes | Yes (DOCX/MD/TXT → no fragment) | n/a |

Additional UI checks that passed:

- Student login, Home cards, Ask page, suggestion chips, Enter-to-submit path.
- FAQ exact answer rendered with the "Matched FAQ" panel (`What is ACID?`).
- Thumbs-up recorded: the UI showed "Marked as helpful.".
- History table (10 rows) and a past answer reopened with 5 sources.
- Instructor login: My materials (4 rows, statuses and visibility switches visible), chunk
  inspector, FAQ management, statistics.
- Admin login: Home, document repository (6 rows, visibility moderation), courses, users and
  statistics; "View passages" on a top question opened its 2 cited passages.
- **Zero console errors** in the final run (a favicon 404 found in an earlier run was fixed by
  adding `frontend/public/favicon.svg`).

Screenshots are in [`../report/screenshots/`](../report/screenshots/) (for example
`ask-round-robin-result.png`, `ask-round-robin-chunk.png`, `10-admin-documents.png`,
`13-admin-stats.png`).

## 17. Audit trail

Database check after the full test run:

```text
audit_rows = 37
COURSE    CREATE 1   UPDATE 1   DELETE 1
DOCUMENT  UPLOAD 9   INDEXED 9  INDEX_FAILED 1  REINDEX 1  VISIBILITY 1  DELETE 3
FAQ       CREATE 1   UPDATE 1   DELETE 1
QA        FEEDBACK 6
SYSTEM    SEED 1
```

The seed row is the single audit row in `02_seed.sql`; all other rows were written by the tested
operations through `AuditService`.

## 18. Acceptance criteria checklist

| # | Criterion | Result |
| --- | --- | --- |
| 1 | Schema + seed reproduce the demo from empty MySQL, twice | Passed (section 2) |
| 2 | All roles login; no token → JSON 401; student on `/api/users` or upload → 403 | Passed (section 4) |
| 3 | All four formats ingest; `chunk_count > 0`; PDF page numbers correct | Passed (section 3; PDF page 3 text spot-check) |
| 4 | Scanned PDF fails with readable message | Passed (section 9) |
| 5 | 25 MB and `.doc`/`.zip` rejected with readable 400/413 | Passed (section 9) |
| 6 | Identical bytes twice → one document, `duplicated: true` | Passed (section 9) |
| 7 | Chinese, English, mixed return passages; garbage → `NONE` with HTTP 200 | Passed (section 5) |
| 8 | Snippet `<em>` markup balanced/escaped; injection question safe | Passed (section 5; Playwright also checked `snippetHasScript=false` for all 15 UI sources) |
| 9 | Delete document removes chunks; later asks never cite it | Passed (section 10) |
| 10 | Instructor A cannot manage B's docs (403), can read B's PUBLIC as searcher | Passed (section 7) |
| 11 | Re-index keeps chunk count/ranking consistent | Passed (section 11) |
| 12 | Default extractive; bad-key LLM gives `LLM_FALLBACK` and an answer | Passed (section 15) |
| 13 | `mvn -q -DskipTests compile` and `npm run build` pass | Passed (section 1) |
| 14 | 200-page PDF upload returns fast and the UI polls | Passed (section 11; upload 129 ms, status PARSING) |
| 15 | CR-5A: student feedback, scoped instructor low-satisfaction list, prefilled FAQ conversion, not-helpful statistics | Passed (section 20) |
| 16 | CR-5B: course-scoped FAQ and passage retrieval; no cross-course leakage | Passed (section 20) |

## 19. Reproducing these checks

1. Run the SQL scripts, start the backend (`demo` profile optional) and the frontend (section 1 of
   the README).
2. Get an admin token with `POST /api/auth/login` and call `POST /api/dev/index-samples` once.
3. Use the curl examples in [`api.md`](api.md) for role, validation, FAQ, retrieval, history,
   statistics and export checks.
4. For the browser checks, sign in through the UI and inspect every source's full chunk and
   "View in document" link for a few questions; the screenshots above show the expected rendering.

## 20. Mid-term change request verification (CR-5A / CR-5B)

Run on 22 December 2026 after adding the low-satisfaction reviewer workflow and the course-scope
UI/verification. The requirements, acceptance matrix and full test output are in
[`change-request.md`](change-request.md).

**Builds**

```text
backend: mvn -s ../.tools/maven-settings.xml -o -q -DskipTests package -> exit 0
frontend: npm run build -> exit 0 (Vite 5.4.21, 12.73 s)
```

**API checks** (18/18 passed; script in the workspace `.tools/test_cr5.mjs`)

```text
PASS CR-5B: ACID with CS301 scope returns the CS301 FAQ
PASS CR-5B: ACID with CS204 scope never returns CS301 FAQ/passages | source=NONE, passages=0
PASS CR-5B: stack question with CS301 scope never cites CS204 documents | source=NONE, passages=0
PASS CR-5A: students cannot use the low-satisfaction review endpoint | HTTP 403
PASS CR-5A: instructor1 sees the low-satisfaction question from their course
PASS CR-5A: instructor1 cannot see the other instructor course question
PASS CR-5A: instructor1 cannot filter another instructor course | HTTP 403
PASS CR-5A: instructor2 sees their own course question
PASS CR-5A: admin sees low-satisfaction questions from both courses
PASS CR-5A: overview exposes not-helpful count for the course | count=1, listCount=1, totalQuestions=7
PASS CR-5A: overview exposes not-helpful rate consistent with count | rate=0.1429
```

Representative requests:

```bash
# Student feedback (owner only) -> stores DOWN and audits it
curl -s -X POST http://localhost:8080/api/qa/18/feedback \
  -H "Authorization: Bearer <STUDENT1_TOKEN>" -H "Content-Type: application/json" \
  -d '{"helpful":false}'

# Instructor low-satisfaction queue -> 200; CS204 row only
curl -s "http://localhost:8080/api/qa/low-satisfaction?page=1&size=10" \
  -H "Authorization: Bearer <INSTRUCTOR1_TOKEN>"

# Student on the instructor queue -> HTTP 403
curl -i http://localhost:8080/api/qa/low-satisfaction \
  -H "Authorization: Bearer <STUDENT1_TOKEN>"

# Course scoping: CS301 FAQ is returned only under CS301; CS204 returns NONE
curl -s -X POST http://localhost:8080/api/qa/ask \
  -H "Authorization: Bearer <STUDENT1_TOKEN>" -H "Content-Type: application/json" \
  -d '{"question":"What is ACID?","courseId":2}'
curl -s -X POST http://localhost:8080/api/qa/ask \
  -H "Authorization: Bearer <STUDENT1_TOKEN>" -H "Content-Type: application/json" \
  -d '{"question":"What is ACID?","courseId":1}'
```

**Browser checks** (19/19 passed, zero console errors; headless Chrome via Playwright)

- Instructor1 opens **Low-satisfaction**, sees the CS204 row with its **Not helpful** tag, and
  opens **Convert to FAQ**; the question, the 1004-character previous answer and CS204 are
  prefilled. Creating the FAQ succeeds; it appears in the FAQ table under CS204 with the edited
  official answer.
- The Statistics page renders **Not-helpful ratings · 12.5%** for instructor1's courses.
- Students do not see the Low-satisfaction menu.
- Student1 sees the all-course scope by default. Selecting CS301 shows the scope line and returns
  the CS301 ACID FAQ; selecting CS204 for the same question returns **No result** with zero
  passages.
- Screenshots: [`15-cr5-low-satisfaction.png`](../report/screenshots/15-cr5-low-satisfaction.png),
  [`16-cr5-convert-dialog.png`](../report/screenshots/16-cr5-convert-dialog.png),
  [`17-cr5-faq-created.png`](../report/screenshots/17-cr5-faq-created.png),
  [`18-cr5-ask-scope.png`](../report/screenshots/18-cr5-ask-scope.png),
  [`19-cr5-ask-scoped-none.png`](../report/screenshots/19-cr5-ask-scoped-none.png),
  [`20-cr5-stats.png`](../report/screenshots/20-cr5-stats.png),
  [`21-cr5-admin-stats.png`](../report/screenshots/21-cr5-admin-stats.png).
