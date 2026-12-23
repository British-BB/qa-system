# API Reference

Base URL: `http://localhost:8080/api`

Every JSON endpoint returns the envelope

```json
{ "code": 200, "msg": "success", "data": { } }
```

- `code` is `200` on success; on failure it equals the HTTP status.
- Failures use the matching HTTP status and a readable English `msg`. A user-caused error is never a
  raw exception or a 500.
- List endpoints return an empty array, never `null`.
- Authentication: `Authorization: Bearer <JWT>` on every endpoint except
  `POST /api/auth/login`. Tokens expire after 12 hours.
- One exception for browser tabs: `GET /api/documents/{id}/file` also accepts `?token=<JWT>`.
- Roles: `STUDENT`, `INSTRUCTOR`, `ADMIN`. Role checks use `@RequireRole`; ownership/visibility of
  documents is enforced by `DocumentService.assertCanManage/assertCanRead`.

Common error examples:

```json
{ "code": 401, "msg": "Please log in to continue.", "data": null }
{ "code": 401, "msg": "Invalid username or password.", "data": null }
{ "code": 403, "msg": "You do not have permission to perform this action.", "data": null }
{ "code": 400, "msg": "Question must be between 2 and 200 characters.", "data": null }
{ "code": 400, "msg": "Only PDF, DOCX, TXT and Markdown files are supported", "data": null }
{ "code": 413, "msg": "File is too large. The maximum size is 20 MB.", "data": null }
```

## 1. Authentication

### `POST /api/auth/login`

Public. Body:

```json
{ "username": "student1", "password": "student123" }
```

Response:

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "token": "eyJhbGciOiJIUzI1NiJ9...",
    "user": {
      "id": 4,
      "username": "student1",
      "realName": "Wang Fang",
      "role": "STUDENT",
      "email": "wang.fang@campus.edu",
      "status": "ACTIVE",
      "createdAt": "2026-12-17 22:30:00"
    }
  }
}
```

Errors: 400 missing username/password; 401 wrong credentials; 403 disabled account.

### `GET /api/auth/me`

Any authenticated role. Returns the current `UserVO` (fresh from the database).

### `PUT /api/auth/password`

Any authenticated role. Body:

```json
{ "oldPassword": "student123", "newPassword": "newpass123" }
```

Response: `{ "code": 200, "msg": "success", "data": null }`.

Errors: 400 wrong old password / new password length outside 6–32. The change is audited.

## 2. Users (ADMIN only)

All endpoints below require `ADMIN`; a student or instructor gets HTTP 403.

### `GET /api/users?role=&keyword=&page=1&size=10`

`role` optional (`STUDENT|INSTRUCTOR|ADMIN`), `keyword` matches username, real name or e-mail.
Response `data`:

```json
{
  "list": [
    { "id": 4, "username": "student1", "realName": "Wang Fang", "role": "STUDENT",
      "email": "wang.fang@campus.edu", "status": "ACTIVE", "createdAt": "2026-12-17 22:30:00" }
  ],
  "total": 1,
  "page": 1,
  "size": 10
}
```

### `POST /api/users`

Body:

```json
{ "username": "student4", "password": "secret123", "realName": "Zhao Min",
  "role": "STUDENT", "email": "zhao.min@campus.edu" }
```

`password` is optional; when omitted the default `123456` is used. Response: the new `UserVO`.

Errors: duplicate username, invalid role, bad username format, password length, invalid e-mail.

### `PUT /api/users/{id}`

Body: `{ "realName": "...", "role": "INSTRUCTOR", "email": "..." }`. Updates identity fields.
An administrator cannot demote their own account (HTTP 400 `"You cannot change your own role."`).

### `PUT /api/users/{id}/status`

Body: `{ "status": "DISABLED" }` (or `ACTIVE`). An administrator cannot disable their own
account → 400 `"You cannot disable your own account."`. A disabled user's existing token stops
working immediately because the interceptor reloads the user row on every request.

### `PUT /api/users/{id}/reset-password`

Resets the target user's password to `123456`. Audited. Response: `{code:200,msg:"success",data:null}`.

### `GET /api/users/instructor-options`

Returns active instructors for the course-owner select:

```json
[ { "id": 2, "username": "instructor1", "realName": "Dr. Zhang Wei" },
  { "id": 3, "username": "instructor2", "realName": "Prof. Li Na" } ]
