"use strict";

// The Nest RSPS admin panel page. Talks only to the panel's own /api/ calls.

let csrf = null;
let overview = null;
let currentTab = "server";
let currentSub = "event";
let logSeq = 0;
let buildSeq = 0;
let logLines = [];
let eventData = null;
let realmData = null;
let accountsData = null;

const $ = (id) => document.getElementById(id);

// ---- Helpers ----

function h(tag, attrs, ...children) {
  const el = document.createElement(tag);
  for (const [key, value] of Object.entries(attrs || {})) {
    if (value === null || value === undefined || value === false) continue;
    if (key === "class") el.className = value;
    else if (key === "text") el.textContent = value;
    else if (key.startsWith("on")) el.addEventListener(key.slice(2), value);
    else if (value === true) el.setAttribute(key, "");
    else el.setAttribute(key, value);
  }
  for (const child of children.flat()) {
    if (child === null || child === undefined || child === false) continue;
    el.append(child instanceof Node ? child : document.createTextNode(String(child)));
  }
  return el;
}

async function api(path, body) {
  const options = { method: body === undefined ? "GET" : "POST", headers: {} };
  if (body !== undefined) {
    options.headers["Content-Type"] = "application/json";
    options.body = JSON.stringify(body);
  }
  if (csrf) options.headers["X-CSRF-Token"] = csrf;
  const response = await fetch(path, options);
  let json = null;
  try {
    json = await response.json();
  } catch (_) {
    throw new Error("The panel sent an answer the page could not read.");
  }
  if (response.status === 401) {
    showGate();
    throw new Error(json.error || "Sign in first.");
  }
  if (!json.ok) throw new Error(json.error || "Refused.");
  return json.data;
}

let toastTimer = null;
function toast(message, bad) {
  const el = $("toast");
  el.textContent = message;
  el.className = bad ? "toast bad" : "toast";
  el.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => (el.hidden = true), bad ? 9000 : 5000);
}

/** Runs an action, shows its answer (or error) and refreshes. */
async function act(promise, after) {
  try {
    const result = await promise;
    const text = typeof result === "string" ? result : result && result.message ? result.message : "Done.";
    toast(text);
    if (after) after(result);
    refreshOverview();
    return result;
  } catch (e) {
    toast(e.message, true);
    return null;
  }
}

function capitalise(text) {
  return text ? text.charAt(0).toUpperCase() + text.slice(1) : text;
}

function duration(ms) {
  if (ms === null || ms === undefined) return "";
  const s = Math.floor(ms / 1000);
  const d = Math.floor(s / 86400), hr = Math.floor((s % 86400) / 3600), m = Math.floor((s % 3600) / 60);
  if (d) return `${d}d ${hr}h`;
  if (hr) return `${hr}h ${m}m`;
  if (m) return `${m}m ${s % 60}s`;
  return `${s}s`;
}

function time(ms) {
  return ms ? new Date(ms).toLocaleString() : "";
}

function bytes(n) {
  if (n > 1e6) return (n / 1e6).toFixed(1) + " MB";
  if (n > 1e3) return (n / 1e3).toFixed(0) + " KB";
  return n + " B";
}

function isUp() {
  return overview && (overview.state === "Running" || overview.state === "Stopping");
}

// ---- Sign-in ----

async function boot() {
  let session;
  try {
    session = await api("/api/session");
  } catch (e) {
    toast(e.message, true);
    return;
  }
  if (session.signedIn) {
    csrf = session.csrf;
    showApp();
  } else {
    showGate(session.setupNeeded);
  }
}

function showGate(setup) {
  csrf = null;
  $("app").hidden = true;
  $("sign-out").hidden = true;
  $("gate").hidden = false;
  $("gate").dataset.setup = setup ? "1" : "";
  $("gate-title").textContent = setup ? "Set a panel password" : "Sign in";
  $("gate-help").textContent = setup
    ? "First start: enter the setup code printed in the panel's console, then choose a password (8 characters or more)."
    : "";
  $("code-row").hidden = !setup;
  $("confirm-row").hidden = !setup;
  $("gate-submit").textContent = setup ? "Set password" : "Sign in";
  $("gate-password").focus();
}

$("gate-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  $("gate-error").textContent = "";
  const setup = $("gate").dataset.setup === "1";
  const password = $("gate-password").value;
  try {
    let data;
    if (setup) {
      if (password !== $("gate-password2").value) throw new Error("The passwords do not match.");
      data = await api("/api/setup", { code: $("gate-code").value, password });
    } else {
      data = await api("/api/login", { password });
    }
    csrf = data.csrf;
    $("gate-password").value = "";
    $("gate-password2").value = "";
    showApp();
  } catch (e) {
    $("gate-error").textContent = e.message;
  }
});

$("sign-out").addEventListener("click", async () => {
  try {
    await api("/api/logout", {});
  } catch (_) {}
  showGate(false);
});

function showApp() {
  $("gate").hidden = true;
  $("app").hidden = false;
  $("sign-out").hidden = false;
  refreshOverview();
  showTab(currentTab);
}

// ---- Tabs ----

for (const button of document.querySelectorAll("#tabs button")) {
  button.addEventListener("click", () => showTab(button.dataset.tab));
}
for (const button of document.querySelectorAll("#subtabs button")) {
  button.addEventListener("click", () => showSub(button.dataset.sub));
}

function showTab(tab) {
  currentTab = tab;
  for (const button of document.querySelectorAll("#tabs button")) {
    button.classList.toggle("active", button.dataset.tab === tab);
  }
  for (const section of document.querySelectorAll(".tab")) {
    section.hidden = section.id !== "tab-" + tab;
  }
  if (tab === "teams") loadTeams();
  if (tab === "teamtasks") loadTeamTasks();
  if (tab === "players") loadPlayers();
  if (tab === "accounts") loadAccounts();
  if (tab === "settings") showSub(currentSub);
  if (tab === "backups") loadBackups();
  if (tab === "audit") loadAudit();
}

