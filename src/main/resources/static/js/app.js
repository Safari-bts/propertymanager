// Shared behaviour for signed-in pages (no inline scripts: our CSP forbids them).
document.addEventListener("DOMContentLoaded", function () {
  // Confirm before destructive form submits: <form data-confirm="Are you sure?">
  document.querySelectorAll("form[data-confirm]").forEach(function (form) {
    form.addEventListener("submit", function (e) {
      if (!window.confirm(form.getAttribute("data-confirm"))) e.preventDefault();
    });
  });

  // Confirm before a single submit button: <button data-confirm-click="Send it?">
  document.querySelectorAll("[data-confirm-click]").forEach(function (b) {
    b.addEventListener("click", function (e) {
      if (!window.confirm(b.getAttribute("data-confirm-click"))) e.preventDefault();
    });
  });

  // Meters fill to their data-pct (set here because the CSP forbids inline styles).
  document.querySelectorAll(".meter-fill[data-pct]").forEach(function (el) {
    requestAnimationFrame(function () { el.style.width = Math.min(100, +el.getAttribute("data-pct")) + "%"; });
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

// Reminders (Day 4).
document.addEventListener("DOMContentLoaded", function () {
  // Drafting waits for Claude (a few seconds): show it on the button and block double submits.
  document.querySelectorAll("form[data-busy]").forEach(function (form) {
    form.addEventListener("submit", function (e) {
      if (form.classList.contains("is-busy")) { e.preventDefault(); return; }
      form.classList.add("is-busy");
      var label = form.querySelector("button span");
      if (label) label.textContent = form.getAttribute("data-busy");
    });
  });

  // Character count under each message (SMS gets long after ~160 characters per part).
  document.querySelectorAll("textarea[data-count]").forEach(function (area) {
    var out = document.createElement("small");
    out.className = "char-count";
    area.insertAdjacentElement("afterend", out);
    var max = area.getAttribute("maxlength") || 1000;
    var soft = area.getAttribute("data-count") || 320; // past this, SMS splits into several messages
    function sync() {
      out.textContent = area.value.length + " / " + max;
      out.classList.toggle("is-long", area.value.length > soft);
    }
    area.addEventListener("input", sync);
    sync();
  });

  // The send links use the saved text: once the message is edited, ask to save first.
  var guarded = document.querySelector("form[data-dirty-guard]");
  var links = document.querySelector("[data-send-links]");
  var hint = document.querySelector("[data-dirty-hint]");
  if (guarded && links) {
    guarded.addEventListener("input", function () {
      links.classList.add("is-disabled");
      if (hint) hint.hidden = false;
    });
  }

  // Copy the message text.
  document.querySelectorAll("[data-copy]").forEach(function (b) {
    b.addEventListener("click", function () {
      if (!navigator.clipboard) return;
      navigator.clipboard.writeText(b.getAttribute("data-copy")).then(function () {
        var old = b.textContent;
        b.textContent = b.getAttribute("data-copied");
        setTimeout(function () { b.textContent = old; }, 1500);
      });
    });
  });
});
