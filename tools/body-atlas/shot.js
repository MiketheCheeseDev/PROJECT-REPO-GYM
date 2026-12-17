// Screenshot of out/preview.html (needs Playwright with Chromium).
const { chromium } = require('playwright');
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 2400, height: 1320 } });
  await p.goto('file://' + require('path').join(__dirname, 'out', 'preview.html'));
  await p.screenshot({ path: process.argv[2] || require('path').join(__dirname, 'out', 'preview.png'), fullPage: true });
  await b.close();
})();