function showSub(sub) {
  currentSub = sub;
  for (const button of document.querySelectorAll("#subtabs button")) {
    button.classList.toggle("active", button.dataset.sub === sub);
  }
  for (const section of document.querySelectorAll(".sub")) {
    section.hidden = section.id !== "sub-" + sub;
  }
  if (sub === "event") loadEvent();
  if (sub === "realm") loadRealms();
  if (sub === "announcements") loadAnnouncements();
  if (sub === "servertoml") loadToml();
}

// ---- Server ----

const STATE_PILL = {
  Running: ["Running", "ok"],
  Starting: ["Starting", "warn"],
  Stopping: ["Stopping", "warn"],
  Stopped: ["Stopped", "bad"],
  Building: ["Building", "warn"],
};

async function refreshOverview() {
  if ($("app").hidden) return;
  try {
    overview = await api("/api/overview");
  } catch (_) {
    return;
  }
  renderOverview();
}

function renderOverview() {
  const o = overview;
  const [label, kind] = STATE_PILL[o.state] || [o.state, ""];
  $("top-state").replaceChildren(h("span", { class: "pill " + kind, text: label }));

  $("warnings").replaceChildren(...o.warnings.map((w) => h("div", { class: "warning", text: w })));

  const s = o.status;
  const facts = [];
  const add = (k, v) => v !== null && v !== undefined && v !== "" && facts.push(h("dt", { text: k }), h("dd", {}, v));
  add("State", label + (o.restartPending ? " (restart queued)" : ""));
  if (o.pid) add("Process", "pid " + o.pid);
  if (o.startedAtMillis && o.state !== "Stopped") add("Up for", duration(Date.now() - o.startedAtMillis));
  if (o.serverToml) add("Realm", `${o.serverToml.realm}, world ${o.serverToml.world}`);
  if (s && isUp()) {
    add("Players online", String(s.playersOnline));
    add("Tick time", `${s.averageTickMillis.toFixed(1)} ms average, ${s.maxTickMillis.toFixed(0)} ms longest (last minute)`);
    add("Slow ticks", `${s.overruns} over 600 ms since start`);
    if (s.millisSinceLastCycle !== null && s.millisSinceLastCycle > 3000) {
      add("Warning", `no game tick for ${duration(s.millisSinceLastCycle)}: the game thread may be stuck`);
    }
    if (s.countdownSeconds !== null) add("Countdown", `${s.countdownSeconds} seconds left`);
  }
  if (o.statusAgeMillis !== null && o.statusAgeMillis > 6000 && isUp()) {
    add("Control API", `no answer for ${duration(o.statusAgeMillis)}`);
  }
  if (o.lastExit) add("Last exit", `${time(o.lastExit.atMillis)}: ${o.lastExit.message}`);
  if (o.lastBuild) add("Last build", `${time(o.lastBuild.atMillis)}: ${o.lastBuild.message}`);
  if (o.builtAtMillis) add("Built", time(o.builtAtMillis));
  $("facts").replaceChildren(...facts);

  const stopped = o.state === "Stopped";
  $("btn-start").disabled = !stopped;
  $("btn-build").disabled = !stopped;
  $("btn-stop").disabled = !isUp();
  $("btn-restart").disabled = !isUp();
  $("btn-cancel").hidden = !(o.state === "Stopping" && o.stopCountdownEndsAtMillis);
  $("btn-kill").hidden = !(o.stopOverdue || o.state === "Starting" || (o.state === "Running" && o.statusAgeMillis > 30000));
  $("log-file").textContent = o.logFile ? "Log file: " + o.logFile : "";
  $("build-card").hidden = !(o.state === "Building" || o.lastBuild);

  const opts = o.options;
  if (document.activeElement.closest && !document.activeElement.closest("#options-form")) {
    $("opt-autorestart").checked = opts.autoRestart;
    $("opt-interval").value = opts.backupIntervalMinutes;
    $("opt-keep").value = opts.keepBackups;
  }

  const teamsEditable = o.state !== "Starting";
  $("btn-freeze").disabled = !isUp();
  $("btn-unfreeze").disabled = !isUp();
  $("team-create").querySelector("button").disabled = !teamsEditable;
}

$("btn-start").addEventListener("click", () => act(api("/api/server/start", {})));
$("btn-build").addEventListener("click", () => {
  buildSeq = 0;
  $("build-console").replaceChildren();
  act(api("/api/server/build", {}));
});
$("btn-cancel").addEventListener("click", () => act(api("/api/server/cancel", {})));
$("btn-kill").addEventListener("click", () => {
  if (!confirm("Kill the server process? Anything since the last autosave is lost. Use this only if a clean stop does not work.")) return;
  act(api("/api/server/kill", { confirm: true }));
});
function stopBody() {
  return { seconds: Number($("stop-delay").value), message: $("stop-message").value || null };
}
$("btn-stop").addEventListener("click", () => {
  const body = stopBody();
  if (!confirm(`Stop the server ${body.seconds ? "in " + body.seconds / 60 + " minute(s)" : "now"}?`)) return;
  act(api("/api/server/stop", body));
});
$("btn-restart").addEventListener("click", () => {
  const body = stopBody();
  if (!confirm(`Restart the server ${body.seconds ? "in " + body.seconds / 60 + " minute(s)" : "now"}? A backup is taken first.`)) return;
  act(api("/api/server/restart", body));
});
$("broadcast-form").addEventListener("submit", (event) => {
  event.preventDefault();
  const text = $("broadcast-text").value.trim();
  if (!text) return;
  act(api("/api/broadcast", { message: text }), () => ($("broadcast-text").value = ""));
});
$("options-form").addEventListener("submit", (event) => {
  event.preventDefault();
  act(
    api("/api/panel/options", {
      autoRestart: $("opt-autorestart").checked,
      backupIntervalMinutes: Number($("opt-interval").value),
      keepBackups: Number($("opt-keep").value),
    })
  );
});
$("password-form").addEventListener("submit", (event) => {
  event.preventDefault();
  act(api("/api/password", { old: $("pw-old").value, new: $("pw-new").value }), () => showGate(false));
});

