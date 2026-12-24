/**
 * Ciferník 24 — lightbox pro snímky z hodinek Galaxy Watch6 Classic (480 × 480)
 * a přepínač náhledu v úvodní sekci.
 */
(function () {
  'use strict';

  // Přepínač náhledů v úvodní sekci (Hero)
  const heroImg = document.getElementById('hero-watch-img');
  const heroLink = document.getElementById('hero-watch-link');
  const heroCap = document.getElementById('hero-caption');
  const heroSwatches = document.querySelectorAll('.hero-swatch');

  heroSwatches.forEach((btn) => {
    btn.addEventListener('click', () => {
      heroSwatches.forEach((b) => {
        b.classList.remove('active');
        b.setAttribute('aria-selected', 'false');
      });
      btn.classList.add('active');
      btn.setAttribute('aria-selected', 'true');
      const imgSrc = btn.dataset.img;
      const capText = btn.dataset.caption;
      const lbIdx = btn.dataset.lb;
      if (heroImg) {
        heroImg.src = imgSrc;
        heroImg.alt = capText;
      }
      if (heroLink) {
        heroLink.href = imgSrc;
        heroLink.setAttribute('data-lightbox', lbIdx);
      }
      if (heroCap) heroCap.textContent = capText;
    });
  });

  // Lightbox
  const lb = document.getElementById('lightbox');
  if (!lb) return;
  const img = lb.querySelector('img');
  const cap = lb.querySelector('.lb-caption');
  const items = [];

  document.querySelectorAll('a[data-lightbox]').forEach((a) => {
    const idx = parseInt(a.getAttribute('data-lightbox'), 10);
    if (Number.isNaN(idx)) return;
    const fig = a.closest('figure');
    const fc = fig ? fig.querySelector('figcaption') : null;
    if (!items[idx] || (fc && !items[idx].fromFig)) {
      const caption = fc ? fc.textContent : (a.querySelector('img') || {}).alt;
      items[idx] = {
        src: a.getAttribute('href'),
        caption: (caption || '').trim(),
        fromFig: !!fc,
      };
    }
    a.addEventListener('click', (e) => {
      e.preventDefault();
      const liveIdx = parseInt(a.getAttribute('data-lightbox'), 10) || 0;
      show(liveIdx);
    });
  });

  let current = 0;

  function show(i) {
    if (!items.length) return;
    current = ((i % items.length) + items.length) % items.length;
    const item = items[current];
    if (!item) return;
    img.src = item.src;
    img.alt = item.caption;
    cap.textContent = item.caption;
    lb.hidden = false;
    lb.classList.add('open');
    document.body.style.overflow = 'hidden';
  }

  function close() {
    lb.classList.remove('open');
    lb.hidden = true;
    document.body.style.overflow = '';
  }

  lb.addEventListener('click', (e) => {
    if (e.target.closest('.lb-next')) { show(current + 1); return; }
    if (e.target.closest('.lb-prev')) { show(current - 1); return; }
    if (e.target.closest('.lb-close')) { close(); return; }
    if (!e.target.closest('img')) close();
  });

  window.addEventListener('keydown', (e) => {
    if (lb.hidden) return;
    if (e.key === 'Escape') close();
    else if (e.key === 'ArrowRight') show(current + 1);
    else if (e.key === 'ArrowLeft') show(current - 1);
  });
})();
