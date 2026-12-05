// Support / FAQ chat bubble. Talks to /api/support (see SupportChatController).
document.addEventListener("DOMContentLoaded", function () {
  var root = document.querySelector("[data-chat]");
  if (!root) return;

  var api = root.getAttribute("data-api");
  var errorText = root.getAttribute("data-error");
  var panel = root.querySelector(".chat-panel");
  var log = root.querySelector("[data-chat-log]");
  var chips = root.querySelector("[data-chat-chips]");
  var form = root.querySelector("[data-chat-form]");
  var input = form.querySelector("input");
  var launcher = root.querySelector(".chat-launcher");
  var loadedStarters = false;

  function csrfHeaders() {
    var headers = { "Content-Type": "application/json" };
    var token = document.querySelector('meta[name="_csrf"]');
    var header = document.querySelector('meta[name="_csrf_header"]');
    if (token && header) headers[header.content] = token.content;
    return headers;
  }

  function toggle(open) {
    var willOpen = typeof open === "boolean" ? open : panel.hidden;
    panel.hidden = !willOpen;
    root.classList.toggle("is-open", willOpen);
    launcher.setAttribute("aria-expanded", String(willOpen));
    if (willOpen) {
      if (!loadedStarters) loadStarters();
      input.focus();
    }
  }

  // Text is always inserted with textContent, never innerHTML.
  function addMessage(text, who) {
    var bubble = document.createElement("div");
    bubble.className = "chat-msg " + who;
    bubble.textContent = text;
    log.appendChild(bubble);
    log.scrollTop = log.scrollHeight;
    return bubble;
  }

  function showSuggestions(list) {
    chips.replaceChildren();
    (list || []).forEach(function (s) {
      var chip = document.createElement("button");
      chip.type = "button";
      chip.className = "chat-chip";
      chip.textContent = s.question;
      chip.addEventListener("click", function () {
        addMessage(s.question, "user");
        send({ faqId: s.id });
      });
      chips.appendChild(chip);
    });
  }

  function loadStarters() {
    loadedStarters = true;
    fetch(api + "/starters", { headers: { Accept: "application/json" } })
      .then(function (r) { return r.json(); })
      .then(showSuggestions)
      .catch(function () { loadedStarters = false; });
  }

  function send(body) {
    chips.replaceChildren();
    var typing = addMessage("…", "bot typing");
    fetch(api + "/chat", { method: "POST", headers: csrfHeaders(), body: JSON.stringify(body) })
      .then(function (r) {
        if (!r.ok) throw new Error(r.status);
        return r.json();
      })
      .then(function (reply) {
        typing.remove();
        addMessage(reply.answer, "bot");
        showSuggestions(reply.suggestions);
      })
      .catch(function () {
        typing.remove();
        addMessage(errorText, "bot");
      });
  }

  root.querySelectorAll("[data-chat-toggle]").forEach(function (b) {
    b.addEventListener("click", function () { toggle(); });
  });
  document.addEventListener("keydown", function (e) {
    if (e.key === "Escape" && !panel.hidden) toggle(false);
  });
  form.addEventListener("submit", function (e) {
    e.preventDefault();
    var text = input.value.trim();
    if (!text) return;
    addMessage(text, "user");
    input.value = "";
    send({ message: text });
  });
});
