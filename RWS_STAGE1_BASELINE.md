# RWS Stage 1 Baseline

Date: 2026-12-23

## Scope

Stage 1 records the current application and database baseline before adding RWS
engineer routing. No RWS routing changes are applied in this stage.

## Protected artifacts

- Current WAR baseline: `dist/pdomobile-stage1-baseline.war`
- Current deployment artifact: `dist/pdomobile.war`
- Git branch: `main`

## Existing workflow to preserve

```text
Citizen submits
  -> PDO_ACCEPTANCE_PENDING
  -> PDO_RESOLUTION_PENDING
  -> CLOSED_BY_PDO
  -> citizen reopen
  -> PDO_REWORK_PENDING
  -> EO_REVIEW_PENDING
  -> APPROVED_AND_CLOSED
```

The existing PDO/EO/CEO workflow remains the compatibility baseline for every
category other than Rural Drinking Water.

## Stage 1 acceptance checks

- [x] Current WAR copied before RWS changes.
- [x] Java source remains targeted to Java 8.
- [x] Current database connection is available through `src/java/db.properties`.
- [ ] Existing complaint submit/resolve/reopen flow verified on the hosted UI.
- [ ] Existing PDO, EO and CEO logins verified on the hosted UI.
- [ ] Database backup created on the deployment server.

The last three checks require the deployed environment and are not inferred from
local source files.
