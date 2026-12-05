// Support / FAQ assistant bubble. Talks to /api/support (see SupportChatController).
// All text is inserted with textContent, never innerHTML.
document.addEventListener("DOMContentLoaded", function () {
  var root = document.querySelector("[data-chat]");
  if (!root) return;

  var api = root.getAttribute("data-api");
  var errorText = root.getAttribute("data-error");
  var allTopicsText = root.getAttribute("data-all-topics");
  var panel = root.querySelector(".chat-panel");
  var log = root.querySelector("[data-chat-log]");
  var chips = root.querySelector("[data-chat-chips]");
  var form = root.querySelector("[data-chat-form]");
  var input = form.querySelector("input");
  var launcher = root.querySelector(".chat-launcher");
  var topicsTemplate = root.querySelector("[data-chat-topics]").cloneNode(true);
  var avatarTemplate = root.querySelector(".chat-avatar").cloneNode(true);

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
    if (willOpen) input.focus();
    else launcher.focus();
  }

  function scrollDown() { log.scrollTop = log.scrollHeight; }

  function addMessage(text, who) {
    var bubble = document.createElement("div");
    bubble.className = "chat-msg " + who;
    bubble.textContent = text;
    if (who.indexOf("bot") === 0) {
      var row = document.createElement("div");
      row.className = "chat-row bot";
      row.append(avatarTemplate.cloneNode(true), bubble);
      log.appendChild(row);
      scrollDown();
      return row;
    }
    log.appendChild(bubble);
    scrollDown();
    return bubble;
  }

  function wireTopics(grid) {
    grid.querySelectorAll("[data-faq]").forEach(function (card) {
      card.addEventListener("click", function () {
        ask(card.getAttribute("data-question"), { faqId: Number(card.getAttribute("data-faq")) });
      });
    });
  }

  function showTopics() {
    chips.replaceChildren();
    var grid = topicsTemplate.cloneNode(true);
    wireTopics(grid);
    log.appendChild(grid);
    scrollDown();
  }

  function chip(text, onClick, extraClass) {
    var b = document.createElement("button");
    b.type = "button";
    b.className = "chat-chip" + (extraClass ? " " + extraClass : "");
    b.textContent = text;
    b.addEventListener("click", onClick);
    return b;
  }

  function showSuggestions(list) {
    chips.replaceChildren();
    (list || []).forEach(function (s) {
      chips.appendChild(chip(s.question, function () { ask(s.question, { faqId: s.id }); }));
    });
    chips.appendChild(chip(allTopicsText, showTopics, "chat-chip-all"));
  }

  // Ask a question: echo it, hide the topic cards, call the API.
  function ask(text, body) {
    log.querySelectorAll("[data-chat-topics]").forEach(function (g) { g.remove(); });
    addMessage(text, "user");
    chips.replaceChildren();
    var typing = addMessage("", "bot typing");
    fetch(api + "/chat", { method: "POST", headers: csrfHeaders(), body: JSON.stringify(body) })
      .then(function (r) {
        if (!r.ok) throw new Error(r.status);
        return r.json();
      })
      .then(function (reply) {
        typing.remove();
        var row = addMessage(reply.answer, "bot");
        showSuggestions(reply.suggestions);
        // Show the start of the answer (with a peek at the question), not its end.
        log.scrollTop = Math.max(0, row.offsetTop - 56);
      })
      .catch(function () {
        typing.remove();
        addMessage(errorText, "bot");
        showSuggestions([]);
      });
  }

  wireTopics(log);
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
    input.value = "";
    ask(text, { message: text });
  });
});
