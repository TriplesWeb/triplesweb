const { test } = require('node:test');
const assert = require('node:assert/strict');
const { kstDate, midnightDelay, onDate, shiftMonth } = require('../../src/main/resources/static/js/home-calendar.js');

test('KST midnight changes the date and month at 15:00 UTC', () => {
    const before = Date.parse('2026-12-31T14:59:59Z');
    assert.equal(kstDate(before), '2026-12-31');
    assert.equal(midnightDelay(before), 1000);
    assert.equal(kstDate(before + 1000), '2027-01-01');
    assert.equal(midnightDelay(before + 1000), 86400000);
    assert.equal(shiftMonth('2026-12-01', 1), '2027-01-01');
});

test('event ranges include both endpoints', () => {
    const event = { start: '2026-12-23', end: '2026-12-25' };
    assert.deepEqual(onDate([event], '2026-12-23'), [event]);
    assert.deepEqual(onDate([event], '2026-12-25'), [event]);
    assert.deepEqual(onDate([event], '2026-12-26'), []);
});

test('Los Angeles evening is already the next Korean date', () => {
    assert.equal(kstDate(Date.parse('2026-12-23T08:30:00Z')), '2026-12-23');
    assert.equal(kstDate(Date.parse('2026-12-23T16:00:00Z')), '2026-12-24');
});
