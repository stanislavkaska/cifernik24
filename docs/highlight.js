/**
 * Ciferník 24 — barevná syntaxe bloků kódu (PowerShell / ADB / Gradle) bez knihoven.
 */
(function () {
  'use strict';
  const RULES = {
    ps: [
      ['com', /#[^\n]*/],
      ['str', /"[^"\n]*"|'[^'\n]*'/],
      ['par', /(?<=\s)--?[A-Za-z][\w-]*/],
      ['cmd', /(?<=^[ \t]*)(?:\.\\)?[\w.\\-]+/],
      ['num', /\b\d+(?:\.\d+)*\b/],
      ['pun', /`$/],
    ],
  };
  const esc = (s) => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');

  function highlight(text, rules) {
    const re = new RegExp(rules.map(([, r]) => '(' + r.source + ')').join('|'), 'gm');
    let out = '';
    let last = 0;
    let m;
    while ((m = re.exec(text)) !== null) {
      if (!m[0]) { re.lastIndex++; continue; }
      const k = m.slice(1).findIndex((g) => g !== undefined);
      out += esc(text.slice(last, m.index)) + '<span class="tok-' + rules[k][0] + '">' + esc(m[0]) + '</span>';
      last = m.index + m[0].length;
    }
    return out + esc(text.slice(last));
  }

  document.querySelectorAll('pre code[data-lang]').forEach((code) => {
    const rules = RULES[code.dataset.lang];
    if (rules) code.innerHTML = highlight(code.textContent, rules);
  });
})();