```

## 3. Courses

### `GET /api/courses?keyword=`

Any authenticated role. Returns all **ACTIVE** courses; `keyword` filters code/name. Each item
includes `ownerName` and `documentCount`.

### `GET /api/courses/options`

Any authenticated role. Returns active courses as `{ id, code, name }` for selectors.

### `GET /api/courses/mine`

`INSTRUCTOR` or `ADMIN`. An instructor gets their own courses (all statuses); an admin gets all
courses. Used by the My Materials and statistics filters.

### `GET /api/courses/admin?keyword=&status=`

`ADMIN` only. Returns all courses in all statuses with document counts.

### `POST /api/courses`

`ADMIN` only. Body:

```json
{ "code": "CS401", "name": "CS401 Computer Networks",
  "description": "Layered network architecture.", "ownerId": 2, "status": "ACTIVE" }
```

Errors: duplicate code, missing/invalid owner, owner is a student, invalid status.

### `PUT /api/courses/{id}`

`ADMIN` only. Same body as create. Duplicate code (excluding itself) → 400.

### `DELETE /api/courses/{id}`

`ADMIN` only. Refused while the course still has documents:
HTTP 400 `"This course still has N document(s). Delete or move them before deleting the course."`.
FAQs of the course are removed and `qa_log.course_id` of historical questions becomes `null`.

## 4. Documents and indexing

### `POST /api/documents/upload`

`INSTRUCTOR` or `ADMIN`; `multipart/form-data`:

| Field | Required | Description |
| --- | --- | --- |
| `file` | yes | PDF, DOCX, TXT or MD (max 20 MB) |
| `courseId` | yes | The course to upload into |
| `title` | no | Defaults to the file name without extension |
| `visibility` | no | `PUBLIC` (default) or `PRIVATE` |

An instructor may only upload to courses they own; an admin may upload to any active course.
Validation order: extension allowlist → non-empty → size → magic bytes → course/ownership. The file is
stored as `uploads/yyyyMM/<uuid>.<ext>` and the DB stores `yyyyMM/<uuid>.<ext>`.

Response:

```json
{
  "documentId": 7,
  "duplicated": false,
  "status": "PARSING",
  "title": "Operating System Scheduling Guide",
  "message": "Upload accepted. Indexing has started."
}
```

Uploading identical bytes to the same course returns the existing row instead:

```json
{ "documentId": 4, "duplicated": true, "status": "INDEXED",
  "title": "operating-system-scheduling-guide",
  "message": "This file already exists in the course." }
