const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { createMatcher } = require('../../src/main/resources/static/js/objekt-incomplete.js');

const membersSource = fs.readFileSync(path.resolve(__dirname,
    '../../src/main/java/com/example/triplesweb/util/TripleSMembers.java'), 'utf8');
const korean = [...membersSource.match(/NAMES_KO = List\.of\(([\s\S]*?)\);/)[1].matchAll(/"([^"]+)"/g)]
    .map(match => match[1]);
const english = Object.fromEntries([...membersSource.matchAll(/Map\.entry\("([^"]+)", "([^"]+)"\)/g)]
    .map(match => [match[1], match[2]]));
assert.equal(korean.length, 24);

const aliases = korean.map(ko => ({ ko, en: english[ko] }));
const { matchesFor, nameHits } = createMatcher(aliases);
const cards = aliases.map((alias, index) => ({
    card: String(index + 1),
    member: alias.ko,
    english: alias.en,
    memberSlug: alias.en.toLowerCase(),
    slug: `sample02-${alias.en.toLowerCase()}-101z`
}));
const noSurname = new Set(['카에데', '코토네']);

function matched(fileName) {
    return matchesFor({ name: fileName }, cards);
}

function onlySelf(fileName, member) {
    const hits = matched(fileName);
    assert.equal(hits.length, 1, `${fileName} -> ${hits.map(card => card.member).join(',')}`);
    assert.equal(hits[0].member, member);
}

test('each of the 24 members matches only itself across filename forms', () => {
    for (const alias of aliases) {
        const en = alias.en;
        const spaced = en.replace(/([a-z])([A-Z])/g, '$1 $2');
        onlySelf(`${en}.png`, alias.ko);
        onlySelf(`${en.toLowerCase()}315z.png`, alias.ko);
        onlySelf(`sample02-${en.toLowerCase()}-101z.png`, alias.ko);
        onlySelf(`${alias.ko}.png`, alias.ko);
        onlySelf(`${alias.ko.normalize('NFD')}.png`, alias.ko);
        onlySelf(`${spaced}.png`, alias.ko);
        const chars = Array.from(alias.ko);
        if (chars.length === 3 && !noSurname.has(alias.ko)) {
            onlySelf(`${chars.slice(1).join('')}.png`, alias.ko);
        } else if (noSurname.has(alias.ko)) {
            assert.deepEqual(matched(`${chars.slice(1).join('')}.png`), []);
        }
    }
});

test('packed substrings and generic names stay unmatched', () => {
    onlySelf('정혜린.jpg', '정혜린');
    onlySelf('정혜린 뒷면.jpg', '정혜린');
    onlySelf('설린.jpg', '설린');
    onlySelf('설린 뒷면.jpg', '설린');
    onlySelf('유연.png', '김유연');
    onlySelf('나경 315Z.png', '김나경');
    assert.deepEqual(matched('KakaoTalk_20261223_convenient.png'), []);
    assert.deepEqual(matched('DaHyunSeo.png'), []);
    assert.deepEqual(matched('back.png'), []);
    assert.deepEqual(matched('IMG_1234.png'), []);
    assert.equal(nameHits('SeoYeon_JiWoo.png').length, 2);
    assert.deepEqual(matched('SeoYeon_JiWoo.png'), []);
});
