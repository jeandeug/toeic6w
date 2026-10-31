// Loads index.html in headless Chromium with a stand-in Android bridge and writes the plan the
// page hands to the app (plan.json). Usage: node scripts/export_plan.js index.html plan.json
const { chromium } = require('playwright');
const path = require('path');
const fs = require('fs');

(async () => {
  const [src, dst] = process.argv.slice(2);
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 390, height: 860 } });
  const errs = [];
  p.on('pageerror', e => errs.push(e.message));
  await p.addInitScript(() => {
    window.__plan = null;
    window.Android = {
      load: () => '{}', save: () => {}, setPlan: s => { window.__plan = s; },
      screenMinutes: () => 90, openUsageSettings: () => {},
    };
  });
  await p.route(/^https?:/, r => r.abort());
  await p.goto('file://' + path.resolve(src));
  await p.waitForFunction(() => window.__plan !== null, null, { timeout: 5000 });
  const plan = JSON.parse(await p.evaluate(() => window.__plan));
  await b.close();
  if (errs.length) { console.error('page errors:', errs); process.exit(1); }
  if (!plan.days || plan.days.length !== 30) { console.error('bad plan'); process.exit(1); }
  fs.writeFileSync(dst, JSON.stringify(plan));
  console.log('plan.json', plan.days.length, 'days');
})();
