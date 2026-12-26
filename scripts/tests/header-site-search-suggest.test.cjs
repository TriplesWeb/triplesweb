const { test } = require('node:test');
const assert = require('node:assert/strict');
const { move } = require('../../src/main/resources/static/js/header-site-search-suggest.js');

test('arrow navigation starts and wraps in both directions', () => {
    assert.equal(move(-1, 0, 1), -1);
    assert.equal(move(-1, 3, 1), 0);
    assert.equal(move(-1, 3, -1), 2);
    assert.equal(move(0, 3, -1), 2);
    assert.equal(move(2, 3, 1), 0);
});
