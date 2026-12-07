const { test } = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { resolve } = require('node:path');
const { runInNewContext } = require('node:vm');

const source = readFileSync(resolve(__dirname, '../../src/main/resources/static/js/media-nav-list.js'), 'utf8');

class Node {
  constructor(tag) {
    this.tagName = String(tag).toUpperCase();
    this.children = [];
    this.className = '';
    this.hidden = false;
    this.value = '';
    this.placeholder = '';
    this.required = false;
    this.maxLength = -1;
    this.autocomplete = '';
    this.type = '';
    this.title = '';
    this.attrs = {};
    this.listeners = {};
    this._text = '';
  }

  set textContent(value) {
    this._text = String(value);
    this.children = [];
  }

  get textContent() {
    return this._text + this.children.map((child) => child.textContent).join('');
  }

  append(...nodes) {
    nodes.forEach((node) => {
      node.parent = this;
      this.children.push(node);
    });
  }

  replaceChildren(...nodes) {
    this.children = [];
    if (nodes.length) this.append(...nodes);
  }

  setAttribute(name, value) {
    this.attrs[name] = String(value);
  }

  addEventListener(type, handler) {
    this.listeners[type] = handler;
  }

  focus() { this.focused = true; }
  select() { this.selected = true; }

  querySelectorAll(selector) {
    let current = [this];
    selector.trim().split(/\s+/).forEach((part) => {
      const next = [];
      current.forEach((node) => {
        const visit = (child) => {
          if (matches(child, part)) next.push(child);
          child.children.forEach(visit);
        };
        node.children.forEach(visit);
      });
      current = next;
    });
    return current;
  }

  querySelector(selector) {
    return this.querySelectorAll(selector)[0] || null;
  }
}

function matches(node, selector) {
  if (selector.startsWith('.')) return node.className.split(/\s+/).includes(selector.slice(1));
  return node.tagName === selector.toUpperCase();
}

function render(tabs, hooks) {
  const list = new Node('div');
  const window = {};
  runInNewContext(source, { window, document: { createElement: (tag) => new Node(tag) } });
  window.MediaNavList.render(list, tabs, hooks);
  return list;
}

const sample = [
  { key: 'mv', label: 'MV', subsections: [] },
  {
    key: 'signal',
    label: 'SIGNAL',
    subsections: [
      { key: 'gapyeong', label: '가평 HAUS' },
      { key: 'tokyo', label: '도쿄 HAUS' }
    ]
  }
];

test('tabs are cards and subsections stay inside the parent card', () => {
  const list = render(sample, {});
  const cards = list.querySelectorAll('.media-nav-card');
  assert.equal(cards.length, 2);
  assert.equal(cards[0].querySelector('.media-nav-item--tab h3').textContent, 'MV');
  assert.equal(cards[0].querySelectorAll('.media-nav-subs').length, 1);
  assert.equal(cards[1].querySelector('.media-nav-count').textContent, '2');
  const signalItems = cards[1].querySelectorAll('.media-nav-subs li');
  assert.equal(signalItems[0].textContent.replace(/\s+/g, ''), '전체이탭');
  assert.deepEqual(
    signalItems.slice(1).map((item) => item.querySelector('.media-nav-item__name').textContent),
    ['가평 HAUS', '도쿄 HAUS']
  );
  assert.equal(signalItems[1].querySelector('.media-nav-editor').hidden, true);
  assert.equal(cards[0].querySelector('.media-nav-fixed').textContent.includes('전체'), true);
  assert.equal(cards[0].querySelector('.media-nav-fixed button'), null);
});

test('rename opens an editor and delete asks before removing a tab', async () => {
  const calls = [];
  let confirmed = '';
  const list = render(sample, {
    confirm: async (message) => {
      confirmed = message;
      return false;
    },
    deleteTab: (tab) => calls.push(tab.key),
    renameTab: (tab, label) => calls.push(tab.key + ':' + label)
  });
  const card = list.querySelector('.media-nav-card');
  const edit = card.querySelector('.media-nav-item--tab').querySelectorAll('button')
    .find((button) => button.textContent === '수정');
  edit.listeners.click();
  const editor = card.querySelector('.media-nav-editor');
  assert.equal(editor.hidden, false);
  assert.equal(card.querySelector('.media-nav-item--tab h3').hidden, true);
  editor.querySelector('input').value = '뮤직비디오';
  editor.listeners.submit({ preventDefault() {} });
  assert.deepEqual(calls, ['mv:뮤직비디오']);

  const remove = card.querySelector('.media-nav-item--tab').querySelectorAll('button')
    .find((button) => button.textContent === '삭제');
  await remove.listeners.click();
  assert.match(confirmed, /탭을 지울까요/);
  assert.deepEqual(calls, ['mv:뮤직비디오']);
});

test('adding a subsection sends the typed name to that tab', () => {
  const calls = [];
  const list = render(sample, {
    addSub: (tab, label) => calls.push([tab.key, label])
  });
  const form = list.querySelectorAll('.media-nav-sub-add')[1];
  form.querySelector('input').value = '성수';
  form.listeners.submit({ preventDefault() {} });
  assert.deepEqual(calls, [['signal', '성수']]);
});
