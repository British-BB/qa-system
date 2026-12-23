# Mid-Term Change Request — Topic 5 (CR-5A / CR-5B)

Source: `Mid-Term Change.docx` (《软件项目实训》中途需求变更), Topic 5 — 智能课程资料问答与知识检索系统.  
Implemented and verified: 22 December 2026.

## 1. Requirements

| ID | Change | Acceptance points |
| --- | --- | --- |
| **CR-5A** | Answer feedback (Helpful / Not helpful): students rate each Q&A result; instructors see a backend list of **Low-Satisfaction Questions** and can convert any of them into an official FAQ with one click. | `qa_log` feedback field; backend statistics/filter; one-click FAQ form **prefilled and inserted**. |
| **CR-5B** | Course-scoped filtering: students restrict search/Q&A to a specific course instead of the whole repository. | Retrieval/recall SQL or vector filter adds a `course_id` condition; prevent cross-course data leakage. |

## 2. What already existed

- `qa_log.feedback` (`NULL` / `UP` / `DOWN`), the student feedback endpoint
  `POST /api/qa/{logId}/feedback`, and its audit log were already part of the initial build.
- The Ask page already had an optional course selector and `POST /api/qa/ask` passed `courseId` to
  FAQ matching and passage retrieval.

No database migration was needed for CR-5A. The change request work therefore focused on the missing
instructor review workflow and on making the course scope visible and verifiable.

## 3. CR-5A — Feedback and low-satisfaction review

### 3.1 Student feedback

- Both the initial Answer card and the history detail expose **Helpful** / **Not helpful** buttons.
- Feedback is owner-only, stored as `UP` / `DOWN` in `qa_log.feedback`, and written to
  `sys_audit_log` (`QA` / `FEEDBACK`).

### 3.2 Instructor low-satisfaction list

- New endpoint: `GET /api/qa/low-satisfaction?courseId=&page=1&size=10`
  (`INSTRUCTOR` and `ADMIN` only; students receive HTTP 403).
- SQL selects `qa_log` rows where `feedback = 'DOWN'`, newest first, joined to `course` for the course
  name. The item shape matches the history item (question, answer, answer source, mode, course,
  feedback, createdAt).
- Scope: instructor → courses they own; administrator → all courses. An instructor passing another
  instructor's `courseId` receives HTTP 403.
- New sidebar item **Low-satisfaction** for instructors and administrators. The page shows the
  question, course, previous answer, source, timestamp and a **Convert to FAQ** action, with an
  optional course filter and pagination.

### 3.3 One-click conversion

- **Convert to FAQ** opens the existing FAQ editor with the log's **course**, **question** and
  **previous answer** prefilled. The instructor can review/edit the answer, keywords and status.
- Saving calls the normal `POST /api/faqs` endpoint. This keeps FAQ ownership checks and audit
  logging in one place and creates an ordinary official FAQ.
- When the original answer was `NONE`, the answer field is intentionally left empty so the instructor
  writes the official answer instead of copying the "no result" message.

### 3.4 Statistics

- `GET /api/stats/overview` now also returns:
  - `lowSatisfactionCount` — number of `feedback='DOWN'` rows in the same instructor/admin scope and
    date range;
  - `lowSatisfactionRate = lowSatisfactionCount / totalQuestions`.
- The Statistics page shows a **Not-helpful ratings** card with the count and percentage.

## 4. CR-5B — Course-scoped filtering

- `courseId` remains optional; when present it must exist and be `ACTIVE`.
- The same `courseId` is applied to:
  - FAQ lookup (`FaqMapper` query adds `faq.course_id = ?`), so another course's FAQ cannot match;
  - passage retrieval (full-text and LIKE fallback SQL both add `course_id = ?`).
- The Ask page shows the active scope directly below the selector:
  - "Searching all active courses and their FAQs." when no course is selected;
  - "Searching only in **CS301 Database Systems** — documents and FAQs from other courses are
    excluded." when scoped.
- A matched FAQ now displays its course in the result card as well.
- Verification: "What is ACID?" with no filter and with CS301 scope returns the CS301 FAQ; the same
  question with CS204 scope returns **No result** and zero passages. "What is a stack?" with CS301
  scope returns zero CS204 passages.

## 5. Acceptance evidence

### 5.1 API tests (18/18 PASS)

Command: `node .tools/test_cr5.mjs` (script exercised all roles against the running backend). The
recorded output is:

