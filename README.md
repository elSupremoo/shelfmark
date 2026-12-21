# shelfmark

shelfmark is one search box over three library sources: the Library of Congress
catalog, Open Library, and a local index of records harvested over OAI-PMH from
Texas A&M's OAKTrust repository. It queries the sources in parallel, merges
records that describe the same item, and shows each result with its call number
and the sources that hold it. If one source is slow or down, the others still
answer and the page says which one is missing.

It is a Spring Boot 4 service with a React front end, built as a single jar.

![Search results for "Galveston Bay" from the Library of Congress, Open Library and harvested OAKTrust records](docs/screenshots/results.png)

| Record view | Phone width |
| --- | --- |
| ![Record view of a map harvested from OAKTrust, with subjects and a link to the original record](docs/screenshots/record.png) | ![Results at 390 px wide](docs/screenshots/phone.png) |

## Sources

| Source | Protocol and format | Why it is here |
| --- | --- | --- |
| Library of Congress catalog | SRU 1.1 at `http://lx2.loc.gov:210/lcdb`, MARCXML records | The national catalog: authority-controlled subject headings and LC call numbers. Shows the MARC parsing (with marc4j) that most catalog integrations need. |
| Open Library | JSON search API at `https://openlibrary.org/search.json` | Broad coverage with edition ISBNs, so it overlaps the catalog often enough to exercise de-duplication. |
| OAKTrust (harvested) | OAI-PMH 2.0 at `https://oaktrust.library.tamu.edu/server/oai/request`, `oai_dc` | Texas A&M's DSpace repository of theses, reports and digitized collections. Repositories are harvested rather than searched live, so this source is a local index filled by a batch job. |

The OAKTrust base URL was confirmed with an `Identify` request (repository name
"OAKTrust", granularity to the second, deleted records "transient"). The LoC
SRU server only speaks plain HTTP.

## Architecture

```
                    browser (React, served from the same jar)
                                   |
                     GET /api/search?q=...&sources=...
                                   |
                         +---------v----------+
                         |   SearchService    |  virtual threads, one per source,
                         |                    |  shared deadline (default 6 s)
                         +--+------+-------+--+
                            |      |       |
          +-----------------+      |       +-------------------+
          |                        |                           |
 +--------v---------+   +----------v---------+   +-------------v------------+
 | LocSruConnector  |   | OpenLibraryConnector|   |   LocalIndexConnector    |
 | SRU + marc4j     |   | JSON                |   | PostgreSQL full-text, or |
 | Caffeine cache   |   | Caffeine cache      |   | LIKE fallback on H2      |
 +--------+---------+   +----------+---------+   +-------------^------------+
          |                        |                           |
   lx2.loc.gov:210          openlibrary.org              local_record table
                                                               ^
                                                               | upsert by OAI identifier
                                                  +------------+-------------+
 POST /api/admin/harvest  ----------------------> | Spring Batch job          |
 (X-API-Key)                                       | OaiPmhItemReader ->       |
                                                   | DublinCoreProcessor ->    |
                                                   | LocalRecordWriter         |
                                                   +------------+-------------+
                                                                |
                                                 oaktrust.library.tamu.edu (OAI-PMH)
```

Every connector implements `SourceConnector` (`search`, `fetch`, `isValidId`).
Each remote connector has its own `RestClient` with connect and read timeouts,
and is wrapped in a Caffeine cache (10 minutes, 500 entries by default) that
stores only successful answers. The local index is not cached, so a finished
harvest is searchable at once.

Results are merged by `RecordMerger`:

1. Records that share a valid ISBN are the same item. ISBN-10s are converted to
   ISBN-13 before comparing, and qualifiers such as "(pbk.)" are ignored. MARC
   020 $z (canceled or invalid ISBNs) is not used.
2. Otherwise, records whose normalized title (case, accents and punctuation
   folded, subtitle and leading article dropped) and first author's surname
   match are the same item. Records with no author are never merged on title
   alone.
3. Matching is transitive. Descriptive fields come from the first source that
   has them, in the order Library of Congress, local repository, Open Library.
   Subjects are unioned, and every source record is kept as a holding.

Results are ordered by the best position any member held in its own source's
ranking, so each source's top hits stay near the top. Paging asks every source
for its page N of 10. Duplicates are merged within a page, not across pages.