// ---- Console ----

async function pollLog() {
  if ($("app").hidden || currentTab !== "server") return;
  try {
    const lines = await api("/api/log?after=" + logSeq);
    if (lines.length) {
      if (lines[0].seq < logSeq) logLines = [];
      logSeq = lines[lines.length - 1].seq;
      logLines.push(...lines);
      if (logLines.length > 5000) logLines = logLines.slice(-5000);
      renderLog();
    } else if (overview && overview.state === "Starting" && logSeq > 0 && logLines.length === 0) {
      renderLog();
    }
    if (overview && (overview.state === "Building" || overview.lastBuild)) {
      const build = await api("/api/buildlog?after=" + buildSeq);
      if (build.length) {
        buildSeq = build[build.length - 1].seq;
        const box = $("build-console");
        box.append(...build.map((l) => h("div", { class: l.level, text: l.text })));
        box.scrollTop = box.scrollHeight;
      }
    }
  } catch (_) {}
}

function renderLog() {
  const errorsOnly = $("log-errors").checked;
  const filter = $("log-filter").value.toLowerCase();
  const shown = logLines.filter(
    (l) => (!errorsOnly || l.level === "ERROR" || l.level === "WARN") && (!filter || l.text.toLowerCase().includes(filter))
  );
  const box = $("console");
  box.replaceChildren(...shown.slice(-2000).map((l) => h("div", { class: l.level, text: l.text })));
  if ($("log-follow").checked) box.scrollTop = box.scrollHeight;
}
$("log-errors").addEventListener("change", renderLog);
$("log-filter").addEventListener("input", renderLog);

// ---- Teams ----

async function loadTeams() {
  let data;
  try {
    data = await api("/api/teams");
  } catch (e) {
    $("teams").replaceChildren(h("p", { class: "error", text: e.message }));
    return;
  }
  $("freeze-state").textContent = data.frozen ? "Standings frozen" : "Standings live";
  $("freeze-state").className = "pill " + (data.frozen ? "warn" : "ok");
  $("teams-mode").textContent = isUp()
    ? "Changes go to the running server and reach players at once."
    : "The server is stopped: changes are written to teams.json and team-progress.json.";
  const teamOptions = data.teams.map((t) => h("option", { value: t.id, text: `${t.id}: ${t.name}` }));

  $("teams").replaceChildren(
    ...(data.teams.length ? [] : [h("p", { class: "muted", text: "No teams yet." })]),
    ...data.teams.map((team) => {
      const addInput = h("input", { placeholder: "Login name to add" });
      return h(
        "div",
        { class: "team" },
        h(
          "div",
          { class: "team-head" },
          h("span", { class: "team-name", text: `${team.id}. ${team.name}` }),
          h("span", {
            class: "team-stats",
            text: `${team.rank ? "#" + team.rank + " · " : ""}${team.racePoints} team points · ${team.claims} completed · ${team.points} league points · ${team.tasks} tasks`,
          }),
          h("span", { class: "spacer" }),
          h("button", {
            class: "mini",
            text: "Rename",
            onclick: () => {
              const name = prompt("New name for team " + team.id, team.name);
              if (name) act(api("/api/teams/rename", { id: team.id, name }), loadTeams);
            },
          }),
          h("button", {
            class: "mini danger-soft",
            text: "Reset progress",
            onclick: () => {
              if (prompt(`Type RESET to clear every task, point and counter of ${team.name}.`) !== "RESET") return;
              act(api("/api/teams/reset", { teamId: team.id, confirm: true }), loadTeams);
            },
          }),
          h("button", {
            class: "mini danger-soft",
            text: "Delete",
            onclick: () => {
              if (prompt(`Type DELETE to remove ${team.name}, its members' places on it and its progress.`) !== "DELETE") return;
              act(api("/api/teams/delete", { id: team.id, confirm: true }), loadTeams);
            },
          })
        ),
        h(
          "div",
          { class: "chips" },
          team.members.length ? null : h("span", { class: "muted small", text: "No members." }),
          ...team.members.map((m) =>
            h(
              "span",
              { class: "chip", title: m.login },
              h("span", { class: "dot" + (m.online ? " on" : "") }),
              m.name,
              h("button", {
                title: "Take off the team",
                text: "×",
                onclick: () => {
                  if (confirm(`Take ${m.name} off ${team.name}?`)) act(api("/api/teams/remove", { username: m.login }), loadTeams);
                },
              })
            )
          )
        ),
        h(
          "form",
          {
            class: "inline",
            onsubmit: (event) => {
              event.preventDefault();
              const name = addInput.value.trim();
              if (name) act(api("/api/teams/assign", { username: name, teamId: team.id }), loadTeams);
            },
          },
          addInput,
          h("button", { type: "submit", class: "mini", text: "Add or move here" })
        )
      );
    })
  );

  $("unassigned-card").hidden = !data.onlineWithoutTeam.length;
  $("unassigned").replaceChildren(
    ...data.onlineWithoutTeam.map((name) => {
      const select = h("select", {}, ...teamOptions.map((o) => o.cloneNode(true)));
      return h(
        "div",
        { class: "inline" },
        h("span", { text: name }),
        select,
        h("button", {
          class: "mini",
          text: "Put on team",
          onclick: () => act(api("/api/teams/assign", { username: name, teamId: Number(select.value) }), loadTeams),
        })
      );
    })
  );
}

