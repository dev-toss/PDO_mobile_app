# RWS Engineer Integration Plan

This plan adds Rural Drinking Water Supply routing to the existing application without creating a separate RWS module or changing the current workflow for other complaint categories.

## Stage 1 — Baseline and safety

- Back up the database and current WAR.
- Record the current PDO/EO/CEO workflow.
- Verify normal complaint submission, resolution, reopen and history.
- Keep a rollback WAR available.

**demo:** Existing application works unchanged.

## Stage 2 — Import and validate RWS mapping

- Import the RWS engineer data from the repository JSON/CSV source files.
- Match records by normalized Taluk and Gram Panchayat.
- Validate the six production Taluks and 189 production Gram Panchayat rows.
- Exclude the separate testing row.
- Treat duplicate phone mappings as one officer identity after review.

**demo:** Search Taluk/Gram Panchayat and verify AE/JE, AEE and EE assignments.

## Stage 3 — Extend Village Master

Keep the existing columns and add:

```text
AE/JE Officer
AE/JE No
AEE Officer
AEE No
EE Officer
EE No
```

Display AE/JE names with the designation suffix `(AE)` or `(JE)`.

**demo:** Open and edit a GP mapping without changing existing PDO/EO data.

## Stage 4 — Add RWS accounts and login roles

Add separate account roles:

```text
AE, JE, AEE, EE
```

The APK role dropdown becomes:

```text
PDO, EO, CEO, AE, JE, AEE, EE
```

Existing dashboards are reused:

```text
AE/JE → PDO dashboard
AEE   → EO dashboard
EE    → CEO monitoring dashboard
```

**demo:** Sign in separately as AE, JE, AEE and EE.

**Implementation status (2026-12-24):**

- [x] Added role codes AE=39, JE=40, AEE=41 and EE=42 without changing PDO=36, EO=37 or CEO=38.
- [x] Imported 18 unique RWS officer accounts from the approved GP CSV into `officer_account_master`.
- [x] Added separate role choices to User Master and the APK officer-login dropdown.
- [x] Mapped AE/JE, AEE and EE to the existing dashboard families with server-side dashboard authorization.
- [x] Built and tested the release/debug APKs and Java 8-compatible WAR locally.
- [ ] Deploy the artifacts and verify each role on the hosted environment.

This stage establishes identity and dashboard access only. RWS-specific ticket routing,
work actions and AEE review permissions remain in Stages 5–7 so the existing
PDO/EO/CEO workflow is not changed prematurely.

## Stage 5 — Add category-specific routing

Only the `Rural Drinking Water` category uses the RWS mapping:

```text
Gram Panchayat → mapped AE or JE
```

All other categories continue using the existing PDO/EO/CEO routing.

**demo:** Submit one RWS complaint and one non-RWS complaint and verify their separate routing.

**Implementation status (2026-12-25):**

- [x] Added the fail-closed Stage 5 procedure migration in `db/rws_stage5_routing_migration.sql`.
- [x] Preserved the existing PDO mapping branch for non-RWS categories.
- [x] Added AE/JE assignment, AEE reference and EE reference for RWS tickets.
- [x] Added server-side EE RWS-only response, history and attachment restrictions.
- [x] Built and verified the Java 8-compatible WAR locally.
- [ ] Apply the SQL migration to the hosted database; the configured MySQL host was unreachable from the development workspace.
- [ ] Deploy the WAR and run the RWS/non-RWS citizen submission smoke tests.

## Stage 6 — Implement the RWS work/rework workflow

```text
Citizen
  → AE/JE
  → AE/JE completes work
  → CLOSED_BY_PDO
  → Citizen reopens
  → same AE/JE receives rework
  → AE/JE submits rework
  → AEE review
```

The same ticket ID and AE/JE assignment are retained after reopen.

**demo:** Complete, reopen and resubmit one RWS complaint.

**Implementation status (2026-12-26):**

- [x] AE/JE accounts can accept and update only RWS tickets assigned to their own mobile number.
- [x] PDO accounts retain the existing non-RWS work path.
- [x] RWS first-pass completion uses the existing `CLOSED_BY_PDO` contract and role-aware dashboard labels.
- [x] Citizen reopen retains the same ticket and AE/JE assignment.
- [x] AE/JE rework submission returns the ticket to `EO_REVIEW_PENDING` with the mapped AEE reference.
- [ ] Implement AEE approve/reject actions in Stage 7.
- [ ] Deploy the updated WAR and run the hosted RWS completion/reopen smoke test.

## Stage 7 — AEE/EE review and terminology

```text
AEE approves → APPROVED_AND_CLOSED
AEE rejects  → PDO_REWORK_PENDING for the same AE/JE
```

The EE receives monitoring visibility through the existing CEO dashboard.

RWS-visible terminology:

```text
AE/JE Acceptance
AE/JE Resolution
AEE Review
EE Monitoring
```

Existing categories continue to display PDO/EO/CEO terminology.

**demo:** Demonstrate AEE approval, AEE rejection and EE monitoring.

**Implementation status (2026-12-28):**

- [x] AEE review endpoint accepts only mapped RWS tickets assigned to that AEE.
- [x] AEE approval moves the ticket to `APPROVED_AND_CLOSED` and records an `AEE_APPROVED` audit event.
- [x] AEE rejection requires remarks, moves the ticket to `PDO_REWORK_PENDING`, and records `AEE_REJECTED`.
- [x] AEE rejection returns the same ticket to the same AE/JE.
- [x] EE remains read-only and RWS-monitoring-only.
- [x] Citizen labels now display `Approved by AEE — Closed` for RWS final closure.
- [x] Built and verified the Java 8-compatible WAR locally.
- [ ] Deploy the WAR and test AEE approve/reject and repeated AE/JE rework on the hosted environment.

## Stage 8 — SLA, tests and deployment

- Add category-aware SLA labels and descriptions.
- Validate overdue calculations for AE/JE, AEE and EE stages.
- Test Kannada/UTF-8 names and GP values.
- Test duplicate phone handling.
- Test ticket history and exports.
- Compile Java for the project’s Java 8 target.
- Build and validate `dist/pdomobile.war`.
- Deploy to Tomcat and run smoke tests for RWS and non-RWS complaints.
- Keep a rollback WAR and database backup.

**Implementation status (2026-12-28):**

- [x] Updated SLA descriptions to distinguish EO review for non-RWS from AEE review for RWS.
- [x] Added AEE/EE-aware overdue calculation for `EO_REVIEW_PENDING` while preserving the existing EO behavior.
- [x] Added a Flutter widget test covering separate PDO, EO, CEO, AE, JE, AEE and EE role choices.
- [x] Flutter analysis and tests pass.
- [x] Java 8 compilation and WAR verification pass.
- [ ] Deploy the final WAR and run the complete hosted RWS/non-RWS smoke test.
- [ ] Create the final deployment backup/rollback record on the server.

## Acceptance checklist

1- [ ] 189 production RWS GP mappings imported.
2- [ ] Testing GP excluded from production routing.
3- [ ] AE and JE accounts remain separate.
4- [ ] AEE receives completed AE/JE work.
5- [ ] EE can monitor RWS tickets.
6- [ ] Citizen reopen returns to the same AE/JE.
7- [ ] AEE rejection returns work to the same AE/JE.
8- [ ] Non-RWS PDO/EO/CEO workflow is unchanged.
9- [ ] SLA and history work for both workflow families.
10- [ ] Java 8-compatible WAR is built and deployed.