## Running it

Requirements: Java 21. Node 24 and npm if you build the UI yourself.

### Default profile (H2, no setup)

```sh
cd web && npm ci && npm run build && cd ..   # optional: builds the UI into web/dist
./mvnw spring-boot:run
```

Open http://localhost:8081. The default profile uses a file-based H2 database
in PostgreSQL mode under `./data/`, so harvested records survive restarts.
Flyway creates the schema. Swagger UI is at http://localhost:8081/swagger-ui.html.

To build one jar that contains the UI:

```sh
./mvnw -Pfrontend package       # installs Node under target/, runs npm ci and the Vite build
java -jar target/shelfmark-0.1.0-SNAPSHOT.jar
```

Without `-Pfrontend`, the build copies `web/dist` into the jar if it exists.

For UI development, run the backend and `npm run dev` in `web/`. Vite serves on
port 5181 and proxies `/api` to port 8081.

### PostgreSQL profile

```sh
docker compose up -d
SPRING_PROFILES_ACTIVE=postgres ./mvnw spring-boot:run
```

`SHELFMARK_DB_URL`, `SHELFMARK_DB_USER` and `SHELFMARK_DB_PASSWORD` override
the connection (defaults match `docker-compose.yml`).

### Local index search: PostgreSQL versus H2

The migrations live in `src/main/resources/db/migration/{common,h2,postgresql}`.
Flyway picks the folder for the connected database.

- On PostgreSQL, `V2__local_record_full_text.sql` adds a generated `tsvector`
  column with a GIN index. Title is weighted A, creators and subjects B, and the
  abstract C. Queries go through `websearch_to_tsquery('english', ...)`, which
  stems words ("wrecks" finds "Wreck"), accepts quoted phrases and never raises
  a syntax error on user input. Results are ordered by `ts_rank`.
- On H2 there is no equivalent, so `PortableLikeSearch` requires every word to
  appear in the title, creators, subjects or abstract (case-insensitive, no
  stemming), and puts title matches first.

The strategy is chosen at startup from the JDBC database product name and logged.

### Configuration

| Property | Default | Notes |
| --- | --- | --- |
| `server.port` | `8081` | |
| `shelfmark.admin.api-key` | `${SHELFMARK_ADMIN_API_KEY:}` | Admin endpoints refuse all requests while blank. |
| `shelfmark.http.allowed-hosts` | `lx2.loc.gov, openlibrary.org, oaktrust.library.tamu.edu` | The only hosts outbound requests may reach. |
| `shelfmark.sources.{loc,openlibrary}.timeout` | `5s` | Connect and read timeout per request. |
| `shelfmark.sources.*.enabled` | `true` | Disabled sources are rejected in `sources=`. |
| `shelfmark.search.deadline` | `6s` | How long a search waits for any source. |
| `shelfmark.cache.ttl`, `max-entries` | `10m`, `500` | Per remote connector. |
| `shelfmark.harvest.base-url` | OAKTrust OAI-PMH endpoint | |
| `shelfmark.harvest.set` | blank (whole repository) | Default setSpec. |
| `shelfmark.harvest.delay` | `2s` | Pause between requests to the repository. |
| `shelfmark.harvest.max-records` | `200` | Default cap per run. |
| `shelfmark.harvest.max-records-limit` | `5000` | Largest cap a caller may request. |

## API

| Method and path | Purpose | Responses |
| --- | --- | --- |
| `GET /api/search?q=&sources=&page=` | Search and merge. `q` is required, 1 to 200 characters. `sources` is a comma-separated list of `loc`, `openlibrary`, `local` (default all enabled). `page` is 1 to 20. | `200` with `results` and a per-source `sources` list (`ok`, `timeout` or `error`, with a message). A failing source never turns the response into an error. `400` for invalid parameters or an unknown source. |
| `GET /api/records/{source}/{id}` | One record from one source. Ids: an LCCN for `loc`, a work id such as `OL20186906W` for `openlibrary`, the numeric index id for `local`. | `200`, `400` (malformed id), `404` (unknown source or record), `502` or `504` when the upstream service fails or times out. |
| `POST /api/admin/harvest` | Start a harvest in the background. Optional JSON body: `{"set": "col_1969.1_2887", "from": "2024-01-01", "until": "2024-12-31", "maxRecords": 200}`. Requires `X-API-Key`. | `202` with the execution id and a `Location` header. `400` invalid body, `401` missing or wrong key, `403` no key configured, `409` a harvest is already running. |
| `GET /api/admin/harvest/{id}` | Status of one run: Spring Batch status, read, written and filtered counts, parameters, timestamps. Requires `X-API-Key`. | `200`, `401`, `403`, `404`. |