$("team-create").addEventListener("submit", (event) => {
  event.preventDefault();
  const id = Number($("team-new-id").value);
  const name = $("team-new-name").value.trim();
  if (!id || !name) return toast("Give the team an id and a name.", true);
  act(api("/api/teams/create", { id, name }), () => {
    $("team-new-id").value = "";
    $("team-new-name").value = "";
    loadTeams();
  });
});
$("btn-freeze").addEventListener("click", () => act(api("/api/event/freeze", {}), loadTeams));
$("btn-unfreeze").addEventListener("click", () => act(api("/api/event/unfreeze", {}), loadTeams));
$("btn-reset-all").addEventListener("click", () => {
  if (prompt("Type RESET ALL to clear every team's progress and every team task completion.") !== "RESET ALL") return;
  act(api("/api/teams/reset", { all: true, confirm: true }), loadTeams);
});

// ---- Players ----

async function loadPlayers() {
  const table = $("players-table");
  if (!isUp()) {
    $("players-note").textContent = "The server is not running.";
    table.replaceChildren();
    return;
  }
  let players;
  try {
    players = await api("/api/players");
  } catch (e) {
    $("players-note").textContent = e.message;
    return;
  }
  $("players-note").textContent = `${players.length} online.`;
  table.replaceChildren(
    h("tr", {}, ...["Name", "Team", "Where", "Mod level", "Online", ""].map((t) => h("th", { text: t }))),
    ...players.map((p) =>
      h(
        "tr",
        {},
        h("td", { text: p.displayName, title: p.username }),
        h("td", { text: p.team || "—" }),
        h("td", { text: `${p.x}, ${p.z} (level ${p.level})` }),
        h("td", { text: p.modLevel }),
        h("td", { text: p.onlineMinutes === null ? "" : p.onlineMinutes + " min" }),
        h(
          "td",
          { class: "actions" },
          h("button", {
            class: "mini",
            text: "Send home",
            onclick: () => act(api("/api/players/home", { username: p.username })),
          }),
          " ",
          h("button", {
            class: "mini danger-soft",
            text: "Kick",
            onclick: () => {
              if (confirm(`Log ${p.displayName} out?`)) act(api("/api/players/kick", { username: p.username }), loadPlayers);
            },
          })
        )
      )
    )
  );
}

// ---- Accounts ----

async function loadAccounts() {
  try {
    accountsData = await api("/api/accounts");
  } catch (e) {
    $("accounts-table").replaceChildren(h("tr", {}, h("td", { class: "error", text: e.message })));
    return;
  }
  renderAccounts();
}

function renderAccounts() {
  const filter = $("account-filter").value.toLowerCase();
  const rows = accountsData.accounts.filter(
    (a) => !filter || a.login.includes(filter) || (a.displayName || "").toLowerCase().includes(filter)
  );
  $("accounts-table").replaceChildren(
    h("tr", {}, ...["Login", "Display name", "Mod level", "Characters", "Last login", ""].map((t) => h("th", { text: t }))),
    ...rows.map((a) => {
      const select = h(
        "select",
        {
          onchange: () => {
            const level = select.value;
            if (!confirm(`Make ${a.login} ${level}?`)) {
              select.value = a.modLevel || "player";
              return;
            }
            act(api("/api/accounts/modlevel", { username: a.login, level }), loadAccounts);
          },
        },
        ...accountsData.levels.map((l) => h("option", { value: l, text: l, selected: (a.modLevel || "player") === l }))
      );
      return h(
        "tr",
        {},
        h("td", { text: a.login }),
        h("td", { text: a.displayName || "" }),
        h("td", {}, select),
        h("td", { text: String(a.characters) }),
        h("td", { text: a.lastLogin || "never" }),
        h(
          "td",
          { class: "actions" },
          h("button", {
            class: "mini",
            text: "Set password",
            onclick: () => {
              const first = prompt(`New game password for ${a.login} (5 characters or more):`);
              if (!first) return;
              const again = prompt("The same password again:");
              if (first !== again) return toast("The passwords did not match.", true);
              act(api("/api/accounts/password", { username: a.login, password: first }));
            },
          })
        )
      );
    })
  );
}
$("account-filter").addEventListener("input", () => accountsData && renderAccounts());

// ---- Event settings ----

function getPath(obj, path) {
  let node = obj;
  for (const part of path.split(".")) {
    if (node === null || typeof node !== "object" || !(part in node)) return undefined;
    node = node[part];
  }
  return node;
}

function setPath(obj, path, value) {
  const parts = path.split(".");
  let node = obj;
  for (const part of parts.slice(0, -1)) {
    if (typeof node[part] !== "object" || node[part] === null || Array.isArray(node[part])) node[part] = {};
    node = node[part];
  }
  const last = parts[parts.length - 1];
  if (value === undefined) delete node[last];
  else node[last] = value;
}

function pruneEmpty(obj) {
  for (const key of Object.keys(obj)) {
    const value = obj[key];
    if (value && typeof value === "object" && !Array.isArray(value)) {
      pruneEmpty(value);
      if (!Object.keys(value).length) delete obj[key];
    }
  }
  return obj;
}

const TASK_TIERS = ["easy", "medium", "hard", "elite", "master"];

async function loadEvent() {
  try {
    eventData = await api("/api/settings/event");
  } catch (e) {
    $("event-result").replaceChildren(h("div", { class: "result bad", text: e.message }));
    return;
  }
  $("event-text").value = eventData.text;
  $("event-result").replaceChildren();
  renderEventForm();
}

function parsedEvent() {
  try {
    const value = JSON.parse(eventData.text);
    return value && typeof value === "object" ? value : {};
  } catch (_) {
    return null;
  }
}

function renderEventForm() {
  const current = parsedEvent();
  const form = $("event-form");
  if (current === null) {
    form.replaceChildren(h("p", { class: "error", text: "The file is not valid JSON; edit the raw file." }));
    $("event-raw").checked = true;
    toggleRaw();
    return;
  }
  const nodes = [];
  let group = null;
  for (const field of eventData.fields) {
    if (field.group !== group) {
      group = field.group;
      nodes.push(h("div", { class: "group", text: group }));
    }
    nodes.push(fieldRow(field, getPath(current, field.path)));
  }
  form.replaceChildren(...nodes);
}

