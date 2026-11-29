(function () {
  'use strict';
  var $ = function (id) { return document.getElementById(id); };
  var editors = { entity: $('entity'), usage: $('usage') };
  var marks = { entity: [], usage: [] };
  var generated = [];
  var current = 0;
  var timer = null;
  var seq = 0;

  function esc(s) { return String(s == null ? '' : s).replace(/[&<>"]/g, function (c) { return ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c]; }); }

  function paint(name) {
    $(name + '-hl').innerHTML = VtpHighlight.render(editors[name].value, marks[name]);
    sync(name);
  }

  function sync(name) {
    var hl = $(name + '-hl');
    hl.scrollTop = editors[name].scrollTop;
    hl.scrollLeft = editors[name].scrollLeft;
  }

  function status(kind, text) {
    $('dot').className = 'dot ' + kind;
    $('status').textContent = text;
  }

  function schedule() {
    clearTimeout(timer);
    timer = setTimeout(compile, 650);
  }

  function compile() {
    var id = ++seq;
    status('busy', 'analyse…');
    fetch('/api/playground/compile', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        entity: editors.entity.value,
        usage: editors.usage.value,
        blacklist: $('blacklist').value,
        mergeNulls: $('mergeNulls').checked
      })
    }).then(function (r) {
      return r.json().then(function (body) { return { ok: r.ok, body: body }; });
    }).then(function (res) {
      if (id !== seq) return;
      if (!res.ok) {
        status('ko', res.body.detail || 'erreur');
        return;
      }
      show(res.body);
    }).catch(function () {
      if (id === seq) status('ko', 'serveur injoignable');
    });
  }

  function show(r) {
    var errors = r.diagnostics.filter(function (d) { return d.kind === 'ERROR'; }).length;
    status(errors ? 'ko' : 'ok', (errors ? errors + ' erreur(s)' : 'OK') + ' · ' + r.generated.length + ' record(s) · ' + r.durationMs + ' ms');
    marks.entity = []; marks.usage = [];
    r.diagnostics.forEach(function (d) {
      if (d.file && d.start >= 0) {
        marks[d.file].push({ start: d.start, end: Math.max(d.end, d.start + 1), kind: d.kind === 'ERROR' ? 'error' : 'warning' });
      }
    });
    paint('entity'); paint('usage');

    var list = r.diagnostics.map(function (d, i) {
      return '<li data-i="' + i + '"><span class="badge ' + esc(d.kind) + '">' + esc(d.kind) + '</span><span>' + esc(d.message) +
        (d.file ? '<br><span class="where">' + esc(d.file) + ':' + d.line + ':' + d.column + '</span>' : '') + '</span></li>';
    }).join('');
    $('diags').innerHTML = list || '<li><span class="badge OK">OK</span><span>Aucun problème : toutes les projections sont valides.</span></li>';
    Array.prototype.forEach.call($('diags').querySelectorAll('li[data-i]'), function (li) {
      li.addEventListener('click', function () {
        var d = r.diagnostics[+li.getAttribute('data-i')];
        if (!d.file || d.start < 0) return;
        var ed = editors[d.file];
        ed.focus();
        ed.setSelectionRange(d.start, Math.max(d.end, d.start + 1));
      });
    });

    $('registry').innerHTML = r.registry.map(function (e) {
      return '<li><code>' + esc(e.name) + '</code> ' + (e.alias ? '<span class="pill amber">alias</span>' : '') +
        '<small>' + esc(e.entity) + ' · ' + esc(e.properties.join(', ')) + '</small></li>';
    }).join('') || '<li class="hint">Aucune projection générée.</li>';

    generated = r.generated;
    if (current >= generated.length) current = 0;
    tabs();
  }

  function tabs() {
    $('tabs').innerHTML = generated.map(function (g, i) {
      return '<button type="button" class="' + (i === current ? 'active' : '') + '" data-i="' + i + '">' + esc(g.name) + '.java</button>';
    }).join('');
    Array.prototype.forEach.call($('tabs').querySelectorAll('button'), function (b) {
      b.addEventListener('click', function () { current = +b.getAttribute('data-i'); tabs(); });
    });
    $('generated').innerHTML = generated.length
      ? VtpHighlight.render(generated[current].source, [])
      : '<span class="empty">Aucun record généré : corrigez les erreurs ou utilisez un nom DTO[Entité][Champs].</span>';
  }

  function loadPreset(p) {
    editors.entity.value = p.entity;
    editors.usage.value = p.usage;
    $('preset-desc').textContent = p.description;
    marks.entity = []; marks.usage = [];
    paint('entity'); paint('usage');
    current = 0;
    compile();
  }

  ['entity', 'usage'].forEach(function (name) {
    editors[name].addEventListener('input', function () { paint(name); schedule(); });
    editors[name].addEventListener('scroll', function () { sync(name); });
    editors[name].addEventListener('keydown', function (e) {
      if (e.key === 'Tab') {
        e.preventDefault();
        var t = e.target, s = t.selectionStart;
        t.setRangeText('    ', s, t.selectionEnd, 'end');
        paint(name); schedule();
      }
    });
  });
  $('blacklist').addEventListener('input', schedule);
  $('mergeNulls').addEventListener('change', compile);
  $('run').addEventListener('click', compile);

  fetch('/api/playground/presets').then(function (r) { return r.json(); }).then(function (presets) {
    $('preset').innerHTML = presets.map(function (p, i) { return '<option value="' + i + '">' + esc(p.title) + '</option>'; }).join('');
    $('preset').addEventListener('change', function () { loadPreset(presets[+this.value]); });
    var wanted = new URLSearchParams(location.search).get('preset');
    var index = Math.max(0, presets.findIndex(function (p) { return p.id === wanted; }));
    $('preset').value = String(index);
    loadPreset(presets[index]);
  }).catch(function () { status('ko', 'presets indisponibles'); });
})();