All errors are RFC 9457 problem details (`application/problem+json`).
Validation errors carry an `errors` array that names each rejected parameter or
field. Responses are DTOs; JPA entities never leave the service layer.

Example:

```sh
export SHELFMARK_ADMIN_API_KEY=change-me      # set before starting the app
curl -X POST http://localhost:8081/api/admin/harvest \
  -H "X-API-Key: $SHELFMARK_ADMIN_API_KEY" -H "Content-Type: application/json" \
  -d '{"maxRecords": 200}'
curl -H "X-API-Key: $SHELFMARK_ADMIN_API_KEY" http://localhost:8081/api/admin/harvest/1
```

## Harvesting design

The harvester is a Spring Batch job (`oaiHarvest`) with one chunk-oriented step.
The job repository is JDBC-backed, and its tables are created by Flyway.

The index behind the screenshots comes from one run on 2026-12-21 against
OAKTrust's OAI-PMH endpoint: it read 200 records (the default cap, which
`shelfmark.harvest.max-records` or a run's `maxRecords` changes), two of them
marked deleted by the repository, so the index holds 198.

- **Resumption tokens.** The first request sends `verb=ListRecords`,
  `metadataPrefix=oai_dc` and the optional `set`, `from` and `until`. Every later
  request sends only `verb` and `resumptionToken`, as the protocol requires. An
  empty or missing `resumptionToken` element ends the list. A `noRecordsMatch`
  error is treated as an empty result; any other OAI-PMH error, such as
  `badResumptionToken`, fails the run with the error code.
- **Politeness.** One harvest at a time (a second request gets `409`), a fixed
  pause before every request after the first (2 s by default), a hard cap on
  records per run, and a descriptive User-Agent. The reader never fetches a page
  it will not use, so a cap of 200 against a repository that pages by 100 makes
  two requests.
- **Idempotency.** The writer upserts by OAI identifier inside each chunk's
  transaction, so running the same harvest again updates records in place and
  never duplicates them. Records whose header says `status="deleted"` are
  removed from the index. Records without a title are filtered out and counted.
- **Restart position.** At each chunk commit the reader stores, in the step
  execution context, the token that fetched the current page and its offset in
  that page. A restarted step refetches that page and skips what was already
  written. The reader handles this and it is unit-tested. There is no API
  endpoint to restart a failed run yet (see below).
- **Dublin Core mapping.** DSpace sends several `dc:date` values (accession and
  availability timestamps besides the issue date). The issue date is the first
  value that is not a full timestamp. The handle URL becomes the record link,
  and ISBNs are taken only from identifiers that look like ISBNs. OAKTrust
  escapes values twice (`Texas A&M` arrives as `Texas A&amp;amp;M`), so after
  XML parsing every value is decoded once more: XML and HTML entities and
  numeric references, in a single pass, with a bare `&` left alone. Rows stored
  before this decoding was added are corrected when a harvest sees them again.

A harvest can also run when the app starts, through Spring Boot's batch
runner. Pass job parameters in Spring Batch's `name=value,type,identifying`
form, with a unique `requestedAt` so the run is a new job instance:

```sh
java -jar target/shelfmark-0.1.0-SNAPSHOT.jar \
  --spring.batch.job.enabled=true --spring.batch.job.name=oaiHarvest \
  "requestedAt=$(date +%s),java.lang.Long" "maxRecords=200,java.lang.Long,false"
```

The app keeps serving requests while the harvest runs.

## Security

- Admin endpoints need the `X-API-Key` header, compared in constant time. With
  no key configured they are closed, not open.
- Outbound requests go only to hosts in `shelfmark.http.allowed-hosts`. Base
  URLs are checked at startup, every request is checked again by an
  interceptor, and redirects are not followed.