function timingPill(timing, label) {
  const kind = timing === "live" ? "ok" : timing === "rescale" ? "bad" : "warn";
  return h("span", { class: "pill timing " + kind, text: label });
}

function fieldRow(field, value) {
  const controls = h("div", { class: "controls" });
  const defaultText = field.default === "null" ? "none" : field.default;
  let read;
  if (field.kind === "number" || field.kind === "whole") {
    const input = h("input", {
      type: "number",
      step: field.kind === "whole" ? "1" : "any",
      placeholder: "default " + defaultText,
      value: value === undefined || value === null ? "" : value,
    });
    controls.append(input);
    read = () => (input.value === "" ? undefined : Number(input.value));
  } else if (field.kind === "flag") {
    const select = h(
      "select",
      {},
      h("option", { value: "", text: `Default (${defaultText === "true" ? "on" : "off"})` }),
      h("option", { value: "true", text: "On", selected: value === true }),
      h("option", { value: "false", text: "Off", selected: value === false })
    );
    controls.append(select);
    read = () => (select.value === "" ? undefined : select.value === "true");
  } else if (field.kind === "choice") {
    const select = h(
      "select",
      {},
      h("option", { value: "", text: `Default (${JSON.parse(field.default)})` }),
      ...field.choices.map((c) => h("option", { value: c, text: c, selected: value === c }))
    );
    controls.append(select);
    read = () => (select.value === "" ? undefined : select.value);
  } else if (field.kind === "tiers") {
    const defaults = JSON.parse(field.default);
    const inputs = [];
    const box = h("div", { class: "controls tiers" });
    for (let tier = 1; tier <= 8; tier++) {
      const v = value && value[String(tier)] !== undefined ? value[String(tier)] : "";
      const input = h("input", {
        type: "number",
        step: "any",
        class: "tiny",
        value: v,
        placeholder: value === undefined && defaults[String(tier)] !== undefined ? defaults[String(tier)] : "",
      });
      inputs.push(input);
      box.append(h("label", {}, "Tier " + tier, input));
    }
    controls.append(box);
    read = () => {
      const out = {};
      inputs.forEach((input, i) => {
        if (input.value !== "") out[String(i + 1)] = Number(input.value);
      });
      return Object.keys(out).length ? out : undefined;
    };
  } else if (field.kind === "whole-list") {
    const input = h("input", {
      placeholder: "default " + JSON.parse(field.default).join(", "),
      value: Array.isArray(value) ? value.join(", ") : "",
      size: 40,
    });
    controls.append(input);
    read = () => {
      const text = input.value.trim();
      if (!text) return undefined;
      return text.split(/[\s,]+/).filter(Boolean).map(Number);
    };
  } else if (field.kind === "task-points") {
    const defaults = JSON.parse(field.default);
    const inputs = {};
    const box = h("div", { class: "controls tiers" });
    for (const tier of TASK_TIERS) {
      const input = h("input", {
        type: "number",
        step: "1",
        class: "tiny",
        value: value && value[tier] !== undefined ? value[tier] : "",
        placeholder: defaults[tier],
      });
      inputs[tier] = input;
      box.append(h("label", {}, capitalise(tier), input));
    }
    controls.append(box);
    read = () => {
      const out = {};
      for (const tier of TASK_TIERS) if (inputs[tier].value !== "") out[tier] = Number(inputs[tier].value);
      return Object.keys(out).length ? out : undefined;
    };
  }
  const row = h(
    "div",
    { class: "field" },
    h("div", {}, h("div", { class: "label", text: field.label }), h("code", { class: "small muted", text: field.path })),
    h("div", {}, controls, h("div", { class: "help" }, field.help, " ", timingPill(field.timing, field.timingLabel)))
  );
  row.readValue = read;
  row.fieldPath = field.path;
  return row;
}

function toggleRaw() {
  const raw = $("event-raw").checked;
  if (raw) $("event-text").value = buildEventText();
  $("event-text").hidden = !raw;
  $("event-form").hidden = raw;
  if (!raw) {
    eventData.text = $("event-text").value;
    renderEventForm();
  }
}
$("event-raw").addEventListener("change", toggleRaw);

/** The file text the page would save: the raw text, or the form's values on top of the file. */
function buildEventText() {
  if ($("event-raw").checked) return $("event-text").value;
  const base = parsedEvent() || {};
  const next = JSON.parse(JSON.stringify(base));
  for (const row of $("event-form").querySelectorAll(".field")) {
    setPath(next, row.fieldPath, row.readValue());
  }
  return JSON.stringify(pruneEmpty(next), null, 2) + "\n";
}

function changeList(changes) {
  if (!changes.length) return h("p", { text: "No changes." });
  return h(
    "ul",
    { class: "changes" },
    ...changes.map((c) =>
      h(
        "li",
        {},
        h("code", { text: c.path }),
        `: ${c.old ?? "default"} → ${c.new ?? "default"} `,
        timingPill(c.timing, c.timingLabel)
      )
    )
  );
}

$("event-preview").addEventListener("click", async () => {
  try {
    const check = await api("/api/settings/event/check", { text: buildEventText() });
    const box = [];
    if (check.error) box.push(h("div", { class: "result bad", text: "Not valid: " + check.error }));
    else {
      box.push(h("div", { class: "result" }, h("strong", { text: "Changes" }), changeList(check.changes)));
      if (check.rescales)
        box.push(
          h("div", {
            class: "result warn",
            text: "This changes how many points tasks are worth or what they buy: every team's points are worked out again, including points already earned.",
          })
        );
      if (check.unknownKeys.length)
        box.push(h("div", { class: "result warn", text: "Unknown keys (ignored): " + check.unknownKeys.join(", ") }));
    }
    $("event-result").replaceChildren(...box);
  } catch (e) {
    $("event-result").replaceChildren(h("div", { class: "result bad", text: e.message }));
  }
});

