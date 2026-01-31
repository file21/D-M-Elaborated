# Design.md — Dormitory Management System (V6)

This document explains the *system design* of the JavaFX Dormitory Management System for a reader who already understands OOP/encapsulation/inheritance, but is newer to **desktop app layering**, **DAO/Repository patterns**, and **JavaFX screen composition**.

The codebase is intentionally small and “semester‑project friendly”:
- **No framework**, no Spring, no ORM.
- **Persistence is CSV files** (`/data/*.csv`).
- **UI is JavaFX built in code** (no FXML).

---

## 1) Big picture architecture

The app is split into 4 layers:

1. **UI layer (JavaFX)**  
   Builds screens, reads user input, shows tables/forms, triggers actions.

2. **Service layer (business rules)**  
   Implements the workflow rules: registration, two‑phase submission, approve/decline, messaging, announcements, assignment/export.

3. **DAO / Repository layer (persistence boundary)**  
   Provides CRUD methods for each aggregate (users, students, applications, announcements, messages).

4. **CSV storage (data files)**  
   Plain files under `/data`. Every change is: read → modify in memory → rewrite file.

### Layer interaction diagram (package view)

```mermaid
flowchart LR
  UI[dorm.ui + dorm.ui.components] --> SVC[dorm.service]
  SVC --> DAO[dorm.dao]
  DAO --> CSV[(data/*.csv)]
  SVC --> MODEL[dorm.model]
  UI --> MODEL
  DAO --> UTIL[dorm.util]
  UTIL --> CSV
```

**Rule of thumb while reading code:**
- UI should NOT edit CSV directly.
- DAO should NOT contain approval rules.
- Service is the “center of gravity”.

---

## 2) Packages and their responsibilities

### `dorm.model`
Domain types (entities + enums).  
These classes are mostly **data + invariants**.

Key entities:
- `User` — login identity (username, password hash/plain, role)
- `Student` — profile (ID format `UGR/XXXX/YY`, name, gender, college…)
- `DormApplication` — the “workflow object” with `ApplicationStatus`
- `Announcement` — admin posts visible to students
- `Message` — admin↔student messaging (includes read tracking)

Key enums:
`Role`, `College`, `Gender`, `Residency`, `SponsorshipType`, `AddisSubcity`, `ApplicationStatus`.

### `dorm.dao`
Repository interfaces + CSV implementations.

Pattern used:
- Interface (e.g., `UserRepository`)
- Implementation (e.g., `CsvUserRepository`)
- `DaoFactory` wires the CSV repositories (simple dependency injection)

Also:
- `DataAccessException` wraps IO failures so UI/service don’t deal with `IOException`.

### `dorm.service`
`DatabaseDormService` is the **use‑case layer**.  
It depends on repositories and exposes operations the UI needs, like:
- register/login
- submit phase 1 / phase 2
- filter applications
- approve/decline/resubmit with a reason
- post announcements
- send messages + mark as read
- assign buildings, export CSV

### `dorm.ui` and `dorm.ui.components`
JavaFX screens and reusable panes.

- Top screens:
  - `LoginViewDb`
  - `StudentDashboardDb`
  - `AdminDashboardDb`
  - `OwnerDashboardDb`
- Components:
  - tables, filters, message pane, export util, etc.

### `dorm.util`
Low-level helpers (CSV reading/writing), *not* business rules.

---

## 3) Persistence design (CSV repositories)

Each repository uses a CSV file in `/data`:

| File | Repository | Data |
|------|------------|------|
| `users.csv` | `CsvUserRepository` | login accounts |
| `students.csv` | `CsvStudentRepository` | student profiles |
| `applications.csv` | `CsvApplicationRepository` | dorm applications + status + building |
| `announcements.csv` | `CsvAnnouncementRepository` | posts |
| `messages.csv` | `CsvMessageRepository` | messaging + read state |

### Why CSV forces a specific update style

CSV is not a database. There is no “UPDATE row … WHERE …”.