- Input limits: query length 200, at most 12 words passed to SRU, page 1 to 20,
  record ids checked against each source's id pattern before any request,
  setSpec restricted to setSpec characters, harvest size capped.
- User words reach the SRU server as quoted, escaped CQL terms, so input such as
  `title=x or 1=1` is searched as plain words. The local index uses bound
  parameters only.
- XML from upstream services is parsed with DTDs and external entities disabled.
- Error responses never include stack traces or exception messages from inside
  the server. The admin-only harvest status shows the first 500 characters of a
  failed run's exit message, which is where Spring Batch records the cause.

## Accessibility

The UI targets WCAG 2.1 AA.

- Landmarks (`header`, `main`, `footer`, a `search` form), a skip link that is
  the first focusable element, and one `h1` per view.
- The search box has a visible label. The sources are a `fieldset` with a
  legend. Validation messages are tied to their fields with
  `aria-describedby` and `aria-invalid`.
- An `aria-live="polite"` status region announces the number of results and any
  source that timed out or failed. Source problems are written out in words,
  never shown by color alone.
- After paging, focus moves to the results heading. Opening a record moves focus
  to its title.
- Call numbers on the spine labels are read by screen readers as one string; the
  stacked lines are hidden from them.
- Every control is keyboard-operable with a visible 3 px focus ring. Text
  contrast is at least 4.5:1 and control borders at least 3:1. Buttons and the
  clickable checkbox labels are at least 44 px tall. Motion is limited to one fade and a progress
  bar, and both are turned off under `prefers-reduced-motion`.
- Fonts are self-hosted from npm packages under the SIL Open Font License
  (Newsreader, Atkinson Hyperlegible Next). There is no CDN.

How it is tested:

- `npm run test:a11y` builds the app, serves it with `vite preview`, answers the
  API from fixtures and runs axe-core (tags `wcag2a`, `wcag2aa`, `wcag21a`,
  `wcag21aa`). It covers the home page, results with a timed-out source,
  results at 375 px (also checked for horizontal scrolling), the record view and
  the error state. It also checks that the skip link comes first and moves
  focus, that a search can be run and a record opened with the keyboard only,
  and that focus is visible. If Chromium is not installed, each test skips with
  a message that says how to install it.
- Vitest tests check the accessible names, descriptions and live-region text
  directly.

axe-core finds many WCAG failures, not all of them. These tests do not replace
a manual screen-reader pass, which has not been done.

## Tests

```sh
./mvnw verify          # backend: unit, WebMvcTest, Spring Batch and API integration tests
cd web && npm test     # frontend unit tests (Vitest, jsdom)
cd web && npx playwright install chromium && npm run test:a11y
```

No test touches the network. WireMock serves trimmed copies of real SRU,
Open Library and OAI-PMH responses (`src/test/resources/fixtures`). Remote base
URLs in the test profile point at a closed local port, so a missed stub fails
instead of reaching the internet.

Backend coverage includes MARC parsing, ISBN handling, decoding of doubly escaped
Dublin Core values, merging rules, timeouts and errors per connector, the host
allowlist, resumption-token paging, the record cap, restart from a saved
position, the full batch job on H2 (counts, idempotent re-runs, updates,
deletions, a failing repository, the one-at-a-time rule), the startup harvest,
and every API status code with its problem detail.

`PostgresIntegrationTest` runs the migrations and full-text search against
PostgreSQL 17 in Testcontainers. It is skipped when no Docker daemon is
reachable; start Docker to run it.

## Not built yet

- No endpoint to restart or stop a harvest run. The reader saves its position,
  but only Spring Batch's own APIs can use it.
- No scheduled harvests and no `ListSets` browsing. A set has to be named by its
  setSpec.
- Only the `oai_dc` metadata format is harvested.
- Duplicates are merged within a page of results, not across pages, and there
  is no relevance ranking across sources beyond interleaving.
- No holdings or availability. Call numbers are classification numbers from the
  records, not shelf locations in any particular library.
- The UI's source labels are fixed in the front end rather than read from the
  server.
- The PostgreSQL path has only been verified by the Testcontainers test
  definition. It was not run on the development machine, where Docker was not
  running.
- No user accounts, no rate limiting, and no production deployment
  configuration.

## License

MIT. See [LICENSE](LICENSE).
