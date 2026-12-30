// Render each page directly from the dashboard's filtered rows. No hidden table.
function createComplaintList({stageBadge, isOverdue, openTicketMenu, closeTicketMenu, hideColumn}) {
    const list = document.getElementById("mobileComplaintList");
    const menu = document.getElementById("ticketMenu");
    const order = document.getElementById("sortField");
    const direction = document.getElementById("sortDirection");
    const size = document.getElementById("rowsPerPage");
    const filters = document.getElementById("extraFilters");
    const toggle = document.getElementById("filterToggle");
    let records = [], fields = [], page = 1, activeButton = null;
    let idKey, nameKey, dateKey;
    const collator = new Intl.Collator(undefined, {numeric: true, sensitivity: "base"});

    function renderCard(row) {
        const card = document.createElement("details");
        card.className = "mobile-complaint-card";
        card.classList.toggle("row-breach", isOverdue(row));
        const id = row[idKey];
        const name = row[nameKey];
        const date = row[dateKey];
        const summary = $("<summary>");
        const heading = $("<span class='mobile-card-heading'>").appendTo(summary);
        const title = $("<span class='mobile-card-title'>").appendTo(heading);
        $("<strong class='mobile-card-ticket'>").text(id ? "#" + id : "Complaint").appendTo(title);
        if (row["Ticket Stage"]) title.append(stageBadge(row["Ticket Stage"], row));
        if (name) $("<span class='mobile-card-name'>").text(name).appendTo(heading);
        if (date) $("<span class='mobile-card-date'>").text(date).appendTo(heading);
        const actions = $("<button type='button' class='dots-btn'>⋮</button>")
            .attr("aria-label", "Ticket actions " + (id || ""))
            .attr("aria-controls", "ticketMenu")
            .on("click", function (event) {
                event.preventDefault();
                event.stopPropagation();
                if (activeButton === this && menu.classList.contains("open")) {
                    closeTicketMenu();
                    return;
                }
                activeButton = this;
                openTicketMenu(this, row);
            });
        summary.append(actions);
        const details = $("<div class='mobile-card-details'>");
        for (const {key, label} of fields) {
            const value = key.trim() === "Current Status" ? PdoDashboardLabels.stage(row, row[key]) : row[key];
            if (value == null || !String(value).trim()) continue;
            if (key === idKey || key === dateKey || key === nameKey || key === "Ticket Stage") continue;
            const field = $("<div class='mobile-card-field'>").appendTo(details);
            $("<span class='mobile-card-label'>").text(label).appendTo(field);
            $("<span class='mobile-card-value'>").text(value).appendTo(field);
        }
        card.append(summary[0], details[0]);
        card.addEventListener("toggle", () => {
            if (!card.open) return;
            list.querySelectorAll("details[open]").forEach(other => {
                if (other !== card) other.open = false;
            });
        });
        return card;
    }

    function renderPage(number, scroll = false) {
        closeTicketMenu();
        activeButton = null;
        const limit = Number(size.value);
        page = Math.max(1, Math.min(number, Math.ceil(records.length / limit)));
        const start = (page - 1) * limit;
        const end = Math.min(start + limit, records.length);
        list.replaceChildren(...records.slice(start, end).map(renderCard));
        $("#emptyState").toggle(!records.length);
        $("#pageInfo").text((records.length ? start + 1 : 0) + "–" + end + " of " + records.length);
        $("#prevPage").prop("disabled", page === 1);
        $("#nextPage").prop("disabled", end >= records.length);
        if (scroll) list.scrollIntoView({block: "start"});
    }

    function sortCards() {
        direction.disabled = !order.value;
        const descending = direction.textContent === "↓";
        direction.setAttribute("aria-label", descending ? "Sort ascending" : "Sort descending");
        if (order.value) {
            const sign = descending ? -1 : 1;
            records.sort((a, b) => sign * collator.compare(a[order.value] ?? "", b[order.value] ?? ""));
        } else {
            records.sort((a, b) => a._rowId - b._rowId);
        }
        renderPage(1);
    }

    order.onchange = () => {
        direction.textContent = "↑";
        sortCards();
    };
    direction.onclick = () => {
        direction.textContent = direction.textContent === "↑" ? "↓" : "↑";
        sortCards();
    };
    size.onchange = () => renderPage(1, true);
    document.getElementById("prevPage").onclick = () => renderPage(page - 1, true);
    document.getElementById("nextPage").onclick = () => renderPage(page + 1, true);
    $("#fSearch").on("keydown", event => {
        if (event.key === "Enter" && !event.isComposing) $("#btnApply").trigger("click");
    });
    function showFilters(show) {
        filters.hidden = !show;
        toggle.setAttribute("aria-expanded", String(show));
        $(".multiselect-panel.open").removeClass("open");
    }
    toggle.onclick = () => showFilters(filters.hidden);
    $("#btnApply, #btnClear").on("click", () => {
        showFilters(false);
        document.activeElement.blur();
    });
    function dismissMenu() {
        if (menu.classList.contains("open")) closeTicketMenu();
    }
    window.addEventListener("scroll", dismissMenu, {passive: true});
    window.addEventListener("resize", dismissMenu);

    return function updateCards(rows, columns, allRows) {
        records = rows;
        idKey = columns.find(key => /^(ticket id|pdo_ticket_id)$/i.test(key.trim())) || columns[1];
        nameKey = columns.find(key => /^(caller name|citizen name|complainant|name)$/i.test(key.trim()));
        dateKey = columns.find(key => /^(date|creation date|created date|pdo_creation_date)$/i.test(key.trim()));
        fields = columns.filter(key => !/caller number|citizen number|mobile number/i.test(key)
                && !hideColumn?.(key))
            .map(key => ({
                key,
                label: /^(caller name|complainant|name)$/i.test(key.trim())
                    ? "Citizen Name" : PdoDashboardLabels.columnLabel(key, allRows)
            }));
        order.replaceChildren(new Option("Sort by", ""));
        for (const field of fields) order.add(new Option(field.label, field.key));
        order.disabled = records.length < 2;
        direction.textContent = "↑";
        direction.setAttribute("aria-label", "Sort descending");
        direction.disabled = true;
        const count = [...filters.querySelectorAll("input, select")].filter(input =>
            input.type === "checkbox" ? input.checked : input.value).length;
        $("#filterCount").text(count ? " (" + count + ")" : "");
        renderPage(1);
    };
}
