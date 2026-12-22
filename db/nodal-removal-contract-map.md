# Direct PDO/EO migration contract map

This map records the live procedure contracts before removing legacy Nodal
dependencies. Procedure signatures must remain unchanged during the rewrite.

## Dashboard procedures

| Procedure | Parameters | Consumer | Contract to preserve |
|---|---:|---|---|
| `sp_data_pdo_rtm` | 7 | `pdodashboard.html` | PDO queue rows, ticket stage, SLA/overdue fields |
| `sp_data_eo_rtm` | 7 | `eodashboard.html` | EO queue rows, ticket stage, SLA/overdue fields |
| `sp_data_ceo_rtm` | 11 | `ceodashboard.html` | CEO oversight rows, ticket stage, SLA/overdue fields |
| `sp_data_pdo_fetch` | 3 | PDO ticket detail | Full PDO ticket detail |
| `sp_data_eo_fetch` | 3 | EO ticket detail | Full EO ticket detail |
| `sp_data_ceo_fetch` | 1 | CEO ticket detail | Full CEO ticket detail |

## Workflow procedures

| Procedure | Purpose | Nodal rewrite |
|---|---|---|
| `sp_citizen_mobile_complaint_create_for_account` | New direct PDO/EO complaint | Keep direct routing; remove Nodal reads/writes later |
| `sp_pdo_mobile_data_update` | PDO mobile work/rework update | Keep status transitions; remove Nodal history fields later |
| `sp_pdo_accept_ticket` | PDO acceptance | Keep PDO validation and status transition |
| `sp_pdo_data_update` | PDO dashboard update | Keep PDO validation and status transition |
| `sp_eo_review_action` | EO approve/reject | Keep EO decision loop and status transition |
| `sp_citizen_reopen_complaint` | Citizen reopen | Keep same PDO and `PDO_REWORK_PENDING` |

## Nodal-only procedures to remove after consumers are rewritten

- `sp_data_nodal_assign_eo`
- `sp_data_nodal_fetch`
- `sp_data_nodal_history`
- `sp_data_nodal_rtm`

## Required status flow

```text
PDO_ACCEPTANCE_PENDING
  -> PDO_RESOLUTION_PENDING
  -> CLOSED_BY_PDO
  -> PDO_REWORK_PENDING (citizen reopen or EO rejection)
  -> EO_REVIEW_PENDING
  -> APPROVED_AND_CLOSED (EO approval)
```

## Legacy fields to remove only after the procedure rewrite

- `pdo_nodal_code`
- `pdo_nodal_officer`
- `pdo_nodal_no1`
- `pdo_nodal_remarks`
- `nodal_officer`
- `nodal_officer_number`
- `nodal_officer_date`
- `pdo_verified_by_nodal`
