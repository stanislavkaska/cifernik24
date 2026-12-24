/**
 * Ciferník 24 — interaktivní živý simulátor ciferníku (WFF v2, 450 × 450 px)
 * Věrná reprodukce rozvržení z watchface.xml a 24h grafu z WeatherGraphRenderer.kt.
 */
(function () {
  'use strict';

  const canvas = document.getElementById('sim-canvas');
  if (!canvas) return;
  const ctx = canvas.getContext('2d');

  // Vnitřní logické rozlišení 450 × 450 (jako watchface.xml), vykreslené ve 2× rozlišení pro ostrost
  const SIZE = 450;
  const SCALE = 2;
  canvas.width = SIZE * SCALE;
  canvas.height = SIZE * SCALE;

  // Offscreen plátno pro 24h graf (534 × 288, bílá + alfa, přebarvená tintColor stejně jako WFF v2)
  const GW = 534;
  const GH = 288;
  const graphCanvas = document.createElement('canvas');
  graphCanvas.width = GW;
  graphCanvas.height = GH;
  const gctx = graphCanvas.getContext('2d');

  const THEMES = {
    mono:  { name: 'Čistě bílá (monochrom)', color: '#ffffff' },
    green: { name: 'Zelená',                 color: '#22c55e' },
    cyan:  { name: 'Modrá',                  color: '#38bdf8' },
    rose:  { name: 'Malinová',               color: '#f43f5e' },
    amber: { name: 'Zlatá',                  color: '#f59e0b' },
  };

  const DAYS_FULL = ['neděle', 'pondělí', 'úterý', 'středa', 'čtvrtek', 'pátek', 'sobota'];
  const DAYS_SHORT = ['ne', 'po', 'út', 'st', 'čt', 'pá', 'so'];

  const SCENARIOS = {
    dry: {
      rimWeather: '☁2°  🌡0°  →☁6°',
      sun: '☼↑07:54  ↓16:08',
      summary: 'Bez srážek',
      temps: [2, 1.8, 1.5, 1.2, 0.5, 0, 1.5, 5, 4.8, 3.8, 3.6, 2.8, 3.1],
      rain:  [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
      snow:  [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
    },
    rain: {
      rimWeather: '🌧14°  🌡13°  →⛅18°',
      sun: '☼↑06:18  ↓19:42',
      summary: 'Déšť 4,6 mm (80 %)',
      temps: [14, 13, 12, 11, 11, 12, 14, 15, 16, 16, 15, 14, 13],
      rain:  [0.2, 0.9, 1.6, 1.2, 0.5, 0.2, 0, 0, 0, 0, 0.4, 0.8, 0],
      snow:  [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
    },
    snow: {
      rimWeather: '❄-1°  🌡-4°  →❄0°',
      sun: '☼↑07:55  ↓16:04',
      summary: 'Sníh 5,8 cm (85 %)',
      temps: [1, 0, -1, -2, -3, -4, -4, -3, -2, -1, 0, -1, -2],
      rain:  [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
      snow:  [0, 0.4, 1.1, 1.7, 1.4, 0.8, 0.4, 0, 0, 0, 0, 0.3, 0],
    },
    mixed: {
      rimWeather: '🌨2°  🌡-1°  →❄1°',
      sun: '☼↑07:52  ↓16:09',
      summary: 'Sníh 4,5cm · Déšť 1,8mm',
      temps: [2, 1, 0, -1, -2, -3, -4, -4, -3, -1, 1, 3, 2],
      rain:  [0.6, 1.2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
      snow:  [0, 0.2, 0.9, 1.4, 1.1, 0.6, 0.3, 0, 0, 0, 0, 0, 0],
    },
  };

  const state = {
    theme: 'mono',
    dateFormat: 'full_year',
    showSeconds: true,
    aod: false,
    systemIcons: false,
    scenario: 'dry',
    battery: 42,
    steps: 12790,
    hr: 86,
  };

  const deg2rad = (deg) => ((deg - 90) * Math.PI) / 180;
  const pad2 = (n) => String(n).padStart(2, '0');
  const fmtSteps = (n) => String(n).replace(/\B(?=(\d{3})+(?!\d))/g, ' ');

  function drawCircularText(text, radius, centerDeg, clockwise, font, color) {
    ctx.save();
    ctx.font = font;
    ctx.fillStyle = color;
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';

    const chars = Array.from(text);
    const widths = chars.map((ch) => ctx.measureText(ch).width);
    const totalW = widths.reduce((a, b) => a + b, 0);
    const totalDeg = (totalW / radius) * (180 / Math.PI);

    let cursorDeg = clockwise
      ? centerDeg - totalDeg / 2
      : centerDeg + totalDeg / 2;

    for (let i = 0; i < chars.length; i++) {
      const chDeg = (widths[i] / radius) * (180 / Math.PI);
      const midDeg = clockwise ? cursorDeg + chDeg / 2 : cursorDeg - chDeg / 2;
      const rad = deg2rad(midDeg);
      const x = 225 + Math.cos(rad) * radius;
      const y = 225 + Math.sin(rad) * radius;

      ctx.save();
      ctx.translate(x, y);
      ctx.rotate(((clockwise ? midDeg : midDeg - 180) * Math.PI) / 180);
      ctx.fillText(chars[i], 0, 0);
      ctx.restore();

      cursorDeg = clockwise ? cursorDeg + chDeg : cursorDeg - chDeg;
    }
    ctx.restore();
  }

  function drawFootstepsIcon(x, y, angleDeg, color) {
    ctx.save();
    ctx.translate(x, y);
    ctx.rotate((angleDeg * Math.PI) / 180);
    ctx.fillStyle = color;
    // Levá stopa
    ctx.beginPath();
    ctx.ellipse(-4.2, -3.5, 2.7, 4.4, -0.18, 0, Math.PI * 2);
    ctx.fill();
    ctx.beginPath();
    ctx.arc(-4.7, 3.2, 2.0, 0, Math.PI * 2);
    ctx.fill();
    // Pravá stopa
    ctx.beginPath();
    ctx.ellipse(4.0, 1.8, 2.7, 4.4, 0.14, 0, Math.PI * 2);
    ctx.fill();
    ctx.beginPath();
    ctx.arc(3.5, 8.4, 2.0, 0, Math.PI * 2);
    ctx.fill();
    ctx.restore();
  }

  function drawBatteryIcon(x, y, angleDeg, color) {
    ctx.save();
    ctx.translate(x, y);
    ctx.rotate((angleDeg * Math.PI) / 180);
    ctx.fillStyle = color;
    // Čepička
    ctx.fillRect(-3.2, -10.5, 6.4, 2.4);
    // Tělo
    ctx.beginPath();
    ctx.roundRect(-5.8, -8.2, 11.6, 18.6, 2.2);
    ctx.fill();
    ctx.restore();
  }

  function drawHeartIcon(cx, cy, size, color) {
    ctx.save();
    ctx.translate(cx, cy);
    const s = size / 24;
    ctx.scale(s, s);
    ctx.fillStyle = color;
    ctx.beginPath();
    ctx.moveTo(0, 8.5);
    ctx.bezierCurveTo(-11, 1.2, -12, -8.2, -5.8, -9.8);
    ctx.bezierCurveTo(-2.4, -10.7, 0, -8.1, 0, -6.2);
    ctx.bezierCurveTo(0, -8.1, 2.4, -10.7, 5.8, -9.8);
    ctx.bezierCurveTo(12, -8.2, 11, 1.2, 0, 8.5);
    ctx.closePath();
    ctx.fill();
    ctx.restore();
  }

  function renderWeatherGraph(now, tintColor) {
    const sc = SCENARIOS[state.scenario];
    const temps = sc.temps;
    const n = temps.length;

    gctx.clearRect(0, 0, GW, GH);

    const x1L = 32;
    const x1R = 502;
    const tTopY = 52;
    const tBotY = 142;

    const minT = Math.min(...temps);
    const maxT = Math.max(...temps);
    const span = Math.max(maxT - minT, 5);
    const maxPrecip = Math.max(2.5, ...sc.rain, ...sc.snow);

    const xs = temps.map((_, i) => x1L + (i / (n - 1)) * (x1R - x1L));
    const ys = temps.map((t) => tBotY - ((t - minT) / span) * (tBotY - tTopY));

    const startHour = now.getHours();
    const hours = temps.map((_, i) => (startHour + i * 2) % 24);

    // Půlnoční svislá tečkovaná čára
    let midnightFrac = null;
    for (let i = 1; i < n; i++) {
      if (hours[i] < hours[i - 1]) {
        const toMid = 24 - hours[i - 1];
        midnightFrac = (i - 1 + toMid / 2) / (n - 1);
        break;
      }
      if (hours[i] === 0) {
        midnightFrac = i / (n - 1);
        break;
      }
    }
    if (midnightFrac !== null) {
      const midX = x1L + Math.min(0.95, Math.max(0.05, midnightFrac)) * (x1R - x1L);
      gctx.save();
      gctx.strokeStyle = 'rgba(255,255,255,0.26)';
      gctx.lineWidth = 2;
      gctx.setLineDash([4, 5]);
      gctx.beginPath();
      gctx.moveTo(midX, 26);
      gctx.lineTo(midX, 218);
      gctx.stroke();
      gctx.restore();
    }

    // Čára mrazu 0 °C
    if (minT <= 0 && maxT >= 0) {
      const y0 = tBotY - ((0 - minT) / span) * (tBotY - tTopY);
      gctx.save();
      gctx.strokeStyle = 'rgba(255,255,255,0.57)';
      gctx.lineWidth = 2.2;
      gctx.setLineDash([7, 5]);
      gctx.beginPath();
      gctx.moveTo(x1L - 8, y0);
      gctx.lineTo(x1R + 8, y0);
      gctx.stroke();
      gctx.restore();
    }

    // Výplň pod křivkou teploty
    gctx.save();
    gctx.beginPath();
    gctx.moveTo(xs[0], ys[0]);
    for (let i = 0; i < n - 1; i++) {
      const mx = (xs[i] + xs[i + 1]) / 2;
      gctx.bezierCurveTo(mx, ys[i], mx, ys[i + 1], xs[i + 1], ys[i + 1]);
    }
    gctx.lineTo(xs[n - 1], tBotY + 14);
    gctx.lineTo(xs[0], tBotY + 14);
    gctx.closePath();
    const grad = gctx.createLinearGradient(0, tTopY, 0, tBotY + 14);
    grad.addColorStop(0, 'rgba(255,255,255,0.34)');
    grad.addColorStop(1, 'rgba(255,255,255,0)');
    gctx.fillStyle = grad;
    gctx.fill();
    gctx.restore();

    // Křivka teploty
    gctx.save();
    gctx.lineWidth = 7.5;
    gctx.lineCap = 'round';
    gctx.lineJoin = 'round';
    for (let i = 0; i < n - 1; i++) {
      const avgT = (temps[i] + temps[i + 1]) / 2;
      gctx.strokeStyle = avgT <= 0 ? 'rgba(255,255,255,0.78)' : '#ffffff';
      gctx.beginPath();
      gctx.moveTo(xs[i], ys[i]);
      const mx = (xs[i] + xs[i + 1]) / 2;
      gctx.bezierCurveTo(mx, ys[i], mx, ys[i + 1], xs[i + 1], ys[i + 1]);
      gctx.stroke();
    }
    gctx.restore();

    // Klíčové body: Teď (0), Min, Max
    let minIdx = 0;
    let maxIdx = 0;
    for (let i = 1; i < n; i++) {
      if (temps[i] < temps[minIdx]) minIdx = i;
      if (temps[i] >= temps[maxIdx]) maxIdx = i;
    }
    const keySet = Array.from(new Set([0, minIdx, maxIdx])).sort((a, b) => a - b);

    let lastLabelX = -999;
    for (const idx of keySet) {
      const px = xs[idx];
      const py = ys[idx];
      const r = idx === 0 ? 8.8 : 7.6;

      // Vymazání okolí tečky (stejné jako PorterDuff.Mode.CLEAR v Kotlinu)
      gctx.save();
      gctx.globalCompositeOperation = 'destination-out';
      gctx.beginPath();
      gctx.arc(px, py, r + 3.2, 0, Math.PI * 2);
      gctx.fill();
      gctx.restore();

      gctx.fillStyle = '#ffffff';
      gctx.beginPath();
      gctx.arc(px, py, r, 0, Math.PI * 2);
      gctx.fill();

      if (idx !== 0 && Math.abs(px - lastLabelX) < 74) continue;
      lastLabelX = px;

      const txt = `${Math.round(temps[idx])}°C`;
      const align = idx === 0 ? 'left' : idx === n - 1 ? 'right' : 'center';
      const offsetY = idx === minIdx && idx !== 0 ? 23 : 18;
      const ty = Math.max(30, py - offsetY);

      gctx.font = '700 30px "DM Sans", sans-serif';
      gctx.textAlign = align;
      gctx.textBaseline = 'alphabetic';

      gctx.save();
      gctx.globalCompositeOperation = 'destination-out';
      gctx.lineWidth = 7;
      gctx.lineJoin = 'round';
      gctx.strokeText(txt, px, ty);
      gctx.restore();

      gctx.fillStyle = '#ffffff';
      gctx.fillText(txt, px, ty);
    }

    // Sloupce srážek (déšť / šrafovaný sníh)
    const x2L = 94;
    const x2R = 440;
    const barBaseY = 216;
    const maxBarH = 52;
    const barW = 20;

    gctx.strokeStyle = 'rgba(255,255,255,0.26)';
    gctx.lineWidth = 2;
    gctx.beginPath();
    gctx.moveTo(x2L - 10, barBaseY);
    gctx.lineTo(x2R + 10, barBaseY);
    gctx.stroke();

    for (let i = 0; i < n; i++) {
      const bx = x2L + (i / (n - 1)) * (x2R - x2L);
      const rainV = sc.rain[i];
      const snowV = sc.snow[i];
      const isSnow = snowV > 0.05 && snowV >= rainV;
      const v = isSnow ? snowV : rainV;
      if (v > 0.05) {
        const h = Math.min(maxBarH, Math.max(11, (v / maxPrecip) * maxBarH));
        const rx = bx - barW / 2;
        const ry = barBaseY - h;

        gctx.save();
        gctx.beginPath();
        gctx.roundRect(rx, ry, barW, h, 4.5);
        if (isSnow) {
          gctx.fillStyle = 'rgba(255,255,255,0.22)';
          gctx.fill();
          gctx.clip();
          gctx.strokeStyle = 'rgba(255,255,255,0.85)';
          gctx.lineWidth = 2.4;
          for (let d = -h; d < barW + h; d += 8) {
            gctx.beginPath();
            gctx.moveTo(rx + d, barBaseY);
            gctx.lineTo(rx + d + h, ry);
            gctx.stroke();
          }
          gctx.restore();
          gctx.save();
          gctx.beginPath();
          gctx.roundRect(rx, ry, barW, h, 4.5);
          gctx.strokeStyle = '#ffffff';
          gctx.lineWidth = 2;
          gctx.stroke();
        } else {
          gctx.fillStyle = 'rgba(255,255,255,0.45)';
          gctx.fill();
          gctx.strokeStyle = 'rgba(255,255,255,0.9)';
          gctx.lineWidth = 1.8;
          gctx.stroke();
        }
        gctx.restore();
      } else {
        gctx.fillStyle = 'rgba(255,255,255,0.3)';
        gctx.beginPath();
        gctx.arc(bx, barBaseY - 5, 2.5, 0, Math.PI * 2);
        gctx.fill();
      }
    }

    // Osa hodin
    const x3L = 122;
    const x3R = 412;
    gctx.textAlign = 'center';
    gctx.textBaseline = 'alphabetic';
    for (const idx of [0, 3, 6, 9, 12]) {
      const tx = x3L + (idx / (n - 1)) * (x3R - x3L);
      gctx.fillStyle = idx === 0 ? '#ffffff' : 'rgba(255,255,255,0.65)';
      gctx.font = `${idx === 0 ? 700 : 400} 25px "DM Sans", sans-serif`;
      gctx.fillText(`${hours[idx]}h`, tx, 246);
    }

    // Spodní souhrn srážek
    gctx.font = `700 ${sc.summary.length > 20 ? 18.5 : 22}px "DM Sans", sans-serif`;
    gctx.fillStyle = 'rgba(255,255,255,0.88)';
    gctx.fillText(sc.summary, GW / 2, 275);

    // Přebarvení celého grafu barvou motivu (přesná obdoba WFF tintColor)
    if (tintColor !== '#ffffff') {
      gctx.save();
      gctx.globalCompositeOperation = 'source-in';
      gctx.fillStyle = tintColor;
      gctx.fillRect(0, 0, GW, GH);
      gctx.restore();
    }
  }

  function drawSystemIcons() {
    // 12. hodina — Samsung Nerušit (DND)
    ctx.save();
    ctx.beginPath();
    ctx.arc(225, 26, 17, 0, Math.PI * 2);
    ctx.fillStyle = '#090b0f';
    ctx.fill();
    ctx.lineWidth = 2;
    ctx.strokeStyle = '#6b7280';
    ctx.stroke();
    ctx.fillStyle = '#ffffff';
    ctx.beginPath();
    ctx.roundRect(216, 23.5, 18, 5, 2.5);
    ctx.fill();
    ctx.restore();

    // 6. hodina — Aktivní přehrávač hudby
    ctx.save();
    ctx.beginPath();
    ctx.arc(225, 424, 17, 0, Math.PI * 2);
    ctx.fillStyle = '#ffffff';
    ctx.fill();
    ctx.beginPath();
    ctx.arc(225, 424, 13.5, 0, Math.PI * 2);
    ctx.fillStyle = '#f43f5e';
    ctx.fill();
    ctx.strokeStyle = '#ffffff';
    ctx.lineWidth = 1.6;
    ctx.beginPath();
    ctx.arc(225, 424, 8.2, 0, Math.PI * 2);
    ctx.stroke();
    ctx.fillStyle = '#ffffff';
    ctx.beginPath();
    ctx.moveTo(222.5, 419.8);
    ctx.lineTo(229.5, 424);
    ctx.lineTo(222.5, 428.2);
    ctx.closePath();
    ctx.fill();
    ctx.restore();
  }

  function draw() {
    const now = new Date();
    const themeColor = THEMES[state.theme].color;

    ctx.save();
    ctx.scale(SCALE, SCALE);

    // Kruhový ořez + čistě černé AMOLED pozadí
    ctx.clearRect(0, 0, SIZE, SIZE);
    ctx.beginPath();
    ctx.arc(225, 225, 225, 0, Math.PI * 2);
    ctx.clip();
    ctx.fillStyle = '#000000';
    ctx.fillRect(0, 0, SIZE, SIZE);

    const dow = now.getDay();
    const day = now.getDate();
    const month = now.getMonth() + 1;
    const year = now.getFullYear();
    const hh = pad2(now.getHours());
    const mm = pad2(now.getMinutes());
    const ss = pad2(now.getSeconds());

    if (state.aod) {
      // Centrovaný Always-On Display (stejný jako aodLayer v watchface.xml)
      ctx.textBaseline = 'middle';
      ctx.textAlign = 'center';

      const dateStr = `${DAYS_FULL[dow]} `;
      const dmStr = `${day}. ${month}.`;
      const yrStr = ` ${year}`;
      ctx.font = '400 21px "DM Sans", sans-serif';
      const w1 = ctx.measureText(dateStr).width;
      const w3 = ctx.measureText(yrStr).width;
      ctx.font = '400 27px "DM Sans", sans-serif';
      const w2 = ctx.measureText(dmStr).width;
      const total = w1 + w2 + w3;
      let x = 225 - total / 2;

      ctx.textAlign = 'left';
      ctx.font = '400 21px "DM Sans", sans-serif';
      ctx.fillStyle = '#71717a';
      ctx.fillText(dateStr, x, 150);
      x += w1;

      ctx.font = '400 27px "DM Sans", sans-serif';
      ctx.fillStyle = '#a1a1aa';
      ctx.fillText(dmStr, x, 150);
      x += w2;

      ctx.font = '400 21px "DM Sans", sans-serif';
      ctx.fillStyle = '#71717a';
      ctx.fillText(yrStr, x, 150);

      ctx.textAlign = 'center';
      ctx.font = '300 98px "DM Sans", sans-serif';
      ctx.fillStyle = '#d4d4d8';
      ctx.fillText(`${hh}:${mm}`, 225, 226);

      ctx.font = '400 22px "DM Sans", sans-serif';
      ctx.fillStyle = '#71717a';
      ctx.fillText(`${state.battery}% · ${fmtSteps(state.steps)} kroků`, 225, 304);

      if (state.systemIcons) drawSystemIcons();
      ctx.restore();
      return;
    }

    // ─── SLOT 1: Horní levý okraj (Kroky) ────────────────────────────────────
    const stepFrac = Math.min(1, Math.max(0, state.steps / 10000));
    drawFootstepsIcon(23, 182, 12, themeColor);
    drawCircularText(fmtSteps(state.steps), 206, 297, true, '700 22px "DM Sans", sans-serif', themeColor);

    ctx.lineCap = 'round';
    ctx.lineWidth = 14.5;
    ctx.strokeStyle = '#22252a';
    ctx.beginPath();
    ctx.arc(225, 225, 206, deg2rad(313), deg2rad(342), false);
    ctx.stroke();

    if (stepFrac > 0.01) {
      ctx.strokeStyle = themeColor;
      ctx.beginPath();
      ctx.arc(225, 225, 206, deg2rad(313), deg2rad(313 + 29 * stepFrac), false);
      ctx.stroke();
    }

    // ─── SLOT 2: Horní pravý okraj (Baterie — 11 dílků) ──────────────────────
    const batFrac = Math.min(1, Math.max(0, state.battery / 100));
    ctx.lineCap = 'butt';
    ctx.lineWidth = 15.5;
    ctx.strokeStyle = '#272a30';
    ctx.beginPath();
    ctx.arc(225, 225, 206, deg2rad(18), deg2rad(54), false);
    ctx.stroke();

    if (batFrac > 0.01) {
      ctx.strokeStyle = themeColor;
      ctx.beginPath();
      ctx.arc(225, 225, 206, deg2rad(54 - 36 * batFrac), deg2rad(54), false);
      ctx.stroke();
    }

    // 10 černých dělících čar → 11 dílků baterie
    ctx.strokeStyle = '#000000';
    ctx.lineWidth = 3.6;
    for (let i = 1; i <= 10; i++) {
      const a = deg2rad(18 + (36 * i) / 11);
      ctx.beginPath();
      ctx.moveTo(225 + Math.cos(a) * 195, 225 + Math.sin(a) * 195);
      ctx.lineTo(225 + Math.cos(a) * 218, 225 + Math.sin(a) * 218);
      ctx.stroke();
    }

    drawCircularText(`${state.battery} %`, 206, 65, true, '700 22px "DM Sans", sans-serif', themeColor);
    drawBatteryIcon(427, 182, -12, themeColor);

    // ─── SLOT 3: Horní střed (Tep srdce) ─────────────────────────────────────
    drawHeartIcon(204, 75, 22, themeColor);
    ctx.fillStyle = themeColor;
    ctx.font = '700 28px "DM Sans", sans-serif';
    ctx.textAlign = 'left';
    ctx.textBaseline = 'middle';
    ctx.fillText(String(state.hr), 223, 76);

    // ─── České datum (3 formáty) ─────────────────────────────────────────────
    ctx.textBaseline = 'middle';
    const dayLabel = state.dateFormat === 'short_year' ? DAYS_SHORT[dow] : DAYS_FULL[dow];
    const dmLabel = `${day}. ${month}.`;

    if (state.dateFormat === 'full_noyear') {
      ctx.font = '400 23px "DM Sans", sans-serif';
      ctx.fillStyle = themeColor;
      ctx.textAlign = 'right';
      ctx.fillText(dayLabel, 214, 114);

      ctx.font = '700 31px "DM Sans", sans-serif';
      ctx.fillStyle = '#ffffff';
      ctx.textAlign = 'left';
      ctx.fillText(dmLabel, 224, 114);
    } else {
      ctx.font = '400 22px "DM Sans", sans-serif';
      ctx.fillStyle = themeColor;
      ctx.textAlign = 'right';
      ctx.fillText(dayLabel, 166, 114);

      ctx.font = '700 30px "DM Sans", sans-serif';
      ctx.fillStyle = '#ffffff';
      ctx.textAlign = 'center';
      ctx.fillText(dmLabel, 225, 114);

      ctx.font = '400 22px "DM Sans", sans-serif';
      ctx.fillStyle = themeColor;
      ctx.textAlign = 'left';
      ctx.fillText(String(year), 284, 114);
    }

    // ─── Hlavní 24h čas + volitelné 50% sekundy ──────────────────────────────
    const drawCenteredColon = (cx, baseY, digitAscent, font, color) => {
      ctx.save();
      ctx.font = font;
      ctx.fillStyle = color;
      ctx.textAlign = 'center';
      ctx.textBaseline = 'alphabetic';
      const m = ctx.measureText(':');
      const asc = m.actualBoundingBoxAscent;
      const desc = m.actualBoundingBoxDescent || 0;
      const y = asc ? (baseY - digitAscent / 2) + (asc - desc) / 2 : baseY - digitAscent * 0.1;
      ctx.fillText(':', cx, y);
      ctx.restore();
    };

    ctx.textBaseline = 'alphabetic';
    if (state.showSeconds) {
      const bigFont = '700 96px "DM Sans", sans-serif';
      const secFont = '700 48px "DM Sans", sans-serif';
      const baseY = 208;

      ctx.font = bigFont;
      const bigAsc = ctx.measureText('0').actualBoundingBoxAscent || 69;
      const hhW = ctx.measureText(hh).width;
      const mmW = ctx.measureText(mm).width;
      const bigColonSlot = 24;

      ctx.font = secFont;
      const secAsc = ctx.measureText('0').actualBoundingBoxAscent || 34;
      const secColonGap = 3;
      const secColonSlot = 14;
      const ssSlotW = Math.max(ctx.measureText('00').width, ctx.measureText(ss).width);

      const totalW = hhW + bigColonSlot + mmW + secColonGap + secColonSlot + ssSlotW;
      const startX = 225 - totalW / 2;

      ctx.font = bigFont;
      ctx.fillStyle = '#ffffff';
      ctx.textAlign = 'left';
      ctx.fillText(hh, startX, baseY);
      drawCenteredColon(startX + hhW + bigColonSlot / 2, baseY, bigAsc, bigFont, '#ffffff');
      ctx.fillText(mm, startX + hhW + bigColonSlot, baseY);

      const secColonX = startX + hhW + bigColonSlot + mmW + secColonGap + secColonSlot / 2;
      drawCenteredColon(secColonX, baseY, secAsc, secFont, themeColor);
      ctx.font = secFont;
      ctx.fillStyle = themeColor;
      ctx.textAlign = 'left';
      ctx.fillText(ss, secColonX + secColonSlot / 2, baseY);
    } else {
      const bigFont = '700 104px "DM Sans", sans-serif';
      const baseY = 210;

      ctx.font = bigFont;
      const bigAsc = ctx.measureText('0').actualBoundingBoxAscent || 74;

      ctx.fillStyle = '#ffffff';
      ctx.textAlign = 'right';
      ctx.fillText(hh, 210, baseY);
      drawCenteredColon(225, baseY, bigAsc, bigFont, '#ffffff');
      ctx.textAlign = 'left';
      ctx.fillText(mm, 240, baseY);
    }

    // ─── SLOT 6: 24h graf počasí (534 × 288 -> 356 × 186) ────────────────────
    renderWeatherGraph(now, themeColor);
    ctx.drawImage(graphCanvas, 47, 214, 356, 186);

    // ─── SLOT 4 & 5: Spodní okraje (počasí + východ/západ Slunce) ────────────
    const sc = SCENARIOS[state.scenario];
    drawCircularText(sc.rimWeather, 206, 226, false, '700 21px "DM Sans", sans-serif', themeColor);
    drawCircularText(sc.sun, 206, 134, false, '700 21px "DM Sans", sans-serif', themeColor);

    if (state.systemIcons) drawSystemIcons();
    ctx.restore();
  }

  // Ovládací prvky simulátoru
  document.querySelectorAll('[data-sim-theme]').forEach((btn) => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('[data-sim-theme]').forEach((b) => b.classList.remove('active'));
      btn.classList.add('active');
      state.theme = btn.dataset.simTheme;
      draw();
    });
  });

  document.querySelectorAll('[data-sim-date]').forEach((btn) => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('[data-sim-date]').forEach((b) => b.classList.remove('active'));
      btn.classList.add('active');
      state.dateFormat = btn.dataset.simDate;
      draw();
    });
  });

  document.querySelectorAll('[data-sim-weather]').forEach((btn) => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('[data-sim-weather]').forEach((b) => b.classList.remove('active'));
      btn.classList.add('active');
      state.scenario = btn.dataset.simWeather;
      draw();
    });
  });

  const optSeconds = document.getElementById('opt-seconds');
  const optAod = document.getElementById('opt-aod');
  const optSys = document.getElementById('opt-sys');
  const rngBat = document.getElementById('rng-bat');
  const valBat = document.getElementById('val-bat');
  const rngSteps = document.getElementById('rng-steps');
  const valSteps = document.getElementById('val-steps');

  if (optSeconds) optSeconds.addEventListener('change', () => { state.showSeconds = optSeconds.checked; draw(); });
  if (optAod) optAod.addEventListener('change', () => { state.aod = optAod.checked; draw(); });
  if (optSys) optSys.addEventListener('change', () => { state.systemIcons = optSys.checked; draw(); });

  if (rngBat) {
    rngBat.addEventListener('input', () => {
      state.battery = parseInt(rngBat.value, 10);
      if (valBat) valBat.textContent = `${state.battery} %`;
      draw();
    });
  }
  if (rngSteps) {
    rngSteps.addEventListener('input', () => {
      state.steps = parseInt(rngSteps.value, 10);
      if (valSteps) valSteps.textContent = fmtSteps(state.steps);
      draw();
    });
  }

  // První vykreslení po načtení písma + živý tik každou sekundu
  draw();
  if (document.fonts && document.fonts.ready) {
    document.fonts.ready.then(draw);
  }
  setInterval(draw, 1000);
})();
