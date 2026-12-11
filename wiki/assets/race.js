// Renders the Leaderboards page (leaderboards.html) from data/race-generated.js (every task, from race_tasks.json)
// and data/race-claims.js (who completed what and the standings, written by the game server while it
// runs). The claims file is loaded again every 30 seconds, so the page keeps itself up to date.
(function () {
  "use strict";

  var G = window.ISLE_RACE_GEN;
  var CLAIMS_SRC = "data/race-claims.js";
  var RELOAD_MS = 30000;
  var TIER_LABEL = { easy: "Easy", medium: "Medium", hard: "Hard" };

  var state = { q: "", category: "", status: "" };
  // Sections the reader has folded away, by id; kept across the 30-second redraws.
  var collapsed = {};
  var root = document.getElementById("race");

  function esc(s) {
    return String(s == null ? "" : s)
      .replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
  }

  function num(n) { return Number(n).toLocaleString("en-GB"); }

  function plural(n, word) { return num(n) + " " + word + (n === 1 ? "" : "s"); }

  function when(millis) {
    var d = new Date(millis);
    return d.toLocaleDateString("en-GB", { weekday: "short", day: "numeric", month: "short" }) + " " +
      d.toLocaleTimeString("en-GB", { hour: "2-digit", minute: "2-digit" });
  }

  function live() { return window.ISLE_RACE_CLAIMS || null; }

  // Live points win over the generated ones: an admin can change them during the event.
  function pointsFor(tier) {
    var L = live();
    var p = (L && L.points) || G.points;
    return p[tier] || 0;
  }

  function claimOf(task) {
    var L = live();
    return (L && L.claims && L.claims[task.id]) || null;
  }

  // "Alice & Bob (Alpha), Carl (Bravo)".
  function claimants(claim) {
    var byTeam = [], seen = {};
    claim.claimants.forEach(function (c) {
      var key = String(c.team);
      if (!seen[key]) { seen[key] = { team: c.teamName, names: [] }; byTeam.push(seen[key]); }
      seen[key].names.push(c.name);
    });
    return byTeam.map(function (t) {
      return "<b>" + esc(t.names.join(" & ")) + "</b> <span class=\"muted\">(" + esc(t.team) + ")</span>";
    }).join(", ");
  }

  // ------------------------------------------------------------------ sections

  // A section that folds away when its heading is clicked.
  function section(id, headHtml, bodyHtml) {
    return '<details class="section fold" id="' + esc(id) + '"' + (collapsed[id] ? "" : " open") + ">" +
      '<summary class="section-head">' + headHtml + "</summary>" + bodyHtml + "</details>";
  }

  function sectionId(category) { return category.toLowerCase().replace(/[^a-z]+/g, "-"); }

  function head() {
    var L = live();
    var total = G.tasks.length;
    var claimed = G.tasks.filter(claimOf).length;
    var pointsTotal = 0, pointsClaimed = 0;
    G.tasks.forEach(function (t) {
      pointsTotal += pointsFor(t.tier);
      if (claimOf(t)) pointsClaimed += pointsFor(t.tier);
    });

    return '<div class="page-head"><h1>Leaderboards</h1></div>' +
      '<div class="stats">' +
      stat("Tasks completed", num(claimed) + " / " + num(total), plural(total - claimed, "task") + " still open") +
      stat("Points earned", num(pointsClaimed) + " / " + num(pointsTotal), "across every team") +
      stat("Teams", num(L && L.standings ? L.standings.length : 0), "") +
      "</div>";
  }

  function stat(label, value, sub) {
    return '<div class="stat"><div class="stat-label">' + esc(label) + '</div><div class="stat-value">' +
      value + '</div><div class="stat-sub">' + esc(sub) + "</div></div>";
  }

  function standings() {
    var L = live();
    if (!L || !L.standings || !L.standings.length) return "";
    var frozen = L.frozen
      ? '<p class="notice">The standings were frozen at ' + esc(when(L.frozenAt)) +
        ". Completed tasks below are still shown as they happen.</p>"
      : "";
    var rows = L.standings.map(function (s) {
      return "<tr><td class=\"n\">" + s.rank + "</td><td><b>" + esc(s.name) + "</b></td>" +
        "<td class=\"n\">" + num(s.points) + "</td><td class=\"n\">" + num(s.claims) + "</td>" +
        "<td class=\"n\">" + num(s.leaguePoints) + "</td><td>" + esc(s.players.join(", ")) + "</td></tr>";
    }).join("");
    return section("standings", "<h2>Standings</h2>",
      frozen + '<div class="table-wrap"><table class="data race"><thead><tr><th class="n">#</th><th>Team</th>' +
      '<th class="n">Team points</th><th class="n">Completed</th><th class="n">League points</th>' +
      "<th>Players</th></tr></thead><tbody>" + rows + "</tbody></table></div>");
  }

  function controls() {
    var options = G.categories.map(function (c) {
      return '<option value="' + esc(c) + '"' + (state.category === c ? " selected" : "") + ">" + esc(c) + "</option>";
    }).join("");
    function opt(value, label) {
      return '<option value="' + value + '"' + (state.status === value ? " selected" : "") + ">" + label + "</option>";
    }
    return '<div class="controls">' +
      '<input type="search" id="race-q" placeholder="Search tasks" value="' + esc(state.q) + '">' +
      '<select id="race-category"><option value="">Every category</option>' + options + "</select>" +
      '<select id="race-status">' + opt("", "Open and completed") + opt("open", "Open only") +
      opt("claimed", "Completed only") + "</select></div>";
  }

  function matches(task) {
    if (state.category && task.category !== state.category) return false;
    var claim = claimOf(task);
    if (state.status === "open" && claim) return false;
    if (state.status === "claimed" && !claim) return false;
    if (!state.q) return true;
    var text = (task.name + " " + task.description + " " + task.id).toLowerCase();
    if (claim) claim.claimants.forEach(function (c) { text += " " + c.name + " " + c.teamName; });
    return text.toLowerCase().indexOf(state.q.toLowerCase()) !== -1;
  }

  function taskRow(task) {
    var claim = claimOf(task);
    var name = esc(task.name);
    var first = claim
      ? claimants(claim) + '<br><span class="muted">' + esc(when(claim.at)) + "</span>"
      : '<span class="muted">Open</span>';
    return "<tr" + (claim ? ' class="faded"' : "") + "><td><b>" + name + "</b></td>" +
      '<td><span class="tier ' + task.tier + '">' + TIER_LABEL[task.tier] + "</span></td>" +
      '<td class="n">' + pointsFor(task.tier) + "</td><td>" + first + "</td></tr>";
  }

  // Open tasks first, then completed ones; each group by points, lowest first (file order on ties).
  function sorted(tasks) {
    return tasks.map(function (t, i) { return { t: t, i: i, done: claimOf(t) ? 1 : 0, p: pointsFor(t.tier) }; })
      .sort(function (a, b) { return a.done - b.done || a.p - b.p || a.i - b.i; })
      .map(function (x) { return x.t; });
  }

  function taskSections() {
    var html = "";
    G.categories.forEach(function (category) {
      var all = G.tasks.filter(function (t) { return t.category === category; });
      var shown = sorted(all.filter(matches));
      if (!shown.length) return;
      var claimed = all.filter(claimOf).length;
      html += section(sectionId(category), "<h2>" + esc(category) + "</h2>" +
        '<div class="counts">' + num(claimed) + " of " + plural(all.length, "task") + " completed</div>",
        '<div class="table-wrap"><table class="data race"><thead><tr><th>Task</th><th>Tier</th>' +
        '<th class="n">Points</th><th>First</th></tr></thead><tbody>' +
        shown.map(taskRow).join("") + "</tbody></table></div>");
    });
    return html || '<p class="empty">No tasks match.</p>';
  }

  // ------------------------------------------------------------------ page

  function render() {
    var focused = document.activeElement && document.activeElement.id;
    root.innerHTML = head() + standings() + controls() + '<div id="race-tasks">' + taskSections() + "</div>";
    bind();
    if (focused) {
      var el = document.getElementById(focused);
      if (el) {
        el.focus();
        if (el.setSelectionRange && el.type === "search") el.setSelectionRange(el.value.length, el.value.length);
      }
    }
  }

  function renderTasks() { document.getElementById("race-tasks").innerHTML = taskSections(); }

  function bind() {
    document.getElementById("race-q").addEventListener("input", function (e) {
      state.q = e.target.value;
      renderTasks();
    });
    document.getElementById("race-category").addEventListener("change", function (e) {
      state.category = e.target.value;
      renderTasks();
    });
    document.getElementById("race-status").addEventListener("change", function (e) {
      state.status = e.target.value;
      renderTasks();
    });
  }

  // A script tag rather than fetch, so the page also works when opened straight from disk.
  function loadClaims(done) {
    var old = document.getElementById("race-claims");
    var tag = document.createElement("script");
    tag.id = "race-claims";
    tag.src = CLAIMS_SRC + "?t=" + Date.now();
    tag.onload = tag.onerror = function () {
      if (old && old.parentNode) old.parentNode.removeChild(old);
      done();
    };
    document.body.appendChild(tag);
  }

  if (!G) {
    root.innerHTML = '<div class="page-head"><h1>Leaderboards</h1><p>data/race-generated.js is missing: ' +
      "run tools/wiki/gen_race.py.</p></div>";
    return;
  }
  // "toggle" does not bubble, so listen while capturing.
  root.addEventListener("toggle", function (e) {
    if (e.target.classList && e.target.classList.contains("fold")) collapsed[e.target.id] = !e.target.open;
  }, true);
  loadClaims(render);
  setInterval(function () { loadClaims(render); }, RELOAD_MS);
})();
