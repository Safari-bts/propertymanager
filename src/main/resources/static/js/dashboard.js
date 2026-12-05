// Dashboard enhancements: animated bar widths, chart tooltips, mobile sidebar.
// Widths are set through the CSSOM (allowed by our Content-Security-Policy, unlike inline style="").
document.addEventListener("DOMContentLoaded", function () {
  // 1. Bars and meters grow to their data-pct.
  requestAnimationFrame(function () {
    document.querySelectorAll("[data-pct]").forEach(function (el) {
      el.style.width = Math.max(0, Math.min(100, Number(el.dataset.pct))) + "%";
    });
  });

  // 2. Tooltip for chart columns (hover and keyboard focus). Built with textContent only.
  var tip = document.querySelector(".chart-tooltip");
  function showTip(target, x, y) {
    tip.replaceChildren();
    var title = document.createElement("strong");
    title.textContent = target.dataset.tipTitle;
    tip.appendChild(title);
    ["tipA", "tipB", "tipC"].forEach(function (key, i) {
      if (!target.dataset[key]) return;
      var parts = target.dataset[key].split("|");
      var row = document.createElement("div");
      row.className = "tip-row tip-" + i;
      var value = document.createElement("b");
      value.textContent = parts[1];
      var label = document.createElement("span");
      label.textContent = parts[0];
      row.append(label, value);
      tip.appendChild(row);
    });
    tip.hidden = false;
    var w = tip.offsetWidth, h = tip.offsetHeight;
    tip.style.left = Math.min(window.innerWidth - w - 8, x + 14) + "px";
    tip.style.top = Math.max(8, y - h - 14) + "px";
  }
  document.querySelectorAll(".col").forEach(function (col) {
    col.addEventListener("pointermove", function (e) { showTip(col, e.clientX, e.clientY); });
    col.addEventListener("pointerleave", function () { tip.hidden = true; });
    col.addEventListener("focus", function () {
      var r = col.getBoundingClientRect();
      showTip(col, r.left + r.width / 2, r.top + 40);
    });
    col.addEventListener("blur", function () { tip.hidden = true; });
  });

  // 3. Sidebar drawer on small screens.
  var app = document.querySelector(".app");
  document.querySelectorAll("[data-sidebar-toggle]").forEach(function (b) {
    b.addEventListener("click", function () { app.classList.toggle("sidebar-open"); });
  });

  // 4. Period switch (visual only in the preview; wired to real data on Day 3).
  document.querySelectorAll(".segmented").forEach(function (group) {
    group.addEventListener("click", function (e) {
      var btn = e.target.closest("button");
      if (!btn) return;
      group.querySelectorAll("button").forEach(function (b) { b.setAttribute("aria-pressed", String(b === btn)); });
    });
  });
});
