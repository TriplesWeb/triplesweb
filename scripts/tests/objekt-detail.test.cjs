const {test} = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');
const path = require('node:path');
const code = fs.readFileSync(path.resolve(__dirname, '../../src/main/resources/static/js/objekt-detail.js'), 'utf8');

function setup(fetch) {
  const button = {disabled: false, attrs: {}, setAttribute(k, v) { this.attrs[k] = v; }};
  const input = {value: 'true'};
  const status = {};
  const form = {action: '/favorite', elements: {namedItem: () => input},
    querySelector: s => s === 'button' ? button : status,
    addEventListener: (type, fn) => { form.submit = fn; }};
  vm.runInNewContext(code, {document: {querySelector: s => s === '[data-objekt-favorite]' ? form : null}, fetch, URLSearchParams,
    window: {SiteFeedback:{confirm:async()=>true, beginBusy:()=>()=>{}}, AboutAdminAuth:{applyAuthHeaders:headers=>({...headers,'X-XSRF-TOKEN':'test-csrf'})}},
    FormData: function(){ return [['favorite',input.value],['_csrf','test-form-token']]; }
  });
  return {form, button, input, status, submit: () => form.submit({preventDefault() {}})};
}

test('duplicate submits send one desired state, then allow explicit removal', async () => {
  let finish, calls = [];
  const ui = setup((url, options) => {
    calls.push(options);
    return new Promise(resolve => { finish = resolve; });
  });
  const pending = ui.submit();
  await ui.submit();
  assert.equal(calls.length, 1);
  assert.equal(calls[0].method, 'PUT');
  assert.equal(calls[0].body.get('favorite'), 'true');
  assert.equal(calls[0].body.get('_csrf'),'test-form-token');
  assert.equal(calls[0].headers['X-XSRF-TOKEN'],'test-csrf');
  finish({ok: true, json: async () => ({favorite: true})});
  await pending;
  assert.equal(ui.input.value, 'false');
  assert.equal(ui.button.attrs['aria-pressed'], 'true');
  const remove = ui.submit();
  await new Promise(setImmediate);
  assert.equal(calls[1].body.get('favorite'), 'false');
  finish({ok: true, json: async () => ({favorite: false})});
  await remove;
  assert.equal(ui.input.value, 'true');
  assert.equal(ui.button.attrs['aria-pressed'], 'false');
  assert.equal(ui.button.disabled, false);
});

test('failed save keeps desired state for a safe retry and restores button', async () => {
  const ui = setup(async () => ({ok: false}));
  await ui.submit();
  assert.equal(ui.input.value, 'true');
  assert.equal(ui.button.disabled, false);
  assert.match(ui.status.textContent, /다시/);
});

test('owner lookup renders serial, nickname and internal profile link without verification identifiers', async () => {
  const result = {children: [], replaceChildren() { this.children = []; }, append(node) { this.children.push(node); }};
  const button = {disabled: false};
  const form = {action: '/owner', reportValidity: () => true, elements: {namedItem: () => ({value: '3'})},
    querySelector: () => button, setAttribute() {}, removeAttribute() {}, addEventListener(type, fn) { this.submit = fn; }};
  vm.runInNewContext(code, {document: {
    querySelector: s => s === '[data-objekt-owner]' ? form : s === '[data-owner-result]' ? result : null,
    createElement: tag => ({tag})
  }, URLSearchParams, fetch: async () => ({ok: true, json: async () => ({status: 'found', serial: 3,
    nickname: 'TVTwe', profileUrl: '/cosmo/profiles/TVTwe', address: '0xprivate', tokenId: '30569938', verifiedAt: 'time', explorerUrl: 'https://abscan.org/token/private'})})});
  await form.submit({preventDefault() {}});
  assert.deepEqual(result.children.map(p => p.textContent), ['#3 · TVTwe', 'TVTwe 님의 오브젝트 보기 →']);
  assert.equal(result.children[1].href, '/cosmo/profiles/TVTwe');
  assert.equal(button.disabled, false);
});
