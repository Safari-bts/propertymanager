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