```

Parsing runs asynchronously on the indexer pool; poll `GET /api/documents` or the document list in
the UI while status is `PARSING`. If the pool's queue (50) is full the document is marked `FAILED`
with `parseError = "Indexer busy, retry later"`.

Errors: 400 unsupported type / content does not match extension / empty file / not the course
owner; 413 file over 20 MB.

### `GET /api/documents?keyword=&status=&courseId=&uploaderId=&page=1&size=10`

`INSTRUCTOR` or `ADMIN`. An instructor's result set is forced to their own uploads; an admin may
filter by `uploaderId`, `courseId`, `status` and title/file-name `keyword`. Response `data` is a
`PageResult<DocumentVO>`:

```json
{
  "list": [
    { "id": 4, "courseId": 1, "courseName": "CS204 Data Structures & Operating Systems",
      "uploaderId": 2, "uploaderName": "Dr. Zhang Wei",
      "title": "operating-system-scheduling-guide", "originalName": "operating-system-scheduling-guide.pdf",
      "fileType": "pdf", "sizeBytes": 192717, "pageCount": 3, "status": "INDEXED",
      "parseError": null, "chunkCount": 7, "checksum": "…64 hex…", "visibility": "PUBLIC",
      "createdAt": "2026-12-17 22:47:01", "updatedAt": "2026-12-17 22:47:03" }
  ],
  "total": 1, "page": 1, "size": 10
}
```

### `GET /api/documents/{id}`

Metadata of one document. Requires `assertCanRead`: public documents are readable by any
authenticated user; private documents only by the uploader and administrators.

### `PUT /api/documents/{id}/visibility`

`INSTRUCTOR` or `ADMIN`, and `assertCanManage` (uploader or admin). Body: `{ "visibility": "PRIVATE" }`.
Returns the updated `DocumentVO`. Audited.

### `POST /api/documents/{id}/reindex`

Uploader or admin. Refused while `PARSING` → 400 `"This document is already being indexed. Please
wait until it finishes."`. Old chunks and citations are removed immediately, status becomes
`PARSING`, and the stored file is parsed again. Returns the updated `DocumentVO`.

### `DELETE /api/documents/{id}`

Uploader or admin. Removes the document's citations, chunks, row and stored file (after commit).
The `qa_log` rows remain but no longer cite the deleted material. Response `{code:200,data:null}`.

### `GET /api/documents/{id}/chunks?page=1&size=10`

Uploader or admin (chunk inspector for the instructor UI). Returns a `PageResult<ChunkVO>` with
`id, documentId, chunkIndex, pageNo, heading, content, charCount`.

### `GET /api/documents/{id}/file?download=false`

Any authenticated user satisfying `assertCanRead`. Inline for PDF/TXT/MD (browser preview) and
`attachment` for DOCX; `download=true` forces an attachment. This is the one endpoint that also
accepts `?token=<JWT>` because a new browser tab cannot add an Authorization header. The frontend
uses it as `/api/documents/{id}/file?token=…#page=N` for "View in document".

Streaming responses are not wrapped in `R`; errors are still the JSON envelope with the matching
status.

## 5. Q&A

### `POST /api/qa/ask`

Any authenticated role. Body:

```json
{ "question": "Explain round robin scheduling", "courseId": 1 }
```

`courseId` is optional (omit or `null` to search all active courses). `question` must be 2–200
characters after trimming; otherwise HTTP 400.

**CR-5B course scope:** when `courseId` is supplied it must exist and be `ACTIVE`. Both the FAQ
match and the passage retrieval SQL receive that `course_id` condition, so a scoped question can only
return that course's active FAQs and documents. Passages belonging to another course are never
returned, and a FAQ from another course cannot be matched. The UI mirrors this with a visible scope
note under the course selector.

**FAQ hit** (`answerSource=FAQ`, no passages):

```json
{
  "logId": 12,
  "answerSource": "FAQ",
  "answer": "Round robin assigns each process a fixed time quantum ...",
  "faq": {
    "id": 2, "courseId": 1, "courseName": "CS204 Data Structures & Operating Systems",
    "question": "What are the main CPU scheduling algorithms?",
    "answer": "The classic CPU scheduling algorithms are ...",
    "matchType": "KEYWORD"
  },
  "latencyMs": 8,
  "passages": []
}
```

`matchType` is `EXACT` for a normalised exact question match or `KEYWORD` for a keyword-coverage
match.

**Passage answer**:

```json
{
  "logId": 13,
  "answerSource": "EXTRACTIVE",
  "answer": "Based on the most relevant course material passages:\n\n[1] operating-system-scheduling, page 2 — ...\n...",
  "faq": null,
  "latencyMs": 46,
  "passages": [
    {
      "chunkId": 340,
      "documentId": 4,
      "documentTitle": "operating-system-scheduling-guide",
      "courseId": 1,
      "courseName": "CS204 Data Structures & Operating Systems",
      "pageNo": 2,
      "heading": null,
      "snippet": "…Round robin assigns each process a fixed time <em>quantum</em> and switches…",
      "score": 0.78
    }
  ]
}
```

