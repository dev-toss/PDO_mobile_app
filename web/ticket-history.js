(function (global) {
    "use strict";

    function element(tag, text, className) {
        var node = document.createElement(tag);
        if (className) node.className = className;
        if (text) node.textContent = text;
        return node;
    }

    function render(body, result, ticket, role) {
        var columns = result.columns;
        var keys = columns.map(function (name) { return name.trim().toLowerCase().replace(/_/g, " "); });
        var labels = columns.map(function (name) {
            return PdoDashboardLabels.columnLabel(name.trim(), [ticket], role);
        });
        var statusIndex = keys.findIndex(function (key) {
            return /^(current status|ticket stage|status|pdo current status)$/.test(key);
        });
        var created = keys.indexOf("creation date");
        var updated = keys.indexOf("updated on");
        var actor = keys.indexOf("updated by");
        var list = element("ol");
        body.replaceChildren();
        if (created >= 0 && result.rows[0][created]) {
            body.append(element("div", "Created: " + result.rows[0][created], "history-created"));
        }
        result.rows.forEach(function (row) {
            var entry = element("li");
            var stage = PdoDashboardLabels.stage(ticket, row[statusIndex], role) || "Update";
            entry.append(element("strong", stage.replace(/_/g, " ")));
            var meta = [row[updated], row[actor] && "By " + row[actor]].filter(Boolean);
            if (meta.length) entry.append(element("div", meta.join(" · "), "history-meta"));
            columns.forEach(function (_, i) {
                if ([created, updated, actor, statusIndex].includes(i)) return;
                var value = row[i] == null ? "" : String(row[i]).trim();
                if (!value || value === "—" || value === "-") return;
                var field = element("div");
                field.append(element("b", labels[i] + ": "), document.createTextNode(value));
                entry.append(field);
            });
            list.append(entry);
        });
        body.append(list);
    }

    global.openTicketHistory = function (ticketId, ticket, role, callProcedure) {
        var dialog = element("dialog");
        dialog.id = "historyModalOverlay";
        dialog.setAttribute("aria-labelledby", "historyModalTitle");
        var bar = element("div", "", "history-bar");
        var title = element("strong", "Ticket History — " + ticketId);
        title.id = "historyModalTitle";
        var close = element("button", "Close");
        close.type = "button";
        close.id = "btnCloseHistory";
        close.onclick = function () { dialog.close(); };
        bar.append(title, close);
        var body = element("div", "Loading history…", "history-events");
        body.setAttribute("aria-live", "polite");
        body.tabIndex = 0;
        dialog.append(bar, body);
        dialog.onclick = function (event) {
            if (event.target === dialog) dialog.close();
        };
        dialog.onclose = function () { dialog.remove(); };
        document.body.append(dialog);
        dialog.showModal();

        function failed() {
            body.textContent = "Failed to load history. Please try again.";
        }
        callProcedure("sp_ticket_history", [ticketId]).done(function (response) {
            if (!dialog.open) return;
            var result = response && response.success && response.result;
            if (!result || !Array.isArray(result.rows)) return failed();
            if (!result.rows.length) {
                body.textContent = "No history found";
                return;
            }
            if (!Array.isArray(result.columns)) return failed();
            render(body, result, ticket, role);
        }).fail(failed);
    };
})(window);