So implementations follow:
1. **Load all rows** into `List<T>`
2. **Modify** the in-memory list
3. **Rewrite** the entire file

This is simple and defendable for a semester project, but it’s not scalable — and that’s okay here.

---

## 4) Core workflows (sequence diagrams)

### 4.1 Login and routing by Role

```mermaid
sequenceDiagram
  participant U as User
  participant UI as LoginViewDb
  participant S as DatabaseDormService
  participant UR as UserRepository
  U->>UI: Enter credentials
  UI->>S: login(username, password)
  S->>UR: findByUsername(username)
  UR-->>S: User?
  S-->>UI: Optional<User> (valid/invalid)
  UI-->>U: If valid: open dashboard by Role
```

### 4.2 Two-phase application submission (student)

```mermaid
sequenceDiagram
  participant UI as StudentDashboardDb
  participant S as DatabaseDormService
  participant AR as ApplicationRepository
  UI->>S: submitPhase1(studentId, phase1Data)
  S->>AR: findByStudentId(studentId)
  AR-->>S: existing?
  alt no existing
    S->>AR: save(new DormApplication with Phase1 fields)
  else already exists
    S->>AR: update(existing with phase1 changes)
  end
  S-->>UI: status/result
```

Phase 2 is normally blocked until Phase 1 is approved (the service enforces this).

### 4.3 Admin decision: approve/decline/resubmit

```mermaid
sequenceDiagram
  participant UI as AdminDashboardDb
  participant S as DatabaseDormService
  participant AR as ApplicationRepository
  participant MR as MessageRepository
  UI->>S: bulkUpdateStatus(ids, APPROVED/DECLINED/RESUBMIT, reason)
  S->>AR: load applications by ids
  S->>AR: update status field(s)
  opt reason exists
    S->>MR: save(system message to student)
  end
  S-->>UI: success/fail
```

### 4.4 Assign building to approved student

```mermaid
sequenceDiagram
  participant UI as AdminDashboardDb
  participant S as DatabaseDormService
  participant AR as ApplicationRepository
  UI->>S: assignBuilding(studentId, buildingCode)
  S->>AR: findByStudentId(studentId)
  AR-->>S: DormApplication
  S->>AR: update(application.building = buildingCode)
  S-->>UI: result
```

---

## 5) Class-level design (high-value parts)

### Service as the boundary for “rules”

**If something is a rule, it belongs in `DatabaseDormService`.**  
Examples:
- “ID format must be `UGR/XXXX/YY`”
- “Phase 2 is locked until Phase 1 is approved”
- “Admins can message students; students can reply”
- “Owners can create admins”

The UI calls service methods and displays whatever the service returns.

### DAO as the boundary for “IO”

Repositories handle:
- file paths
- CSV parsing/writing
- converting rows ↔ objects
- throwing `DataAccessException`

The service does *not* know how CSV is stored.

---

## 6) How to read the code in the right order

Recommended reading order (fastest to understand):

1. `dorm/App.java` — app entry point & wiring
2. `dorm/dao/DaoFactory.java` — how repositories are constructed
3. `dorm/service/DatabaseDormService.java` — all use cases + rules
4. `dorm/dao/*Repository.java` interfaces — what persistence provides
5. `dorm/dao/Csv*Repository.java` — how CSV persistence works
6. `dorm/ui/LoginViewDb.java` — first screen + role routing
7. Dashboards (`StudentDashboardDb`, `AdminDashboardDb`, `OwnerDashboardDb`)
8. UI components (`dorm/ui/components/*`) — tables/filters/messages/export

---

## 7) Commit message guidelines (for grading)

Good commit messages explain **intent**, not just “edited stuff”.

Suggested pattern:

- `feat(ui): add application filter pane`
- `feat(service): enforce phase-2 locked until phase-1 approved`
- `fix(dao): handle missing csv file by creating header`
- `refactor(model): rename field for clarity`
- `docs: add Design.md and package documentation`

See also: `COMMIT_MESSAGES.md` (added in this repo).

---
