const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');
const dir = __dirname + '/';
const out = path.join(__dirname, '..', '..', 'store') + '/';
const [car, badge] = JSON.parse(fs.readFileSync(dir + 'final.json')).final;
const art = (size, vb) => `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="${vb}">
  <path d="${car}" fill="#fff" fill-rule="evenodd"/><path d="${badge}" fill="#fff" fill-rule="evenodd"/></svg>`;
const font = `'DejaVu Sans', 'Liberation Sans', sans-serif`;
function banner(title, tagline, chips) {
  return `<body style="margin:0"><div style="width:1024px;height:500px;box-sizing:border-box;display:flex;align-items:center;gap:40px;padding:0 72px;
    background:linear-gradient(135deg,#1976D2 0%,#1565C0 45%,#0D47A1 100%);font-family:${font};color:#fff">
    <div style="flex:none;width:300px;height:300px;border-radius:72px;background:rgba(255,255,255,0.10);display:flex;align-items:center;justify-content:center">
      ${art(300, '18 18 72 72')}</div>
    <div style="display:flex;flex-direction:column;gap:18px">
      <div style="font-size:84px;font-weight:bold;letter-spacing:-1px;line-height:1">${title}</div>
      <div style="font-size:34px;line-height:1.25;opacity:.95">${tagline}</div>
      <div style="display:flex;gap:12px;flex-wrap:wrap;margin-top:8px">${chips.map(c => `<span style="font-size:22px;padding:8px 18px;border-radius:999px;background:rgba(255,255,255,.16)">${c}</span>`).join('')}</div>
    </div></div></body>`;
}
(async () => {
  const b = await chromium.launch();
  // Play Market belgisi: 512x512, to'liq kvadrat (burchaklarni Play o'zi yumaloqlaydi)
  let p = await b.newPage({ viewport: { width: 512, height: 512 }, deviceScaleFactor: 1 });
  await p.setContent(`<body style="margin:0"><div style="width:512px;height:512px;background:#1565C0">${art(512, '13 13 82 82')}</div></body>`);
  await p.screenshot({ path: out + 'play-icon-512.png', clip: { x: 0, y: 0, width: 512, height: 512 } });
  await p.close();
  const texts = {
    uz: ['AvtoDiag', 'Avtomobil diagnostikasi<br>va xizmat daftari', ['OBD-II', 'Eslatmalar', 'Xarajatlar']],
    ru: ['AvtoDiag', 'Диагностика автомобиля<br>и сервисная книжка', ['OBD-II', 'Напоминания', 'Расходы']],
  };
  for (const [lang, [t, tag, chips]] of Object.entries(texts)) {
    p = await b.newPage({ viewport: { width: 1024, height: 500 }, deviceScaleFactor: 1 });
    await p.setContent(banner(t, tag, chips));
    await p.screenshot({ path: out + `feature-graphic-${lang}.png`, clip: { x: 0, y: 0, width: 1024, height: 500 } });
    await p.close();
  }
  await b.close();
})();