async function saveEventSettings() {
  const text = buildEventText();
  let check;
  try {
    check = await api("/api/settings/event/check", { text });
  } catch (e) {
    return toast(e.message, true);
  }
  if (check.error) {
    // Toasted too: the floating Save button is often far from the result box.
    toast("Not saved: " + check.error, true);
    return $("event-result").replaceChildren(h("div", { class: "result bad", text: "Not saved: " + check.error }));
  }
  if (!check.changes.length) return toast("Nothing changed.");
  if (check.rescales && !confirm("This recalculates every team's points, including points already earned. Save?")) return;
  const result = await act(api("/api/settings/event", { text }));
  if (!result) return;
  const box = [h("div", { class: "result" }, h("strong", { text: result.message }), changeList(result.changes))];
  const reload = result.reload;
  if (reload) {
    if (reload.error) box.push(h("div", { class: "result bad", text: "The server did not apply it: " + reload.error }));
    for (const note of reload.notes || []) box.push(h("div", { class: "result warn", text: note }));
    for (const line of reload.broadcasts || []) box.push(h("div", { class: "result", text: "Broadcast: " + line.replace(/<[^>]*>/g, "") }));
  }
  $("event-result").replaceChildren(...box);
  eventData.text = text;
  $("event-text").value = text;
  if (!$("event-raw").checked) renderEventForm();
}

// Two Save buttons: the one under the form and one that floats beside it while scrolling.
const eventSaveButtons = [$("event-save"), $("event-save-float")];
for (const button of eventSaveButtons) {
  button.addEventListener("click", async () => {
    for (const b of eventSaveButtons) b.disabled = true;
    try {
      await saveEventSettings();
    } finally {
      for (const b of eventSaveButtons) b.disabled = false;
    }
  });
}

// ---- Realms ----

const REALM_FIELDS = [
  ["loginMessage", "Login message", "text", "Shown to a player when they log in. Next login."],
  ["loginBroadcast", "Login broadcast", "text", "A broadcast line at login. Next login."],
  ["description", "Description", "text", "Only shown here."],
  ["devMode", "Dev mode", "bool", "Every account is made owner at login, and with 'ignore passwords' anyone can log in as anyone. Never for players online. Next login."],
  ["ignorePasswords", "Ignore passwords", "bool", "Only works with dev mode. Next login."],
  ["requireRegistration", "Require registration", "bool", "Off: a new login name creates an account. Next login."],
  ["autoAssignDisplayNames", "Auto display names", "bool", "Display name from the login name. Next login."],
  ["playerXpRate", "Player XP rate", "number", "For new characters only; event-settings' base XP rate overrides it at every login."],
  ["spawnCoord", "Spawn point", "text", "New characters only, and the Soul Wars lobby spawn overrides it. Format level_mx_mz_lx_lz."],
  ["respawnCoord", "Respawn point", "text", "Not used by the server (no effect)."],
  ["globalXpRate", "Global XP rate", "number", "Not used by the server (no effect)."],
];

async function loadRealms() {
  try {
    realmData = await api("/api/realms");
  } catch (e) {
    $("realm-form").replaceChildren(h("p", { class: "error", text: e.message }));
    return;
  }
  const pick = $("realm-pick");
  const previous = pick.value || realmData.serverToml.realm;
  pick.replaceChildren(
    ...realmData.realms.map((r) =>
      h("option", { value: r.name, text: r.name + (r.name === realmData.serverToml.realm ? " (in use)" : ""), selected: r.name === previous })
    )
  );
  renderRealm();
}

function renderRealm() {
  const realm = realmData.realms.find((r) => r.name === $("realm-pick").value);
  if (!realm) return;
  const active = realm.name === realmData.serverToml.realm;
  $("realm-note").textContent = active
    ? isUp()
      ? "The server uses this realm. Saving applies it from the next login, without a restart."
      : "The server uses this realm. Saving applies it when the server starts."
    : "The server does not use this realm (switch it on the server.toml tab).";
  const inputs = {};
  const rows = REALM_FIELDS.map(([key, label, kind, help]) => {
    let input;
    if (kind === "bool") input = h("input", { type: "checkbox", checked: !!realm[key] });
    else if (kind === "number") input = h("input", { type: "number", step: "0.01", value: realm[key] });
    else input = h("input", { value: realm[key] ?? "", size: 50 });
    inputs[key] = [input, kind];
    return h("label", {}, h("span", {}, h("strong", { text: label }), " ", h("span", { class: "muted small", text: help })), input);
  });
  const save = h("button", { type: "submit", class: "primary", text: "Save realm" });
  const form = $("realm-form");
  form.replaceChildren(...rows, save);
  form.onsubmit = (event) => {
    event.preventDefault();
    const body = { name: realm.name };
    for (const [key, [input, kind]] of Object.entries(inputs)) {
      body[key] = kind === "bool" ? input.checked : kind === "number" ? Number(input.value) : input.value;
    }
    if (body.devMode && body.ignorePasswords && !confirm("Dev mode with ignored passwords lets anyone log in as anyone with owner rights. Save anyway?")) return;
    act(api("/api/realms/update", body), loadRealms);
  };
}
$("realm-pick").addEventListener("change", renderRealm);

// ---- Announcements and server.toml ----

async function loadAnnouncements() {
  try {
    $("ann-text").value = (await api("/api/settings/announcements")).text;
  } catch (e) {
    toast(e.message, true);
  }
}
$("ann-save").addEventListener("click", () => act(api("/api/settings/announcements", { text: $("ann-text").value })));

