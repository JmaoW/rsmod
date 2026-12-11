// Renders the Skills index (skills.html) and the skill pages (skill.html?s=<id>) from
// data/skills.js (hand-written), data/skills-generated.js (from the game code) and data/content.js
// (build and test state).
(function () {
  "use strict";

  var H = window.ISLE_SKILLS;
  var G = window.ISLE_SKILLS_GEN || { skills: {}, areas: {}, entrances: {} };
  var OSRS = "https://oldschool.runescape.wiki/w/";

  function esc(s) {
    return String(s == null ? "" : s)
      .replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
  }

  // Hand-written text may hold a few tags; everything else is escaped.
  // {dir:<key>} becomes where that landmark is ("about 40 tiles south of the lobby"), from the game code.
  function rich(s) {
    return esc(s).replace(/&lt;(\/?)(b|i)&gt;/g, "<$1$2>").replace(/\{dir:(\w+)\}/g, function (m, k) {
      var e = G.entrances && G.entrances[k];
      return e && e.dir ? e.dir : "on the isle";
    }).replace(/\{growth\}/g, function () {
      // Farming's growth speed from the event settings (gen_skills.py farming()).
      var f = G.skills && G.skills.farming;
      return f && f.growthMultiplier ? String(f.growthMultiplier).replace(/\.0$/, "") : "20";
    });
  }

  function el(tag, cls, html) {
    var e = document.createElement(tag);
    if (cls) e.className = cls;
    if (html != null) e.innerHTML = html;
    return e;
  }

  // Skills-tab icons from the cache (tools/wiki/gen_skill_icons.py), one per skill the page covers.
  function icons(skill) {
    return '<span class="head-icons">' + (skill.icons || [skill.id]).map(function (n) {
      return '<img src="assets/skills/' + esc(n) + '.png" alt="" width="25" height="25">';
    }).join("") + "</span>";
  }

  // ------------------------------------------------------------------ index page

  function renderIndex() {
    var root = document.getElementById("groups");
    H.groups.forEach(function (g) {
      var skills = H.skills.filter(function (s) { return s.group === g.id; });
      if (!skills.length) return;
      var sec = el("section", "skill-group");
      sec.appendChild(el("h2", null, esc(g.name)));
      var grid = el("div", "skill-grid");
      skills.forEach(function (s) {
        var tile = el(s.page ? "a" : "div", "skill-tile centred-tile" + (s.page ? "" : " soon"));
        if (s.page) tile.href = "skill.html?s=" + encodeURIComponent(s.id);
        tile.innerHTML = "<h3>" + esc(s.name) + "</h3>" + icons(s) +
          (s.page ? "" : '<div class="tile-foot"><span class="tag">' + esc(s.soon || "Page coming") + "</span></div>");
        grid.appendChild(tile);
      });
      sec.appendChild(grid);
      root.appendChild(sec);
    });
  }

  // ------------------------------------------------------------------ skill page

  function section(id, title, inner) {
    return '<section class="panel" id="' + id + '"><h2>' + esc(title) + "</h2>" + inner + "</section>";
  }

  function isNum(v) { return typeof v === "number"; }

  function table(t) {
    var reach = t.reachable;
    var head = t.cols.map(function (c, i) {
      var num = t.rows.length && isNum(t.rows[0][i]);
      return "<th" + (num ? ' class="n"' : "") + ">" + esc(c) + "</th>";
    }).join("");
    if (reach) head += "<th>Can you reach it?</th>";
    var body = t.rows.map(function (r, ri) {
      var cells = r.map(function (v) { return "<td" + (isNum(v) ? ' class="n"' : "") + ">" + esc(v) + "</td>"; }).join("");
      if (reach) cells += "<td>" + (reach[ri] ? '<span class="pill passed">Yes</span>' : '<span class="pill no">Not yet</span>') + "</td>";
      return "<tr" + (reach && !reach[ri] ? ' class="faded"' : "") + ">" + cells + "</tr>";
    }).join("");
    return (t.note ? '<p class="muted">' + rich(t.note) + "</p>" : "") +
      '<div class="table-wrap"><table class="data"><thead><tr>' + head + "</tr></thead><tbody>" + body + "</tbody></table></div>";
  }

  function inBox(b, x, z) { return x >= b[0] && z >= b[1] && x <= b[2] && z <= b[3]; }

  function reachText(skill, area) {
    var t = (skill.reach && skill.reach[area] != null) ? skill.reach[area]
      : (H.reach[area] != null ? H.reach[area] : H.reach._dungeon);
    if (!t) return "";
    var e = G.entrances[area];
    return t.replace("{dir}", e && e.dir ? e.dir : "on the isle");
  }

  function placesHtml(skill, gen) {
    if (!gen.places || !gen.places.length) {
      return "<p>Nothing for this skill stands anywhere a player can reach yet.</p>";
    }
    var areas = [];
    var byArea = {};
    gen.places.forEach(function (p) {
      if (!byArea[p.area]) { byArea[p.area] = []; areas.push(p.area); }
      var named = (skill.placeNames || []).filter(function (n) { return n.area === p.area && inBox(n.box, p.x, p.z); })[0];
      var key = named ? "n:" + named.name : "p:" + p.x + "," + p.z;
      var row = byArea[p.area].filter(function (r) { return r.key === key; })[0];
      if (!row) {
        row = {
          key: key, named: named, x: p.x, z: p.z, level: p.level, things: {},
          name: named ? named.name : (p.dir ? p.dir.charAt(0).toUpperCase() + p.dir.slice(1) : "")
        };
        byArea[p.area].push(row);
      }
      p.things.forEach(function (t) { row.things[t.name] = (row.things[t.name] || 0) + t.count; });
    });
    var bareRows = "";
    var parts = areas.map(function (a) {
      var how = reachText(skill, a);
      var rows = byArea[a].map(function (r) {
        var things = Object.keys(r.things).sort().map(function (n) {
          return '<span class="thing">' + esc(n) + ' <span class="muted">&times;' + r.things[n] + "</span></span>";
        }).join("");
        var coords = skill.hideCoords ? "" : '<span class="coords" title="Tile coordinates, for the map later">' + r.x + ", " + r.z +
          (r.level ? ", level " + r.level : "") + "</span>";
        return "<li>" + (r.name ? '<div class="place-name">' + esc(r.name) + " " + coords + "</div>" : "") +
          (r.named && r.named.text ? '<p class="place-text">' + rich(r.named.text) + "</p>" : "") +
          '<div class="things">' + things + (r.name ? "" : coords) + "</div></li>";
      }).join("");
      if ((skill.bareAreas || []).indexOf(a) >= 0) { bareRows += rows; return null; }
      return '<div class="area"><h3>' + esc(G.areas[a] || a) + "</h3>" +
        (how ? '<p class="how">' + rich(how) + "</p>" : "") + '<ul class="places">' + rows + "</ul></div>";
    }).filter(Boolean);
    if (bareRows) parts.unshift('<div class="area"><ul class="places">' + bareRows + "</ul></div>");
    return parts.join("");
  }

  function miningGems(gen) {
    var g = gen.gems;
    if (!g) return "";
    return "<p>1 in " + g.chance + " ores also gives an uncut gem: " +
      g.gems.map(function (x) { return esc(x.gem.replace("Uncut ", "")) + " " + x.share + "%"; }).join(", ") + ".</p>";
  }

  function tasksHtml(gen) {
    var ts = (gen.tasks || []).slice().sort(function (a, b) {
      return (a.points || 0) - (b.points || 0) || a.name.localeCompare(b.name, undefined, { numeric: true });
    });
    if (!ts.length) return "<p>No league tasks for this skill.</p>";
    var total = ts.reduce(function (n, t) { return n + (t.points || 0); }, 0);
    var dead = ts.filter(function (t) { return !t.live; }).length;
    var rows = ts.map(function (t) {
      return "<tr" + (t.live ? "" : ' class="faded"') + '><td><span class="tier ' + t.tier.toLowerCase() + '">' + esc(t.tier) +
        "</span></td><td><b>" + esc(t.name) + "</b>" + (t.desc && t.desc.toLowerCase() !== t.name.toLowerCase() ? '<div class="muted">' + esc(t.desc) + "</div>" : "") +
        (t.live ? "" : ' <span class="pill no">Can\'t be done yet</span>') + '</td><td class="n">' + (t.points || "") + "</td></tr>";
    }).join("");
    return "<p>" + ts.length + " tasks worth " + total.toLocaleString() + " points." +
      (dead ? " " + dead + " of them can't be completed on the server yet." : "") + "</p>" +
      '<div class="table-wrap"><table class="data"><thead><tr><th>Tier</th><th>Task</th><th class="n">Points</th></tr></thead><tbody>' +
      rows + "</tbody></table></div>";
  }

  function renderSkill() {
    var root = document.getElementById("skill");
    var id = new URLSearchParams(location.search).get("s");
    var skill = H.skills.filter(function (s) { return s.id === id; })[0];
    if (!skill || !skill.page) {
      root.innerHTML = '<div class="page-head"><h1>' + (skill ? esc(skill.name) : "Skill not found") + "</h1><p>" +
        (skill ? "This page hasn't been written yet." : "There is no skill page called that.") +
        ' <a href="skills.html">Back to Skills</a>.</p></div>';
      return;
    }
    document.title = skill.name + " · The Nest RSPS wiki";
    var gen = G.skills[skill.id] || {};

    var html = '<p class="crumbs"><a href="skills.html">Skills</a> &rsaquo; ' + esc(skill.name) + "</p>" +
      '<div class="page-head centred-head"><h1>' + esc(skill.name) + "</h1>" + icons(skill) +
      '<div class="skill-state">' +
      (skill.osrs ? '<a href="' + OSRS + encodeURIComponent(skill.osrs) + '" target="_blank" rel="noopener">OSRS Wiki: ' + esc(skill.osrs) + "</a>" : "") +
      "</div></div>";
    if (skill.notice) html += '<div class="notice">' + rich(skill.notice) + "</div>";

    var nav = [["where", "Where to train"]];
    if (skill.gear && skill.gear.length) nav.push(["gear", "Gear and shops"]);
    if (skill.relics && skill.relics.length) nav.push(["relics", "Relics"]);
    nav.push(["tasks", "League tasks"]);
    html += '<nav class="toc">' + nav.map(function (n) { return '<a href="#' + n[0] + '">' + esc(n[1]) + "</a>"; }).join("") + "</nav>";

    var where = (skill.where || []).map(function (p) { return "<p>" + rich(p) + "</p>"; }).join("");
    if (!skill.where || (gen.places && gen.places.length)) where += placesHtml(skill, gen);
    (gen.tables || []).forEach(function (t) {
      if (skill.id === "mining" && t.id === "rocks") where += miningGems(gen);
      if (gen.lightChance && t.id === "logs") {
        where += "<p>Every log is equally hard to light: at level 1 a try works " + gen.lightChance.level1 +
          "% of the time, and from level " + gen.lightChance.certainFrom + " the first try always works.</p>";
      }
    });
    html += section("where", "Where to train", where);
    if (skill.gear && skill.gear.length) {
      html += section("gear", "Gear and shops", "<dl class='defs'>" + skill.gear.map(function (g) {
        return "<dt>" + esc(g.name) + "</dt><dd>" + rich(g.text) + "</dd>";
      }).join("") + "</dl>");
    }
    if (skill.relics && skill.relics.length) {
      html += section("relics", "Relics", "<dl class='defs'>" + skill.relics.map(function (r) {
        var anchor = r.name.toLowerCase().replace(/'/g, "").replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");
        return '<dt><a href="relics.html#' + anchor + '">' + esc(r.name) + '</a> <span class="muted">tier ' + r.tier +
          "</span></dt><dd>" + rich(r.text) + "</dd>";
      }).join("") + "</dl>");
    }
    html += section("tasks", "League tasks", tasksHtml(gen));
    root.innerHTML = html;
  }

  if (!H) return;
  if (document.getElementById("groups")) renderIndex();
  if (document.getElementById("skill")) renderSkill();
})();
