// Renders the Bosses index (bosses.html) and the boss pages (boss.html?b=<id>) from data/bosses.js (hand-written) and data/bosses-generated.js
// (from the game code).
(function () {
  "use strict";

  var H = window.ISLE_BOSSES;
  var G = window.ISLE_BOSSES_GEN || { fights: {}, pages: {}, entrances: {}, settings: {}, dropMultiplier: {} };
  var OSRS = "https://oldschool.runescape.wiki/w/";
  var S = G.settings || {};

  function esc(s) {
    return String(s == null ? "" : s)
      .replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
  }

  // The item's icon (assets/items, from tools/wiki/gen_item_icons.py), or nothing if it has none.
  function icon(name) {
    var icons = window.ISLE_ITEM_ICONS || {};
    var file = icons[name] || icons[String(name).replace(/ \([\d,]+\)$/, "")];
    return file ? '<img class="ico" src="assets/items/' + file + '" alt="" loading="lazy"> ' : "";
  }

  // An item's name as the tables show it: without its state, "Scythe of vitur (uncharged)" is the scythe.
  function label(name) {
    return esc(String(name).replace(/ \((uncharged|empty|full|unf)\)$/, ""));
  }

  // Seconds that `ticks` of respawn time take at the league's respawn speed.
  function secs(ticks) {
    var s = ticks * 0.6 / (G.respawnSpeed || 1);
    if (s < 1.5) return "about a second";
    return "about " + Math.round(s) + " seconds";
  }

  var TOKENS = {
    zulrahScales: function () { return S.zulrahScaleMultiplier || 1; },
    toaPaths: function () { return (S.toa && S.toa.pathsRequired) || 4; },
    toaTeamUniques: function () { return (S.toa && S.toa.teamUniquesFromLevel) || 0; },
    tobCap: function () { return (S.tob && S.tob.partyCap) || 8; },
    coxCap: function () { return (S.cox && S.cox.partyCap) || 100; },
    nodes: function () { return S.gauntletNodesDeplete === false ? "never run out" : "run out as in the main game"; }
  };

  // Hand-written text may hold <b>, <i> and <a> tags; everything else is escaped.
  function rich(s) {
    return esc(s)
      .replace(/&lt;(\/?)(b|i)&gt;/g, "<$1$2>")
      .replace(/&lt;a href=&quot;([^&]*)&quot;&gt;/g, '<a href="$1">').replace(/&lt;\/a&gt;/g, "</a>")
      .replace(/\{dir:(\w+)\}/g, function (m, k) {
        var e = G.entrances && G.entrances[k];
        return e && e.dir ? e.dir : "on the isle";
      })
      .replace(/\{secs:(\d+)\}/g, function (m, n) { return secs(+n); })
      .replace(/\{(\w+)\}/g, function (m, k) { return TOKENS[k] ? esc(TOKENS[k]()) : m; });
  }

  function paras(list) { return (list || []).map(function (p) { return "<p>" + rich(p) + "</p>"; }).join(""); }

  function el(tag, cls, html) {
    var e = document.createElement(tag);
    if (cls) e.className = cls;
    if (html != null) e.innerHTML = html;
    return e;
  }

  function tiers() {
    return Object.keys(G.dropMultiplier || {}).sort(function (a, b) { return a - b; });
  }

  // Hiscore boss icons from the cache (tools/wiki/gen_boss_icons.py). A key with no icon file drops out.
  function icons(keys, cls) {
    return '<span class="' + (cls || "skill-icons") + '">' + keys.map(function (n) {
      return '<img src="assets/bosses/' + esc(n) + '.png" alt="" width="25" height="25" onerror="var s=this.parentNode;this.remove();if(!s.children.length)s.remove()">';
    }).join("") + "</span>";
  }

  // A page's icons, on their own centred line under its title.
  function pageIcons(p) { return icons(p.icons || [p.id], "head-icons"); }

  // ------------------------------------------------------------------ index page

  function tile(p, href) {
    var t = el(p.built === false && !href ? "div" : "a", "skill-tile centred-tile" + (p.built === false ? " soon" : ""));
    t.href = href || "boss.html?b=" + encodeURIComponent(p.id);
    t.innerHTML = "<h3>" + esc(p.name) + "</h3>" + pageIcons(p) +
      (p.built === false ? '<div class="tile-foot"><span class="tag">Not in the league yet</span></div>' : "");
    return t;
  }

  function renderIndex() {
    var root = document.getElementById("groups");
    H.groups.forEach(function (g) {
      var pages = H.pages.filter(function (p) { return p.group === g.id; });
      if (!pages.length) return;
      var sec = el("section", "skill-group");
      sec.appendChild(el("h2", null, esc(g.name)));
      var grid = el("div", "skill-grid");
      pages.forEach(function (p) { grid.appendChild(tile(p)); });
      sec.appendChild(grid);
      root.appendChild(sec);
    });
  }

  // ------------------------------------------------------------------ boss page

  function section(id, title, inner) {
    return '<section class="panel" id="' + id + '"><h2>' + esc(title) + "</h2>" + inner + "</section>";
  }

  function dataTable(cols, rows, numCols) {
    var head = cols.map(function (c, i) { return "<th" + (numCols[i] ? ' class="n"' : "") + ">" + c + "</th>"; }).join("");
    var body = rows.map(function (r) {
      return "<tr" + (r.faded ? ' class="faded"' : r.cls ? ' class="' + r.cls + '"' : "") + ">" + r.cells.map(function (v, i) {
        return "<td" + (numCols[i] ? ' class="n"' : "") + ">" + v + "</td>";
      }).join("") + "</tr>";
    }).join("");
    return '<div class="table-wrap"><table class="data"><thead><tr>' + head + "</tr></thead><tbody>" + body + "</tbody></table></div>";
  }

  function statsHtml(stats) {
    if (!stats || !stats.length) return "";
    var rows = stats.map(function (s) {
      return { cells: ["<b>" + esc(s.label || s.name) + "</b>", s.level, s.hitpoints.toLocaleString(), s.attack, s.strength, s.defence, s.ranged, s.magic, s.size + "x" + s.size] };
    });
    var html = dataTable(["", "Combat", "Hitpoints", "Attack", "Strength", "Defence", "Ranged", "Magic", "Size"], rows,
      [false, true, true, true, true, true, true, true, true]);
    var notes = stats.map(function (s) {
      var bits = [];
      if (s.weakness) bits.push("weak to " + esc(s.weakness));
      if (s.attackType) bits.push("attacks with " + esc(s.attackType.toLowerCase()));
      if (s.immune) bits.push("immune to " + esc(s.immune.join(", ")));
      if (s.slayerXp) bits.push(esc(s.slayerXp) + " Slayer XP");
      return bits.length ? "<li><b>" + esc(s.label || s.name) + ":</b> " + bits.join("; ") + "</li>" : "";
    }).join("");
    return html + (notes ? '<ul class="bullets stat-notes">' + notes + "</ul>" : "");
  }

  function fightHtml(f, i, all) {
    var gen = G.fights[f.id] || {};
    var html = '<div class="fight" id="f-' + esc(f.id) + '">' +
      (f.name ? "<h3>" + (all.length > 1 ? icons([f.id]) : "") + esc(f.name) + "</h3>" : "");
    html += statsHtml(gen.stats);
    if (gen.hpBySize && gen.hpBySize.length) {
      html += "<p class='muted'>Hitpoints by party size:</p>" + dataTable(["Party size", "Head", "Each claw"], gen.hpBySize.map(function (r) {
        return { cells: [esc(r.size), esc(r.head.toLocaleString("en-GB")), esc(r.claw.toLocaleString("en-GB"))] };
      }), [true, true, true]);
    }
    html += paras(f.text);
    if (f.attacks && f.attacks.length) {
      html += "<dl class='defs'>" + f.attacks.map(function (a) {
        return "<dt>" + esc(a.name) + "</dt><dd>" + rich(a.text) + "</dd>";
      }).join("") + "</dl>";
    }
    return html + "</div>";
  }

  function qty(r) {
    var q = r.qty && r.qty !== "1" ? " &times;" + esc(r.qty) : "";
    return q + (r.noted ? ' <span class="muted">(noted)</span>' : "");
  }

  function itemCell(r) {
    return (r.table ? "" : icon(r.item)) + label(r.item) + qty(r) +
      (r.table ? ' <span class="muted">(a roll on that table)</span>' : "");
  }

  function boostCells(r) {
    return tiers().map(function (t) { return r.boosted ? esc(r["t" + t]) : '<span class="muted">same</span>'; });
  }

  function boostCols() {
    return tiers().map(function (t) { return "Tier " + t + " relic (" + G.dropMultiplier[t] + "x)"; });
  }

  function dropRows(list) {
    return list.map(function (r) { return { cells: [itemCell(r), esc(r.text || "Always")].concat(boostCells(r)) }; });
  }

  function tableHtml(t, open) {
    var nCols = [false, true].concat(tiers().map(function () { return true; }));
    var cols = ["Item", "Chance"].concat(boostCols());
    var body = "";
    if (t.always.length) {
      body += "<p class='k'>Always</p><ul class='loot'>" + t.always.map(function (r) { return "<li>" + itemCell(r) + "</li>"; }).join("") + "</ul>";
    }
    if (t.main.length) {
      body += "<p class='k'>Main table" + (t.rolls > 1 ? ", rolled " + t.rolls + " times a kill" : ", one roll a kill") + "</p>" +
        dataTable(cols, dropRows(t.main), nCols);
    }
    if (t.tertiary.length) {
      body += "<p class='k'>Rolled on their own</p>" + dataTable(cols, dropRows(t.tertiary), nCols);
    }
    var count = t.always.length + t.main.length + t.tertiary.length;
    return "<details class='drop'" + (open ? " open" : "") + "><summary>" + esc(t.label) + " <span class='muted'>" + count +
      " lines</span></summary>" + body + "</details>";
  }

  function uniquesHtml(fights) {
    var rows = [];
    fights.forEach(function (f) {
      ((G.fights[f.id] || {}).uniques || []).forEach(function (u) {
        rows.push({ cells: [(fights.length > 1 ? '<span class="muted">' + esc(f.name) + ":</span> " : "") + icon(u.item) + label(u.item), esc(u.base)].concat(boostCells(u)) });
      });
    });
    if (!rows.length) return "";
    return dataTable(["Item", "Chance"].concat(boostCols()), rows, [false, true].concat(tiers().map(function () { return true; })));
  }

  // The echo boss's own drops, shown in the main boss's table with an "Echo" tag and a highlight.
  function echoRows(page) {
    var t = (G.pages[page.id] || {}).echo;
    return page.echo && t && t.tertiary ? t.tertiary : [];
  }

  // Just a table: the generated uniques where there are some, else the hand-written rows (page.drops),
  // then the echo drops.
  function dropsHtml(page, gen) {
    var echo = echoRows(page).map(function (r) {
      return { r: r };
    });
    var fights = (page.fights || []).filter(function (f) { return ((G.fights[f.id] || {}).uniques || []).length; });
    var tag = '<span class="echo-tag">Echo</span> ';
    var cols = ["Item", "Chance"].concat(boostCols());
    var nCols = [false, true].concat(tiers().map(function () { return true; }));
    var eRows = echo.map(function (e) {
      return { cls: "echo", cells: [tag + itemCell(e.r), esc(e.r.text || "Always")].concat(boostCells(e.r)) };
    });
    if (fights.length) {
      var rows = [];
      fights.forEach(function (f) {
        ((G.fights[f.id] || {}).uniques || []).forEach(function (u) {
          rows.push({ cells: [(fights.length > 1 ? '<span class="muted">' + esc(f.name) + ":</span> " : "") + icon(u.item) + label(u.item), esc(u.base)].concat(boostCells(u)) });
        });
      });
      return dataTable(cols, rows.concat(eRows), nCols);
    }
    var list = page.drops || [];
    var plain = !eRows.length && list.every(function (r) { return r[1] === list[0][1]; });
    var rows2 = list.map(function (r) {
      return { cells: plain ? [icon(r[0]) + label(r[0])] : [icon(r[0]) + label(r[0]), esc(r[1].replace(/^1 in /, "1/"))] };
    });
    if (eRows.length) {
      return dataTable(["Item", "Chance"], rows2.concat(eRows.map(function (e) { return { cls: "echo", cells: e.cells.slice(0, 2) }; })), [false, true]);
    }
    return dataTable(plain ? ["Item"] : ["Item", "Chance"], rows2, plain ? [false] : [false, true]);
  }

  function entrancesHtml(gen) {
    var es = gen.entrances || [];
    if (!es.length) return "";
    return '<ul class="places">' + es.map(function (e) {
      var where = e.area ? esc(e.areaTitle) + (e.dir ? ", " + esc(e.dir) : "") : "";
      return '<li><div class="place-name">' + esc(e.label) + "</div>" +
        (where ? '<div class="things"><span class="thing">' + where + "</span></div>" : "") + "</li>";
    }).join("") + "</ul>";
  }

  var MONSTER_NAMES = {
    tztok_jad: "TzTok-Jad", zuk: "TzKal-Zuk", nibbler: "Jal-Nib", bat: "Jal-MejRah", blob: "Jal-Ak", melee: "Jal-ImKot",
    ranger: "Jal-Xil", mager: "Jal-Zek", jad: "JalTok-Jad", jad_triple: "JalTok-Jad"
  };

  function wavesHtml(gen, page) {
    var w = gen.waves;
    if (!w) return "";
    var full = page.id === "fight_caves" ? 63 : 69;
    var txt = "<p>The event is set to the <b>" + esc(w.mode) + "</b> version: <b>" + w.count + " wave" + (w.count === 1 ? "" : "s") + "</b>" +
      (w.mode === "full" ? "." : " (the full version has " + full + ").") + "</p>";
    if (w.list && w.list.length) {
      txt += '<ol class="waves">' + w.list.map(function (wave) {
        var c = {};
        wave.forEach(function (m) { c[m] = (c[m] || 0) + 1; });
        return "<li>" + Object.keys(c).map(function (m) {
          return esc(MONSTER_NAMES[m] || m.replace(/_/g, " ")) + (c[m] > 1 ? " &times;" + c[m] : "");
        }).join(", ") + "</li>";
      }).join("") + "</ol>";
    }
    if (w.count === 1) {
      txt += "<p class='muted'>Only the boss wave is set at the moment, so the fight can be tested quickly.</p>";
    }
    return txt;
  }

  function clogHtml(gen, page) {
    var cats = gen.clog || [];
    if (!cats.length) return "";
    var fromTables = (page.fights || []).some(function (f) { return ((G.fights[f.id] || {}).tables || []).length; });
    return cats.map(function (c) {
      var items = c.items.map(function (n, i) {
        var missing = fromTables && page.built !== false && !c.fromDrops[i];
        return '<span class="thing' + (missing ? " faded" : "") + '"' + (missing ? ' title="Not in these drop tables"' : "") + ">" + icon(n) + label(n) + "</span>";
      }).join("");
      return (cats.length > 1 ? "<h3>" + esc(c.name) + "</h3>" : "") + '<div class="things">' + items + "</div>";
    }).join("") + (fromTables && page.built !== false && cats.some(function (c) { return c.fromDrops.indexOf(false) !== -1; })
      ? "<p class='muted'>Faded slots don't come from the drop tables above.</p>" : "");
  }

  function tasksHtml(ts) {
    if (!ts || !ts.length) return "<p>No league tasks for this yet.</p>";
    ts = ts.slice().sort(function (a, b) {
      return (a.points || 0) - (b.points || 0) || a.name.localeCompare(b.name, undefined, { numeric: true });
    });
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

  function renderBoss() {
    var root = document.getElementById("boss");
    var id = new URLSearchParams(location.search).get("b");
    var page = H.pages.filter(function (p) { return p.id === id; })[0];
    if (!page) {
      root.innerHTML = '<div class="page-head"><h1>Boss not found</h1><p>There is no boss page called that. <a href="bosses.html">Back to Bosses</a>.</p></div>';
      return;
    }
    document.title = page.name + " · The Nest RSPS wiki";
    var gen = G.pages[page.id] || {};
    var built = page.built !== false;
    var group = H.groups.filter(function (g) { return g.id === page.group; })[0];

    var html = '<p class="crumbs"><a href="bosses.html">Bosses</a> &rsaquo; ' + esc(group ? group.name : "") + " &rsaquo; " + esc(page.name) + "</p>" +
      '<div class="page-head centred-head"><h1>' + esc(page.name) + "</h1>" + pageIcons(page) +
      '<div class="skill-state">' + (built ? "" : '<span class="tag">Not in the league yet</span>') +
      (page.osrs ? '<a href="' + OSRS + encodeURIComponent(page.osrs.replace(/ /g, "_")) + '" target="_blank" rel="noopener">OSRS Wiki: ' + esc(page.osrs) + "</a>" : "") +
      "</div></div>";
    if (page.notice) html += '<div class="notice">' + rich(page.notice) + "</div>";
    if (page.pvp && S.pvp && S.pvp[page.pvp]) {
      html += '<div class="notice"><b>PvP is on here.</b> Other players can attack you on the way in' +
        (page.pvp === "wildernessBossLairs" ? " and inside the lairs" : "") + ".</div>";
    }
    var hasDrops = (page.fights || []).some(function (f) { return ((G.fights[f.id] || {}).uniques || []).length; }) || (page.drops && page.drops.length) || echoRows(page).length;
    var nav = [];
    if (page.getThere) nav.push(["there", "Getting there"]);
    if (built && hasDrops) nav.push(["drops", "Drops"]);
    if (built) nav.push(["tasks", "League tasks"]);
    html += '<nav class="toc">' + nav.map(function (n) { return '<a href="#' + n[0] + '">' + esc(n[1]) + "</a>"; }).join("") + "</nav>";

    if (page.getThere) html += section("there", "Getting there", paras(page.getThere) + entrancesHtml(gen));
    if (built && hasDrops) html += section("drops", "Drops", dropsHtml(page, gen));
    if (built) html += section("tasks", "League tasks", tasksHtml(gen.tasks));
    root.innerHTML = html;
    if (location.hash) {
      var target = document.getElementById(location.hash.slice(1));
      if (target) target.scrollIntoView();
    }
  }

  if (!H) return;
  if (document.getElementById("groups")) renderIndex();
  if (document.getElementById("boss")) renderBoss();
})();
