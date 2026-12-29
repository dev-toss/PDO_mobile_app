document.addEventListener('DOMContentLoaded', () => {
  const table = document.getElementById('dataTable');
  const body = document.getElementById('tableBody');
  if (!table || !body) return;

  const cards = document.createElement('div');
  cards.id = 'mobileComplaintCards';
  table.insertAdjacentElement('afterend', cards);
  let activeMobileMenu = null;

  function renderCards() {
    cards.replaceChildren();
    const headers = Array.from(table.querySelectorAll('thead th')).map((header) => header.textContent.trim());
    body.querySelectorAll(':scope > tr').forEach((row) => {
      const cells = Array.from(row.children);
      const ticketIndex = Math.max(0, headers.findIndex((header) => /ticket id/i.test(header)));
      const nameIndex = headers.findIndex((header) => /caller name|citizen name|complainant|^name$/i.test(header));
      const dateIndex = headers.findIndex((header) => /date|created/i.test(header));
      const details = document.createElement('details');
      details.className = 'mobile-complaint-card';
      details.classList.toggle('row-breach', row.classList.contains('row-breach'));
      const summary = document.createElement('summary');
      const heading = document.createElement('span');
      heading.className = 'mobile-card-heading';
      const ticket = document.createElement('span');
      ticket.className = 'mobile-card-ticket';
      const ticketNode = cells[ticketIndex]?.querySelector('.ticket-id-text');
      const ticketValue = (ticketNode?.textContent || cells[ticketIndex]?.textContent || '')
        .replace(/[⋮…]/g, '').trim();
      ticket.textContent = ticketValue ? `#${ticketValue}` : '#Complaint';
      heading.appendChild(ticket);
      if (dateIndex >= 0 && cells[dateIndex]?.textContent.trim()) {
        const date = document.createElement('span');
        date.className = 'mobile-card-date';
        date.textContent = cells[dateIndex].textContent.trim();
        heading.appendChild(date);
      }
      if (nameIndex >= 0 && cells[nameIndex]?.textContent.trim()) {
        const name = document.createElement('span');
        name.className = 'mobile-card-date';
        name.textContent = cells[nameIndex].textContent.trim();
        heading.appendChild(name);
      }
      const originalMenu = row.querySelector('.dots-btn');
      if (originalMenu) {
        const menu = originalMenu.cloneNode(true);
        menu.className += ' mobile-card-menu';
        menu.addEventListener('click', (event) => {
          event.preventDefault();
          event.stopPropagation();
          const ticketMenu = document.getElementById('ticketMenu');
          if (activeMobileMenu === menu && ticketMenu?.classList.contains('open')) {
            ticketMenu.classList.remove('open');
            activeMobileMenu = null;
            return;
          }
          // Keep the row's existing action handler, anchored to the visible card.
          $(originalMenu).trigger('click', [menu]);
          activeMobileMenu = menu;
        });
        summary.appendChild(menu);
      }
      summary.insertBefore(heading, summary.firstChild);
      details.appendChild(summary);

      const content = document.createElement('div');
      content.className = 'mobile-card-details';
      cells.forEach((cell, index) => {
        if (/caller number|citizen number|mobile number/i.test(headers[index] || '')) return;
        const field = document.createElement('div');
        field.className = 'mobile-card-field';
        const label = document.createElement('span');
        label.className = 'mobile-card-label';
        label.textContent = /caller name|complainant|^name$/i.test(headers[index] || '')
          ? 'Citizen Name'
          : (headers[index] || `Field ${index + 1}`);
        const value = cell.cloneNode(true);
        value.querySelectorAll('.dots-btn').forEach((button) => button.remove());
        value.className = 'mobile-card-value';
        if (index === ticketIndex) value.textContent = ticket.textContent;
        field.append(label, value);
        content.appendChild(field);
      });
      details.appendChild(content);
      details.addEventListener('toggle', () => {
        if (details.open) cards.querySelectorAll('details').forEach((item) => {
          if (item !== details) item.removeAttribute('open');
        });
      });
      cards.appendChild(details);
    });
  }

  new MutationObserver(renderCards).observe(body, {childList: true, subtree: true});
  renderCards();
});