async function loadToml() {
  try {
    realmData = await api("/api/realms");
  } catch (e) {
    toast(e.message, true);
    return;
  }
  $("toml-realm").replaceChildren(
    ...realmData.realms.map((r) => h("option", { value: r.name, text: `${r.name}${r.description ? " — " + r.description : ""}`, selected: r.name === realmData.serverToml.realm }))
  );
  $("toml-world").value = realmData.serverToml.world;
}
$("toml-form").addEventListener("submit", (event) => {
  event.preventDefault();
  act(api("/api/settings/server", { realm: $("toml-realm").value, world: Number($("toml-world").value) }));
});

// ---- Team tasks ----

let ttData = null;
let ttHistory = [];
/** The task whose inline form is open: { taskId, mode: "complete" | "addteam" }, or null. */
let ttForm = null;

async function loadTeamTasks() {
  try {
    const [data, history] = await Promise.all([api("/api/teamtasks"), api("/api/teamtasks/history")]);
    ttData = data;
    ttHistory = history;
  } catch (e) {
    toast(e.message, true);
    return;
  }
  renderTeamTasks();
  renderTeamTaskHistory();
}

function claimantsText(claim) {
  return claim.claimants.map((c) => `${c.name} (${c.teamName})`).join(", ");
}

function renderTeamTasks() {
  const data = ttData;
  if (!data) return;
  const state = $("tt-state");
  if (data.open === true) {
    state.textContent = "Open";
    state.className = "pill ok";
  } else if (data.open === false) {
    state.textContent = "Closed";
    state.className = "pill warn";
  } else {
    state.textContent = "Server stopped";
    state.className = "pill";
  }
  $("tt-mode").textContent = !isUp()
    ? "The server is stopped: changes are written to race-claims.json and are not announced."
    : data.open === false
      ? "Players cannot complete team tasks while they are closed (race.open), but you can. Completions you make are announced."
      : "Changes apply to the running server. Completions you make (and teams you add) are announced like a player's; reopens and restores are not.";

  const filter = $("tt-filter").value;
  const search = $("tt-search").value.trim().toLowerCase();
  const tasks = data.tasks.filter((t) => {
    if (filter === "open" && t.claim) return false;
    if (filter === "done" && !t.claim) return false;
    if (!search) return true;
    const hay = [t.id, t.name, t.category, t.claim ? claimantsText(t.claim) : ""].join(" ").toLowerCase();
    return hay.includes(search);
  });
  const done = data.tasks.filter((t) => t.claim).length;
  $("tt-count").textContent = `${done} of ${data.tasks.length} completed · showing ${tasks.length}`;

  const rows = [];
  for (const task of tasks) {
    rows.push(
      h(
        "tr",
        {},
        h("td", { text: task.id }),
        h("td", { text: task.name, title: task.description }),
        h("td", { text: task.tier }),
        h("td", { text: task.points }),
        h(
          "td",
          {},
          task.claim ? claimantsText(task.claim) : h("span", { class: "pill", text: "open" })
        ),
        h("td", { text: task.claim ? time(task.claim.at) : "" }),
        h(
          "td",
          { class: "actions" },
          task.claim
            ? [
                h("button", {
                  class: "mini",
                  text: "Add team",
                  onclick: () => openTeamTaskForm(task.id, "addteam"),
                }),
                " ",
                h("button", {
                  class: "mini danger-soft",
                  text: "Reopen",
                  onclick: () => reopenTeamTask(task),
                }),
              ]
            : h("button", {
                class: "mini",
                text: "Complete",
                onclick: () => openTeamTaskForm(task.id, "complete"),
              })
        )
      )
    );
    if (ttForm && ttForm.taskId === task.id) {
      rows.push(h("tr", {}, h("td", { colspan: 7 }, teamTaskForm(task))));
    }
  }
  $("tt-table").replaceChildren(
    h("tr", {}, ...["Id", "Task", "Tier", "Points", "Completed by", "When", ""].map((t) => h("th", { text: t }))),
    ...rows
  );
}

function openTeamTaskForm(taskId, mode) {
  ttForm = { taskId, mode };
  renderTeamTasks();
}

function closeTeamTaskForm() {
  ttForm = null;
  renderTeamTasks();
}

/** The inline form under a task: team, player, (when completing) time, and a reason. */
function teamTaskForm(task) {
  const adding = ttForm.mode === "addteam";
  const onTask = task.claim ? task.claim.claimants.map((c) => c.teamId) : [];
  const teams = ttData.teams.filter((t) => !onTask.includes(t.id));
  if (!teams.length) {
    return h(
      "div",
      { class: "inline" },
      h("span", { class: "muted", text: adding ? "Every team is already on this task." : "There are no teams yet." }),
      h("button", { class: "mini", text: "Close", onclick: closeTeamTaskForm })
    );
  }
  const teamSelect = h("select", {}, ...teams.map((t) => h("option", { value: t.id, text: `${t.id}: ${t.name}` })));
  const playerSelect = h("select", {});
  const fillPlayers = () => {
    const team = teams.find((t) => String(t.id) === teamSelect.value);
    const members = team ? team.members : [];
    playerSelect.replaceChildren(
      ...(members.length
        ? members.map((m) => h("option", { value: m.login, text: m.name === m.login ? m.login : `${m.name} (${m.login})` }))
        : [h("option", { value: "", text: "(no members: the team is named)" })])
    );
  };
  teamSelect.addEventListener("change", fillPlayers);
  fillPlayers();
  const when = adding ? null : h("input", { type: "datetime-local", title: "Leave empty for now" });
  const reason = h("input", { placeholder: "Reason (optional)", maxlength: 200 });
  const submit = () => {
    const body = {
      task: task.id,
      teamId: Number(teamSelect.value),
      username: playerSelect.value || null,
      reason: reason.value.trim() || null,
    };
    if (when && when.value) {
      const at = new Date(when.value).getTime();
      if (Number.isNaN(at)) {
        toast("That time could not be read.", true);
        return;
      }
      body.at = at;
    }
    const path = adding ? "/api/teamtasks/addteam" : "/api/teamtasks/complete";
    act(api(path, body), () => {
      ttForm = null;
      loadTeamTasks();
    });
  };
  return h(
    "div",
    { class: "inline" },
    h("strong", { text: adding ? `Add a team to ${task.id}:` : `Complete ${task.id} for:` }),
    teamSelect,
    playerSelect,
    when ? h("label", { class: "small muted", text: "Completed at" }) : null,
    when,
    reason,
    h("button", { class: "mini primary", text: adding ? "Add team" : "Complete", onclick: submit }),
    h("button", { class: "mini", text: "Cancel", onclick: closeTeamTaskForm })
  );
}

