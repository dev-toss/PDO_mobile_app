document.addEventListener('DOMContentLoaded', () => {
  const table = document.getElementById('dataTable');
  const body = document.getElementById('tableBody');
  if (!table || !body) return;

  const style = document.createElement('style');
  style.textContent = `
    #mobileComplaintCards { display: none; }
    .mobile-complaint-card { margin: 4px 0; border: 1px solid #dbe3ee; border-radius: 9px; background: #f8fafc; overflow: hidden; box-shadow: 0 1px 4px rgba(15,23,42,.04); }
    .mobile-complaint-card[open] { border-color: #1867ef; }
    .mobile-complaint-card summary { display: flex; align-items: center; gap: 6px; padding: 8px 10px; cursor: pointer; list-style: none; }
    .mobile-complaint-card summary::-webkit-details-marker { display: none; }
    .mobile-card-heading { display: flex; flex: 1; min-width: 0; flex-direction: column; gap: 2px; }
    .mobile-card-ticket { color: #0f4fa8; font-weight: 750; overflow-wrap: anywhere; }
    .mobile-card-date { color: #6b7280; font-size: .78rem; }
    .mobile-card-details { display: grid; grid-template-columns: 1fr; gap: 4px; padding: 0 10px 8px; border-top: 1px solid #dbe3ee; }
    .mobile-card-field { padding-top: 4px; }
    .mobile-card-label { display: block; color: #6b7280; font-size: .68rem; font-weight: 700; margin-bottom: 1px; }
    .mobile-card-value { overflow-wrap: anywhere; white-space: normal; line-height: 1.2; font-size: .9rem; }
    .mobile-card-menu { flex: 0 0 auto; }
    @media (max-width: 640px) {
      #dataTable { display: none !important; }
      html.mobile-menu-opening #dataTable { display: table !important; }
      #mobileComplaintCards { display: block; }
    }
  `;
  document.head.appendChild(style);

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
          const previousDisplay = table.style.display;
          document.documentElement.classList.add('mobile-menu-opening');
          table.style.display = 'table';
          originalMenu.click();
          document.documentElement.classList.remove('mobile-menu-opening');
          table.style.display = previousDisplay;
          activeMobileMenu = menu;
          if (ticketMenu && ticketMenu.classList.contains('open')) {
            const menuRect = ticketMenu.getBoundingClientRect();
            const margin = 8;
            const maxLeft = Math.max(margin, window.innerWidth - menuRect.width - margin);
            if (menuRect.right > window.innerWidth - margin) {
              ticketMenu.style.left = `${maxLeft + window.scrollX}px`;
            }
            if (menuRect.left < margin) {
              ticketMenu.style.left = `${margin + window.scrollX}px`;
            }
          }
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
