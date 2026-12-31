(function (global) {
    "use strict";

    var RWS_CATEGORY = "rural drinking water";
    var nonWaterMonitors = ["DS", "PD", "CPO"];
    var role = "";

    function normalized(value) {
        return String(value == null ? "" : value).trim().toLowerCase();
    }

    function isRwsRole(value) {
        var current = String(value || "").toUpperCase();
        return current === "AE" || current === "JE" || current === "AEE" || current === "EE";
    }

    function categoryOf(row) {
        if (!row) return "";
        return row["Issue Category"] || row["Category"] || row.issue_category || row.pdo_issue_category
                || row.category || row["Complaint Category"] || "";
    }

    function isRws(row) {
        return normalized(categoryOf(row)).indexOf(RWS_CATEGORY) >= 0;
    }

    function inMonitorScope(row) {
        if (role === "EE") return isRws(row);
        if (nonWaterMonitors.includes(role)) return !!normalized(categoryOf(row)) && !isRws(row);
        return true;
    }

    function workOfficerLabel(overrideRole) {
        return overrideRole === "AE" || overrideRole === "JE"
                ? overrideRole : (role === "AE" || role === "JE" ? role : "AE/JE");
    }

    function stage(row, value, overrideRole) {
        var current = String(value == null ? "" : value);
        switch (current) {
            case "PDO_ACCEPTANCE_PENDING": return "Received";
            case "PDO_RESOLUTION_PENDING": return "Accepted";
            case "PDO_IN_PROCESS": return "In Process";
            case "NOT_APPLICABLE": return "Not Applicable";
            case "CLOSED_BY_PDO": return "Resolved";
        }
        if (nonWaterMonitors.includes(role)) {
            if (current === "EO_REVIEW_PENDING") return "Review pending";
            if (current === "PDO_REWORK_PENDING") return "PDO rework pending";
            if (current === "APPROVED_AND_CLOSED") return "Approved and closed";
            if (current === "EO") return "EO / AD";
        }
        if (!isRws(row)) return current;
        var workOfficer = workOfficerLabel(overrideRole);
        var aliases = {
            "Closed by PDO": "Closed by " + workOfficer,
            "PDO_REWORK_PENDING": workOfficer + " rework pending",
            "Rejected by EO": "Returned by AEE",
            "Rejected by AEE": "Returned by AEE",
            "Escalated by EO": "Returned by AEE",
            "Reopened by Citizen": "Reopened — " + workOfficer + " rework pending",
            "Assigned": "Assigned — awaiting " + workOfficer + " acceptance",
            "PDO": workOfficer,
            "EO": "AEE",
            "EO Review Pending": "AEE review pending",
            "EO_REVIEW_PENDING": "AEE review pending",
            "Approved": "Approved and closed",
            "Approved by AEE": "Approved by AEE — Closed",
            "CEO Closed": "Approved and closed",
            "APPROVED_AND_CLOSED": "Approved and closed"
        };
        return aliases[current] || current;
    }

    // Presentation only: filter and route on the original procedure values.
    function stageBadgeClass(value) {
        var text = normalized(value).replace(/_/g, " ");
        if (/not applicable|reject|escalat|overdue/.test(text)) return "badge-rejected";
        if (/review|submitted|resolved reworked/.test(text)) return "badge-review";
        if (/reopen|rework|returned/.test(text)) return "badge-rework";
        if (/closed|approved|resolved/.test(text)) return "badge-resolved";
        if (/accepted|resolution pending|in progress|in process|^(pdo|ae|je|ae\/je)$/.test(text)) return "badge-progress";
        if (/pending|received|assigned|awaiting/.test(text)) return "badge-pending";
        return "badge-review";
    }

    function columnLabel(column, rows, overrideRole) {
        if (nonWaterMonitors.includes(role)) return column.replace(/^EO /, "Reviewer ");
        var useRwsLabels = isRwsRole(overrideRole) || isRwsRole(role)
                || (rows && rows.length && rows.every(isRws));
        if (!useRwsLabels) return column;
        var value = String(column || "");
        var officer = workOfficerLabel(overrideRole);
        if (/pdo executive|pdo officer/i.test(value)) return officer + " Officer";
        if (/pdo exec number|pdo no/i.test(value)) return officer + " No";
        if (/pdo resolution date/i.test(value)) return officer + " Resolution Date";
        if (/pdo accepted date/i.test(value)) return officer + " Accepted Date";
        if (/pdo assigned date/i.test(value)) return officer + " Assigned Date";
        if (/pdo remark/i.test(value)) return officer + " Remark";
        if (/^eo officer$|^eo executive$|^eo no/i.test(value)) return "AEE Officer";
        if (/^eo assigned date/i.test(value)) return "AEE Assigned Date";
        if (/^eo remarks?/i.test(value)) return "AEE Remarks";
        if (/^eo reject count/i.test(value)) return "AEE Reject Count";
        if (/^ceo officer$|^ceo no/i.test(value)) return "EE Officer";
        if (/ceo remarks?/i.test(value)) return "EE Remarks";
        if (/ceo action date/i.test(value)) return "EE Action Date";
        if (/ceo file/i.test(value)) return "EE Report File";
        return value;
    }

    function setLabel(selector, text) {
        var element = document.querySelector(selector);
        if (!element) return;
        var icon = element.querySelector(".stat-icon");
        while (element.firstChild) element.removeChild(element.firstChild);
        if (icon) element.appendChild(icon);
        element.appendChild(document.createTextNode(text));
    }

    function setFieldLabel(inputSelector, text) {
        var input = document.querySelector(inputSelector);
        var label = input && input.parentElement
                ? input.parentElement.querySelector("label") : null;
        if (label) label.textContent = text;
    }

    function hide(selector) {
        var element = document.querySelector(selector);
        if (element) element.style.display = "none";
    }

    function applyStaticLabels(currentRole) {
        var current = String(currentRole || "").toUpperCase();
        if (current === "AE" || current === "JE") {
            var title = document.querySelector(".page-title");
            if (title) title.textContent = current + " Dashboard";
            setLabel(".stat-card.total .stat-label", "Received");
            setLabel(".stat-card.rejected .stat-label", "Rework");
            var rejected = document.querySelector("#rejectedBadge");
            if (rejected) rejected.textContent = "Returned by AEE — resubmit";
            var remarks = document.querySelector("#eoRemarksBox b");
            if (remarks) remarks.textContent = "AEE rejection remarks";
        } else if (current === "AEE") {
            var reviewTitle = document.querySelector(".page-title");
            if (reviewTitle) reviewTitle.textContent = "AEE Review Dashboard";
            setLabel(".stat-card.assigned .stat-label", "AE/JE Work Submitted");
            setLabel(".stat-card.approved .stat-label", "Approved and closed");
            setLabel(".stat-card.rejected .stat-label", "Returned to AE/JE");
            var reviewRejected = document.querySelector("#rejectedBadge");
            if (reviewRejected) reviewRejected.textContent = "Returned to AE/JE — read only";
            var escalated = document.querySelector("#escalatedBadge");
            if (escalated) escalated.textContent = "Returned to AE/JE — read only";
            setFieldLabel("#mEoRemarks", "AEE Remarks");
            setFieldLabel("#mPdoRemarks", "AE/JE Remarks");
        } else if (current === "AD-NREGA" || current === "AD-PR") {
            var reviewerTitle = document.querySelector(".page-title");
            if (reviewerTitle) reviewerTitle.textContent = current + " Review Dashboard";
            setLabel(".stat-card.assigned .stat-label", "Assigned");
            setLabel(".stat-card.approved .stat-label", "Approved and closed");
            setLabel(".stat-card.rejected .stat-label", "Returned for rework");
            setFieldLabel("#mEoRemarks", current + " Remarks");
            setFieldLabel("#mPdoRemarks", "PDO Remarks");
        } else if (current === "EE" || nonWaterMonitors.includes(current)) {
            var monitorTitle = document.querySelector(".page-title");
            if (monitorTitle) monitorTitle.textContent = current + " Monitoring Dashboard";
            var hiddenStages = current === "EE" ? ["PDO", "EO"] : ["AE", "JE", "AEE"];
            hiddenStages.forEach(function (stage) {
                hide('.stat-card[data-stage="' + stage + '"]');
                var select = document.getElementById("ms" + stage[0] + stage.slice(1).toLowerCase());
                if (select) select.closest(".field").style.display = "none";
            });
            if (current === "EE") {
                setFieldLabel("#mEoRemarks", "AEE Remarks");
                setFieldLabel("#mCeoRemarks", "EE Remarks");
            } else {
                setLabel('.stat-card[data-stage="EO"] .stat-label', "EO / AD");
                setLabel('label[for="msEoBtn"]', "Reviewer (EO / AD)");
                setLabel("#msEoLabel", "All reviewers");
            }
            hide("#menuUploadReport");
            hide("#btnSubmitReport");
        }
    }

    function init() {
        return fetch("officer-auth", {cache: "no-store"})
                .then(function (response) {
                    return response.ok ? response.json() : null;
                })
                .then(function (state) {
                    role = state && state.authenticated ? String(state.role || "").toUpperCase() : "";
                    applyStaticLabels(role);
                    return state ? role : null;
                })
                .catch(function () {
                    role = "";
                    return null;
                });
    }

    global.PdoDashboardLabels = {
        init: init,
        isRws: isRws,
        isNonWaterMonitor: function () { return nonWaterMonitors.includes(role); },
        inMonitorScope: inMonitorScope,
        isRwsRole: function () { return isRwsRole(role); },
        reviewOfficerLabel: function () { return role === "AEE" ? "AEE" : "EO"; },
        stage: stage,
        stageBadgeClass: stageBadgeClass,
        columnLabel: columnLabel
    };
}(window));