`answerSource` is one of `FAQ`, `EXTRACTIVE`, `LLM`, `LLM_FALLBACK`, `NONE`.
`snippet` is HTML-safe: the backend escapes HTML first and only then wraps matched terms in `<em>`.
No result (`NONE`) still returns HTTP 200:

```json
{ "logId": 14, "answerSource": "NONE",
  "answer": "No matching passage was found in the course materials. Try different keywords.",
  "faq": null, "latencyMs": 5, "passages": [] }
```

### `GET /api/qa/history?page=1&size=10`

Returns only the caller's questions, newest first. Each item has
`id, question, answerSource, answer, mode, courseId, courseName, passageCount, latencyMs,
retrievalScore, feedback, createdAt`.

### `GET /api/qa/history/{logId}`

Owner or `ADMIN`; anyone else gets HTTP 403 `"You can only view your own query history."`.
Response adds `passages` rebuilt from the stored `qa_citation` rows, with snippets highlighted again
for the logged question. If a cited document was deleted, its citations are gone and the list no
longer contains it.

### `POST /api/qa/{logId}/feedback`

Owner only. Body: `{ "helpful": true }` (or `false`). Stores `UP` / `DOWN` and audits the change.
Response `{code:200,data:null}`.

### `GET /api/qa/low-satisfaction?courseId=&page=1&size=10`

`INSTRUCTOR` or `ADMIN` only (students get HTTP 403) — **CR-5A**. Returns a `PageResult` of the
caller's low-satisfaction questions, i.e. `qa_log` rows whose `feedback` is `DOWN`, newest first.
Each item has the same fields as a history item:
`id, question, answerSource, answer, mode, courseId, courseName, passageCount, latencyMs,
retrievalScore, feedback, createdAt`.

`courseId` is optional. An instructor only sees logs whose course they own and receives HTTP 403
when they pass a course owned by someone else. An admin sees all courses. This is the backend list
behind the **Low-satisfaction** page:

```json
{
  "list": [
    { "id": 18, "question": "Explain round robin scheduling", "courseId": 1,
      "courseName": "CS204 Data Structures & Operating Systems", "answerSource": "EXTRACTIVE",
      "answer": "Based on the most relevant course material passages: ...", "feedback": "DOWN",
      "createdAt": "2026-12-22 20:50:19" }
  ],
  "total": 1, "page": 1, "size": 10
}
```

The one-click conversion is a UI flow: **Convert to FAQ** opens the FAQ editor with the log's
course, question and previous answer prefilled; saving calls the regular `POST /api/faqs` endpoint
below, so the resulting FAQ is an ordinary official FAQ and is audited. A `NONE` answer is left
empty on purpose so the instructor writes the official answer.

### `GET /api/qa/chunks/{chunkId}`

Any authenticated user who can read the chunk's document. Returns the complete stored chunk for the
"Show full chunk" drawer:

```json
{ "id": 340, "documentId": 4, "documentTitle": "operating-system-scheduling-guide",
  "courseName": "CS204 Data Structures & Operating Systems", "fileType": "pdf",
  "chunkIndex": 12, "pageNo": 2, "heading": null, "content": "…", "charCount": 612 }
```

## 6. FAQs

`INSTRUCTOR` or `ADMIN`. Instructors are scoped to courses they own; admins to all courses.

### `GET /api/faqs?courseId=&keyword=&status=&page=1&size=10`

Returns `PageResult<FaqVO>`; `keyword` matches question, answer or keywords. Instructors may only
pass a course they own (403 otherwise).

### `POST /api/faqs`

Body:

```json
{ "courseId": 1, "question": "What is a context switch?",
  "answer": "A context switch saves the state of one process ...",
  "keywords": "context switch, context-switch, 上下文切换", "status": "ACTIVE" }
```

`status` defaults to `ACTIVE`. Response: the new `FaqVO` (with `courseName`, `createdByName`,
`hitCount`).

