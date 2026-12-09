# Architecture decision: strengthen the offline training loop

Date: December 3, 2026. Status: implemented for Android 0.9.0, except sections explicitly marked future.

## Boundaries and flow

```mermaid
flowchart LR
    UI[Compose planner / live logger / review] --> Domain[Pure planner and session-review functions]
    UI --> Studio[TrainingStudio StateFlow]
    Studio --> Port[StudioStorage]
    Port --> DB[(Private SQLite)]
    DB --> Studio
    File[User-selected routine JSON] --> Codec[Bounded validated codec]
    Codec --> Editor[Routine editor preview]
    Editor --> Studio
```

`shared` owns exercise and plan models plus movement education. `data` owns the deterministic planner, session-review calculations, and existing serialized TrainingStudio lifecycle. Android UI orchestrates file pickers and presents state; `StudioDatabase` is the persistence adapter. No new cloud service or database schema is required.

The existing database/observable repository remains the source of saved truth, consistent with [Android offline-first guidance](https://developer.android.com/topic/architecture/data-layer/offline-first). Draft changes publish immediately, then checkpoint through the existing mutex/conflated queue. Finish remains transactional and idempotent. No network request is on the routine creation or set-logging path.

## Invariants and failure handling

- Generated templates do not save until reviewed in the existing routine editor. The builder holds saveable primitive choices; saved plans contain ordinary exercise prescriptions.
- Copying a set never marks it completed and never overwrites entered or logged values. Values stay in the active workout’s selected unit; no unit reinterpretation occurs.
- A swap can replace only an exercise with no logged sets. Confirmation explains the removal of unlogged values. Both draft exercise and plan snapshot update together; existing routines and completed history are untouched.
- Imported files must have the explicit routine format/version, fit within 256 KB and pass existing routine validation. Fresh routine/exercise IDs prevent accidental overwrite. Imported schedules are discarded. UI never executes embedded paths, URLs or instructions.
- Export runs off the main thread and uses Android’s document picker without broad storage permissions. Failures retain local routines and surface retry guidance. A partially written external file may remain on provider failure.
- Session comparisons use the previous workout with the same normalized exercise-name set. They compare recorded external volume, not physiological strength, calories, or workout quality. First observations establish a baseline instead of invented personal records.
- Recent completion ID is transient UI state; persisted history remains accessible after a restart. A failed history refresh retains the successful completion notice and cannot resurrect a finished draft.

## Performance and scale

No server is needed for current app-owned training records; cloud operating cost is therefore not proportional to installed users for this functionality. ML Kit’s own services remain independently disclosed.

Planner computation is bounded by a small curated catalog. Import size, exercise count, text lengths, sets and load values are bounded. The live UI groups exercise history once per performance snapshot and memoizes record calculations instead of rescanning everything on every keystroke.

Current limitation: StudioDatabase loads full performance history, and reviews are linear in loaded history. This has not been benchmarked for millions of sets. Before introducing a large-history scale claim, add paginated session queries, indexed per-exercise history and persisted/SQL aggregates; benchmark at 1k/10k sessions with cold-start and memory budgets. Do not hide missing scalability behind a microservices diagram.

## Future synchronization design — not implemented

Retain local SQLite as the offline read source. Use immutable completion IDs, a transactional outbox, background retry and idempotent server writes. Scope all server records by authenticated user ID, with authorization on every request. Version editable routines, avoid last-write-wins destruction of completed sets, and surface conflicts requiring review. Apply encryption in transit/at rest, consent, export/deletion, backup retention and abuse controls before launch.

Begin with a modular monolith and managed relational database. Store media separately behind object storage/CDN. Introduce queues or separate services only for measured contention, independent workloads or operational ownership. Cloud scale, cost and reliability budgets must be set from actual beta usage, not fabricated user counts.

## Trade-offs

Templates are explainable and offline, but not adaptive coaching. Exercise-name normalization preserves current schema compatibility but cannot distinguish machines with different leverage; future canonical exercise/equipment IDs need migrations that preserve historical meaning. Routine portability helps acquisition and ownership, but full-history restore remains a separate reliability project.

The new UI dialogs are isolated from the existing large StudioScreens file; a broader ViewModel/screen-state split can follow once navigation and restoration tests cover it. Do not rewrite stable persistence in the same release as feature expansion.