function reopenTeamTask(task) {
  const teams = [...new Set(task.claim.claimants.map((c) => c.teamName))].join(", ");
  const reason = prompt(
    `Reopen ${task.id} (${task.name})? ${teams} will lose ${task.points} point(s). ` +
      `It can be restored from the history.\n\nReason (optional):`,
    ""
  );
  if (reason === null) return;
  act(api("/api/teamtasks/reopen", { task: task.id, reason: reason.trim() || null }), loadTeamTasks);
}

function restoreTeamTask(entry) {
  const reason = prompt(
    `Put back ${entry.taskId} (${entry.taskName || ""}) for ${claimantsText(entry.claim)}, ` +
      `with its original time?\n\nReason (optional):`,
    ""
  );
  if (reason === null) return;
  act(
    api("/api/teamtasks/restore", { task: entry.taskId, reopenedAt: entry.at, reason: reason.trim() || null }),
    loadTeamTasks
  );
}

const HISTORY_PILL = { reopened: "warn", reset: "bad" };

function renderTeamTaskHistory() {
  const openTasks = new Set(ttData ? ttData.tasks.filter((t) => !t.claim).map((t) => t.id) : []);
  // Only the newest reopen of a task that is still open can be restored.
  const restorable = new Set();
  const seen = new Set();
  for (const entry of ttHistory) {
    if (!entry.taskId || seen.has(entry.taskId)) continue;
    if (entry.kind === "reopened") {
      seen.add(entry.taskId);
      if (openTasks.has(entry.taskId) && entry.claim) restorable.add(entry);
    }
  }
  if (!ttHistory.length) {
    $("tt-history").replaceChildren(h("tr", {}, h("td", { class: "muted", text: "Nothing recorded yet." })));
    return;
  }
  $("tt-history").replaceChildren(
    h("tr", {}, ...["When", "Change", "Task", "Players", "By", "Reason", ""].map((t) => h("th", { text: t }))),
    ...ttHistory.map((e) =>
      h(
        "tr",
        {},
        h("td", { text: time(e.at) }),
        h("td", {}, h("span", { class: "pill " + (HISTORY_PILL[e.kind] || "ok"), text: e.label })),
        h("td", { text: e.taskId ? `${e.taskId}${e.taskName ? " " + e.taskName : ""}` : "", title: e.taskName || "" }),
        h("td", {
          text: e.claim ? claimantsText(e.claim) : e.note || "",
          title: e.claim ? "Completed " + time(e.claim.at) : "",
        }),
        h("td", { text: e.by }),
        h("td", { text: e.reason || "" }),
        h(
          "td",
          { class: "actions" },
          restorable.has(e)
            ? h("button", { class: "mini", text: "Restore", onclick: () => restoreTeamTask(e) })
            : null
        )
      )
    )
  );
}

$("tt-filter").addEventListener("change", renderTeamTasks);
$("tt-search").addEventListener("input", renderTeamTasks);

// ---- Backups and audit ----

async function loadBackups() {
  let list;
  try {
    list = await api("/api/backups");
  } catch (e) {
    toast(e.message, true);
    return;
  }
  $("backups-table").replaceChildren(
    h("tr", {}, ...["Made", "Reason", "Size", "Kind", ""].map((t) => h("th", { text: t }))),
    ...list.map((b) =>
      h(
        "tr",
        {},
        h("td", { text: time(b.createdAtMillis), title: b.name }),
        h("td", { text: b.reason }),
        h("td", { text: bytes(b.bytes) }),
        h("td", { text: b.automatic ? "automatic" : "by hand" }),
        h(
          "td",
          { class: "actions" },
          h("button", {
            class: "mini danger-soft",
            text: "Restore",
            disabled: overview && overview.state !== "Stopped",
            title: overview && overview.state !== "Stopped" ? "Stop the server first" : "",
            onclick: () => {
              if (prompt(`Type RESTORE to put back the backup from ${time(b.createdAtMillis)}. The current state is backed up first.`) !== "RESTORE") return;
              act(api("/api/backups/restore", { name: b.name, confirm: true }), loadBackups);
            },
          })
        )
      )
    )
  );
}
$("backup-form").addEventListener("submit", (event) => {
  event.preventDefault();
  act(api("/api/backups/create", { label: $("backup-label").value || null }), () => {
    $("backup-label").value = "";
    loadBackups();
  });
});

async function loadAudit() {
  let entries;
  try {
    entries = await api("/api/audit");
  } catch (e) {
    toast(e.message, true);
    return;
  }
  $("audit-table").replaceChildren(
    h("tr", {}, ...["When", "Action", "Detail", "Result"].map((t) => h("th", { text: t }))),
    ...entries.map((e) =>
      h(
        "tr",
        {},
        h("td", { text: time(e.atMillis) }),
        h("td", {}, h("span", { class: "pill " + (e.ok ? "ok" : "bad"), text: e.action })),
        h("td", { text: e.detail }),
        h("td", { text: e.result })
      )
    )
  );
}

// ---- Timers ----

setInterval(refreshOverview, 2000);
setInterval(pollLog, 1000);
setInterval(() => {
  if ($("app").hidden) return;
  if (currentTab === "teams" && !document.activeElement.matches("input")) loadTeams();
  if (currentTab === "teamtasks" && !ttForm && !document.activeElement.matches("input, select")) loadTeamTasks();
  if (currentTab === "players") loadPlayers();
}, 5000);

boot();
