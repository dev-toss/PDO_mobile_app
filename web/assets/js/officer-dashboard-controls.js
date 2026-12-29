// Measure the menu after role-specific actions have been shown or hidden.
function positionTicketMenu(menu, anchor) {
    menu.classList.add("open");
    var rect = anchor.getBoundingClientRect();
    var margin = 8;
    var left = Math.min(rect.left, window.innerWidth - menu.offsetWidth - margin);
    var top = rect.bottom + 4;
    if (top + menu.offsetHeight > window.innerHeight - margin) {
        top = rect.top - menu.offsetHeight - 4;
    }
    menu.style.left = Math.max(margin, left) + "px";
    menu.style.top = Math.max(margin, top) + "px";
}
