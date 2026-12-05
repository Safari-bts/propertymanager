// Shared behaviour for signed-in pages (no inline scripts: our CSP forbids them).
document.addEventListener("DOMContentLoaded", function () {
  // Confirm before destructive form submits: <form data-confirm="Are you sure?">
  document.querySelectorAll("form[data-confirm]").forEach(function (form) {
    form.addEventListener("submit", function (e) {
      if (!window.confirm(form.getAttribute("data-confirm"))) e.preventDefault();
    });
  });

  // Sidebar drawer on small screens.
  var app = document.querySelector(".app");
  document.querySelectorAll("[data-sidebar-toggle]").forEach(function (b) {
    b.addEventListener("click", function () { app.classList.toggle("sidebar-open"); });
  });

  // Toasts fade out after a few seconds.
  document.querySelectorAll("[data-toast]").forEach(function (t) {
    setTimeout(function () { t.classList.add("is-leaving"); }, 4000);
    setTimeout(function () { t.remove(); }, 4600);
  });
});

// Show a field only when another control in the same form has a given value:
// <div data-show-when="type:HOUSE"> is visible only while the form's "type" control is HOUSE.
// If the form has no such control, the field stays visible (the server decides what applies).
document.addEventListener("DOMContentLoaded", function () {
  document.querySelectorAll("[data-show-when]").forEach(function (el) {
    var rule = el.getAttribute("data-show-when").split(":");
    var form = el.closest("form");
    var control = form && form.elements.namedItem(rule[0]);
    if (!control) return;
    function sync() { el.hidden = control.value !== rule[1]; }
    control.addEventListener("change", sync);
    sync();
  });
});
