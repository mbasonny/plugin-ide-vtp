/* Tiny Java highlighter with diagnostic underlines (no dependency). */
(function (global) {
  'use strict';
  var KEYWORDS = new Set(('abstract boolean break byte case catch char class continue default do double else enum extends final finally ' +
    'float for if implements import instanceof int interface long new package private protected public record return short static ' +
    'super switch this throw throws try var void while null true false').split(' '));
  var RULES = [
    ['com', /\/\/[^\n]*|\/\*[\s\S]*?\*\//y],
    ['str', /"(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])*'/y],
    ['ann', /@[A-Za-z_][\w.]*/y],
    ['num', /\b\d+(?:\.\d+)?[LlDdFf]?\b/y],
    ['word', /[A-Za-z_$][\w$]*/y]
  ];

  function classes(text) {
    var cls = new Array(text.length);
    var i = 0;
    while (i < text.length) {
      var matched = false;
      for (var r = 0; r < RULES.length; r++) {
        var re = RULES[r][1];
        re.lastIndex = i;
        var m = re.exec(text);
        if (m && m[0].length) {
          var kind = RULES[r][0];
          if (kind === 'word') {
            var w = m[0];
            if (KEYWORDS.has(w)) kind = 'kw';
            else if (/^DTO[A-Z]/.test(w)) kind = 'dto';
            else if (/^[A-Z]/.test(w)) kind = 'type';
            else kind = null;
          }
          for (var k = i; k < i + m[0].length; k++) cls[k] = kind;
          i += m[0].length;
          matched = true;
          break;
        }
      }
      if (!matched) i++;
    }
    return cls;
  }

  function esc(s) {
    return s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
  }

  /** marks: [{start, end, kind: 'error'|'warning'}] (0-based offsets) */
  function render(text, marks) {
    var cls = classes(text);
    var mark = new Array(text.length);
    (marks || []).forEach(function (m) {
      if (m.start < 0 || m.end <= m.start) return;
      for (var k = m.start; k < Math.min(m.end, text.length); k++) {
        if (mark[k] !== 'error') mark[k] = m.kind;
      }
    });
    var out = '';
    var i = 0;
    while (i < text.length) {
      var c = cls[i], mk = mark[i], j = i + 1;
      while (j < text.length && cls[j] === c && mark[j] === mk && text[j] !== '\n') j++;
      if (text[i] === '\n') { out += '\n'; i++; continue; }
      var chunk = esc(text.slice(i, j));
      if (c) chunk = '<span class="tk-' + c + '">' + chunk + '</span>';
      if (mk) chunk = '<span class="diag-' + mk + '">' + chunk + '</span>';
      out += chunk;
      i = j;
    }
    return out + '\n';
  }

  global.VtpHighlight = { render: render };
})(window);