```text
PASS | CR-5B control: ACID returns the CS301 FAQ without a filter
PASS | CR-5B: ACID with CS301 scope returns the CS301 FAQ
PASS | CR-5B: ACID with CS204 scope never returns CS301 FAQ/passages | source=NONE, passages=0, faqLeak=false
PASS | CR-5B: stack question with CS301 scope never cites CS204 documents | source=NONE, passages=0, faqLeak=false
PASS | CR-5A: student can mark an answer not helpful
PASS | CR-5A: second student can mark an answer not helpful
PASS | CR-5A: students cannot use the low-satisfaction review endpoint | HTTP 403
PASS | CR-5A: instructor1 sees the low-satisfaction question from their course
PASS | CR-5A: instructor1 cannot see the other instructor course question
PASS | CR-5A: instructor1 list only contains owned courses | [1]
PASS | CR-5A: instructor1 cannot filter another instructor course | HTTP 403
PASS | CR-5A: instructor2 sees their own course question
PASS | CR-5A: instructor2 cannot see instructor1 course question
PASS | CR-5A: admin sees low-satisfaction questions from both courses
PASS | CR-5A: admin low-satisfaction course filter works
PASS | CR-5A: overview exposes not-helpful count for the course | count=1, listCount=1, totalQuestions=7
PASS | CR-5A: overview exposes not-helpful rate consistent with count | rate=0.1429
PASS | CR-5A: admin overview counts low-satisfaction ratings across courses | count=2
```

### 5.2 Browser UI test (19/19 PASS, zero console errors)

The headless Chrome flow verified:

- instructor sidebar has **Low-satisfaction**; students do not see it;
- the queue shows the CS204 row with its **Not helpful** tag and **Extractive answer** source;
- **Convert to FAQ** prefills the student question, the 1004-char previous answer, and preselects
  CS204;
- creating the FAQ returns HTTP 200, and the FAQ appears in the FAQ table under CS204 with the edited
  official answer;
- the Statistics card shows the not-helpful count/rate;
- the student sees the all-course scope by default and the CS301-only scope after selecting a course;
- CS301-scoped ACID returns the CS301 FAQ; CS204-scoped ACID returns **No result** with zero
  passages.

### 5.3 Builds

- Backend: `mvn -s ../.tools/maven-settings.xml -o -q -DskipTests package` → exit 0
  (`qa-backend-1.0.0.jar` rebuilt).
- Frontend: `npm run build` → exit 0 (Vite 5.4.21 production build).

### 5.4 Screenshots

- [Low-satisfaction queue](../report/screenshots/15-cr5-low-satisfaction.png)
- [Prefilled Convert-to-FAQ dialog](../report/screenshots/16-cr5-convert-dialog.png)
- [FAQ created from the low-satisfaction question](../report/screenshots/17-cr5-faq-created.png)
- [CS301-scoped question returns the CS301 FAQ](../report/screenshots/18-cr5-ask-scope.png)
- [CS204-scoped question does not return the CS301 FAQ](../report/screenshots/19-cr5-ask-scoped-none.png)
- [Not-helpful ratings card in Statistics](../report/screenshots/20-cr5-stats.png)
- [Admin statistics with the new ratings card](../report/screenshots/21-cr5-admin-stats.png)

The local demo database retains the test logs (CS204 log 18 and CS301 log 19, both `DOWN`) and the FAQ
converted from log 18, so the instructor Low-satisfaction page and inbox can be demonstrated live.

## 6. Key files

- Backend: [`QaController.java`](../backend/src/main/java/com/campus/qa/controller/QaController.java),
  [`QaLogMapper.java`](../backend/src/main/java/com/campus/qa/mapper/QaLogMapper.java),
  [`QaService.java`](../backend/src/main/java/com/campus/qa/service/QaService.java),
  [`StatsService.java`](../backend/src/main/java/com/campus/qa/service/StatsService.java),
  [`StatsOverviewVO.java`](../backend/src/main/java/com/campus/qa/vo/StatsOverviewVO.java).
- Frontend: [`LowSatisfaction.vue`](../frontend/src/views/LowSatisfaction.vue),
  [`Ask.vue`](../frontend/src/views/Ask.vue),
  [`AnswerResult.vue`](../frontend/src/components/AnswerResult.vue),
  [`Stats.vue`](../frontend/src/views/Stats.vue), router, layout and `api/qa.js`.
- Docs: this file, [`api.md`](api.md), [`design.md`](design.md), [`test-evidence.md`](test-evidence.md),
  [`README.md`](../README.md).

## 7. Design decisions and limits

- **Low-satisfaction is strictly `feedback='DOWN'`.** Unrated answers and `answerSource=NONE` answers
  are not automatically called "low satisfaction". If an answer is both `DOWN` and `NONE`, it appears
  in the queue with an empty answer field.
- **Instructor scope is course ownership.** Questions asked with "All courses" have a null
  `course_id` and are visible to administrators but not to any individual instructor, matching the
  existing statistics/history authorization model.
- **No separate FAQ table or conversion endpoint.** Conversion through the existing FAQ creation path
  preserves ownership checks and audit logging.
- **No automatic removal after conversion.** The original `DOWN` log remains as history/audit; an
  instructor could convert it again, as with any duplicate FAQ (FAQ questions are not unique).
- **No new infrastructure.** MySQL remains the only external service; no vector database,
  Elasticsearch, SQLite FTS or extra message queue was added.