### `PUT /api/faqs/{id}`

Same body. Can move the FAQ to another course only if the caller can manage that course. Can
enable/disable by changing `status`.

### `DELETE /api/faqs/{id}`

Removes the FAQ and audits it. Historical `qa_log.faq_id` becomes `null` (the log row survives).

## 7. Statistics

`INSTRUCTOR` or `ADMIN`. Instructors see only their own courses; an admin sees everything or filters
to one course. Date filters are `yyyy-MM-dd`, inclusive.

### `GET /api/stats/overview?courseId=&from=&to=`

```json
{
  "documentsByStatus": [
    { "status": "UPLOADED", "documentCount": 0 },
    { "status": "PARSING", "documentCount": 0 },
    { "status": "INDEXED", "documentCount": 5 },
    { "status": "FAILED", "documentCount": 0 }
  ],
  "totalDocuments": 5, "indexedDocuments": 5, "pendingDocuments": 0, "failedDocuments": 0,
  "chunkCount": 34,
  "totalQuestions": 12,
  "questionsByDay": [ { "day": "2026-12-17", "questionCount": 8 },
                       { "day": "2026-12-18", "questionCount": 4 } ],
  "answerSources": [ { "answerSource": "FAQ", "questionCount": 3 },
                      { "answerSource": "EXTRACTIVE", "questionCount": 8 },
                      { "answerSource": "NONE", "questionCount": 1 } ],
  "noResultRate": 0.0833,
  "faqHitRate": 0.25,
  "lowSatisfactionCount": 1,
  "lowSatisfactionRate": 0.0833,
  "medianLatencyMs": 7,
  "topQuestions": [ { "question": "Explain round robin scheduling", "normalizedQuestion": "explain round robin scheduling",
                       "questionCount": 3, "logId": 13 } ],
  "topDocuments": [ { "documentId": 4, "title": "operating-system-scheduling-guide",
                       "courseName": "CS204 Data Structures & Operating Systems", "citationCount": 9 } ]
}
```

- Rates are fractions in `[0,1]` (the UI formats them as percentages).
- `lowSatisfactionCount` is the number of `feedback=DOWN` answers in the filtered scope;
  `lowSatisfactionRate = lowSatisfactionCount / totalQuestions`.
- Median latency is computed in SQL with window functions.
- `pendingDocuments = UPLOADED + PARSING`.
- Values are 0 / empty arrays when there is no data.

### `GET /api/stats/queries/{logId}`

`INSTRUCTOR` or `ADMIN`, scoped: an instructor may only open logs whose `course_id` belongs to a
course they own. Returns the same shape as `GET /api/qa/history/{logId}` (question, answer, sources).
Used by the "View passages" action in the top-questions table.

### `GET /api/stats/queries/export?courseId=&from=&to=`

Streams an `.xlsx` file (EasyExcel) of the filtered, scoped `qa_log` rows with columns:
`Log ID, Username, Real Name, Course, Question, Normalized Question, Mode, Answer Source, Answer,
Passages, Latency (ms), Feedback, Created At`. Response headers include
`Content-Disposition: attachment; filename="qa-queries-<timestamp>.xlsx"`.

## 8. Demo helper (profile `demo` only)

### `POST /api/dev/index-samples`

Only registered when the backend runs with `--spring.profiles.active=demo`
(or `SPRING_PROFILES_ACTIVE=demo`). Requires `ADMIN`. Reads the five files in `samples/`, maps
`operating-system-*` / `data-structures-*` to `CS204` and `database-*` to `CS301`, imports each on
behalf of the course owner, skips duplicates and starts asynchronous indexing. Response:

```json
{
  "total": 5, "duplicated": 0, "skipped": 0,
  "documents": [
    { "documentId": 1, "title": "data-structures-stack",
      "course": "CS204 Data Structures & Operating Systems", "status": "PARSING", "duplicated": false }
  ]
}
```

Without the demo profile the endpoint is not registered (404).
